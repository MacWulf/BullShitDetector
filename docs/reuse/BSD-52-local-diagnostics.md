# BSD-52: helyi diagnosztikai módszer
Jira: BSD-52. A [Windows tesztstack](https://wolfprojects.atlassian.net/browse/BSD-6#comment-21384) a helyi futtatási alap; a valós hozzáférés elfogadási kapuja változatlanul BSD-2.

## Egy futás, egy bizonyítékcsomag
1. Írd fel a forrás commitját, az APK SHA-256-át, változatát és az emulátor Android API-ját; ne az eszköz sorozatszámát. Jelöld a módot: szintetikus vagy élő. Külön teszteset a név, URL, kamera, újraindítás, lemondás és váratlan megszakadás.
2. Hibakereséshez egyszer kapcsold be a részletes diagnosztikát a Settingsben. Ismételhető köröknél egy hibajelenség esetén egy futás induljon, ne legyen párhuzamos elemzés; így az időrend és a kérés START/END sorai együtt olvashatók. Exportáld a naplót a hiba után és újraindítás után is, törlés előtt.
3. Automatizálás: a meglévő plan-flow smoke validálja a pontos APK-t, az exportot, a kapcsolót, az újraindítást és a törlést. A meglévő demo/Appium út bizonyítja a UI-t és a virtuális kamerát tesztadattal. Képernyőkép, UI-fa és célzott Logcat kizárólag tiszta, fiók nélküli szintetikus körből. Élő körben csak a szűrt exportot mentsd; ne mentse a futtató a böngésző vagy a felhasználó egyéb nézeteit.
4. Első eltérés: környezet / auth / előkészítés / szolgáltatói stream / kimenetfeldolgozás / forrásvalidáció / jelentés vagy tárolás. Rögzítsd a várt és mért eseményeket, a teszteset eredményét és a futás azonosítóját. Nyers csomag ne kerüljön a repóba vagy Jirába; oda elég a szűrt kivonat. A lokális szintetikus nyomokat legfeljebb 7 napig tartsd, kivéve ha konkrét hibajegyhez szükséges még az anonimizált kivonat.

## A v2 export értelmezése
- PROVIDER_REQUEST_START/END: web és kép jelző, sikertelen/értelmezett/megszakított, valamint 100 ms-os egységek. Értelmezett válasz nem egyenlő sikeres riporttal.
- OAUTH_EXCHANGE_CAUSE: belépés vagy frissítés, az AppAuth által közölt kivétel engedélylistás kategóriája, transport/OAuth/egyéb. Kategóriát naplóz, nem kivételüzenetet, külső hibaválaszt, kódot vagy tokent. A CALLBACK_ACCEPTED önmagában nem érvényes munkamenet.
- EXCHANGE_AWAITING_APP: a böngésző visszajelzése után a próbaapp megvárja az Android-aktivitás visszatérését, a meglévő egyszeri időkorláton belül. Az AppAuth az előtérben váltja be az egyszer használható kódot. Nincs háttérjogosultság-, DNS- vagy TLS-módosítás.
- SDK_STREAM és SDK_SEARCH: feldolgozott események, terminális állapot, üzenet- és befejezett webes keresésszám. Ha nincs SDK sor, a megfigyelt streamfeldolgozásig még nem jutott el.
- SDK_ANSWER és SDK_CITATION_INPUT: végső válasz fázisa, SDK-szinten felismert hivatkozások a lezárt üzenetben, terminális összegzésben és az önálló eseményben. Nulla minden csatornán azt bizonyítja, hogy az adapter nem kapott felismerhető metaadatot, nem azt, hogy biztosan mit küldött a szolgáltató a hálózaton.
- SDK_CITATION_MATCH/REJECT és PART_DONE: kiválasztott üzenetrészhez kötött események, elfogadott egyedi URL-ek, korlát, hibás szövegpozíció vagy URL, valamint lezárt tartalomrészekben érkező típusos hivatkozások. A korábbi kísérleti „unmapped” számláló nem volt használható; az SDK a leképezett eseményeknél is kitölti a nyers JSON-mezőt.
- A webes válasz a hivatkozásokkal ellátott rövid, E1/E2 címkézett mondatokat külön adja a JSON-tól. Egy címke csak akkor oldható fel, ha a végső válasz pontos sorához egyetlen érvényes, típusos OpenAI-hivatkozás kötődik. A JSON szerkezetet külön értelmezzük. A modellből származó forráscímke vagy URL önmagában nem bizonyíték. IDENTIFICATION_CANDIDATES: értelmezett, helyes alakú, forrásigazolt jelöltek.
- STRUCTURED_REPLY_REJECTED külön jelzi a JSON-blokk határainak és sémájának hibáját. Egy-egy nem értelmezhető kutatási válasz minősítés nélküli eredményt ad az érintett állításra, a többi állítás feldolgozása folytatódik. Belépési, kvóta- és kapcsolati hiba továbbra is szünetelteti a munkát.
- Importált fotónál az állítások kiolvasása csak a képet használja, külön webkeresés nélkül. Kizárólag olvasható, ellenőrizhető szöveg kerülhet fotóeredetű állításnak; a külön bizonyítékkutatás csak utána, állításonként fut webes forrásokkal. Üres állításlista esetén a riport ezt jelzi, nem értékeli igaznak az állításokat.
- WEB_EVIDENCE és a munkafolyamat vége: sikeres keresés és ellenőrzött hivatkozás külön mérték. A keresés önmagában nem válik forrássá; generált szöveges URL továbbra sem használható igazolásként.
- A meglévő 128 soros, 7 napos helyi napló szűrése megmarad. Nincs nyers kérés, válasz, URL, kép, terméknév, fiókazonosító, tokentartalom vagy stack trace, automatikus feltöltés sincs. Kikapcsolt részletes módban a plusz sorok nem tárolódnak.

## Regressziós kapu
Próbáld külön: hiányzó metaadat; másik üzenethez/részhez tartozó esemény; hibás span; hibás URL; hiányzó terminális esemény; megváltozott terminális szöveg; azonos végső üzenet ritkított terminális összegzéssel. A ritkított összegzésnél csak azonos lezárt üzenet, azonos rész és azonos szöveg korábban érkezett típusos hivatkozása használható. A szintetikus PASS nem igazolja az élő ChatGPT-fiókot. Első élő validálás: ugyanazzal a kiadással, szándékos bejelentkezéssel, egy reprodukció, szűrt export, majd csak az igazolt eltérés javítása.

## Reuse
A meglévő BSD-52 DiagnosticJournal és Android export, az OpenAI Java SDK típusos eseményei és a meglévő Plan Flow automatizálás maradnak. Nem kerül be új hálózati logger, második napló vagy hitelesítési réteg.

## Request deadline: 8-claim live incident

The second claim request ended at the exact 120-second client deadline:
977 typed stream events, 7 completed search events, no terminal event, and no
completed output message. Only the first finding was saved. No source was
accepted from the interrupted response. Prior builds reported a generic
provider failure; the historic log does not contain the exception type.

Reuse the installed SDK transport and its chained IO cause, and use the
existing Android WorkManager network retry/backoff path. Recognized timeout
causes now map to PAUSED_NETWORK and the fixed PROVIDER_TIMEOUT diagnostic;
other IO, auth, quota and invalid-response paths keep their distinct handling.
Do not infer a timeout from elapsed duration alone; no provider bodies or
exception text reach storage. The existing per-request deadline is unchanged.

Regression: eight fixture claims, typed/wrapped transport timeout after the
first, then successful resume without re-running the saved verdict. Live
incident observed separately; the regression does not claim to reproduce the
provider failure on demand.

### v4: evidence decision trace (BSD-52, reproduced BSD-66)

The locally exported journal follows one claim through cache/live selection, transport and extraction (existing events), wire evidence and citation attestation, per-evidence typed flags and scope presence, all policy rejection checks, accepted/deduplicated directions, observation validation, and exact final decision branch. Event ordinals are scoped to this run and claim. The export includes a self-describing legend. The request prompt, accepted policy, persisted report and auth flow are unchanged. Only fixed codes and bounded numbers are logged, no raw strings, no automatic upload. The existing rolling retention and detailed toggle apply.
