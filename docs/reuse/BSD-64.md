# BSD-64: optional model variant at the identification boundary

- Jira: [BSD-64](https://wolfprojects.atlassian.net/browse/BSD-64); reproduced in [BSD-20](https://wolfprojects.atlassian.net/browse/BSD-20#comment-21409).
- Reuse the existing model response parser, product/provenance validation, workflow and persisted Product schema. No dependency, extra request, storage migration or change to verdict policy.
- Treat absent, null, blank and non-text variant as unspecified at the provider boundary. Preserve trimmed usable text. The normalized Product keeps a non-null variant and stable ID through extraction, research, report serialization and reload. Unknown variant does not assert a particular size/model; ambiguity between candidates and unverified provenance still block automatic identification.
- Regression exercises the complete fake-provider workflow including report round-trip; the emulator checks the previously failing live input independently of mock verdicts.
