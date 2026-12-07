package bsd.app

import android.content.Context
import android.net.Uri
import android.os.Build
import bsd.core.DiagnosticEvent
import bsd.core.DiagnosticJournal

class DeviceDiagnostics(private val context: Context) {
    private val prefs = context.getSharedPreferences("bsd-diagnostics", Context.MODE_PRIVATE)
    private val journal = DiagnosticJournal(System::currentTimeMillis,
        { prefs.getString("events", "").orEmpty() }, { prefs.edit().putString("events", it).apply() })

    val detailed get() = prefs.getBoolean("detailed", false)
    fun setDetailed(value: Boolean) { prefs.edit().putBoolean("detailed", value).apply() }
    fun clear() {
        journal.clear()
        prefs.edit().remove("pending_crash").apply()
    }
    fun record(event: DiagnosticEvent, a: Int, b: Int, c: Int) = journal.append(event, detailed, a, b, c)

    fun captureUnhandled() {
        val default = Thread.getDefaultUncaughtExceptionHandler() ?: return
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                // Latest known marker only; no exception object, text, or stack is persisted.
                prefs.edit().putLong("pending_crash", System.currentTimeMillis()).commit()
            } catch (_: Exception) { /* Native handler still owns the crash. */ }
            finally { default.uncaughtException(thread, error) }
        }
        if (prefs.contains("pending_crash")) {
            prefs.edit().remove("pending_crash").apply()
            record(DiagnosticEvent.APP_CRASH, 0, 0, 0)
        }
    }

    fun export(uri: Uri): Boolean {
        val snapshot = journal.snapshot()
        val header = "BSD diagnostics v2\n" +
            "app_version=${BuildConfig.VERSION_NAME}; android_api=${Build.VERSION.SDK_INT}; detailed=$detailed\n" +
            "epoch_ms|event|a|b|c\n" +
            "WEB_EVIDENCE: a=completed_stream_events, b=completed_final_calls, c=verified_url_citation_count\n" +
            "PROVIDER_REQUEST_START: a=web_requested, b=photo_attached\n" +
            "PROVIDER_REQUEST_END: a=0 failure/1 parsed/2 cancelled, b=elapsed_100ms\n" +
            "SDK_STREAM: a=events_seen, b=0 no terminal/1 complete/2 failed/3 incomplete, c=item_done_messages\n" +
            "SDK_SEARCH: a=stream_completed_searches, b=final_completed_searches, c=final_messages\n" +
            "SDK_ANSWER: a=0 absent/1 unphased/2 final, b=item_done_url_annotations, c=final_url_annotations\n" +
            "SDK_CITATION_INPUT: a=stream_annotation_events, b=stream_url_annotations, c=malformed_candidates\n" +
            "SDK_CITATION_MATCH: a=stream_candidates_for_selected_part, b=unique_accepted_urls, c=storage_cap_hits\n" +
            "SDK_CITATION_REJECT: a=invalid_span, b=invalid_url_or_length\n" +
            "SDK_CITATION_PART_DONE: a=typed_URL_annotations_in_completed_content_parts\n" +
            "IDENTIFICATION_CANDIDATES: a=parsed, b=valid_shape, c=verified_provenance\n" +
            "STRUCTURED_REPLY_REJECTED: a=1 framing/2 JSON schema\n" +
            "CLAIM_FILTER: a=extracted_count, b=retained_count\n" +
            "CLAIM_REQUEST_START: a=attempt_local_ordinal, b=max_concurrency\n" +
            "CLAIM_REQUEST_END: a=attempt_local_ordinal, b=0 failed/1 saved/2 not dispatched\n" +
            "OAUTH_EXCHANGE_CAUSE: a=0 sign-in/1 refresh, b=0 none/1 DNS/2 peer/3 TLS/4 timeout/5 connect/6 protocol/7 interrupted/8 socket/9 IO/10 other, c=0 unknown/1 transport/2 OAuth/3 other\n"
        val stream = context.contentResolver.openOutputStream(uri, "wt") ?: return false
        stream.bufferedWriter(Charsets.UTF_8).use { it.write(header); it.write(snapshot); it.newLine() }
        return true
    }
}
