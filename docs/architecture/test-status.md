# Android testing evidence

This is development evidence, not release approval. A mock, skipped job, or owner smoke test does not substitute for the full [BSD-25 acceptance matrix](https://wolfprojects.atlassian.net/browse/BSD-25).

## Verified on `76676b6`

| Check | Result and scope |
| --- | --- |
| [GitHub Android CI](https://github.com/MacWulf/BullShitDetector/actions/runs/48089299971) | Demo build, core tests, lint, release compilation and hosted Android API 35 synthetic demo smoke passed. Token Sharing checks and Plan Flow smoke skipped on this ref. |
| Local Android development checks | 66 JVM tests and 12 Android mock/fixture tests passed; Debug and Plan Preview assembled. |
| [Physical Android phone, live gallery inputs](https://wolfprojects.atlassian.net/browse/BSD-31#comment-21449) | Photo-only fallback: 4/4 claims reviewed. Ambiguous product: confirmation followed by the normal web analysis, 6/6 reviewed. |
| [Physical camera smoke](https://wolfprojects.atlassian.net/browse/BSD-31#comment-21451) | Owner reported successful capture and analysis. Boundary cases and full physical acceptance remain open. |

## Current development checks

- [BSD-74](https://wolfprojects.atlassian.net/browse/BSD-74): the consolidated same-repository private PR to main now has Token Sharing build/test/lint and exact Plan Preview APK smoke configured. Each emulator job now builds its APK on its own runner, records its SHA-256, and checks that same file immediately before the existing smoke script installs it. APK and evidence uploads are optional and attempted after smoke; upload availability is reported separately from the required test result. This CI smoke is account-free and does not verify live access. Check the latest PR run for its actual outcome.
- [BSD-31](https://wolfprojects.atlassian.net/browse/BSD-31): physical camera boundary cases and exact identification still need individual evidence. Keep live, fixture and skipped results separate.
- Keep the [BSD-25](https://wolfprojects.atlassian.net/browse/BSD-25) and [BSD-28](https://wolfprojects.atlassian.net/browse/BSD-28) acceptance gates closed until all required evidence and review exist.

Local synthetic check (JDK 17, Android SDK 35, Gradle 8.9):

```sh
gradle :core:test :app:lintDebug :app:assembleDebug :app:testDebugUnitTest
```
