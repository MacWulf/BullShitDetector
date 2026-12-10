# BSD-2 — OpenAI integrációs kapu, 2026-12-05

Ticket: BSD-2
Decision: NO-GO
Sources: [Jira BSD-2](https://wolfprojects.atlassian.net/browse/BSD-2), [VibeWithMe README](https://github.com/MacWulf/VibeWithMe/blob/main/README.md), [AI Developer Factory README](https://github.com/MacWulf/AI-Developer-Factory/blob/main/README.md), [OpenAI native mobile](https://developers.openai.com/siwc/native-mobile), [quickstart](https://developers.openai.com/siwc/quickstart), [open-source registration](https://developers.openai.com/siwc/token-sharing-open-source/sign-in), [preview limitations](https://developers.openai.com/siwc/token-sharing-open-source/preview-limitations), [inference](https://developers.openai.com/siwc/token-sharing-open-source/models-and-inference), [official cookbook](https://developers.openai.com/cookbook/articles/sign-in-with-chatgpt), [plan usage](https://help.openai.com/en/articles/20001542-using-your-chatgpt-plan-in-other-apps-and-sites). Ellenőrizve 2026-12-05.
Candidates: (1) A tulajdonos prioritása szerint VibeWithMe/ADF meglévő Codex runtime. Mindkét README visszaolvasva: VibeWithMe helyi Codex runtime, ADF hivatalos openai-codex 0.147.0 / App Server és Windows/WSL runtime. Android API 29 kompatibilitás, saját jogú bejelentkezés és általános kutatás nincs igazolva; nincs kódátvétel. (2) Hivatalos SIWC Token Sharing / Responses API: helyi személyes/open-source projektekhez dokumentált dinamikus regisztráció és loopback callback; natív mobil út külön HTTPS App Link/public client. Közvetlen eszközoldali exchange dokumentált, de nincs dedikált mobil SDK. A két út Androidon való összekapcsolhatósága nem igazolt. (3) AppAuth-Android korábban azonosított OAuth/OIDC jelölt (Apache-2.0); speciális regisztráció és callback kompatibilitás nem tesztelt.
Applicability: A kép input és web search dokumentált, de modell- és account/workspace-függő; nem garantált az adott alkalmazásban. Felhasználói modellválasztás szükséges. A privát repo jelenlegi állapota önmagában nem igazolja és nem zárja ki a helyi személyes projekt jogosultságát. Éles kliens, engedélyezett scope, plan usage, kép és web keresés bizonyítéka hiányzik.
Security: Csak saját kiadott kliensazonosító, külön keretengedély, PKCE/state/nonce, védett helyi tokenek. Nincs más kliens ID-je, saját authenticator, nem dokumentált backend-api, fizetős fallback vagy titok a repóban.
License: AppAuth-Android Apache-2.0 a korábbi Jira kutatás szerint; a konkrét verzió és függőségek licencauditja NOT RUN. A privát mintarepositoryk licenc- és újrafelhasználási feltételei nem validáltak. OpenAI használatára szolgáltatási feltételek és jogosultsági szabályok érvényesek.
Maintenance: Hivatalos OpenAI dokumentáció jelenleg preview korlátokat jelez; SDK/runtime verzió és Android karbantarthatóság külön validálandó.
Compatibility: Kotlin/Compose és minSdk 29 tulajdonosi prioritás (BSD-4 kommentek), de Android PoC és verzióaudit hiányzik. Jelen futtatási környezetben Java és Git van; adb, emulator, gradle és Android SDK a vizsgált standard helyeken nem található. Nincs hozzáférhető interaktív, jogosult Android tesztfiók/session.
Cost: Kizárólag engedélyezett ChatGPT-keret; külön API-kulcs/számlázás, kredit fallback, fizetős szolgáltatás és saját backend tiltott.
Rationale: A dokumentáció alapján van reális hivatalos út, de az éles GO feltételek még nem igazoltak. Ez nem végleges műszaki lehetetlenség. Függő éles termékkód fejlesztése nem indulhat; elsőként a saját jogosult kliens Android PoC-ját kell elvégezni.
Approval: N/A (NO-GO; nincs BUILD kivétel, nincs tulajdonosi követelményváltoztatás).

## Végrehajtás és tesztbizonyíték

- Jira projekt 49 jegy, BSD-2 In Progress. Korábbi NO-GO megállapítás és 21311/21321 tulajdonosi döntések visszaolvasva.
- AC-1: részleges dokumentációs ellenőrzés; saját kliensjogosultság nincs igazolva.
- AC-2 és AC-5: BLOCKED (élő Android környezet és jogosult session nincs).
- AC-3: NO-GO az éles implementációra.
- AC-4: előzetes reuse jelöltek, tényleges integráció nem igazolt.
- TC-1–5: NOT RUN (nem állítunk élő vagy mock PASS eredményt).
- A PoC-hoz saját jóváhagyott regisztrációval Android 10+ rendszerböngészős belépés, tényleges keretengedély, modellek listázása, kép- és webkeresési próba (forrásokkal), restart/refresh, engedélymegtagadás, limit és visszavonás dokumentálandó. Titok nélküli build/hash, redaktált log és usage bizonyíték szükséges.
- BSD-25 elfogadási kapu zárva; BSD-26–28 nem kezdhető meg.
- Termékkód, main, repository láthatósága és előfizetés nem változott.

## 2026-12-06 — official integration authorization and recheck
Owner authorized proceeding with integration under the existing no-paid-fallback constraints. There is still no verified native public client ID, registered Android HTTPS App Link or plan-usage grant. The [native registration guide](https://developers.openai.com/siwc/request-client-id) documents partner availability and client review. The [preview loopback flow](https://developers.openai.com/siwc/token-sharing-open-source/sign-in) is documented separately for open-source/local clients; it does not establish approval for this Android app or replace its HTTPS App Link. Updated the existing Responses SDK adapter to omit two unsupported request fields per the [official preview requirements](https://developers.openai.com/siwc/token-sharing-open-source/preview-limitations); no new library or flow added. Demo and default live lock unchanged. Live PoC remains blocked, not PASS.
