package bsd.core

import kotlinx.coroutines.asContextElement
import kotlinx.coroutines.withContext
import kotlin.random.Random


/** Only fixed event codes and bounded numeric counters can cross this boundary. */
enum class DiagnosticEvent(val detail: Boolean = false) {
    APP_STARTED, APP_CRASH, STARTUP_FAILED, SIGN_IN_STARTED(true), SIGN_IN_OK(true), SIGN_IN_FAILED,
    SESSION_MISSING(true), CALLBACK_ACCEPTED(true), CALLBACK_MISSING, EXCHANGE_STARTED(true),
    EXCHANGE_FAILED, EXCHANGE_OK(true), REFRESH_STARTED(true), REFRESH_OK(true), REFRESH_FAILED, SIGN_OUT, CAMERA_FAILED, IMPORT_FAILED, INPUT_REJECTED(true),
    JOB_QUEUED(true), WORK_STARTED(true), WORK_CANCELLED(true), WORK_FAILED,
    IDENTIFYING(true), CLARIFICATION(true), RESEARCHING(true), COMPLETE(true), CANCELLED(true),
    AUTH_FAILURE, QUOTA_FAILURE, NETWORK_FAILURE, INVALID_RESPONSE, UNEXPECTED_FAILURE,
    MISSING_WEB_SEARCH, MISSING_VERIFIED_SOURCES, INVALID_STRUCTURED_OUTPUT, EMPTY_STRUCTURED_OUTPUT,
    MODEL_REFUSAL, NO_CHECKABLE_CLAIMS, STREAM_INCOMPLETE, STREAM_NOT_COMPLETED, PROVIDER_BAD_REQUEST,
    PROVIDER_NOT_FOUND, PROVIDER_UNPROCESSABLE, PROVIDER_REQUEST_FAILED,
    WEB_EVIDENCE, CATALOG_LOADED(true),
    PROVIDER_REQUEST_START(true), PROVIDER_REQUEST_END(true),
    SDK_STREAM(true), SDK_SEARCH(true), SDK_ANSWER(true), SDK_CITATION_INPUT(true),
    SDK_CITATION_MATCH(true), SDK_CITATION_REJECT(true), SDK_CITATION_PART_DONE(true), IDENTIFICATION_CANDIDATES(true),
    OAUTH_EXCHANGE_CAUSE, EXCHANGE_AWAITING_APP(true), STRUCTURED_REPLY_REJECTED, CLAIM_RESEARCH_INCONCLUSIVE, PROVIDER_TIMEOUT,
    CLAIM_FILTER(true), CLAIM_REQUEST_START(true), CLAIM_REQUEST_END(true),
    RUN_START, RUN_END, RUN_STAGE(true), CLAIM_DECISION(true), STRUCTURED_SCHEMA_DETAIL, SAFE_EXCEPTION,
    RESEARCH_WIRE(true), EVIDENCE_ATTESTATION(true), EVIDENCE_FORM(true),
    EVIDENCE_POLICY(true), EVIDENCE_OUTCOME(true), DECISION_PATH(true), DECISION_INPUT(true),
    RESEARCH_ROUTE(true), OBSERVATION_OUTCOME(true), STRUCTURED_REPLY_FILTERED(true), STRUCTURED_REPLY_ACCEPTED(true)
}

// Two separate, forward-only bitsets (each <= 8191, below the journal clamp).
enum class EvidenceCheck(val group: Int, val bit: Int) {
    COMPARISON(1,0), REVOKED(1,1), VERSION(1,2), CLAIM_ID(1,3), PRODUCT_ID(1,4),
    CONDITIONS(1,5), RELEVANCE(1,6), APPLICABILITY(1,7), QUALITY(1,8),
    URL(2,0), TITLE(2,1), EXCERPT(2,2), CITATION_ID(2,3), RETRIEVAL_TIME(2,4),
    UNVERIFIED_CITATION(2,5), REVIEW_MISSING(2,6), REVIEW_EXPIRED(2,7), PRICE_KIND(2,8)
}
enum class EvidenceWireStep {
    ACCEPTED, ROW_SHAPE, SOURCE_SHAPE, SOURCE_REFERENCE_MISSING, SOURCE_NOT_ATTESTED,
    EXCERPT_MISSING, SOURCE_INVALID, DIRECTION_INVALID, KIND_INVALID
}
val decisionTracePaths = listOf("research_not_closed", "source_inaccessible", "conflicting_evidence",
    "unresolved_conflict", "validated_refutation", "validated_misleading_comparison",
    "validated_contextual_misleading", "validated_support", "verified_evidence_mismatch",
    "documented_search_no_support", "completed_search_insufficient_support")

