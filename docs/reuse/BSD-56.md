# Progressive claim cards

Ticket: BSD-56
Decision: INTEGRATE
Sources: existing saved AnalysisJob.claims/findings, ReportComponents and Material 3/Compose animation already on the classpath.
Candidates: reuse the existing report cards, verdict badges and claim evidence dialog. Do not fetch a second list or poll the provider for progress.
Applicability: extracted but unfinished claims show progress only during research; show neutral text while queued or stopped. The saved ID keeps a card in place when its result appears.
Security: no new permissions, inputs or network calls.
License: existing AndroidX Compose dependencies; simple first-party vector drawable.
Maintenance: single clock per report, stops when there is no unfinished active claim.
Compatibility: pre-existing snapshots render without a database migration, including findings without a matching extraction row.
Cost: no new library or model call.
Rationale: expose stored progress rather than infer evidence or invent backend state.
Approval: owner request recorded in BSD-56 (2026-12-07).
