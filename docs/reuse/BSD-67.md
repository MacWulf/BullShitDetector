# BSD-67: scoped evidence policy (rejected experiment)

Live acceptance failed: 38 negative icons, zero positive; at least 17 positive proposals were overridden. Rule version 8 removes this gate and restores BSD-66 behavior. Keep the optional subject and evidence types for decoding historical reports only.

Compare with the BSD-66 baseline, not the pre-audit negative-only results. Reuse DecisionEngine, source attestation, evidence applicability and the fake Responses transport; add one optional subject to the existing research result and one evidence kind for certification. No new model/request, source finder, or list of products. Rule version 7 namespaces local knowledge; old serialized reports can still be opened. BSD-66 remains a separate baseline commit.

| Subject | What can produce a positive verdict |
| --- | --- |
| Declared product data | Direct label/ingredient list/manual or appropriate independently recorded specification for this variant and conditions. |
| Separately verified attribute | A relevant independent test or a trustworthy issuer's matching certification record, valid for the claimed scope. |
| Effect | Direct applicable independent scientific evidence in the stated scope; no self-declared spec or certification as support. |
| Other or not classified | Existing independent non-certificate path. |

Negative verdict proposals do not become positive solely because an evidence row exists. A declared spec explicitly contradicting the premise can refute it; mere omission is not contradiction. Transport metadata attests that a cited URL was returned, not that the quoted content, subject, product or certificate was independently validated. Semantic matching and trustworthy-issuer assessment remain with the model; none of those steps are validated by mocks.

Fixtures abstract source and product metadata and deliberately include incorrect TRUE proposals. Source inspirations: [BioTechUSA TST + GH](https://shop.biotechusa.hu/products/tst-gh-300-g), [OlyLife Vitality Wand](https://olylifenetwork.com/products/vitality-wand/), [Apple specification](https://support.apple.com/en-us/121029), [ENERGY STAR refrigerator registry](https://www.energystar.gov/productfinder/product/certified-residential-refrigerators/results). Wrong variant, expired certificate, unproven effect, retailer repetition and direct-study cases are reconstructed controls, not findings about these products.
