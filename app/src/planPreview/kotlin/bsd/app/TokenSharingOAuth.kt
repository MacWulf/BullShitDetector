package bsd.app

import android.content.Context
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import bsd.core.DiagnosticEvent
import bsd.core.Diagnostics
import bsd.core.FailureKind
import bsd.core.ProviderFailure
import bsd.provider.OAuthCredentialPort
import bsd.provider.PlanCredentials
import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jwt.SignedJWT
import com.nimbusds.oauth2.sdk.id.ClientID
import com.nimbusds.oauth2.sdk.id.Issuer
import com.nimbusds.openid.connect.sdk.Nonce
import com.nimbusds.openid.connect.sdk.validators.IDTokenValidator
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import net.openid.appauth.*
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.json.JSONObject
import java.net.InetAddress
import java.net.URI
import java.security.MessageDigest
import java.util.UUID
import java.util.logging.Level
import java.util.logging.Logger
import kotlin.coroutines.resume

internal class TokenSharingOAuth(private val context: Context) : OAuthCredentialPort {
    private val lock = Mutex()
    private val vault = EncryptedState(context)
    private val oauth = AuthorizationService(context)
    private val config = AuthorizationServiceConfiguration(
        Uri.parse("$ISSUER/api/accounts/authorize"), Uri.parse("$ISSUER/api/accounts/oauth/token")
    )

    suspend fun connect(awaitUi: suspend () -> Unit) {
        // Never allow two browser attempts (or launch a second registration on rapid taps).
        if (!lock.tryLock()) return
        try {
            withTimeout(180_000) {
                val saved = read()
                val host = vault.get("plan-host") ?: ("urn:uuid:" + UUID.randomUUID()).also { vault.put("plan-host", it) }
                val result = authorize(saved, host, awaitUi)
                persist(result)
            }
        } finally {
            lock.unlock()
        }
    }

    private suspend fun authorize(saved: JSONObject?, host: String, awaitUi: suspend () -> Unit): JSONObject {
        val existing = saved?.getString("client")
        val response = CompletableDeferred<Callback>()
        // Reuse the private diagnostic harness; no request lines with codes may be logged.
        Logger.getLogger(MockWebServer::class.java.name).level = Level.OFF
        val listener = MockWebServer().apply { bodyLimit = 0L }
        try {
            withContext(Dispatchers.IO) { listener.start(InetAddress.getByName("127.0.0.1"), 0) }
            val redirect = Uri.parse("http://127.0.0.1:" + listener.port + "/auth/callback")
            val params = mutableMapOf("resource" to RESOURCE, "ext_agent_host_id" to host)
            if (existing == null) params["agent_name_hint"] = "BullShitDetector"
            val request = AuthorizationRequest.Builder(config, existing ?: "dynamic_agent_client", ResponseTypeValues.CODE, redirect)
                .setScope("openid profile email offline_access resource.invoke chatgpt.tokens.use.direct")
                .setNonce(UUID.randomUUID().toString()).setAdditionalParameters(params).build()
            val expectedState = requireNotNull(request.state)
            val nonce = requireNotNull(request.nonce)
            val verifier = requireNotNull(request.codeVerifier)
            require(request.codeVerifierChallengeMethod == "S256")
            listener.dispatcher = object : Dispatcher() {
                override fun dispatch(req: RecordedRequest): MockResponse {
                    val result = validateCallback(req.method, req.getHeader("Host"), req.requestUrl, listener.port, expectedState, existing)
                    val accepted = result != null && response.complete(result)
                    return MockResponse().setResponseCode(if (accepted) 200 else 400)
                        .setHeader("Cache-Control", "no-store")
                        .setHeader("Referrer-Policy", "no-referrer")
                        .setHeader("Content-Type", "text/plain; charset=utf-8")
                        .setBody(if (accepted) "Callback received. Return to BullShitDetector." else "This is not a valid callback.")
                }
            }
            withContext(Dispatchers.Main) {
                val intent = CustomTabsIntent.Builder().build()
                intent.intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                intent.launchUrl(context, request.toUri())
            }
            val callback = (try { response.await() } catch (e: TimeoutCancellationException) {
                Diagnostics.record(DiagnosticEvent.CALLBACK_MISSING)
                throw e
            }) as? Callback.Accepted ?: run {
                Diagnostics.record(DiagnosticEvent.CALLBACK_MISSING)
                return saved ?: JSONObject()
            }
            Diagnostics.record(DiagnosticEvent.CALLBACK_ACCEPTED)
            // Keep the issued ID even if the code exchange fails; do not make duplicate grants.
            val issued = saved ?: JSONObject().put("client", callback.clientId)
            if (saved == null) persist(issued)
            // The browser has acknowledged the callback. Keep the one-time exchange in the
            // user's resumed app, rather than consuming the code from a background activity.
            Diagnostics.record(DiagnosticEvent.EXCHANGE_AWAITING_APP)
            awaitUi()
            val exchange = TokenRequest.Builder(config, callback.clientId)
                .setGrantType(GrantTypeValues.AUTHORIZATION_CODE)
                .setAuthorizationCode(callback.code).setRedirectUri(redirect)
                .setCodeVerifier(verifier).setNonce(nonce)
                .setAdditionalParameters(mapOf("resource" to RESOURCE)).build()
            Diagnostics.record(DiagnosticEvent.EXCHANGE_STARTED)
            val (token, failure) = send(exchange)
            if (token == null) {
                Diagnostics.record(DiagnosticEvent.EXCHANGE_FAILED)
                recordExchangeCause(failure, false)
                throw exchangeFailure(failure)
            }
            val id = requireNotNull(token.idToken)
            val sub = subject(id, callback.clientId, nonce)
            require(!issued.has("subject") || issued.getString("subject") == sub)
            return accept(issued.put("subject", sub), token, initial = true)
                .also { Diagnostics.record(DiagnosticEvent.EXCHANGE_OK) }
        } finally {
            response.cancel()
            withContext(NonCancellable + Dispatchers.IO) { runCatching { listener.shutdown() } }
        }
    }