typealias DiagnosticSink = (DiagnosticEvent, Int, Int, Int) -> Unit

// These names are static contract fields, never strings copied from a response.
enum class DiagnosticField {
    ROOT, CANDIDATES, DEFINITIVE, BRAND, NAME, VARIANT, GTIN, PROVENANCE, CLAIMS,
    PRODUCT_ID, ORIGINAL, INTERPRETATION, IMPLICIT, PILLAR, SOURCE, CAPTURED_AT,
    CONDITIONS, CANONICAL, SYNONYMS, CATEGORY, RATIONALE, UNCERTAINTY, EVIDENCE,
    EXAMINED, ISSUE_SOURCE_REFS, CLAIM_ID, URL, TITLE, RETRIEVED_AT, KIND, EXCERPT,
    CITATION_ID, DIRECTION, INDEPENDENT, RELEVANT, APPLICABLE, QUALITY_ADEQUATE,
    REVIEW_BY, VERSION, REVOKED, METRIC, COMPARISON, PRODUCT_AMOUNT, PRODUCT_BASIS,
    REFERENCE_AMOUNT, REFERENCE_BASIS, AMOUNT_UNIT, BASIS_UNIT, CLAIMED_GREATER_CONCENTRATION,
    OTHER_KNOWN_FIELD
}

enum class ModelMessageKind { INSTRUCTIONS, INPUT, REPLY, REPLY_METADATA }

object Diagnostics {
    // Random, ephemeral correlation only. No account, job, request or claim identifiers.
    internal data class Scope(val run: Int, val claim: Int)
    private val context = ThreadLocal<Scope?>()
    fun runNumber(): Int = context.get()?.run ?: 0
    fun claimNumber(): Int = context.get()?.claim ?: 0
    suspend fun <T> run(block: suspend () -> T): T =
        withContext(context.asContextElement(Scope(Random.nextInt(1, Int.MAX_VALUE), 0))) { block() }
    suspend fun <T> claim(ordinal: Int, block: suspend () -> T): T =
        withContext(context.asContextElement(Scope(runNumber(), ordinal))) { block() }

    // Only coarse known exception families; neither message, stack nor concrete class string.
    fun exception(component: Int, error: Throwable) {
        val family = when (error) {
            is java.net.SocketTimeoutException -> 1
            is java.net.UnknownHostException -> 2
            is javax.net.ssl.SSLException -> 3
            is java.io.IOException -> 4
            is SecurityException -> 5
            is IllegalArgumentException -> 6
            is IllegalStateException -> 7
            is NullPointerException -> 8
            is OutOfMemoryError -> 9
            else -> 0
        }
        record(DiagnosticEvent.SAFE_EXCEPTION, component, family)
    }

