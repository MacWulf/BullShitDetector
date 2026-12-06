# BSD-2: physical validation in the real BSD UI (not a release)
The first disposable Android app established owner-reported PASS for the synthetic test after sign-in. It kept the grant only in memory. This candidate runs the existing BSD screens, photo/name/link workflow, analysis workers, and local history with the existing provider/SDK in an isolated `planPreview` build. The preview has its own package and does not upgrade the demo, read its reports, or import credentials from the probe. The public release switches and App Link candidate stay unchanged.

## Research and reuse
- [OpenAI OSS registration](https://developers.openai.com/siwc/token-sharing-open-source/sign-in) and [session lifecycle](https://developers.openai.com/siwc/token-sharing-open-source/profiles-and-sessions): use documented endpoints, per-host identity, issued client ID, exact loopback URI, granted permissions, and per-registration refresh.
- Existing AppAuth Android for PKCE and code/refresh exchange; Nimbus for signature and identity checks. Reuse the project's Android Keystore AES-GCM helper, app account partition, provider and official Responses SDK. Not an API key path.
- Reuse the already-tested private callback harness and validator only in `planPreview`, with redacted logging. Do not link the harness in release; production listener/tooling and distribution fit require separate review.
- One named device/owner test only. The preview has one saved account slot, local sign-out and manual disconnection in ChatGPT settings. It is not production-ready or a claim that the current private repo is entitled to distribute this integration.

## Test gate (BSD-2 / BSD-5 before BSD-10 release)
1. Owner signs in to the preview via browser, explicitly consents, then verifies a supported name/link analysis and a non-personal sample photograph. Confirm scope and actual citations without publishing secrets.
2. Force-stop and relaunch. Check that the signed-in state and local report persist and a second inference succeeds without browser/login. Repeat after access expiry to prove rotation in the real device build.
3. Denial: no plan analysis. Check disconnect, temporary network loss, limits, and local sign-out separately; no retries that spend against an unintended billing path. For production, add the documented remote logout behavior and account management UX.
4. Verify the default Debug APK is still synthetic and Release stays closed. No merge or distribution based only on CI, fixtures or the old prototype result.

## Separate diagnostic installation
The private variant uses package `hu.macwulf.bullshitdetector.plandiagnostics` and launcher name **BullShitDetector • Plan Diagnostics**. It installs alongside the original `hu.macwulf.bullshitdetector.planpreview`, demo, and probe; never uninstall or reuse credentials from any of them. The real UI shows a redacted category and analysis step for known failures. This is diagnostic only until the live fault is identified, corrected, and retested on-device. The new package needs its own user-initiated sign-in.

## Android failure reproduced: required web search was optional in the request
The diagnostics build showed Product identification: The model did not perform the required web search. The existing Responses SDK request exposed web search but left tool choice at its default, so the model could return a response without a tool call. For research steps only, use the pinned official SDK to set required tool choice with web search as the sole tool; require a completed search result and retain citation-origin checks. This request-level fix must be rechecked against real Android Token Sharing; do not claim live PASS from unit tests. The next installable package `hu.macwulf.bullshitdetector.plansearchfix` coexists with Plan Diagnostics and all prior apps. It does not import sessions or switch payment paths.


## Combined Plan Flow regression pass

The phone's Plan Log exported two searches with stream/final/citation counters 2/0/0 and 1/0/0; no finished report. The local replay on pinned OpenAI Java 4.117.0 showed a typed citation can arrive in a separate event; a malformed structured reply is a separate failure. See the [complete audit and acceptance gate](https://wolfprojects.atlassian.net/browse/BSD-2#comment-21376).

- Reuse the official typed SSE SDK: a citation must be on the chosen completed output text, or an official citation event bound to that exact message ID/content index. Terminal Responses completion is mandatory. Commentary, unrelated annotations, out-of-bounds spans, and generic text URLs do not become evidence. Use the completed final answer rather than concatenating progress text; accept typed completed output-item text when the terminal snapshot is sparse. Refusal, empty text, malformed JSON and missing citations are separate outcomes.
- Preserve the existing source policy and Plan Usage-only request. No separate paid API, credentials transfer, or unsupported request fields. Reuse 15-second model-name results only after verified credentials for the same account/client; authentication and scope checks are still required. Transient errors, exhausted plan and access problems have distinct states.
- No claims is a qualified result, not a positive verdict. Partial reports remain explicit and unverified evidence does not produce a verdict. The existing diagnostics expose fixed category codes without upstream content.
- New private test package `hu.macwulf.bullshitdetector.planflow` can coexist with Plan Log and previous builds. No installation or merge is part of this PR. Keep prior versions untouched. No real chat account is used by these automated tests.
- Automated gates: pinned SDK streaming fixtures, production worker-independent Analyze/provider/decision matrix on the JVM, exact candidate Android smoke (diagnostic export/reopen/clear without sign-in) and synthetic demo report smoke on Android API 35. Real token issuance, refresh/revocation sandbox evidence, and a full private live report from mobile remain separate acceptance gates. A CI APK is not a public release or a live integration PASS.
