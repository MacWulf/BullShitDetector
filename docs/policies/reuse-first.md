# Reuse First — kötelező policy

Forrás: BSD-1, BSD-2, BSD-4, BSD-6, BSD-45. Hatókör: minden implementációs munka, mindkét szakasz.

## Eljárás
1. Azonosítsd a Jira-jegyet, AC-kat, függőségeket, prioritást és meglévő döntéseket.
2. Először a projektkódot és tudásbázist, majd a hivatalos platform-, SDK- és API-dokumentációt, karbantartott könyvtárakat és nyílt forrású komponenseket ellenőrizd. Ne csak keresési találatot, hanem alkalmazhatóságot is ellenőrizz.
3. Jelöltenként rögzítsd a forrást/verziót, funkcionalitást, biztonságot, licencet, karbantartottságot, kompatibilitást, költséget és korlátokat. Valós próba vagy dokumentált akadály kell; szimulált eredmény nem bizonyít éles hozzáférést.
4. Döntés: **REUSE** (közvetlen felhasználás/konfiguráció), **INTEGRATE** (minimális adapter), **BUILD** (csak a ténylegesen hiányzó rész), vagy **NO-GO** (blokkoló). Megfelelő meglévő megoldás újrafejlesztése tilos. BUILD kivételhez előzetes, visszakereshető tulajdonosi jóváhagyás szükséges; hiányzó hozzáférés nem jogosít megkerülésre.
5. A döntés és források a Jira-jegyben és a repository `docs/reuse/<BSD-key>.md` fájljában szerepeljenek; jelentős architekturális döntéshez ADR is kell. A sablon: [reuse record](../reuse/TEMPLATE.md).
6. A review ellenőrzi a kutatás szakmai minőségét, a választott megoldás tényleges használatát, a minimális saját kódot, a kivételek jóváhagyását és a teszteket. Eltérésnél nincs merge. A CI szerkezeti minimumot ellenőriz, nem igazolja a források hitelességét vagy a Jira jóváhagyás valódiságát.

## OpenAI
A BSD-2-ben validált hivatalos Sign in with ChatGPT integráció és annak dokumentált, támogatott komponensei használandók. A belépés és a ChatGPT-keret engedélyezése külön jogosultság. Tilos saját OpenAI-authenticator, saját OAuth/OIDC protokollimplementáció, más alkalmazás kliensazonosítójának használata és jogosultság megkerülése. Csak a szükséges app-specifikus adapter, konfiguráció és munkamenet-kezelés készülhet. Hivatalos kliensjogosultság vagy képesség hiányában NO-GO, döntésre visszaadás, nincs automatikus fizetős fallback.

## Enforcement
A PR-címben egy elsődleges BSD-kulcs legyen; a PR-leírásban a megfelelő Jira-link, a reuse record útvonala és a négy kitöltött ellenőrzőpont szerepeljen. A record kötelező mezői a sablonban találhatók. A policy check sikeressége nem helyettesíti a review-t. A workflow/validator módosítása maga is review-köteles; a main védelmét külön be kell állítani.


### Egyszeri első fázisú konszolidáció
A [PR #3](https://github.com/MacWulf/BullShitDetector/pull/3) (eredeti repó, `develop/bsd-phase-1` → `main`, BSD-1) történeti ág-auditjára külön szerkezeti szabály vonatkozik. A BSD-1 irányelv, nem termékelfogadási kritérium. A történeti `NO-GO` döntés, az audit hiányai és a nem teljesített pontok változatlanul láthatók; nem kapnak hamis PASS-t. A normál Jira- és auditlink mellé a PR a [tulajdonosi scope-döntést](https://wolfprojects.atlassian.net/browse/BSD-45#comment-21476) és a [BSD-25 termékelfogadást](https://wolfprojects.atlassian.net/browse/BSD-25) hivatkozza. A check a hivatkozások szerkezetét vizsgálja, nem a jóváhagyás vagy a termékteszt teljesülését. Egyetlen más PR-ra nem vonatkozik; a normál reuse-szabályok, a BSD-2 hitelesítési feltételei, a kódreview és a tényleges tesztek megmaradnak.