    @Volatile private var sink: DiagnosticSink? = null
    fun install(writer: DiagnosticSink) { sink = writer }
    fun record(event: DiagnosticEvent, a: Int = 0, b: Int = 0, c: Int = 0) {
        try { sink?.invoke(event, a, b, c) } catch (_: Exception) { /* Diagnostics cannot fail app work. */ }
    }
    private class MessageSink(val enabled: () -> Boolean, val write: (Int, ModelMessageKind, String) -> Unit)
    @Volatile private var messageSink: MessageSink? = null
    fun installModelMessages(enabled: () -> Boolean = { true }, writer: (Int, ModelMessageKind, String) -> Unit) {
        messageSink=MessageSink(enabled,writer)
    }
    fun modelMessage(stage: Int, kind: ModelMessageKind, text: () -> String) {
        try {
            messageSink?.takeIf { it.enabled() }?.write?.invoke(stage,kind,text())
        } catch (_: Exception) { /* Optional local capture. */ }
    }
    fun modelMessage(stage: Int, kind: ModelMessageKind, text: String) = modelMessage(stage,kind) { text }
    fun failure(kind: FailureKind, reason: String?) {
        val category = when (kind) {
            FailureKind.AUTH, FailureKind.UNAVAILABLE -> DiagnosticEvent.AUTH_FAILURE
            FailureKind.QUOTA -> DiagnosticEvent.QUOTA_FAILURE
            FailureKind.NETWORK -> DiagnosticEvent.NETWORK_FAILURE
            FailureKind.INVALID_RESPONSE -> DiagnosticEvent.INVALID_RESPONSE
        }
        record(category)
        val code = when (reason) {
            "missing_web_search" -> DiagnosticEvent.MISSING_WEB_SEARCH
            "missing_verified_sources" -> DiagnosticEvent.MISSING_VERIFIED_SOURCES
            "invalid_structured_output" -> DiagnosticEvent.INVALID_STRUCTURED_OUTPUT
            "empty_structured_output" -> DiagnosticEvent.EMPTY_STRUCTURED_OUTPUT
            "model_refusal" -> DiagnosticEvent.MODEL_REFUSAL
            "incomplete_response" -> DiagnosticEvent.STREAM_INCOMPLETE
            "stream_not_completed" -> DiagnosticEvent.STREAM_NOT_COMPLETED
            "server_bad_request" -> DiagnosticEvent.PROVIDER_BAD_REQUEST
            "server_not_found" -> DiagnosticEvent.PROVIDER_NOT_FOUND
            "server_unprocessable" -> DiagnosticEvent.PROVIDER_UNPROCESSABLE
            "provider_timeout" -> DiagnosticEvent.PROVIDER_TIMEOUT
            "official_provider_error", "official_provider_request_failed" -> DiagnosticEvent.PROVIDER_REQUEST_FAILED
            else -> null
        }
        code?.let { record(it) } // No exception text or unrecognized code is ever serialized.
    }
}

/** App-owned adapter over private storage. Always validates stored rows before export. */
class DiagnosticJournal(
    private val clock: () -> Long,
    private val read: () -> String,
    private val write: (String) -> Unit
) {
    companion object {
        const val MAX_ROWS = 2048
        private const val MAX_CHARS = 256 * 1024
    }
    private var cachedSerialized: String? = null
    private var cachedRows: List<String> = emptyList()
    private val maxAge = 7L * 24 * 60 * 60 * 1000
    private fun clean(raw: String, now: Long): List<String> = raw.takeLast(MAX_CHARS).lineSequence().mapNotNull { line ->
        val p = line.split('|', limit = 8)
        if (p.size != 5 && p.size != 7) return@mapNotNull null
        val time = p[0].toLongOrNull() ?: return@mapNotNull null
        if (time < 0 || time > now || now - time > maxAge) return@mapNotNull null
        val event = DiagnosticEvent.entries.firstOrNull { it.name == p[1] } ?: return@mapNotNull null
        val v = p.subList(2, 5).map { it.toIntOrNull()?.takeIf { n -> n in 0..10000 } ?: return@mapNotNull null }
        val run = if (p.size == 7) p[5].toIntOrNull()?.takeIf { it >= 0 } ?: return@mapNotNull null else 0
        val claim = if (p.size == 7) p[6].toIntOrNull()?.takeIf { it in 0..10000 } ?: return@mapNotNull null else 0
        row(time, event, v[0], v[1], v[2], run, claim)
    }.toList().takeLast(MAX_ROWS)

    private fun row(time: Long, event: DiagnosticEvent, a: Int, b: Int, c: Int, run: Int, claim: Int) =
        "${time}|${event.name}|${a.coerceIn(0,10000)}|${b.coerceIn(0,10000)}|${c.coerceIn(0,10000)}|$run|$claim"

    @Synchronized fun append(event: DiagnosticEvent, detailed: Boolean, a: Int, b: Int, c: Int, run: Int = 0, claim: Int = 0) {
        if (event.detail && !detailed) return
        val now = clock()
        persist((retained(read(), now) + row(now, event, a, b, c, run.coerceAtLeast(0), claim.coerceIn(0, 10000))).takeLast(MAX_ROWS))
    }

    private fun retained(raw: String, now: Long): List<String> =
        if (raw != cachedSerialized) clean(raw, now) else cachedRows.filter {
            val time=it.substringBefore('|').toLong()
            time <= now && now - time <= maxAge
        }

    private fun persist(rows: List<String>): String {
        val serialized = rows.joinToString("\n")
        if (serialized != cachedSerialized) write(serialized)
        cachedRows = rows
        cachedSerialized = serialized
        return serialized
    }

    @Synchronized fun snapshot(): String = persist(retained(read(), clock()))

    @Synchronized fun clear() { persist(emptyList()) }
}
