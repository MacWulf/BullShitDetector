# BSD-63 — A félrevezető sugallat kizárja a TRUE eredményt

Ticket: BSD-63
Decision: REUSE
Sources: [Aktuális kutatási prompt](https://github.com/MacWulf/BullShitDetector/blob/539e1aabe0f413b50b92224e18c59771b946bc3a/provider-openai/src/main/kotlin/bsd/provider/ResponsesPort.kt#L181-L192); [BSD-15](https://wolfprojects.atlassian.net/browse/BSD-15); ellenőrizve 2026-12-09.
Candidates: Meglévő állításonkénti research prompt és MISLEADING_IMPLICATION kategória. A Policy.kt változatlan; a kategórianév megjelenítésének bővítése nem része ennek a módosításnak.
Applicability: A tényszerű mondat nem kap TRUE-t, ha a ténylegesen ellenőrzött kontextus lényegesen más, nem igazolt vagy cáfolt következtetést sugall. A normál működés fenntartása nem egy alacsony érték megemelése.
Security: Külső tartalom továbbra is csak adat; nincs új eszköz vagy jogosultság.
License: A meglévő projektkód és meglévő modellkapcsolat újrahasználata; nincs új függőség.
Maintenance: Egy verziózott promptszabályban változik a döntési utasítás.
Compatibility: Változatlan API, JSON séma, enum, modellhívásszám és kódolt értékelési logika.
Cost: Nincs új hívás; csak a prompt rövid kiegészítése.
Rationale: A megtévesztő kontextus megítélése szemantikai feladat. Nem vezetünk be termékspecifikus kivételt vagy új ellenőrzési kört.
Approval: N/A — a meglévő viselkedés újrahasználata.

## Célzott regressziós esetek — élő futtatás nem történt

- Az igazolt mondat semleges környezetben csak normál működés fenntartását mondja: a sugallatra vonatkozó szabály önmagában nem tiltja a TRUE-t.
- Ugyanez a mondat olyan környezetben, amely konkrét elemekkel egy alacsony érték megemelését ígéri közvetlen igazolás nélkül: nem TRUE.
- Ha a környezetből nem vezethető le az erősebb ígéret: a modell ne találja ki.
