# BSD-70: Structured response projection and local model transcript

[Jira BSD-70](https://wolfprojects.atlassian.net/browse/BSD-70) · Related: BSD-52, BSD-65.

Ticket: BSD-70
Decision: INTEGRATE
Sources: [kotlinx.serialization ignoreUnknownKeys](https://kotlinlang.org/api/kotlinx.serialization/kotlinx-serialization-json/kotlinx.serialization.json/-json-builder/ignore-unknown-keys.html), [Android app-specific storage](https://developer.android.com/training/data-storage/app-specific), and the existing BSD-52 Java/Kotlin diagnostics boundary. Reviewed 2026-12-07.
Candidates: global ignoreUnknownKeys, narrow response projection with the pinned kotlinx.serialization 1.7.3 parser, existing BSD-52 journal/export, raw transport logging (excluded).
Applicability: descriptor projection and explicit keys only for the already dynamic model-reply nodes; existing numeric event stream plus opt-in message payloads.
Security: no auth-client interception, no automatic uploads, app-private no-backup directory; review the explicit export before sharing.
License: same Apache-2.0 Kotlin JSON dependency and Android framework; no new dependencies.
Maintenance: reuse the existing decoder, diagnostic correlation and document UI.
Compatibility: persisted event rows and job/report format unchanged, diagnostic header extended to v5.
Cost: no new model calls, services or billing.
Rationale: preserve existing checks, count model schema drift, and preserve the application-visible conversation for test replay.
Approval: direct request from project owner.

## Reuse decisions

- **REUSE**: the pinned kotlinx.serialization JSON reader, strict decoders and existing serializer descriptors. Blanket ignoreUnknownKeys alone cannot count ignored fields or reach the deliberately flexible JsonElement rows. Project onto descriptor fields and the existing hand-read wire fields, then keep the existing validation.
- **INTEGRATE**: extend the existing BSD-52 event journal, coroutine-scoped run and claim numbers, existing settings and user-initiated Android document export. No new dependency, model call, rights, telemetry backend or SDK interception. The model transcript is separate from events, app-private (no backup), off by default, up to 16 MiB and seven days, and deleted when disabled or cleared.
- **Verification boundary**: the optional transcript contains the application-supplied instruction/input text, SDK-selected answer text and app-visible citation metadata. It is not a wire dump and does not include auth headers, photos, hidden reasoning, or data the SDK did not return. Known key/token/email patterns and URL query/fragment are masked, but the transcript may still contain private input and must be reviewed before sharing. Previous manually exported files are not recalled by the app. No automatic upload.

## Contract

Ignore extra JSON fields without relaxing required fields, provenance, source matching, or technical-failure routes. Event codes report the response stage, count of ignored fields and successful structural decode. Known field values are not repaired or manufactured. Semantic decisions still run through the existing pipeline. For per-claim invalid research output, preserve technical-incomplete handling, not a negative verdict.

## Verification

- Full-flow fixtures: extras at identification, extraction and research (including nested rows); missing/wrong required fields; invented provenance; injected technical closure cannot control the verdict; transcript correlation.
- Core fixtures: sensitive-pattern masking and observable truncation.
