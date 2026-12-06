package bsd.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import bsd.provider.OAuthCredentialPort
import bsd.provider.PlanCredentials
import com.nimbusds.jwt.SignedJWT
import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.oauth2.sdk.id.ClientID
import com.nimbusds.oauth2.sdk.id.Issuer
import com.nimbusds.openid.connect.sdk.Nonce
import com.nimbusds.openid.connect.sdk.validators.IDTokenValidator
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import net.openid.appauth.*
import org.json.JSONObject
import java.security.MessageDigest
import kotlin.coroutines.resume

/** AppAuth owns OAuth/PKCE; Nimbus validates signed identity. No borrowed client ID or secret. */
internal class NativeOAuth(private val context:Context):OAuthCredentialPort {
    private val issuer="https://auth.openai.com"
    private val resource="https://api.openai.com/v1"
    private val required=setOf("resource.invoke","chatgpt.tokens.use.direct")
    private val client=BuildConfig.OPENAI_CLIENT_ID
    private val redirect=Uri.parse(BuildConfig.OPENAI_REDIRECT_URI)
    private val storage=EncryptedState(context)
    private val service=AuthorizationService(context)
    private val mutex=Mutex()
    private fun configOk(c:AuthorizationServiceConfiguration):Boolean {
        val d=c.discoveryDoc ?: return false
        val endpoints=listOf(c.authorizationEndpoint,c.tokenEndpoint,d.jwksUri)
        return d.issuer==issuer && endpoints.all { it.scheme=="https" && it.host=="auth.openai.com" && it.port==-1 && it.userInfo==null }
    }
    suspend fun begin():Intent=mutex.withLock {
        require(BuildConfig.LIVE_ENABLED && client.isNotBlank() && redirect.scheme=="https")
        val c=suspendCancellableCoroutine<AuthorizationServiceConfiguration?> { k ->
            AuthorizationServiceConfiguration.fetchFromIssuer(Uri.parse(issuer)) { cfg,_ -> if(k.isActive)k.resume(cfg) }
        } ?: error("discovery_failed")
        require(configOk(c))
        val r=AuthorizationRequest.Builder(c,client,ResponseTypeValues.CODE,redirect)
            .setScope("openid offline_access resource.invoke chatgpt.tokens.use.direct")
            .setAdditionalParameters(mapOf("resource" to resource)).build()
        require(!r.codeVerifier.isNullOrBlank() && !r.nonce.isNullOrBlank() && !r.state.isNullOrBlank())
        storage.put("pending",r.jsonSerializeString())
        service.getAuthorizationRequestIntent(r)
    }
    suspend fun finish(intent:Intent?)=mutex.withLock {
        val pending=storage.get("pending") ?: return@withLock
        storage.remove("pending")
        val r=AuthorizationRequest.jsonDeserialize(pending)
        val a=intent?.let(AuthorizationResponse::fromIntent) ?: return@withLock
        require(a.state==r.state && a.request.clientId==client && a.request.redirectUri==redirect &&
            a.request.codeVerifier==r.codeVerifier && a.request.nonce==r.nonce && configOk(r.configuration))
        val token=suspendCancellableCoroutine<TokenResponse?> { k ->
            service.performTokenRequest(a.createTokenExchangeRequest(mapOf("resource" to resource))) { t,_ ->
                if(k.isActive)k.resume(t)
            }
        } ?: error("token_exchange_failed")
        val granted=token.scope.orEmpty().split(" ").filter{it.isNotBlank()}.toSet()
        require(granted.containsAll(required) && !token.accessToken.isNullOrBlank())
        val sub=verify(token.idToken ?: error("missing_identity"),r.configuration,r.nonce)
        val state=AuthState(a,null);state.update(token,null)
        storage.put("session",JSONObject().put("auth",state.jsonSerializeString()).put("sub",sub)
            .put("scope",granted.joinToString(" ")).put("client",client).toString())
    }
    private suspend fun verify(raw:String,c:AuthorizationServiceConfiguration,nonce:String?):String=withContext(Dispatchers.IO){
        require(configOk(c))
        val validator=IDTokenValidator(Issuer(issuer),ClientID(client),JWSAlgorithm.RS256,
            java.net.URI(c.discoveryDoc!!.jwksUri.toString()).toURL())
        val claims=validator.validate(SignedJWT.parse(raw),nonce?.let(::Nonce))
        claims.subject?.value?.takeIf { it.isNotBlank() } ?: error("missing_identity_subject")
    }
    override suspend fun fresh():PlanCredentials?=mutex.withLock {
        try {
            val saved=storage.get("session")?.let(::JSONObject) ?: return@withLock null
            if(saved.getString("client")!=client)return@withLock null
            val state=AuthState.jsonDeserialize(saved.getString("auth"))
            val c=state.authorizationServiceConfiguration ?: return@withLock null
            if(!configOk(c))return@withLock null
            val sub=saved.getString("sub")
            val access=suspendCancellableCoroutine<String?> { k ->
                state.performActionWithFreshTokens(service,mapOf("resource" to resource)) { token,_,ex ->
                    if(k.isActive)k.resume(if(ex==null)token else null)
                }
            } ?: return@withLock null
            val scopes=state.scope.orEmpty().split(" ").filter{it.isNotBlank()}.toSet()
            if(!scopes.containsAll(required))return@withLock null
            val old=AuthState.jsonDeserialize(saved.getString("auth")).idToken
            if(state.idToken!=old && verify(state.idToken ?: error("missing_identity"),c,null)!=sub) {
                storage.remove("session");return@withLock null
            }
            storage.put("session",saved.put("auth",state.jsonSerializeString()).toString())
            val account=MessageDigest.getInstance("SHA-256").digest((client+":"+sub).toByteArray())
                .joinToString(""){"%02x".format(it)}
            PlanCredentials(account,client,scopes,access)
        } catch(e:CancellationException){throw e}
          catch(_:Exception){null}
    }
    suspend fun signOut()=mutex.withLock {
        // Local sign-out is guaranteed. Remote grant revocation needs registered-client validation.
        storage.remove("session");storage.remove("pending")
    }
}
