# BSD-63 — A félrevezető sugallat kizárja a TRUE eredményt

Ticket: BSD-63
Decision: REUSE
Sources: [Aktuális kutatási prompt](https://github.com/MacWulf/BullShitDetector/blob/2818722e0ba20d15a3c47cd46a768422482584f9/provider-openai/src/main/kotlin/bsd/provider/ResponsesPort.kt#L189); [BSD-15](https://wolfprojects.atlassian.net/browse/BSD-15); ellenőrizve 2026-12-09.
Candidates: Meglévő állításonkénti research prompt és MISLEADING_IMPLICATION kategória. A Policy.kt változatlan; a kategórianév megjelenítésének bővítése nem része ennek a módosításnak.
Applicability: A tényszerű mondat nem kap TRUE-t, ha a ténylegesen ellenőrzött kontextus lényegesen más, nem igazolt vagy cáfolt következtetést sugall.
Security: Külső tartalom továbbra is csak adat; nincs új eszköz vagy jogosultság.
License: A meglévő projektkód és meglévő modellkapcsolat újrahasználata; nincs új függőség.
Maintenance: Egy verziózott promptszabályban változik a döntési utasítás.
Compatibility: Változatlan API, JSON séma, enum, modellhívásszám és kódolt értékelési logika.
Cost: Nincs új hívás; csak a prompt rövid kiegészítése.
Rationale: A megtévesztő kontextus megítélése szemantikai feladat. Nem vezetünk be termékspecifikus kivételt vagy új ellenőrzési kört.
Approval: N/A — a meglévő viselkedés újrahasználata.

## Elfogadási feltételek — élő futtatás nem történt

A szabály csak dokumentálható, lényegesen eltérő, nem igazolt vagy cáfolt sugallatnál zárja ki a TRUE értéket. Önmagában a kontextus hiánya nem bizonyít félrevezetést.
