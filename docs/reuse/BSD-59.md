# BSD-59 reuse and decision record

- Jira: [BSD-59](https://wolfprojects.atlassian.net/browse/BSD-59). The owner approved one verdict for every completed check; only technical incompletion stays unbadged.
- Reused: existing deterministic DecisionEngine, evidence gate, documented absence, nine claim categories, localized report presentation and unfinished-claim retry. Inspected the official Responses adapter already used in this repo: it checks completion and web use, separates typed citations from prose, and rejects malformed structured output. No new adapter, dependency or call.
- Chosen: after a verified completed check reaches the generic insufficient-evidence branch, persist an unsubstantiated verdict with a dedicated explanation. Refutation, contradiction and contextual reasons retain their specific explanations. Only verified support gets the positive badge.
- Technical interruption (including unavailable required sources, invalid structured response, incomplete searches and timeouts) remains retryable and icon-free. Citation and evidence validity criteria remain unchanged; manufacturer-only material does not become independent proof. The separate manufacturer-label exception was not approved here.
- Rule version 3 invalidates prior policy cache approvals. Previously stored reports are not rewritten; their existing Retry paths can generate new findings.
- Regression scope: confirmed support; insufficient, unverified, manufacturer-only and expired evidence; conflict; malformed and interrupted checks; badge, explanation, report completeness and retry.
