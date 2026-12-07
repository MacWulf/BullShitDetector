# BSD-67: scope evidence to the claim subject

**Status:** Rejected after live validation. See [the Jira test report](https://wolfprojects.atlassian.net/browse/BSD-67#comment-21417). Rule version 8 restores the BSD-66 policy without the source/subject gate. Old reports retain their original evidence and verdict.

**Context:** The global independence gate rejected correct direct product data. Removing it (BSD-66) preserves a working baseline but cannot distinguish a manufacturer specification from a marketing claim judged TRUE on the wrong basis.

**Decision:** Keep the existing transport-attestation and applicability checks and enforce a small subject/evidence compatibility matrix in rule version 7. Use the existing research call to assign the optional subject; it does not choose technical completion. A declared datum can support the exact product fact, a certificate can support a specifically verified property, and effects need direct independent scientific evidence. An absent classification is not a schema failure.

**Consequences:** No extra provider requests. Reuse the saved reports and cache-version check; the stricter contract applies only to new judgments. Mocked cases deliberately replay overly permissive TRUE proposals, but cannot validate whether the live model classifies a source or claim correctly. Revert to BSD-66 if later live validation shows material regressions.
