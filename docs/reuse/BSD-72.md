# Reuse decision record

Ticket: BSD-72
Decision: INTEGRATE
Sources: [BSD-72](https://wolfprojects.atlassian.net/browse/BSD-72), [Compose UI state saving](https://developer.android.com/develop/ui/compose/state-saving) checked 2026-12-08; development baseline 484bdcf.
Candidates: Existing Material 3 Scan Scaffold, Report and ClaimCards, persisted Room jobs and Graph cancellation; existing bilingual Copy and Settings report-language chips and SharedPreferences.
Applicability: Inline Scan reuses the existing Report and native claim/source dialogs; History keeps its existing navigation. UI locale gets a separate preference and preserves the report-language key.
Security: Existing local stores only; no new permissions, network paths or diagnostic data.
License: No dependency changes; existing AndroidX/Material libraries retain their licenses.
Maintenance: One set of report components and one existing bilingual copy mechanism.
Compatibility: Existing Android min/target SDK and data schemas unchanged.
Cost: No new service, billable request or library.
Rationale: Existing primitives cover navigation, rendering and persistence. A second reasoner, screen or storage subsystem is unnecessary.
Approval: N/A
