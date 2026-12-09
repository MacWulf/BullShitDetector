# BSD-1 implementation architecture (development snapshot)
Owner approved implementation ahead of acceptance tests on 2026-12-05; release gates remain closed.
Kotlin JVM core contains domain models, deterministic policies, use cases, and ports. No Android or network dependency in the core. Android owns persistence, WorkManager, photo capture, lifecycle and Compose UI. Research/session integrations are adapters, not business logic. A separate price/discovery port isolates phase 2; no phase 2 production activation before BSD-25.
The default decision policy is explicitly a draft pending BSD-14 threshold approval. Evidence citation attestations must come from an authorized provider's actual retrieval/citation metadata, not model text. HTTPS syntax checks do not replace DNS/IP/redirect validation. Live network remains disabled until BSD-2. No API key, paid fallback, or improvised OAuth.
Dependencies pinned provisionally: Kotlin 2.0.21, AGP 8.7.3, JDK 17, kotlinx serialization 1.7.3 and coroutines 1.9.0. BSD-4 version compatibility/license audit and comparative PoC are NOT RUN. See BSD-2 reuse record and approved UI design commit a436bb83e8fdb9cb88a4a152217ecb2cbb62eb2f.
Traceability: models BSD-8/9/13, policy BSD-7/14–21/47, Analyze BSD-10–12/22/23, Alternatives BSD-26/27. Draft source only, not a passed acceptance test. Independent knowledge persistence, real adapter and complete UI verification pending.

## Current module boundaries
- app: Compose screens, Room/WorkManager, Android camera, Keystore/AppAuth release binding.
- core: platform-free entities, policy, workflow, knowledge/price/candidate ports.
- provider-openai: structured retrieval, grant checks, citation metadata binding, alternative and merchant-quote adapters.
- sdk-openai: official Java SDK wrapper; only this module knows SDK response types.
- Local knowledge approval is explicit and versioned, never automatic. No user-facing approval workflow yet.
- Phase 2 candidate checks run the same decision engine. Merchant verification remains an injected port, intentionally not treated as verified just because the model returned a URL. Phase 2 UI and activation remain locked.
- Native OAuth candidate wired, disabled by default; see native-auth.md. Remote revoke missing. Build/test/real account validation NOT RUN.

## One-product claim research (BSD-53)
Identification and claim extraction are ordered. The core filters deterministic duplicates from the newly extracted list before scheduling independently researched claims. A bounded coroutine queue shares one state writer: completed claims are stored immediately and rendered in stable ID order. A per-claim deadline preserves all available work. Quota or access failures stop new dispatch without expanding access or increasing timeouts. This does not allow simultaneous product jobs or change the release gate. Private preview caps and the test protocol are recorded in [BSD-53](../reuse/BSD-53.md).

## Stopped analyses (BSD-55)
Network, access, quota and invalid-response stops save partial results and release the account slot. Queued/identifying/researching and product confirmation still reserve it. There is no automatic retry after a stop; stale workers reject non-runnable stages. Retry reclaims the slot transactionally using the same Room gate as new admission and resumes only missing work. No schema migration: previously stopped reports become non-blocking on upgrade.

If the current version cannot decode a saved report, the original bytes are retained and only that report appears as an unreadable, deletable history item; it is not runnable and cannot hold the slot. An unexpected worker exception transitions a still-runnable report to FAILED without discarding its checkpoint (BSD-55).

## Claim findings and technical retries (BSD-58)
A partial snapshot still has a COMPLETE stage for persistence. Only unfinished claim IDs are eligible for explicit retry through the same single-slot Room transaction. The new JSON observations list defaults empty on old snapshots; the store compares decoded state and atomically swaps the serialized payload against the original raw payload. The v2 evidence rule does not automatically certify old cached evidence under new rules.
