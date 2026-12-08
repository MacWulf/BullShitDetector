# BSD-46 UI implementation notes

Approved basis: [BullShitDetector UI/UX v1](../design/BullShitDetector-UI-UX-v1.html). [BSD-46](https://wolfprojects.atlassian.net/browse/BSD-46) and subsequent owner scope decisions control where the HTML and the app differ.

| Design flow | Native Phase 1 adaptation |
| --- | --- |
| Product check home | Light palette, hero, primary camera action, manual name/link action and recent/active check. |
| Photo review | System capture/picker, bounded local preview, explicit use/retake/manual fallback. No simulated system camera frame. |
| Identification and progressive result | The newly created job renders inline under Your checks on Scan. Active analysis replaces its input actions with Cancel; stopped states restore inputs and retain the result below. |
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

## BSD-72

Scan remains the entry screen and retains the common bottom navigation. The inline report reuses the saved job, counters, claim cards and source dialogs. Failed, cancelled and no-product jobs release the input actions. History remains a snapshot view. Settings provides a persisted English/Hungarian interface selection, default English independently of the OS, and a separate persisted language selection for new reports. Changing interface language does not regenerate or translate existing claim content.

## BSD-73

Place a distinct, visually small trash icon in each History card (48 dp target, localized accessible name). The card still opens its report. The trash button opens the existing confirmation dialog for that report; the separate Delete all action is unchanged.

## BSD-11 / BSD-31

Photo identification sends the image through the existing authorized search flow. Only web-attested candidates enter the standard product path; ambiguity uses the existing candidate UI. On a completed search with no attested match, present a Photo only report with no catalog identity or further web calls. Only legible photographed text is evaluated. A check mark in this limited mode means a directly visible declaration, not independent validation; marketing, effects and separate guarantees remain unsubstantiated. An unreadable label has no verdicts. Technical failures retain existing stop and retry behavior. The same scope label appears on Scan and History, and retained source quotations follow existing photo retention policy.
