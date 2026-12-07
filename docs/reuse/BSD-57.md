# Product-level count of visible claim badges

Ticket: BSD-57
Decision: INTEGRATE
Sources: existing ReportComponents, BSD-54 badge policy and BSD-56 distinct claim cards.
Candidates: reuse the existing badge treatment and derive counts from saved findings. The old boolean product flag is not an aggregate; leave it and the evidence model unchanged.
Applicability: same summary in scan, history and report header; zero omitted, one emoji, two or more prefixed with the count and x. No pending result is classified or counted.
Security: no new permissions, inputs or network calls.
License: existing Compose/Android emoji rendering.
Maintenance: one shared claim badge classification and summary builder.
Compatibility: saved results display without changing stored data.
Cost: no new resources or model call.
Rationale: expose how many claims received each visible badge; keep report completeness a separate signal.
Approval: owner request recorded in BSD-57 (2026-12-07).
