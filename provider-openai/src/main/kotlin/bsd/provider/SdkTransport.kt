package bsd.provider

import bsd.core.*
import bsd.sdk.PlanSdk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// Deliberately not a data class: accidental logging must not expose bearer credentials.
class PlanCredentials(val accountId:String,val clientId:String,val scopes:Set<String>,val accessToken:String)
interface OAuthCredentialPort {
    suspend fun fresh():PlanCredentials?
}
@Serializable private data class Catalog(val models:List<ModelEntry>)
@Serializable private data class ModelEntry(val slug:String,val display_name:String,val visibility:String)
class SdkTransport(private val credentials:OAuthCredentialPort,private val photoData:(String)->String):
    OfficialResponsesTransport {
    private val sdk=PlanSdk()
    private val json=Json {ignoreUnknownKeys=true}
    private suspend fun authorized(accountId:String):PlanCredentials {
        val c=credentials.fresh() ?: throw ProviderFailure(FailureKind.AUTH,"sign_in_required")
        if(c.accountId!=accountId || !c.scopes.containsAll(setOf("resource.invoke","chatgpt.tokens.use.direct")))
            throw ProviderFailure(FailureKind.AUTH,"plan_grant_required")
        return c
    }
    // Cache only model names for a single verified account/client, never a token or a grant.
    private val catalogLock=kotlinx.coroutines.sync.Mutex()
    private data class CachedCatalog(val account:String,val client:String,val loaded:Long,val models:Map<String,String>)
    private var cache:CachedCatalog?=null
    private suspend fun models(c:PlanCredentials):Map<String,String> {
        catalogLock.lock()
        try {
            val now=System.nanoTime()
            val old=cache
            if (old!=null && old.account==c.accountId && old.client==c.clientId &&
                now-old.loaded in 0..15_000_000_000L) return old.models
            return providerCall {
                json.decodeFromString<Catalog>(sdk.models(c.accessToken)).models
                    .filter {it.visibility=="list" && it.slug.isNotBlank() && it.display_name.isNotBlank()}
                    .associate {it.slug to it.display_name}
                    .also { Diagnostics.record(DiagnosticEvent.CATALOG_LOADED, it.size) }
            }.also { cache=CachedCatalog(c.accountId,c.clientId,System.nanoTime(),it) }
        } finally { catalogLock.unlock() }
    }
    suspend fun clearCatalog() {
        catalogLock.lock()
        try { cache=null } finally { catalogLock.unlock() }
    }
    override suspend fun grant(accountId:String):PlanGrant? {
        val c=authorized(accountId) // Always get fresh validated OAuth credentials before touching cache.
        return PlanGrant(accountId,c.clientId,c.scopes,models(c).keys)
    }
    override suspend fun complete(accountId:String,model:String,instructions:String,data:String,photoId:String?,web:Boolean):CompletedResponse {
        val c=authorized(accountId)
        // Actual account model list is checked before each inference by the application adapter.
        return providerCall {
            val result=sdk.complete(c.accessToken,model,instructions,data,photoId?.let(photoData),web)
            if (web) Diagnostics.record(DiagnosticEvent.WEB_EVIDENCE,
                result.completedSearchEvents, result.completedFinalSearches, result.citations.size)
            CompletedResponse(result.text,result.citations.map{RetrievedCitation(it.key,it.value)}.toSet(),true,result.usedWeb)
        }
    }
    private suspend fun <T> providerCall(block:()->T):T = try {
        runInterruptible(Dispatchers.IO){block()}
    } catch(e:CancellationException){throw e}
      catch(e:PlanSdk.Failed){
        val code=e.code.lowercase()
        val kind=when {
            "usage_limit" in code || "usage_unavailable" in code -> FailureKind.QUOTA
            "invalid_user" in code || "auth_required" in code || "revoked" in code -> FailureKind.AUTH
            else -> FailureKind.INVALID_RESPONSE
        }
        val reason=when(code) {
            "incomplete_response", "stream_not_completed", "empty_structured_output", "model_refusal" -> code
            else -> "official_provider_error"
        }
        throw ProviderFailure(kind,reason)
    } catch(e:Exception) {
        // No exception body is logged: service errors may contain request content.
        val kind=when(e.javaClass.simpleName) {
            "UnauthorizedException","PermissionDeniedException" -> FailureKind.AUTH
            "RateLimitException" -> FailureKind.QUOTA
            "OpenAIIOException","SocketTimeoutException","IOException","ConnectException","InternalServerException" -> FailureKind.NETWORK
            else -> FailureKind.INVALID_RESPONSE
        }
        val reason=when(e.javaClass.simpleName) {
            "BadRequestException" -> "server_bad_request"
            "NotFoundException" -> "server_not_found"
            "UnprocessableEntityException" -> "server_unprocessable"
            else -> "official_provider_request_failed"
        }
        throw ProviderFailure(kind,reason)
    }
}
