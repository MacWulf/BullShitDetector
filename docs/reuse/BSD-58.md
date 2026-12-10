# Product-claim outcomes, reasons and unfinished checks

Ticket: BSD-58
Decision: INTEGRATE
Sources: existing Analyze pipeline, EvidencePolicy, citation bindings, Room CAS, Compose cards and original research at https://www.ftc.gov/business-guidance/resources/health-products-compliance-guidance and https://food.ec.europa.eu/food-safety/labelling-and-nutrition/nutrition-and-health-claims/nutrition-claims_en .
Candidates: reuse the existing evidence engine and single research response per claim. Do not equate any AI or network failure with a negative claim. Do not add a separate agent, endpoint or checkout analyzer.
Applicability: nine negative reason codes and a supported badge. Other requires a verified source and a non-empty concrete explanation. Only verified observations appear; model text alone cannot supply provenance. Inapplicable evidence can substantiate mismatch but not support the original claim. Existing quantitative comparison requires matched quantities.
Security: citation IDs are bound to trusted URL metadata, quality/application flags are still checked, and no new permissions, services or network destinations are added.
License: existing runtime dependencies with no change.
Maintenance: deterministic reason precedence, one displayed badge per claim; additional verified reasons appear in details.
Compatibility: optional fields default empty in existing reports. Room schema unchanged. Partial snapshots can be explicitly retried, after atomic slot admission. Existing final findings persist.
Cost: no extra call per claim and no automatic retry.
Rationale: completed negative findings and technical failures are not equivalent. Documented absence is a closed outcome; an interrupted or invalid check isn't.
Approval: owner approved the nine labels in the ChatGPT conversation on 2026-12-07; webshop scope expressly excluded.
