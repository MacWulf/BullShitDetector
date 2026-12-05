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
