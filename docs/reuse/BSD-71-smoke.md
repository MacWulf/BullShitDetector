# BSD-71: Android smoke maintenance

[Jira BSD-71](https://wolfprojects.atlassian.net/browse/BSD-71) · [Baseline CI evidence](https://github.com/MacWulf/BullShitDetector/actions/runs/47915078706)

- Reused the existing ADB/XML smoke scripts, the exact APK fixture, the DocumentsUI picker selectors and the export format. No new dependency or application changes.
- The demo evidence shows the next claim starts below the fold. Use bounds from the active scrollable view and a bounded search; do not skip claim verdict/reason, source, or history assertions.
- Verify that Save produces one new file with the diagnostics header, then verify the visible app notice. Retain event, restart and clear checks. Test the current default (detailed on) and persist both explicitly chosen switch values.
- Local verification: both scripts compile; fixture-driven checks covered a target revealed by scrolling, bounded failure on a missing target, DocumentsUI Save recognition, and a delayed new export file. The actual APK UI flow still requires a successful GitHub emulator run on this commit.
