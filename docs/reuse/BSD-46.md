# BSD-46 — Native Android adaptation of the approved design

Ticket: BSD-46
Decision: INTEGRATE
Sources: [Jira](https://wolfprojects.atlassian.net/browse/BSD-46), [approved prototype](https://github.com/MacWulf/BullShitDetector/blob/a436bb83e8fdb9cb88a4a152217ecb2cbb62eb2f/docs/design/BullShitDetector-UI-UX-v1.html), [Material 3 components](https://developer.android.com/develop/ui/compose/designsystems/material2-material3), [bounded Android bitmap decoding](https://developer.android.com/topic/performance/graphics/load-bitmap.html).
Candidates: Existing Kotlin/Compose screen, Material 3 card/navigation/dialog components, Activity Result camera and picker, existing app-private PhotoStore and Android BitmapFactory. Reusing the HTML directly as a WebView would duplicate Android state, input handoffs and accessibility paths.
Applicability: Reuse the native shell and the existing job/state model, adapt the prototype’s information architecture, and reuse bounded bitmap decoding for the local photo preview.
Security: No new permission, service, network path, dependency or photo retention. Source details are read-only; synthetic sources cannot appear as usable web citations.
License: No third-party code assets copied; existing AndroidX Compose dependencies remain unchanged, Android SDK APIs are used as supplied.
Maintenance: Existing project dependency versions; no dependency upgrades or new library lifecycle.
Compatibility: Existing Android API 29 minimum, Compose BOM 2024.12.01 and native activity contracts. Runtime checks are tracked separately.
Cost: No new services or commercial dependencies.
Rationale: Native components preserve platform behavior while aligning the main user flows with the approved prototype.
Approval: Owner approved application of the design with necessary minimal, non-pixel-exact adaptations. Phase 1 remains single-product.

### Follow-up: preview polish

Reused Material 3 OutlinedCard, Surface, NavigationBar and AlertDialog, AndroidX
edge-to-edge system bar styles, and the existing Copy class and AnalysisJob
state. Custom rendering/animation and a WebView are unnecessary. No new
dependencies or permissions. Business decisions, evidence and persistence
are unchanged. Coverage: ReportPresentationTest exercises partial/empty/ready
and interrupted states, both copy languages and unknown-code suppression.
