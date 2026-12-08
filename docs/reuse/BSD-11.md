# Reuse decision record
Ticket: BSD-11
Decision: INTEGRATE
Sources: [BSD-11](https://wolfprojects.atlassian.net/browse/BSD-11), [BSD-31](https://wolfprojects.atlassian.net/browse/BSD-31), existing SDK transport and source attestations at base 93c4b55, reviewed 2026-12-08.
Candidates: Existing OpenAI multimodal and web tools, Analyze lifecycle, candidate confirmation, existing adapter, persisted findings and report UI.
Applicability: Photo uses the same canonical flow as name and URL after match. Only a genuine no-match uses existing image-only extraction plus a limited local verdict.
Security: Existing granted session, same image handoff, no additional services or permissions; photo-only verdicts cannot use external citations or shared knowledge.
License: No dependency changes.
Maintenance: One web evidence path and one clearly bounded photo-only policy.
Compatibility: Additive serialized fields default to false for older jobs and claims; existing Room columns unchanged.
Cost: No new service, and photo-only needs no per-claim model requests after extraction.
Rationale: Existing primitives implement the shared path. Added scope selection, source checks and UI labeling only; no OCR or barcode library.
Approval: N/A
