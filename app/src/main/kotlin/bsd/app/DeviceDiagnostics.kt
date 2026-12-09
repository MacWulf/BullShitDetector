package bsd.app

import android.content.Context
import android.net.Uri
import android.os.Build
import bsd.core.DiagnosticEvent
import bsd.core.DiagnosticJournal
import bsd.core.DiagnosticField
import bsd.core.Diagnostics
import bsd.core.JobStage
import bsd.core.InputKind
import bsd.core.ClaimAssessment
import bsd.core.Verdict
import bsd.core.ModelMessageKind
import bsd.core.ModelMessageRedaction
import java.io.File
import org.json.JSONObject

class DeviceDiagnostics(private val context: Context) {
    private val prefs = context.getSharedPreferences("bsd-diagnostics", Context.MODE_PRIVATE)
    private val journal = DiagnosticJournal(System::currentTimeMillis,
        { prefs.getString("events", "").orEmpty() }, { prefs.edit().putString("events", it).apply() })

    val detailed get() = prefs.getBoolean("detailed", true)
    fun setDetailed(value: Boolean) { prefs.edit().putBoolean("detailed", value).apply() }
    private val messagesDir = File(context.noBackupFilesDir, "bsd-model-transcript")
    private val messageAge = 7L * 24 * 60 * 60 * 1000
    private val messageBudget = 16L * 1024 * 1024
    private var ordinal = 0L
    val captureMessages get() = prefs.getBoolean("model_messages", false)
    @Synchronized fun setCaptureMessages(value: Boolean) {
        prefs.edit().putBoolean("model_messages", value).apply()
        if (!value) messagesDir.listFiles()?.forEach { it.delete() }
    }

    private fun retainedMessages(now: Long): List<File> {
        var bytes = 0L
        return messagesDir.listFiles().orEmpty().sortedByDescending { it.name }.filter { file ->
            val saved = file.name.substringBefore('-').toLongOrNull() ?: return@filter false
            val length = file.length()
            if (saved > now || now-saved > messageAge || bytes+length > messageBudget) {
                file.delete()
                false
            } else {
                bytes+=length
                true
            }
        }.asReversed()
    }

    @Synchronized fun recordModelMessage(stage: Int, kind: ModelMessageKind, text: String) {
        if (!captureMessages || stage !in 1..3) return
        val now = System.currentTimeMillis()
        val entry = JSONObject().put("epoch_ms",now).put("run",Diagnostics.runNumber())
            .put("claim",Diagnostics.claimNumber()).put("stage",stage).put("kind",kind.name)
            .put("text",ModelMessageRedaction.redact(text))
        messagesDir.mkdirs()
        var target: File
        do {
            target=File(messagesDir,"$now-"+(++ordinal).toString().padStart(12,'0')+".json")
        } while (target.exists())
        val pending=File(messagesDir,"pending")
        pending.writeText(entry.toString(), Charsets.UTF_8)
        check(pending.renameTo(target))
        retainedMessages(now)
    }
    @Synchronized private fun writeModelMessages(out: java.io.Writer) {
        if (!captureMessages) return
        out.write("\n--- OPT-IN MODEL TRANSCRIPT (JSON lines; may contain private input) ---\n")
        for (file in retainedMessages(System.currentTimeMillis())) {
            file.reader(Charsets.UTF_8).use { it.copyTo(out) }
            out.write("\n")
        }
    }

