# Claim-level verdict presentation

Ticket: BSD-54
Decision: REUSE
Sources: existing Compose VerdictBadge, Copy, ReportComponents and BSD-18/BSD-46.
Candidates: reuse the existing badge on both report surfaces; no second evidence decision engine.
Applicability: only rendered Findings get an icon. Substantiated => green check; every other Finding, including an inconclusive evaluated response, => poop. No question-mark marker. Keep structured verdict and a localized explanation, the report-level flag and partial status. A pending or timed-out claim without a Finding gets no icon until evaluated.
Security: no new data or network access.
License: existing Compose and Android glyph rendering only.
Maintenance: one deterministic mapping shared by cards and details; localized, fixed copy for legacy rows.
Compatibility: existing saved reports and current Android Plan Preview.
Cost: no inference or new service.
Rationale: two indicators without confusing a lack of proof with verified refutation.
Approval: 2026-12-07 owner request linked in BSD-54.
