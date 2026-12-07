package bsd.core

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
    CLAIM_FILTER(true), CLAIM_REQUEST_START(true), CLAIM_REQUEST_END(true)
}

typealias DiagnosticSink = (DiagnosticEvent, Int, Int, Int) -> Unit

object Diagnostics {
    @Volatile private var sink: DiagnosticSink? = null
    fun install(writer: DiagnosticSink) { sink = writer }
    fun record(event: DiagnosticEvent, a: Int = 0, b: Int = 0, c: Int = 0) {
        try { sink?.invoke(event, a, b, c) } catch (_: Exception) { /* Diagnostics cannot fail app work. */ }
    }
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
    private val maxRows = 128
    private val maxAge = 7L * 24 * 60 * 60 * 1000
    private fun clean(raw: String, now: Long): List<String> = raw.takeLast(16384).lineSequence().mapNotNull { line ->
        val p = line.split('|', limit = 6)
        if (p.size != 5) return@mapNotNull null
        val time = p[0].toLongOrNull() ?: return@mapNotNull null
        if (time < 0 || time > now || now - time > maxAge) return@mapNotNull null
        val event = DiagnosticEvent.entries.firstOrNull { it.name == p[1] } ?: return@mapNotNull null
        val v = p.drop(2).map { it.toIntOrNull()?.takeIf { n -> n in 0..10000 } ?: return@mapNotNull null }
        row(time, event, v[0], v[1], v[2])
    }.toList().takeLast(maxRows)

    private fun row(time: Long, event: DiagnosticEvent, a: Int, b: Int, c: Int) =
        "${time}|${event.name}|${a.coerceIn(0,10000)}|${b.coerceIn(0,10000)}|${c.coerceIn(0,10000)}"

    @Synchronized fun append(event: DiagnosticEvent, detailed: Boolean, a: Int, b: Int, c: Int) {
        if (event.detail && !detailed) return
        val now = clock()
        write((clean(read(), now) + row(now, event, a, b, c)).takeLast(maxRows).joinToString("\n"))
    }

    @Synchronized fun snapshot(): String {
        val raw = read()
        val clean = clean(raw, clock()).joinToString("\n")
        if (raw != clean) write(clean)
        return clean
    }

    @Synchronized fun clear() { write("") }
}
