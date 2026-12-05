# BSD-46 – Reuse decision record

Ticket: BSD-46
Decision: REUSE
Sources: Eredeti [Jira-csatolmány #10022](https://wolfprojects.atlassian.net/rest/api/3/attachment/content/10022), [tulajdonosi jóváhagyás](https://wolfprojects.atlassian.net/browse/BSD-46?focusedCommentId=21307), UI/UX Design v1.0, 2026-12-05.
Candidates: A jóváhagyott Jira-csatolmány és a beszélgetésből letöltött helyi példány SHA-256 lenyomata egyezik. A BSD-46 leírása a control-center-v2.html fájlt tartalmi mintaként azonosítja. A main ág fájllistáján a jóváhagyott prototípus még nem szerepelt.
Applicability: A v1.0 dokumentálja a design systemet, 38 képernyőt, a két fázis határát, az interaktív folyamatokat, a hibautakat, az akadálymentességet, a lokalizációt, a fejlesztői átadást és a Jira-megfeleltetést.
Security: Szintetikus mintaadatok, önálló HTML, beágyazott CSS és JavaScript. A vizsgált folyamatok böngészőből, helyi kiszolgálón futottak. A dokumentáció Jira-hivatkozásai külön kattintással nyithatók meg.
License: Tulajdonos által jóváhagyott, belső projektanyag a privát repositoryhoz. Az archiválás nem vesz fel külső függőséget.
Maintenance: A jóváhagyott v1.0 változat megőrzése. A natív platformkomponensek kiválasztását a BSD-4 stackdöntése vezérli.
Compatibility: Windows / Microsoft Edge, 360 px mobilnézet helyi HTTP-ről ellenőrizve. A prototípus önálló dokumentumként került a repositoryba.
Cost: Az archiválás és a mock ellenőrzés nem igényelt új szolgáltatást vagy díjköteles integrációt.
Rationale: A Jira-csatolmány bájtpontos másolata a [design dokumentum](../design/BullShitDetector-UI-UX-v1.html). SHA-256: `35b44544b387b6aa58e0529df800d0a9756fc9f899843b8845d47fe85cf56bcb`.
Approval: https://wolfprojects.atlassian.net/browse/BSD-46?focusedCommentId=21307

## Ellenőrzés

- Windows / Edge: 38 képernyő a katalógusban, vízszintes túlcsordulás nélkül a tesztelt 360 px nézetben. A párhuzamos mintában két futó vizsgálat és egy korai jelölés látható. A megtagadott kameraengedély képernyőjén elérhető a manuális bevitel. A hiányzó ár szimulációja nem jelenít meg megtakarítást.
- Az eredeti prototípus teljesebb Chromium-tesztjegyzőkönyve a [BSD-46 megjegyzésében](https://wolfprojects.atlassian.net/browse/BSD-46?focusedCommentId=21306) található. Az éles Android, kamera, OpenAI, backend és kereskedői árak kívül esnek ezen az archiválási ellenőrzésen.