    private suspend fun subject(id: String, client: String, nonce: String?): String = withContext(Dispatchers.IO) {
        val signed = SignedJWT.parse(id)
        require(signed.header.algorithm == JWSAlgorithm.RS256)
        val verifier = IDTokenValidator(Issuer(ISSUER), ClientID(client), JWSAlgorithm.RS256,
            URI("$ISSUER/.well-known/jwks.json").toURL())
        verifier.validate(signed, nonce?.let(::Nonce)).subject?.value?.takeIf { it.isNotBlank() }
            ?: error("missing_identity")
    }

    private fun accept(saved: JSONObject, token: TokenResponse, initial: Boolean): JSONObject {
        val scopes = if (initial) token.scope.orEmpty() else token.scope ?: saved.getString("scope")
        val expiry = token.accessTokenExpirationTime
        require(token.tokenType.equals("Bearer", ignoreCase = true) &&
            !token.accessToken.isNullOrBlank() && expiry != null && expiry > System.currentTimeMillis())
        val refresh = token.refreshToken ?: if (initial) null else saved.optString("refresh").ifBlank { null }
        require(!refresh.isNullOrBlank())
        return saved.put("access", token.accessToken).put("expiry", expiry).put("refresh", refresh)
            .put("scope", scopes).apply { token.idToken?.let { put("identity", it) } }
    }

    private suspend fun send(request: TokenRequest): Pair<TokenResponse?, AuthorizationException?> =
        withTimeout(30_000) {
            suspendCancellableCoroutine { continuation ->
                oauth.performTokenRequest(request) { token, failure ->
                    if (continuation.isActive) continuation.resume(token to failure)
                }
            }
        }

