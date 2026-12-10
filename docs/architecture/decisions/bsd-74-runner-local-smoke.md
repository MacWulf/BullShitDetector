# BSD-74: Run Android smoke tests without artifact storage

Status: Implemented in the development workflow; hosted proof is tracked in [BSD-74](https://wolfprojects.atlassian.net/browse/BSD-74).

## Context and decision

The original workflow uploaded APKs before the hosted emulators could test them. GitHub rejected the upload in three attempts of run 48339246694 while compilation and core checks passed. Do not retry unmodified jobs or use an external storage service to transport build outputs.

Keep three distinct existing job names and reuse the repository's Python smoke scripts and pinned Android emulator action. Each smoke job assembles its own variant once, logs its SHA-256, verifies it immediately before installation, and runs on a fresh Android API 35 emulator. The jobs do not share files and may run in parallel. The main build job still checks core, debug and release compilation and the previously gated Token Sharing checks. A failed build, checksum, emulator start or smoke is still a failure. The original same-repository, private pull-request condition for Plan Flow stays unchanged. CI uses no account, token or live inference.

Upload the tested APK and checksum only after a passing smoke, and attempt the smoke evidence even on failure. Optional uploads have two-day retention and attempt-specific names; the job summary reports availability independently. A passing test does not claim that a downloadable APK exists, nor does it verify production release or authentication. See the [GitHub workflow syntax](https://docs.github.com/en/actions/reference/workflows-and-actions/workflow-syntax) for step outcomes and the upload action's v4 interface.

The extra setup per smoke runner is a deliberate tradeoff for independent fresh emulators and preserved job names. Smoke jobs use the existing Gradle cache read-only to avoid duplicate cache writes. No change to merge, acceptance or release rules.
