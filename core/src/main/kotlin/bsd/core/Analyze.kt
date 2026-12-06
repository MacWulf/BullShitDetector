package bsd.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

class Analyze(private val store: JobStore, private val sessions: SessionPort,
    private val research: ResearchPort, private val knowledge: KnowledgePort,
    private val engine: DecisionEngine, private val clock: () -> Long) {
    suspend fun execute(account: String, id: String) {
        var job = store.get(account, id) ?: return
        if (job.terminal || job.stage == JobStage.CLARIFICATION) return
        suspend fun save(next: AnalysisJob) {
            currentCoroutineContext().ensureActive()
            if (!store.replace(job, next)) throw CancellationException("job_changed")
            if (next.stage != job.stage) when (next.stage) {
                JobStage.IDENTIFYING -> Diagnostics.record(DiagnosticEvent.IDENTIFYING)
                JobStage.CLARIFICATION -> Diagnostics.record(DiagnosticEvent.CLARIFICATION)
                JobStage.RESEARCHING -> Diagnostics.record(DiagnosticEvent.RESEARCHING)
                JobStage.COMPLETE -> Diagnostics.record(DiagnosticEvent.COMPLETE, next.findings.size)
                else -> Unit
            }
            job = next
        }
        suspend fun checkSession() {
            val session = sessions.current()
            if (session == null || session.accountId != account || !session.planGranted || job.model !in session.allowedModels)
                throw ProviderFailure(FailureKind.AUTH, "session_or_model_unavailable")
        }
        val context=ResearchContext(account,id,job.reportLanguage)
        try {
            checkSession()
            if (!InputPolicy.valid(job.input)) throw ProviderFailure(FailureKind.INVALID_RESPONSE, "invalid_input")
            val product = job.product ?: run {
                save(job.copy(stage=JobStage.IDENTIFYING, message=null))
                checkSession()
                val result = research.identify(job.input, job.model, context)
                val candidates = result.candidates.filter { it.valid() }.distinctBy { it.id }
                if (!result.definitive || candidates.size != 1) {
                    save(job.copy(stage=JobStage.CLARIFICATION, candidates=candidates, message="confirm_product"))
                    return
                }
                candidates.single().also { save(job.copy(product=it, candidates=emptyList())) }
            }
            save(job.copy(stage=JobStage.RESEARCHING, message=null))
            if (job.claims.isEmpty()) {
                checkSession()
                val claims = research.claims(product, job.input, job.model, context)
                if (claims.any { !it.valid() || it.productId != product.id })
                    throw ProviderFailure(FailureKind.INVALID_RESPONSE, "invalid_claim")
                save(job.copy(claims=claims.distinctBy { it.id }.sortedBy { it.id }))
            }
            for (claim in job.claims) {
                currentCoroutineContext().ensureActive()
                if (job.findings.any { it.claim.id == claim.id && it.verdict != null }) continue
                val now = clock()
                val cached = knowledge.lookup(claim, now)
                val cachedFinding = cached?.let { engine.evaluate(claim, it.research, now, it.verifiedCitationIds) }
                val finding = if (cachedFinding?.verdict != null) cachedFinding else {
                    checkSession()
                    try {
                        val result = research.research(claim, job.model, context)
                        engine.evaluate(claim, result.research, clock(), result.verifiedCitationIds)
                    } catch (e: ProviderFailure) {
                        // A single malformed evidence response must not erase the other findings.
                        // Network, plan/quota and login failures still pause and preserve the job.
                        if(e.kind!=FailureKind.INVALID_RESPONSE || e.message !in setOf(
                                "invalid_structured_output","missing_web_search","missing_verified_sources","model_refusal")) throw e
                        Diagnostics.failure(e.kind,e.message)
                        Diagnostics.record(DiagnosticEvent.CLAIM_RESEARCH_INCONCLUSIVE)
                        val unresolved=Research(emptyList(),emptyList(),Closure.OPEN,"","research_response_inconclusive")
                        engine.evaluate(claim,unresolved,clock(),emptySet())
                            .copy(verdict=null,conflict=false,decisionReason="research_response_inconclusive")
                    }
                }
                save(job.copy(findings=job.findings.filterNot { it.claim.id == claim.id } + finding))
            }
            val resultCode = when {
                job.claims.isEmpty() -> "no_checkable_claims"
                job.findings.any { it.verdict == null } -> "partial"
                else -> null
            }
            if (resultCode=="no_checkable_claims") Diagnostics.record(DiagnosticEvent.NO_CHECKABLE_CLAIMS)
            save(job.copy(stage=JobStage.COMPLETE, message=resultCode))
        } catch (e: CancellationException) { throw e }
        catch (e: ProviderFailure) {
            Diagnostics.failure(e.kind, e.message)
            val state = when(e.kind) {
                FailureKind.AUTH, FailureKind.UNAVAILABLE -> JobStage.PAUSED_AUTH
                FailureKind.QUOTA -> JobStage.PAUSED_QUOTA
                FailureKind.NETWORK -> JobStage.PAUSED_NETWORK
                FailureKind.INVALID_RESPONSE -> JobStage.FAILED
            }
            save(job.copy(stage=state, message=e.message))
        } catch (_: Exception) {
            Diagnostics.record(DiagnosticEvent.UNEXPECTED_FAILURE)
            save(job.copy(stage=JobStage.FAILED, message="unexpected_error"))
        }
    }
}
