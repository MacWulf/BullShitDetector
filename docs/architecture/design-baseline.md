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

## Native presentation pass (BSD-46)

- Review status is derived at render time from the saved job and its findings. A
  partial report and a report with no checkable claims have different labels
  from a completed review. Reviewed counts count attempted claims, not
  successful verdicts. Rendering does not rewrite earlier reports.
- Reuse native Material 3 cards, navigation, dialogs and system chrome. Apply
  approved surface/outline/ink colors and show a text status alongside color.
  Keep claim and source details in native dialogs, per the existing adaptation.
- Known decision codes map to fixed EN/HU copy; arbitrary codes are not shown.
  This changes presentation only, not the evidence rules, access or retention.

- BSD-56: show extracted claims immediately in stable ID order. A shared, decorative spinning gear and localized progress text mark pending cards during research. Saved findings replace the progress marker on the same cards. After a stop, unfinished cards show “Not checked”, without a verdict.

- BSD-57: product cards and report headers show the distinct counts of the visible claim badges, not a standalone product verdict. Single results use the bare emoji; empty categories are omitted. An unresolved evaluated finding counts as 💩; a claim without a finding does not count. Partial report remains a separate status.

- BSD-58 supersedes the earlier null-result icon rule. Closed claims display a supported badge or the most specific substantiated concern. Technical or unfinished results have no verdict icon and can be retried without repeating saved verdicts. The webshop checkout is out of scope.
