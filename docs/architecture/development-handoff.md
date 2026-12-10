# Development handoff — 2026-12-05
Branch develop/bsd-phase-1. Owner requested code first, tests afterwards. No build, test, APK signing, deployment or E2E result claimed.
## Jira traceability
| Issue | Code / status |
|---|---|
| BSD-2,10 | NativeOAuth, SdkTransport, PlanSdk, ResponsesPort; registered client and live entitlement unverified. |
| BSD-3 | Official OpenAI web discovery and citations implemented; source matrix and independent verification still pending. |
| BSD-4,47 | Four Gradle modules, dependency inversion; compatibility/license audit pending. |
| BSD-5 | Private Room, local encrypted credentials, photo handling, no backup; remote revoke and privacy audit pending. |
| BSD-6 | Android CI and initial unit fixtures authored; not executed. |
| BSD-7 | Input syntax and prompt-injection isolation; provider-side DNS/redirect assurances not validated. |
| BSD-8,9,13 | Canonical models, variant clarification and structured claim extraction. |
| BSD-11,12 | Native camera/gallery/name/link inputs and provider adapters. |
| BSD-14–20 | Draft evidence applicability and deterministic verdict engine; thresholds, scientific quality and broader misleading comparisons require review/extension. |
| BSD-21 | Explicit local evidence approval/revocation API; owner approval UI/policy workflow incomplete. |
| BSD-22 | Single active job based on owner-approved first-release scope; no multi-product concurrent intake. |
| BSD-23,24 | Progressive persisted findings and HU/EN controls; complete translation and design coverage pending. |
| BSD-26,27 | Alternative discovery, candidate research, deterministic price rank and merchant verification port; live verifier and UI not implemented. |
| BSD-25,28–44 | Acceptance gates/tests not run. |
| BSD-46 | Initial native design adaptation, not all approved 38 screens implemented. |
| BSD-48,49 | Optional self-expanding knowledge and Android notification functionality not implemented. |
## Build entry point (not run)
JDK 17, Android SDK 35, Gradle 8.9: gradle :app:assembleDebug. Debug = synthetic fixtures only. Default release locked. See native-auth.md for registration prerequisites. Manual GitHub release signing not configured. Main untouched.
