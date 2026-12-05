# BSD-45 — policy bootstrap

Ticket: BSD-45
Decision: INTEGRATE
Sources: https://wolfprojects.atlassian.net/browse/BSD-1 ; https://wolfprojects.atlassian.net/browse/BSD-6 ; https://github.com/actions/checkout
Candidates: üres repository (áglista és méret ellenőrizve); GitHub Actions, GitHub PR template, Python standard library unittest és json/re modulok.
Applicability: meglévő GitHub workflow és PR-template mechanizmus; csak a BSD-specifikus formátum és szerkezeti ellenőrzés szükséges.
Security: read-only contents jogosultság, nincs titok, PR eseményadat fájlból olvasva, nem shellbe interpolálva.
License: GitHub Actions szolgáltatás és checkout action; Python standard library; nincs új alkalmazásfüggőség.
Maintenance: workflow verziózott; action frissítése és review szükséges; policy dokumentum verziókövetett.
Compatibility: GitHub Actions Ubuntu runner, Python 3; alkalmazás frameworktől független.
Cost: GitHub csomaghoz tartozó Actions kvóta; branch protection elérhetősége külön ellenőrzendő.
Rationale: nincs meglévő BSD kód vagy szabályzat; a platform natív lehetőségeit használjuk, az egyedi validator csak projektspecifikus mezők ellenőrzésére szolgál.
Approval: https://wolfprojects.atlassian.net/browse/BSD-45

A tulajdonos a szabályzatok előkészítését jóváhagyta. A teljes BSD-6 CI/CD implementáció és a BSD-4 stack-döntés nem része ennek a bootstrapnak.
