# Reuse decision record
Ticket: BSD-73
Decision: INTEGRATE
Sources: [BSD-73](https://wolfprojects.atlassian.net/browse/BSD-73), [Android Compose accessibility guidance](https://developer.android.com/codelabs/jetpack-compose-accessibility), checked 2026-12-08.
Candidates: Existing Material IconButton, existing JobCard, Copy and existing report deletion AlertDialog.
Applicability: Icon action belongs only to History cards; card opening and Delete all remain separate.
Security: Existing local confirmation and delete path; no permissions, storage or network changes.
License: No dependency changes; simple local vector path.
Maintenance: One shared card and one existing dialog.
Compatibility: Existing Android API levels and localization mechanism.
Cost: No new dependency or service.
Rationale: Native control supplies semantics and a usable touch target without adding an icon library.
Approval: N/A
