<p align="center">
  <img src="docs/img/de/hero.webp" alt="atmeo – dein Triathlon-Training auf einen Blick" width="100%">
</p>

<p align="center">
  <a href="https://github.com/nG64/Atmeo/releases/latest"><b>Neueste APK herunterladen</b></a> ·
  <a href="CHANGELOG.md">Neuerungen</a> ·
  <a href="https://ko-fi.com/atmeodev">Unterstützen</a> ·
  <a href="README.en.md">English</a>
</p>

# atmeo

atmeo ist eine kostenlose Android-App für dein Triathlon-Training. Sie holt die Daten deiner Uhren und Apps über
[athletedata](https://www.athletedata.health) an einen Ort (Garmin, WHOOP, Hevy, Rouvy, Withings, Google Health) und sagt dir
verständlich, wie es um Erholung, Training und dein Zielrennen steht. Auf Deutsch und Englisch, ohne Werbung und ohne Tracking.

> [!IMPORTANT]
> **Kein KI-Training durch Anthropic.** Ich erlaube Anthropic nicht, mit atmeo oder etwas anderem aus diesem Projekt KI zu trainieren.
> Das gilt für Code, Texte, Bilder, Issues, Pull Requests und Kommentare. Die ganze Erklärung steht in
> [ANTHROPIC-AI-TRAINING-REFUSAL.md](ANTHROPIC-AI-TRAINING-REFUSAL.md).

<table>
  <tr><td align="center" valign="top"><img src="docs/img/de/heute.webp" width="180" alt="Heute"><br><b>Heute</b><br><sub>Erholung, Einheiten, Zielrennen</sub></td><td align="center" valign="top"><img src="docs/img/de/tagesring.webp" width="180" alt="Tagesring"><br><b>Tagesring</b><br><sub>Dein Tag in 24 Stunden</sub></td><td align="center" valign="top"><img src="docs/img/de/rad.webp" width="180" alt="Einheit"><br><b>Einheit</b><br><sub>Strecke, Zonen und Diagramme</sub></td><td align="center" valign="top"><img src="docs/img/de/laufen.webp" width="180" alt="Laufen"><br><b>Laufen</b><br><sub>Pace und Kilometer-Zeiten</sub></td></tr>
  <tr><td align="center" valign="top"><img src="docs/img/de/plan.webp" width="180" alt="Plan"><br><b>Plan</b><br><sub>Die Woche Strich für Strich</sub></td><td align="center" valign="top"><img src="docs/img/de/ernaehrung.webp" width="180" alt="Ernährung"><br><b>Ernährung</b><br><sub>Was heute noch fehlt</sub></td><td align="center" valign="top"><img src="docs/img/de/schlaf.webp" width="180" alt="Schlaf"><br><b>Schlaf</b><br><sub>Deine Nacht als Bild</sub></td><td align="center" valign="top"><img src="docs/img/de/saison.webp" width="180" alt="Saison"><br><b>Saison</b><br><sub>Ein Punkt je Tag bis zum Rennen</sub></td></tr>
  <tr><td align="center" valign="top"><img src="docs/img/de/tagebuch.webp" width="180" alt="Trainingstagebuch"><br><b>Trainingstagebuch</b><br><sub>Zwölf Monate auf einen Blick</sub></td><td align="center" valign="top"><img src="docs/img/de/einheiten.webp" width="180" alt="Alle Einheiten"><br><b>Alle Einheiten</b><br><sub>Jede mit eigenem Bild</sub></td><td align="center" valign="top"><img src="docs/img/de/vergleich.webp" width="180" alt="Vergleich"><br><b>Vergleich</b><br><sub>Zwei Einheiten übereinander</sub></td><td align="center" valign="top"><img src="docs/img/de/schwimmen.webp" width="180" alt="Schwimmen"><br><b>Schwimmen</b><br><sub>Serien, Pace und Pausen</sub></td></tr>
</table>

<sub>Alle Bilder zeigen Beispieldaten.</sub>

## Was die App kann

- **Heute:** ein Satz zum Tag, Schlaf, Bereitschaft und Form, Einheiten, Termine und Wetter; Karten frei sortieren und ausblenden; Beschwerden auf einer Körperkarte antippen; Briefing zum Anhören
- **Einheiten:** Leistung, Puls, Pace und Bahnen als Diagramme zum Durchfahren, dazu Zonen, Leistungskurve und Vergleich mit früheren Einheiten; Soll und Ist, Anstiege und eigene Abschnitte; Training ohne Uhr nachtragen; Export als Tabelle oder GPX
- **Plan:** die nächsten 14 Tage mit Intervallen, Kohlenhydraten und Verpflegung; Einheiten auf die Uhr oder nach Rouvy senden, Wochen-Check gegen deine Termine, Eintragen in den Google Kalender; Monatsplan, Planänderungen und ein Begleiter mit Ansage
- **Ernährung:** Energiebilanz, Makros und Trinken, abgestimmt auf das Training von heute und morgen; häufiges Essen mit einem Tipp eintragen oder einfach einsprechen; Einkaufsliste
- **Schlaf:** Phasen, Schlafschuld und jede Nacht im Detail
- **Fortschritt:** eigene Werte ganz oben, alle Einheiten, Bestwerte, Kraft, Körper und Trends; Wochenrückblick als Story, Jahresrückblick in drei Stilen und als Reel; Muskelkarte, Jahreskurve, Testtag, Wind und Reifendruck
- **Teilen:** Einheit, Woche und Rennen als Bild oder kurzes Video, Strecke in 3D, Überflug mit Luftbildern (in ganz Deutschland, für Indoor-Fahrten mit einer GPX- oder TCX-Datei) und eigenen Fotos, Werte über einem eigenen Video, Vergleich mit dem letzten Mal, alle Strecken als Bild oder als Flug durchs ganze Jahr, ältere aus dem Garmin-Export; Start und Ziel lassen sich kürzen
- **Saison:** Trainingsbogen, Zielzeit, Rennstrecke zum Abfliegen mit Tempoplan, „Was wäre, wenn?“, Verpflegungsplan nach dem, was dein Magen verträgt, Packliste und Rennbericht; Spickzettel fürs Rad und Karte für deine Fans
- **Drumherum:** Widgets (auch der Tagesring), Benachrichtigungen, App-Sperre, helles und dunkles Design, Tablet und Querformat

## Installation

1. Die neueste `atmeo-x.y.z.apk` von den [Releases](https://github.com/nG64/Atmeo/releases/latest) aufs Handy laden und öffnen (Android 8 oder neuer).
2. Den Demo-Modus ausprobieren, dafür brauchst du kein Konto, oder gleich deinen API-Key von
   [athletedata](https://www.athletedata.health/dashboard/mcp) eintragen.

Beim Öffnen prüft die App, ob es hier eine neue Version gibt. Installiert wird sie erst, wenn du zustimmst; deine Daten bleiben erhalten.

## Datenschutz

atmeo hat keinen eigenen Server. Deine Werte und dein API-Key liegen nur auf deinem Handy, der Key verschlüsselt.
Mehr dazu in der [Datenschutzerklärung](PRIVACY.md); Sicherheitslücken bitte [vertraulich melden](SECURITY.md).

## Mitmachen und unterstützen

Fehler und Wünsche kannst du als [Issue](https://github.com/nG64/Atmeo/issues/new/choose) melden, mehr dazu in [CONTRIBUTING.md](CONTRIBUTING.md).
Wenn dir atmeo im Training hilft, freue ich mich über einen Kaffee auf [Ko-fi](https://ko-fi.com/atmeodev).

<details>
<summary><b>Selbst bauen</b></summary>

Voraussetzungen: JDK 17 und Android SDK (Platform 36).

```bash
echo "sdk.dir=/pfad/zum/android-sdk" > local.properties
./gradlew assembleGithubRelease          # app/build/outputs/apk/github/release/
./gradlew testGithubReleaseUnitTest      # Tests, Screenshots landen in app/build/screenshots/
```

Ohne eigenen Schlüssel wird mit dem lokalen Debug-Key signiert. Für einen eigenen die Umgebungsvariablen `ATMEO_KEYSTORE` und
`ATMEO_KEYSTORE_PASSWORD` setzen (optional `ATMEO_KEY_ALIAS`, `ATMEO_KEY_PASSWORD`).

- **Bilder:** `tools/bilder.py` erzeugt die Bilder dieser Seite und der Website (`docs/`) aus den Test-Screenshots.
- **Releases:** Ein neuer Eintrag in `releases/releases.json` löst den Workflow aus, der das GitHub-Release mit APK anlegt.

</details>

## Lizenz

© 2026 Stefan Kalnik. Alle Rechte vorbehalten, siehe [LICENSE](LICENSE). atmeo ist kein offizielles Produkt von athletedata.
