# BSD-2 Plan Flow validation

Jira: BSD-2. This tests the isolated private Plan Flow package without an account; it is not acceptance of live Plan Usage.

| Check | Evidence |
| --- | --- |
| App, provider, SDK | Build, lint, test jobs on the PR head |
| Synthetic demo | Independent Android API 35 runner: name/link reports, details and restart/history |
| Exact private APK | Separate fresh Android API 35 runner: APK SHA-256, installed package, Settings without login, system export to Downloads, detail switch and stored events survive process restart, clearing verified by a new empty export |
| Real account/phone | Separate manual acceptance, not covered by the emulator |

## Failure separation

* Run 47679145077: multiline shell input failed before test execution.
* Run 47681360266: the first attempt was blocked by the emulator launcher. Its retry proved the demo and reached Plan Flow export, but did not complete it.
* Run 47685348483: demo passed; Plan Flow's captured picker showed a live enabled `SAVE` button with `android:id/button1` in Downloads. The harness rejected this actual control, so export and subsequent checks were not proven.

The two app smoke jobs no longer share an emulator or wait on each other. The Plan Flow job must retrieve its own run's candidate and replays the observed selector before it starts a fresh emulator. It verifies a fresh exported file each time, including Android's numeric suffix collision behavior. Failure screenshot and accessibility tree are from the no-account emulator only. A pass requires the real emulator assertions; the replay is an additional preflight, not a substitute. Neither the test nor the application uploads user diagnostic logs.
