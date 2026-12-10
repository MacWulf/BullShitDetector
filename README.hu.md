[English version](README.md)

<img src="docs/images/launcher-icon.png" alt="A BullShitDetector ikonja: nagyító, zöld pipa és kaki emoji" width="104">

# BullShitDetector

[![Android APK letöltése](https://img.shields.io/badge/Android%20APK%20let%C3%B6lt%C3%A9se-207A49?style=for-the-badge&logo=android&logoColor=white)](https://github.com/MacWulf/BullShitDetector/releases/download/v0.1.0-preview.1/BullShitDetector-0.1.0-preview.1.apk)

[Kiadási megjegyzések és SHA-256](https://github.com/MacWulf/BullShitDetector/releases/tag/v0.1.0-preview.1)

**Nézd meg, mi áll a termékígéretek mögött.** A BullShitDetector egy kísérleti androidos alkalmazás. Kiemeli a termékről tett, ellenőrizhető állításokat, és megmutatja, mi támasztja alá őket. Terméknévvel, termékoldal linkjével vagy a csomagolásról készült fotóval indíthatsz ellenőrzést.

| Ellenőrzés | Jelentés állításonként |
| --- | --- |
| <img src="docs/images/scan-hu.png" alt="A BullShitDetector ellenőrzőképernyője" width="275"> | <img src="docs/images/report-hu.png" alt="A BullShitDetector jelentése az ellenőrzött állításokról" width="275"> |

### Így működik

1. **Keresd meg a terméket.** Adj meg egy nevet vagy linket, illetve készíts vagy válassz egy fotót. Ha nem egyértelmű, melyik a termék, válassz a találatok közül. Ha a fotóról nem található a termék, az app magát a képet elemezheti.
2. **Kövesd az ellenőrzést.** A megtalált állítások már ellenőrzés közben megjelennek a főoldalon. Ott marad a legutóbbi futás, a mentett jelentéseket pedig az Előzményekben találod.
3. **Az indoklást is olvasd el.** A ✅ azt jelzi, hogy az állítás a megjelenő formájában alátámasztható. A 💩 azt jelzi, hogy nem igazolt, félrevezető vagy cáfolt. A bizonyíték hiánya önmagában nem jelenti azt, hogy az állítás hamis. Technikai hiba esetén az ellenőrzés befejezetlen maradhat. Az állítás részleteinél találod az indoklást és az elérhető forrásokat.

A felület angolul és magyarul használható. Döntés előtt nézd meg a forrásokat: az app kihagyhat állításokat, félreolvashatja a csomagolást, vagy tévesen értelmezheti a bizonyítékokat. A jelentés nem biztonsági tanúsítvány, és nem helyettesíti a szakértői tanácsot.

### Az androidos előnézet telepítése

- **Feltételek:** Android 10 (API 29) vagy újabb. Az élő ellenőrzéshez internetkapcsolat és a támogatott bejelentkezési módra jogosult OpenAI-fiók kell. Az előnézet nem tartalmaz belépési adatokat, és nem ad fiókhozzáférést.
- **APK:** Töltsd le az aláírt **Plan Preview** APK-t a [GitHub-előzetesből](https://github.com/MacWulf/BullShitDetector/releases/tag/v0.1.0-preview.1). Nyisd meg Androidon, vagy telepítsd az `adb install -r <apk-eleresi-utja>` paranccsal. Az Android engedélyt kérhet az APK-t megnyitó alkalmazás számára. Kizárólag megbízható forrásból telepíts: az előnézet fejlesztői kulccsal van aláírva, nem Play Áruházbeli kiadói kulccsal. A frissítéshez kompatibilis aláírás kell.
- **A változatok különböznek.** A `planPreview` az OpenAI Plan Flow-t használó kísérleti előnézet. A `debug` szintetikus tesztadatokkal működő demó, élő ellenőrzés nélkül. Az alapértelmezett `release` buildben az élő OpenAI-kapcsolat ki van kapcsolva, amíg a build készítője nem állít be jóváhagyott klienst. A telepíthetőség nem igazolja az új bejelentkezést, a hozzáférés visszavonását, az összes Android-eszközzel való kompatibilitást vagy a nyilvános terjeszthetőséget.

### Adatkezelés

A jelentések és az előzmények a készüléken tárolódnak, és az Előzményekből törölhetők. Az élő elemzéshez a projekt nem üzemeltet saját szervert: az előnézet az ellenőrzéshez szükséges bemenetet, például a termék nevét, linkjét vagy fotóját, az OpenAI-nak küldi. A jelentés törlése a készüléken tárolt adatot távolítja el, nem a szolgáltatónak már elküldött adatokat. Lehetőleg ne legyenek a fotókon emberek, dokumentumok vagy egyéb érzékeny adatok.

### Build forrásból

JDK 17, Gradle 8.9 és Android SDK Platform 35 szükséges. A repó gyökérkönyvtárából:

```sh
gradle :app:assemblePlanPreview   # Előnézet saját használatra
gradle :app:assembleDebug         # Szintetikus demó
gradle :core:test                # A magmodul egységtesztjei
```

Az APK az `app/build/outputs/apk/` alatt található. Hibajelentésnél add meg a buildváltozatot, az Android-verziót, a lépéseket, illetve az elvárt és tényleges működést. Hozzáférési tokent, személyes fotót vagy privát fiókadatot ne csatolj.

### Licenc

A projekt saját kódja és egyéb anyagai **személyes, nem kereskedelmi használatra** díjmentesen felhasználhatók [a licenc](LICENSE) feltételei szerint. A külső szoftverekre és szolgáltatásokra saját feltételeik vonatkoznak. A forráskód hozzáférhető, de a licenc nem nyílt forráskódú.