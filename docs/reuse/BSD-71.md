# BSD-71: consolidate branches without changing main

Ticket: [BSD-71](https://wolfprojects.atlassian.net/browse/BSD-71)
Decision: REUSE
Source: [approved BSD-46 UI/UX HTML, PR #2](https://github.com/MacWulf/BullShitDetector/pull/2).
The original HTML Git blob is copied unchanged. The design baseline points to the local repository copy. No Android app, CI or dependency changes.

[PR #4](https://github.com/MacWulf/BullShitDetector/pull/4) is the disposable token-sharing probe, not the current Plan Flow integration. Archive its original history rather than integrating the probe into the app. A verified Git bundle of all nine original heads was retained before any branch cleanup. Do not fast-forward or merge to main.

Approval: the project owner requested the original HTML be retained and explicitly authorized removal of the archived probe.