    @Synchronized fun clear() {
        journal.clear()
        messagesDir.listFiles()?.forEach { it.delete() }
        prefs.edit().remove("pending_crash").apply()
    }
    fun record(event: DiagnosticEvent, a: Int, b: Int, c: Int) = journal.append(event, detailed, a, b, c, Diagnostics.runNumber(), Diagnostics.claimNumber())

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
        val header = "BSD diagnostics v5\n" +
            "app_version=${BuildConfig.VERSION_NAME}; android_api=${Build.VERSION.SDK_INT}; detailed=$detailed; model_transcript=$captureMessages\n" +
            "epoch_ms|event|a|b|c|run|claim\n" +
            "run: ephemeral attempt number, 0 outside analysis; claim: within-attempt ordinal, 0 outside a claim.\n" +
            "RUN_START: a=input kind, b=existing claims, c=existing findings; RUN_END: a=final stage, b=findings, c=claims.\n" +
            "RUN_STAGE: a=previous stage, b=next stage, c=findings.\n" +
            "CLAIM_DECISION: a=model category, b=final verdict, c=attested evidence count (0 category/verdict means absent).\n" +
            "RESEARCH_ROUTE: a=1 cache/2 live, b=cache record present. RESEARCH_WIRE: a=evidence rows, b=examined rows, c=verified URLs.\n" +
            "EVIDENCE_ATTESTATION: a=wire ordinal (examined rows follow evidence rows), b=wire step, c=engine evidence ordinal (0 if none).\n" +
            "wireSteps=${bsd.core.EvidenceWireStep.entries.mapIndexed { i,v -> "${i+1}:$v" }.joinToString(",")}\n" +
            "EVIDENCE_FORM: a=wire ordinal; b=base-4 values for relevance, applicability, quality, independence, revocation (0 missing/null, 1 false, 2 true, 3 nonboolean); c=scope flags (claim has conditions=1, evidence has conditions=2, parsed review=4, parsed comparison=8), plus 16*directionOrdinal, 64*evidenceKindOrdinal, 512*sourceKindOrdinal.\n" +
            "directionOrder=${bsd.core.Direction.entries.joinToString(",")}; evidenceKindOrder=${bsd.core.EvidenceKind.entries.joinToString(",")}; sourceKindOrder=${bsd.core.SourceKind.entries.joinToString(",")}\n" +
            "EVIDENCE_POLICY: a=engine evidence ordinal, b=applicability rejection bits, c=provenance/timing/type rejection bits; zero bits means accepted. All failed checks are included.\n" +
            "policyBits=${bsd.core.EvidenceCheck.entries.joinToString(",") { "${it.group}/${1 shl it.bit}:${it.name}" }}\n" +
            "EVIDENCE_OUTCOME: a=passed pre-dedup, b=passed after dedup, c=bitmask of accepted directions. DECISION_INPUT: a=closure ordinal+1, b=nonblank rationale, c=examined count.\n" +
            "closureOrder=${bsd.core.Closure.entries.joinToString(",")}\n" +
            "DECISION_PATH: a=path code, b=final verdict, c=conflict. OBSERVATION_OUTCOME: a=proposed, b=validated, c=contextual.\n" +
            "decisionPaths=${bsd.core.decisionTracePaths.mapIndexed { i,v -> "${i+1}:$v" }.joinToString(",")}\n" +
            "SAFE_EXCEPTION: a=component (1 analysis, 2 startup, 3 worker, 4 saved report), b=family (0 other,1 timeout,2 DNS,3 TLS,4 IO,5 security,6 argument,7 state,8 null,9 memory).\n" +
            "stageCodes=${JobStage.entries.mapIndexed { i,v -> "${i+1}:${v.name}" }.joinToString(",")}\n" +
            "inputCodes=${InputKind.entries.mapIndexed { i,v -> "${i+1}:${v.name}" }.joinToString(",")}\n" +
            "categoryCodes=${ClaimAssessment.entries.mapIndexed { i,v -> "${i+1}:${v.name}" }.joinToString(",")}\n" +
            "verdictCodes=${Verdict.entries.mapIndexed { i,v -> "${i+1}:${v.name}" }.joinToString(",")}\n" +
            "STRUCTURED_REPLY_FILTERED: a=response stage (1 identification/2 extraction/3 research), b=dropped unknown fields; STRUCTURED_REPLY_ACCEPTED: a=response stage.\n" +
            "STRUCTURED_SCHEMA_DETAIL: a=1 identification/2 extraction/3 research; b=1 framing/2 invalid JSON/3 missing field/4 unknown field/5 wrong type/6 invalid enum/7 other; c=field code.\n" +
            "schemaFieldCodes=${DiagnosticField.entries.joinToString(",") { "${it.ordinal}:${it.name}" }}\n" +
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
        stream.bufferedWriter(Charsets.UTF_8).use { it.write(header); it.write(snapshot); it.newLine(); writeModelMessages(it) }
        return true
    }
}
