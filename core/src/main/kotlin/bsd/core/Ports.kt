package bsd.core

import kotlinx.coroutines.flow.Flow

data class Session(val accountId: String, val planGranted: Boolean, val allowedModels: Set<String>)
enum class FailureKind { AUTH, QUOTA, NETWORK, INVALID_RESPONSE, UNAVAILABLE }
class ProviderFailure(val kind: FailureKind, message: String) : Exception(message)
interface SessionPort {
    suspend fun current(): Session?
    suspend fun signOut()
}
data class ResearchContext(val accountId:String,val jobId:String,val reportLanguage:String,val photoOnly:Boolean=false)
data class Identification(val candidates: List<Product>, val definitive: Boolean)
data class ResearchResult(val research: Research, val verifiedCitationIds: Set<String>)
interface ResearchPort {
    // Each call is isolated by job context. Only an authorized adapter may create citation attestations.
    suspend fun identify(input: ProductInput, model: String, context: ResearchContext): Identification
    suspend fun claims(product: Product, input: ProductInput, model: String, context: ResearchContext): List<Claim>
    suspend fun research(claim: Claim, model: String, context: ResearchContext): ResearchResult
}
interface KnowledgePort {
    suspend fun lookup(claim: Claim, at: Long): ResearchResult?
}
object EmptyKnowledge : KnowledgePort {
    override suspend fun lookup(claim: Claim, at: Long): ResearchResult? = null
}
interface JobStore {
    fun observe(account: String): Flow<List<AnalysisJob>>
    suspend fun get(account: String, id: String): AnalysisJob?
    suspend fun createIfIdle(job: AnalysisJob): Boolean
    // Compare-and-set prevents a stopped or cancelled worker resurrecting a job.
    suspend fun replace(expected: AnalysisJob, next: AnalysisJob): Boolean
    suspend fun delete(account: String, id: String)
    suspend fun deleteAll(account: String)
}
object LockedSession : SessionPort {
    override suspend fun current(): Session? = null
    override suspend fun signOut() {}
}
object LockedResearch : ResearchPort {
    private fun unavailable(): Nothing = throw ProviderFailure(FailureKind.UNAVAILABLE, "official_integration_unavailable")
    override suspend fun identify(input: ProductInput, model: String, context: ResearchContext): Identification = unavailable()
    override suspend fun claims(product: Product, input: ProductInput, model: String, context: ResearchContext): List<Claim> = unavailable()
    override suspend fun research(claim: Claim, model: String, context: ResearchContext): ResearchResult = unavailable()
}
