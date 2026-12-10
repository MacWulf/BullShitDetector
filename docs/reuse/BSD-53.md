# Bounded per-claim research

Ticket: BSD-53
Decision: INTEGRATE
Sources: repository core Analyze, JobStore CAS, existing WorkManager retry, official Java SDK adapter, kotlinx-coroutines-core 1.9.0; inspected 2026-12-07.
Candidates: existing serial Analyze as baseline; coroutineScope + Channel for a bounded queue and one store writer; existing WorkManager handles durable retries. No new executor, persistence store or dependency.
Applicability: one product at a time; claims independently researchable after product and claim extraction. Reuse an approved cache entry before calling the provider. Keep existing report IDs and saved findings on retry. Only newly extracted lists are deduplicated.
Security: retain official Token Sharing and per-request grant checks. No token, product input, evidence text, or URL is added to diagnostics. Fixed event types and local ordinals only. The live test is explicitly opt-in and skips production/debug variants.
License: existing kotlinx.coroutines Apache-2.0 dependency and existing official provider SDK; unchanged.
Maintenance: Kotlin structured concurrency controls worker lifetime; Room compare-and-set and WorkManager remain unchanged.
Compatibility: Kotlin 2.0.21, coroutines 1.9.0, existing Android/Room schema. No database migration or product-scope expansion.
Cost: existing plan usage only; possible concurrency-dependent limit, no paid fallback.
Rationale: single writer persists findings as work finishes; sorted IDs keep display order deterministic. Individual 120 s provider deadlines do not block dispatching other independent claims. Account/plan/quota/network-wide failures stop dispatch, allow already-started work to settle, and preserve durable progress. No automatic retries of completed responses (including inconclusive); stop/retry stays under existing WorkManager/UI rules. Dedupe same qualified claim ID or same normalized display text, conditions and implied meaning. No fuzzy matching of dose, populations or conditions; product identity labels alone are filtered. Model extraction is instructed to avoid paraphrased duplicates.
Approval: User approved implementation and testing on 2026-12-07; ties to BSD-53. No production release approval.

## Test procedure

- JVM/provider fixture locks eight claims and exercises 1, 2, 4 and 8. Also exercises timeout, quota, cancellation, report order, display-text duplication and distinct conditions.
- Plan Preview build can select a cap via `-PbsdPreviewClaimConcurrency=1|2|4|8` (default 8 for private preview only, measured in BSD-53; other variants remain at 1).
- Private Android instrumentation: build test APK via `:app:assemblePlanPreviewAndroidTest -PbsdPlanInstrumentation=true`; use only a test emulator with an already authorized Luna session, no queued/in-flight user job and enough plan capacity. Select test `bsd.app.ClaimConcurrencyLiveTest` with `bsdLiveClaimBenchmark=true` and `bsdClaimConcurrency=1|2|4|8` instrumentation arguments. Eight fixed claims from the same public UK Coca-Cola Zero Sugar product page; no photos, no saved user report, no credential egress beyond the official transport. Record peak overlapping research calls, elapsed/first-save times, deadlines, quota and number of saved results. Start with one parallel wave and stop or step down if a quota limit appears. Fixture outcomes are not a validation of evidence quality or live throughput.

Live Luna emulator, same eight claims, one trial per setting: 1 = 238.239 s; 2 = 132.996 s; 4 = 84.095 s; 8 = 46.643 s. All four saved 8/8, with zero observed deadlines or quota failures. See BSD-53 comment 21392. This is not a general production capacity result.
