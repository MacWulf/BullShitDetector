# BSD-46 UI implementation notes

Approved basis: [BullShitDetector UI/UX v1](https://github.com/MacWulf/BullShitDetector/blob/a436bb83e8fdb9cb88a4a152217ecb2cbb62eb2f/docs/design/BullShitDetector-UI-UX-v1.html). [BSD-46](https://wolfprojects.atlassian.net/browse/BSD-46) and subsequent owner scope decisions control where the HTML and the app differ.

| Design flow | Native Phase 1 adaptation |
| --- | --- |
| Product check home | Light palette, hero, primary camera action, manual name/link action and recent/active check. |
| Photo review | System capture/picker, bounded local preview, explicit use/retake/manual fallback. No simulated system camera frame. |
| Identification and progressive result | The newly created job opens directly, shows determinate finding counts alongside indeterminate progress, reuses existing confirmation/retry/cancel. |
| Claims and evidence | Compact claim cards with textual verdicts; separate accessible Material dialogs for claim and then source details, applicability, conditions and uncertainty. Fixture links are not displayed as real citations. |
| Saved results | Explicit saved snapshot and a check-again action that starts with editable prefilled input; no automatic reuse of old evidence. |
| Account | Existing access state and settings remain; debug fixture state is disclosed at entry and in results. |

Intentional adaptations: one active product (no queue UI); Android system camera/picker; native dialogs rather than pixel matching individual HTML pages. Real OpenAI authorization and Phase 2 remain gated. Visual/accessibility acceptance across the entire prototype and physical-camera validation are not inferred from a demo smoke test.
