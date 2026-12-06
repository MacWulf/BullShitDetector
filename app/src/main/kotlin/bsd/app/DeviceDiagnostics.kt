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
        val header = "BSD diagnostics v1\n" +
            "app_version=${BuildConfig.VERSION_NAME}; android_api=${Build.VERSION.SDK_INT}; detailed=$detailed\n" +
            "epoch_ms|event|a|b|c\n" +
            "WEB_EVIDENCE: a=completed_stream_events, b=completed_final_calls, c=verified_url_citation_count\n"
        val stream = context.contentResolver.openOutputStream(uri, "wt") ?: return false
        stream.bufferedWriter(Charsets.UTF_8).use { it.write(header); it.write(snapshot); it.newLine() }
        return true
    }
}
