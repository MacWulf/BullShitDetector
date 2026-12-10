# Preserve typed access-check failures

Ticket: BSD-10
Decision: INTEGRATE
Sources: Existing Plan Preview `BuildProviders.sessions`, production `SdkTransport` error mapping and `SessionPort`; see the [native auth candidate](../architecture/native-auth.md).
Candidates: Adopt the preview's null-only-on-missing/AUTH behavior in release; reject mapping all errors to missing session or treating temporary catalog failures as an OAuth grant change.
Applicability: BSD-10 AC-3, catalog/grant failures; no change to token refresh, OAuth, or model selection. Scan shows a recheck action without recommending sign-in while a temporary typed access failure prevents reading the session. Background analysis receives the original failure category.
Security: Report only the existing safe diagnostics and localized messages, never provider text or credentials.
License: No dependency changes.
Maintenance: Reuses the existing SessionPort/ProviderFailure contract, SDK classifier and error copy.
Compatibility: No credential storage or format change. Production availability remains gated by BSD-2.
Cost: No new service, automatic paid fallback, or retry loop.
Rationale: A temporary quota/connection failure is not proof of logout or revocation; keep explicit recheck and existing typed worker behavior.
Approval: 2026-12-09 owner approved the targeted BSD-10 fix ahead of open dependencies, without waiving the release gate.
