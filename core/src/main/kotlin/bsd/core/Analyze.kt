package bsd.core

import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

class Analyze(private val store: JobStore, private val sessions: SessionPort,
    private val research: ResearchPort, private val knowledge: KnowledgePort,
    private val engine: DecisionEngine, private val clock: () -> Long,
    private val concurrency: Int = 1) {
    init { require(concurrency in 1..8) }

    private data class Outcome(val index: Int, val finding: Finding? = null, val failure: ProviderFailure? = null)
    suspend fun execute(account: String, id: String) = Diagnostics.run { executeInTrace(account, id) }
    private suspend fun executeInTrace(account: String, id: String) {
        var job = store.get(account, id) ?: return
        if (!job.stage.runsWorker) return
        Diagnostics.record(DiagnosticEvent.RUN_START, job.input.kind.ordinal+1, job.claims.size, job.findings.size)
        suspend fun save(next: AnalysisJob) {
            currentCoroutineContext().ensureActive()
            if (!store.replace(job, next)) throw CancellationException("job_changed")
            if (next.stage != job.stage)
                Diagnostics.record(DiagnosticEvent.RUN_STAGE, job.stage.ordinal+1, next.stage.ordinal+1, next.findings.size)
            if (next.stage != job.stage) when (next.stage) {
                JobStage.IDENTIFYING -> Diagnostics.record(DiagnosticEvent.IDENTIFYING)
                JobStage.CLARIFICATION -> Diagnostics.record(DiagnosticEvent.CLARIFICATION)
                JobStage.RESEARCHING -> Diagnostics.record(DiagnosticEvent.RESEARCHING)
                JobStage.COMPLETE -> Diagnostics.record(DiagnosticEvent.COMPLETE, next.findings.size)
                else -> Unit
            }
            job = next
        }
        suspend fun checkSession(model: String) {
            val session = sessions.current()
            if (session == null || session.accountId != account || !session.planGranted || model !in session.allowedModels)
                throw ProviderFailure(FailureKind.AUTH, "session_or_model_unavailable")
        }
        val context=ResearchContext(account,id,job.reportLanguage)
        try {
            checkSession(job.model)
            if (!InputPolicy.valid(job.input)) throw ProviderFailure(FailureKind.INVALID_RESPONSE, "invalid_input")
            val product = job.product ?: run {
                save(job.copy(stage=JobStage.IDENTIFYING, message=null))
                checkSession(job.model)
                val result = research.identify(job.input, job.model, context)
                val candidates = result.candidates.filter { it.valid() }.distinctBy { it.id }
                if (candidates.isEmpty()) {
                    if (job.input.kind != InputKind.PHOTO) {
                        save(job.copy(stage=JobStage.NO_PRODUCT, candidates=emptyList(), message=null))
                        return
                    }
                    // Scope-only identity, not a catalog product and never shared across photos.
                    photoScopeProduct(job.id).also {
                        save(job.copy(product=it, photoOnly=true, candidates=emptyList()))
                    }
                } else {
                    if (!result.definitive || candidates.size != 1) {
                        save(job.copy(stage=JobStage.CLARIFICATION, candidates=candidates, message="confirm_product"))
                        return
                    }
                    candidates.single().also { save(job.copy(product=it, candidates=emptyList())) }
                }
            }
            val claimContext = context.copy(photoOnly=job.photoOnly)
            save(job.copy(stage=JobStage.RESEARCHING, message=null))
            if (job.claims.isEmpty()) {
                checkSession(job.model)
                val claims = research.claims(product, job.input, job.model, claimContext)
                if (claims.any { !it.valid() || it.productId != product.id })
                    throw ProviderFailure(FailureKind.INVALID_RESPONSE, "invalid_claim")
                val selected = uniqueClaims(product, claims)
                Diagnostics.record(DiagnosticEvent.CLAIM_FILTER, claims.size, selected.size)
                save(job.copy(claims=selected))
            }
            val model = job.model
            val completed = job.resolvedFindings.keys
            val pending = job.claims.filterNot { it.id in completed }
            val failure = researchPending(pending, {
                if (claimContext.photoOnly) evaluatePhotoOnly(it, clock())
                else evaluate(it, model, claimContext) { checkSession(model) }
            }) { finding ->
                // The coordinator is the sole writer; completion order cannot change report order.
                save(job.copy(findings=(job.findings.filterNot { it.claim.id == finding.claim.id } + finding).sortedBy { it.claim.id }))
            }
            if (failure != null) throw failure
            val resultCode = when {
                job.claims.isEmpty() -> "no_checkable_claims"
                job.hasUnfinishedClaims -> "partial"
                else -> null
            }
            if (resultCode=="no_checkable_claims") Diagnostics.record(DiagnosticEvent.NO_CHECKABLE_CLAIMS)
            save(job.copy(stage=JobStage.COMPLETE, message=resultCode))
        } catch (e: CancellationException) {
            Diagnostics.record(DiagnosticEvent.WORK_CANCELLED)
            throw e
        }
        catch (e: ProviderFailure) {
            Diagnostics.failure(e.kind, e.message)
            val state = when(e.kind) {
                FailureKind.AUTH, FailureKind.UNAVAILABLE -> JobStage.PAUSED_AUTH
                FailureKind.QUOTA -> JobStage.PAUSED_QUOTA
                FailureKind.NETWORK -> JobStage.PAUSED_NETWORK
                FailureKind.INVALID_RESPONSE -> JobStage.FAILED
            }
            save(job.copy(stage=state, message=e.message))
        } catch (e: Exception) {
            Diagnostics.exception(1,e)
            Diagnostics.record(DiagnosticEvent.UNEXPECTED_FAILURE)
            save(job.copy(stage=JobStage.FAILED, message="unexpected_error"))
        } finally {
            Diagnostics.record(DiagnosticEvent.RUN_END, job.stage.ordinal+1, job.findings.size, job.claims.size)
        }
    }

    private suspend fun evaluate(claim: Claim, model: String, context: ResearchContext,
        checkSession: suspend () -> Unit): Finding {
        val now = clock()
        val cached = knowledge.lookup(claim, now)
        val cachedFinding = cached?.let { engine.evaluate(claim, it.research, now, it.verifiedCitationIds) }
        Diagnostics.record(DiagnosticEvent.RESEARCH_ROUTE, if(cachedFinding?.verdict != null) 1 else 2,
            if(cached == null) 0 else 1)
        return if (cachedFinding?.verdict != null) cachedFinding else {
            checkSession()
            try {
                val result = research.research(claim, model, context)
                engine.evaluate(claim, result.research, clock(), result.verifiedCitationIds).also {
                    Diagnostics.record(DiagnosticEvent.CLAIM_DECISION,
                        result.research.assessment?.ordinal?.plus(1) ?: 0,
                        it.verdict?.ordinal?.plus(1) ?: 0, result.research.evidence.size)
                }
            } catch (e: ProviderFailure) {
                // A single malformed evidence response must not erase the other findings.
                // Network, plan/quota and login failures still pause and preserve the job.
                if(e.kind!=FailureKind.INVALID_RESPONSE || e.message !in setOf(
                        "invalid_structured_output","missing_web_search","missing_verified_sources","model_refusal",
                        "incomplete_response","stream_not_completed","incomplete_or_missing_search",
                        "empty_structured_output")) throw e
                Diagnostics.failure(e.kind,e.message)
                Diagnostics.record(DiagnosticEvent.CLAIM_RESEARCH_INCONCLUSIVE)
                val unresolved=Research(emptyList(),emptyList(),Closure.OPEN,"","research_response_inconclusive")
                engine.evaluate(claim,unresolved,clock(),emptySet())
                    .copy(verdict=null,conflict=false,decisionReason="research_response_inconclusive")
            }
        }
    }

    private suspend fun researchPending(pending: List<Claim>, evaluate: suspend (Claim) -> Finding,
        persist: suspend (Finding) -> Unit): ProviderFailure? = coroutineScope {
        val outcomes = Channel<Outcome>(concurrency)
        val stopDispatch = AtomicBoolean(false)
        val failures = mutableListOf<Outcome>()
        val coordinator = coroutineContext[kotlinx.coroutines.Job]!!
        var next = 0
        var active = 0
        fun dispatch() {
            while (active < concurrency && next < pending.size && !stopDispatch.get()) {
                val index = next++
                active++
                launch { Diagnostics.claim(index+1) {
                    val result = try {
                        if (stopDispatch.get()) Outcome(index) else {
                            Diagnostics.record(DiagnosticEvent.CLAIM_REQUEST_START, index+1, concurrency)
                            Outcome(index, finding=evaluate(pending[index]))
                        }
                    } catch (e: CancellationException) {
                        coordinator.cancel(e)
                        throw e
                    } catch (e: ProviderFailure) {
                        // Only an individual deadline may leave the queue running.
                        if (e.kind != FailureKind.NETWORK || e.message != "provider_timeout") stopDispatch.set(true)
                        Outcome(index, failure=e)
                    }
                    outcomes.send(result)
                } }
            }
        }
        try {
            dispatch()
            while (active > 0) {
                val result = outcomes.receive()
                active--
                result.finding?.let { persist(it) }
                if (result.failure != null) failures.add(result)
                Diagnostics.record(DiagnosticEvent.CLAIM_REQUEST_END, result.index+1,
                    if (result.finding != null) 1 else if (result.failure != null) 0 else 2)
                dispatch()
            }
            // Global failures take precedence over a single deadline; otherwise choose by stable index.
            failures.minWithOrNull(compareBy<Outcome> {
                when (it.failure?.kind) {
                    FailureKind.AUTH, FailureKind.UNAVAILABLE -> 0
                    FailureKind.QUOTA -> 1
                    FailureKind.INVALID_RESPONSE -> 2
                    else -> 3
                }
            }.thenBy { it.index })?.failure
        } finally {
            outcomes.cancel()
        }
    }
}
