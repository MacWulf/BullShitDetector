# BSD-74 reuse decision

- Reuse the existing Android workflow, its pinned emulator action and both Python smoke scripts. Reuse the existing runner's filesystem and standard SHA-256 tooling for the APK handoff; no external storage, self-hosted service or authentication changes.
- The previous inter-job artifact handoff cannot satisfy the smoke gate during a storage outage, as shown by three attempts of run 48339246694. Preserve optional artifact publication with bounded retention after, not before, the tests.
- See [the decision record](../architecture/decisions/bsd-74-runner-local-smoke.md) and [BSD-74](https://wolfprojects.atlassian.net/browse/BSD-74). Existing product and review acceptance rules are unchanged.
