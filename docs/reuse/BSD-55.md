# Release the analysis slot on stop

Ticket: BSD-55
Decision: INTEGRATE
Sources: existing RoomJobStore transactional admission, Room 2.6.1 compare-and-set, WorkManager 2.10.0 unique work and core Analyze findings checkpoint.
Candidates: Compose-only button change rejected (database would still reject start); marking stopped reports terminal rejected (would prevent same-report retry); retained Room and WorkManager without adding a scheduler.
Applicability: derive slot/runnable policy from JobStage. Guard retries and new jobs with the same Room transaction while retaining explicit confirmation and one active job per account.
Security: all updates remain account scoped; no new permissions, network destinations or logs of product inputs.
License: existing AndroidX Room and WorkManager dependencies, unchanged.
Maintenance: one shared stage policy; no schema or dependency changes.
Compatibility: old PAUSED/FAILED rows are automatically non-blocking; stale workers cannot restart stopped rows.
Cost: no new services; no background retry requests after a stop.
Rationale: preserve existing findings and retry only missing work while freeing the new-product entry.
Approval: owner request recorded in BSD-55, 2026-12-07.

## Follow-up: no verified product

An empty identification result is not actionable clarification. End it as NO_PRODUCT: no verdict, no retry or cancellation, a clear explanation and a fresh-input action. Genuine clarification with at least one verified candidate still reserves the slot. General web articles without an identifiable product as their primary subject should return no candidate, not an incidental advert or mention.

Reuse the shared stage policy and Room admission transaction. Normalize old empty CLARIFICATION records on read and check their normalized state inside admission, so upgrading releases the old slot without deleting history or changing the database schema. New state is appended to preserve existing diagnostic ordinals.
