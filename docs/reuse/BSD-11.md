# Reuse decision record
Ticket: BSD-11
Decision: INTEGRATE
Sources: [BSD-11](https://wolfprojects.atlassian.net/browse/BSD-11), [BSD-31](https://wolfprojects.atlassian.net/browse/BSD-31), existing SDK transport and source attestations at base 93c4b55, reviewed 2026-12-08.
Candidates: Existing OpenAI multimodal and web tools, Analyze lifecycle, candidate confirmation, existing adapter, persisted findings and report UI.
Applicability: Photo uses the same canonical flow as name and URL after match. Only a genuine no-match uses existing image-only extraction plus a limited local verdict.
Security: Existing granted session, same image handoff, no additional services or permissions; photo-only verdicts cannot use external citations or shared knowledge.
License: No dependency changes.
Maintenance: One web evidence path and one clearly bounded photo-only policy.
Compatibility: Additive serialized fields default to false for older jobs and claims; existing Room columns unchanged.
Cost: No new service, and photo-only needs no per-claim model requests after extraction.
Rationale: Existing primitives implement the shared path. Added scope selection, source checks and UI labeling only; no OCR or barcode library.
Approval: N/A

## Follow-up: EXIF orientation in the camera and gallery paths

Reuse Android's [ImageDecoder API](https://developer.android.com/reference/android/graphics/ImageDecoder)
(API 28; the app requires API 29), whose
[platform implementation](https://android.googlesource.com/platform/frameworks/base/+/android-9.0.0_r12/core/jni/android/graphics/ImageDecoder.cpp)
respects EXIF orientation. Both preview and outgoing JPEG share one bounded decode. The original
file size and dimensions are checked before full decode; the 640/2048-pixel bounds and the outbound
15 MiB limit remain. JPEG is rendered from oriented pixels without copying original EXIF data.
No new dependency, permission or service. BitmapFactory alone does not apply EXIF orientation;
a custom matrix or extra EXIF dependency is unnecessary with this platform API.
Synthetic camera-URI instrumentation tests cover no orientation tag, all eight EXIF orientations,
and large-photo limits (preview and encoded output). These do not replace a physical camera test
or prove live model/OAuth behavior.