    override suspend fun fresh(): PlanCredentials? = lock.withLock {
        try {
            val saved = read() ?: return@withLock null
            val sub = saved.optString("subject").takeIf { it.isNotBlank() } ?: return@withLock null
            val client = saved.getString("client")
            if (!eligible(scopes(saved))) return@withLock null
            val now = System.currentTimeMillis()
            if (mustRefresh(saved.optLong("expiry"), now)) {
                val refresh = saved.optString("refresh").takeIf { it.isNotBlank() } ?: return@withLock null
                val request = TokenRequest.Builder(config, client).setGrantType(GrantTypeValues.REFRESH_TOKEN)
                    .setRefreshToken(refresh).setAdditionalParameters(mapOf("resource" to RESOURCE)).build()
                Diagnostics.record(DiagnosticEvent.REFRESH_STARTED)
                val (response, failure) = send(request)
                if (response == null) {
                    Diagnostics.record(DiagnosticEvent.REFRESH_FAILED)
                    recordExchangeCause(failure, true)
                    if (isTerminalRefresh(failure?.error)) {
                        persist(mappingOnly(saved))
                        return@withLock null
                    }
                    throw exchangeFailure(failure)
                }
                // Validate any new signed identity; retain the previously verified mapping otherwise.
                if (response.idToken != null) require(subject(response.idToken!!, client, null) == sub)
                persist(accept(saved, response, initial = false))
                Diagnostics.record(DiagnosticEvent.REFRESH_OK)
            }
            val grants = scopes(saved)
            if (!eligible(grants)) return@withLock null
            val access = saved.optString("access").takeIf { it.isNotBlank() } ?: return@withLock null
            val account = MessageDigest.getInstance("SHA-256").digest("$client:$sub".toByteArray())
                .joinToString("") { "%02x".format(it) }
            PlanCredentials(account, client, grants, access)
        } catch (_: TimeoutCancellationException) {
            Diagnostics.record(DiagnosticEvent.REFRESH_FAILED)
            throw ProviderFailure(FailureKind.NETWORK,"refresh_timeout")
        } catch (e: CancellationException) {
            throw e
        } catch (e: ProviderFailure) {
            throw e
        } catch (_: Exception) {
            Diagnostics.record(DiagnosticEvent.REFRESH_FAILED)
            null
        }
    }

    /** Classify only documented/fixed machine values; no upstream body reaches UI or logs. */
    private fun recordExchangeCause(error: AuthorizationException?, refresh: Boolean) {
        Diagnostics.record(DiagnosticEvent.OAUTH_EXCHANGE_CAUSE, if (refresh) 1 else 0,
            classifyOAuthCause(error?.cause), when {
                error == null -> 0
                error.type == AuthorizationException.TYPE_GENERAL_ERROR &&
                    error.code == AuthorizationException.GeneralErrors.NETWORK_ERROR.code -> 1
                error.type == AuthorizationException.TYPE_OAUTH_TOKEN_ERROR -> 2
                else -> 3
            })
    }

    private fun exchangeFailure(error:AuthorizationException?):ProviderFailure {
        val kind=when {
            error?.error in setOf("rate_limit_exceeded","usage_limit_exceeded") -> FailureKind.QUOTA
            (error?.type==AuthorizationException.TYPE_GENERAL_ERROR &&
                error.code==AuthorizationException.GeneralErrors.NETWORK_ERROR.code) ||
                error?.error in setOf("temporarily_unavailable","server_error") -> FailureKind.NETWORK
            error?.error in setOf("invalid_grant","access_denied","invalid_client") -> FailureKind.AUTH
            else -> FailureKind.INVALID_RESPONSE
        }
        return ProviderFailure(kind,"oauth_exchange_failed")
    }

    // Public preview sign-out is local; remote disconnection remains in ChatGPT settings.
    suspend fun signOut() = lock.withLock { read()?.let { persist(mappingOnly(it)) }; Unit }

    private fun scopes(record: JSONObject) = record.optString("scope").split(' ').filter(String::isNotBlank).toSet()
    private fun read(): JSONObject? = vault.get("plan-session")?.let(::JSONObject)
    private fun persist(record: JSONObject) {
        if (record.has("client")) vault.put("plan-session", record.toString())
    }
    private fun mappingOnly(record: JSONObject) = JSONObject().put("client", record.getString("client"))
        .apply { if (record.has("subject")) put("subject", record.getString("subject")) }
    companion object {
        const val ISSUER = "https://auth.openai.com"
        const val RESOURCE = "https://api.openai.com/v1"
    }
}

internal fun eligible(scopes: Set<String>) = scopes.containsAll(setOf("resource.invoke", "chatgpt.tokens.use.direct"))
internal fun mustRefresh(expiry: Long, now: Long) = expiry <= now || expiry - now <= 60_000
internal fun isTerminalRefresh(code: String?) = code in setOf("invalid_grant", "invalid_refresh_token",
    "token_expired", "refresh_token_expired", "refresh_token_invalidated", "refresh_token_reused")
