# Athletedata Android-App

Native Android-App (Kotlin, Jetpack Compose) für den gehosteten
[athletedata MCP-Server](https://github.com/athletedata-health/mcp)
(`https://mcp.athletedata.health/mcp`, Streamable HTTP).

![Heute](screenshots/1_heute.png)

## Installation

1. `dist/Athletedata.apk` aufs Handy laden und öffnen (Installation aus unbekannten Quellen erlauben).
2. Beim ersten Start den MCP-API-Key (`sk_soma_...`) eintragen –
   zu finden unter <https://www.athletedata.health/dashboard/mcp>.

## Funktionen

- **Heute** – athletedata-Readiness & Recovery-Score, Empfehlung, HRV/Ruhepuls gegen die eigene Baseline,
  Schlafschuld, Fitness/Ermüdung/Form (CTL/ATL/TSB), Tageszonen (Puls & Leistung).
- **Schlaf** – 7/14/30 Nächte, Diagramm nach Schlafphasen, Score, HRV, SpO₂, Atmung.
- **Training** – Stunden/Einheiten/Load nach Sportart, Plan-Erfüllung inkl. verpasster Einheiten,
  Wochenumfang, Pulszonen-Verteilung.
- **Tools** – alle Funktionen des Servers auf Deutsch, gruppiert nach Thema oder App (verbundene Apps zuerst),
  mit Suche und Markierung (✎) für Funktionen, die Daten ändern.

Screenshots: `./gradlew testDebugUnitTest` rendert alle Screens mit Beispieldaten nach `app/build/screenshots/`.

Der API-Key liegt nur lokal in den App-Einstellungen (privater App-Speicher, kein Backup).

## Selbst bauen

Voraussetzungen: JDK 17+, Android SDK (Platform 35).

```bash
echo "sdk.dir=/pfad/zum/android-sdk" > local.properties
./gradlew assembleRelease
# -> app/build/outputs/apk/release/app-release.apk
```

Der Release-Build wird mit dem lokalen Debug-Key signiert. Wird auf einem anderen Rechner gebaut,
muss die alte App vor dem Update deinstalliert werden (anderer Signatur-Key).
