# BSD-52: reusable local diagnostics

Ticket: BSD-52
Decision: INTEGRATE
Sources: [Android document creator](https://developer.android.com/reference/kotlin/androidx/activity/result/contract/ActivityResultContracts.CreateDocument), [Android app-local preferences](https://developer.android.com/training/data-storage/shared-preferences), [OpenAI Responses stream](https://developers.openai.com/api/reference/resources/responses/streaming-events), existing OpenAI Java 4.117.0 and AndroidX Activity 1.10.0, checked 2026-12-06.
Candidates: Existing private app Preferences, Android document picker, WorkManager events, typed Responses events; reviewed Android Logcat and remote telemetry as poor fits for an end-user-selected, local, redacted export.
Applicability: Integrates existing platform interfaces and the current provider transport. The app supplies only its allowlist and bounded record format; no new dependencies. Preview APK has a separate package so other installs remain untouched.
Security: No data, identifiers, requests, credentials, exception messages or stacks accepted by the recording API; exception reason codes are explicitly mapped before serialization. Internal preferences use MODE_PRIVATE; backup stays disabled. Automatic upload and auto-sharing are absent. User selects a destination, which can be a cloud storage provider if the user chooses one. Exports must still be reviewed before sharing: they contain activity times, app version and Android API level.
License: No new dependency or redistribution. Platform APIs and existing pinned project dependencies only.
Maintenance: Installable app package, versioned schema and built-in export/clear. Additional event types need a code update; cases covered by existing events do not need a rebuild.
Compatibility: Android API 29+, no new permissions. Android crash collection is best effort for managed exceptions; cannot promise native crashes, force-kills, startup failures before registration, or complete logging during storage failure.
Cost: No telemetry service or additional paid API.
Rationale: Prefer Android storage and chooser; avoid broad device logs and remote telemetry. Use the existing typed search-completion event as evidence alongside the final response, retaining independently checked URL citations.
Approval: User requested in private Dot chat; no separate architectural or data-sharing expansion.

## Instructions

Settings → Diagnostics → enable Detailed events if reproducing an issue → reproduce once → Export diagnostics. Choose the destination deliberately. Clear diagnostics deletes only the in-app copy, not exported files. Baseline failure events are retained even with Detailed events off. The last 2,048 eligible events, at most seven days old, are retained on access and pruned again on startup/write/export. Sign-out clears earlier entries. In WEB_EVIDENCE, counters a/b/c are completed stream search events / completed final search items / unique URL citations. WORK_STARTED records the WorkManager retry attempt in a. COMPLETE records finding count in a.

## Verification

- Pure Kotlin test: persistence across new journal instances, 2,048-row cap, expiry, detail toggle, clear, malformed/raw text rejection, numeric clamping.
- SDK: local synthetic SSE reproduced the original bug and checks final, stream-only, started-only, and no search with/without citations.
- Android CI and physical OpenAI Plan Usage acceptance are separate gates. No merge or public release here; review the private prototype and run export/reopen/clear on actual Android before marking accepted.

## v3: use the same export for new failures
Detailed events are enabled by default when the user has not already chosen a setting. Existing explicit opt-outs are preserved. The bounded, seven-day local journal adds random per-attempt correlation and a claim ordinal. It records stage transitions, model category versus final verdict, and known exception families without content. The provider inspects failed structured replies against the existing serialization descriptors and records the operation, error class, and nearest known contract field. Unknown key names, field values, original exceptions and full replies are never emitted. Successful decoding and failure handling are unchanged. v2 rows are read as uncorrelated v3 rows. Export remains manual and existing files are not changed. No new dependency or network request; an unknown case can still fall into OTHER and native force-kills remain outside the journal's guarantees.
