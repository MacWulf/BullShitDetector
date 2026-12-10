# BSD-46 — Native Android adaptation of the approved design

Ticket: BSD-46
Decision: INTEGRATE
Sources: Jira and primary documentation: [Jira](https://wolfprojects.atlassian.net/browse/BSD-46), [approved prototype](https://github.com/MacWulf/BullShitDetector/blob/a436bb83e8fdb9cb88a4a152217ecb2cbb62eb2f/docs/design/BullShitDetector-UI-UX-v1.html), [Material 3 components](https://developer.android.com/develop/ui/compose/designsystems/material2-material3), [bounded Android bitmap decoding](https://developer.android.com/topic/performance/graphics/load-bitmap.html).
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

### Follow-up: launcher, localized documentation and personal installable package

- Ticket: BSD-46
- Decision: REUSE
- Sources: [Android adaptive icons](https://developer.android.com/develop/ui/compose/system/icon_design_adaptive), checked 2026-12-10; [accepted design and requested packaging](https://wolfprojects.atlassian.net/browse/BSD-46#comment-21488); existing Android manifests, Plan Preview Gradle variant, and emulator smoke scripts.
- Candidates: The existing main manifest used Android's default app icon. Android's existing adaptive-icon resource format and density-specific mipmaps support the approved artwork; the previously validated Plan Preview build already provides private sideloading and was preferred to a new distribution system.
- Applicability: The approved artwork maps to normal and round launcher icons and to the documented adaptive mask. The private Plan Preview variant is built from main; the synthetic demo and default release retain their current behavior. The two README files and owner-approved personal-use license are repository documentation, not new runtime code.
- Security: No change to OpenAI credentials, signing configuration, permissions, network behavior, or live entitlements. Screenshots use public test product data, with no account or credential views.
- License: The original project and original icon are covered by the personal use terms in LICENSE. Android resource APIs and third-party libraries are unaffected and retain their own terms.
- Maintenance: The approved 1024 px source image is in docs/images. Platform resources and the current build variants remain the only launcher and packaging mechanisms.
- Compatibility: Android API 29+ app; adaptive icons for API 26+ with density fallbacks. Android 15/API 35 is the local verification target, not a claim of exhaustive device coverage.
- Cost: No new dependency, paid backend, service fee, or production publisher.
- Rationale: Reuse the approved artwork, built-in Android resource selectors, and existing development-signed Plan Preview. Do not change authentication, production release defaults, app IDs, or the renderer.
- Approval: https://wolfprojects.atlassian.net/browse/BSD-46#comment-21488
