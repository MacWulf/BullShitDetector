# BSD-66: remove the blanket independence gate

The BSD-59 audit showed that a model proposal may be turned down by the blanket source restriction. Reuse DecisionEngine, input/provenance validation, the attested Responses adapter and the existing fake transport. No new provider, lookup, live test or prompt change is needed for the baseline.

Draft rule 6 removes the global independent/source-kind requirement. It still checks retrieved citations, validity, relevance and applicability metadata, expiry and conditions. A mock may show that supplying accepted evidence and TRUE produces a green verdict; this is not evidence that the actual model judges products correctly. BSD-67 compares a narrower, scoped alternative.
