# BSD-2/10/11/12/14/20 provider boundary
The provider-openai module contains the model-facing application adapter, strict serialization and provenance checks. An authorized transport must obtain the actual granted scope and account-specific model list via official OAuth and /v1/models, use the public Responses API streaming (store=false), and return completion + URL annotations from SDK metadata. It must not infer authorization or citations from generated text. No raw key, undocumented endpoint, alternate billing or bypass.
Official docs checked 2026-12-05:
- https://developers.openai.com/siwc/token-sharing-open-source/models-and-inference (models array, visible slug, streaming, OAuth access token)
- https://developers.openai.com/siwc/token-sharing-open-source/sign-in (loopback preview, resource, granted scopes)
- https://developers.openai.com/siwc/native-mobile (native public client/App Links; no dedicated Android SDK; page full retrieval unavailable)
- https://github.com/openai/openai-java (official SDK; Android API 29 compatibility unverified)
- https://github.com/openid/AppAuth-Android (existing Android OAuth/OIDC library, Apache-2.0)
The open-source dynamic registration loopback path is not automatically equivalent to the Android public-client HTTPS callback path. Own client registration, verified domain/app link, ID token verification/refresh and plan grant remain blockers. SDK and identity library compatibility audit and concrete transport wiring are unfinished. The module deliberately remains independent of the app release binding; it cannot send live requests by itself. Debug uses synthetic data in debug source set; release uses fail-closed provider.
Citation annotations attest a URL, not an independent guarantee of every quoted observation. Semantic source quality remains model-assessed and requires BSD-14 validation. Current deterministic policy specifically supports a numeric concentration fixture; other misleading truth cases need additional approved rules. No acceptance claim.

The private preview uses the [BSD-66 baseline](../reuse/BSD-66.md) without a source/subject gate (rule version 8). The scoped [BSD-67 experiment](../reuse/BSD-67.md) was rejected after live validation. Existing reports retain their originally recorded evidence and verdict. The draft does not certify source contents or change release eligibility.
