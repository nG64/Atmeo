# atmeo im Google Play Store – Vorbereitung

Alles, was für einen Eintrag im Play Store gebraucht wird: Texte, Grafiken, Formular-Antworten und eine Checkliste.
Grafiken liegen in `screenshots/store/` und `screenshots/landing/`.

**Fertiges Paket für die Play Console:** Ordner `play/` – `Anleitung.html` (alle Felder zum Kopieren, Formular-Antworten, Ablauf), `texte/`, Store-Screenshots 1080 × 1920 in `screenshots/de` und `screenshots/en`, `icon_512.png` (mit Alpha), `feature_graphic.png`, `datenschutz.html`. Das `.aab` liegt am GitHub-Release bzw. wird lokal signiert gebaut.

## Stand der Vorbereitung

- ✅ **Paket-ID:** `app.atmeo` (ab Version 3.9.0; der Code-Namespace bleibt `health.athletedata.app`, das sieht niemand).
- ✅ **Upload-Schlüssel:** `atmeo-upload.jks`, Alias `atmeo`, gültig bis 2057, SHA-256 `6E:61:97:F9:7A:6D:87:ED:EA:52:11:EB:58:79:0A:AA:75:70:1C:D7:08:9D:39:3F:A3:C8:83:A5:8E:BC:35:10`.
  Liegt **nicht** im Repository. Sicher aufbewahren (Passwort-Manager) – ohne ihn keine Updates mehr.
- ✅ **Signiert bauen:** `build.gradle.kts` liest `ATMEO_KEYSTORE`, `ATMEO_KEYSTORE_PASSWORD` (optional `ATMEO_KEY_ALIAS`, `ATMEO_KEY_PASSWORD`).
  Der Release-Workflow baut APK und App-Bundle (`.aab`) selbst, sobald die GitHub-Secrets `ATMEO_KEYSTORE_B64` und `ATMEO_KEYSTORE_PASSWORD` gesetzt sind,
  und hängt beide ans Release.
- ⬜ **GitHub-Secrets anlegen:** Repository → Settings → Secrets and variables → Actions → *New repository secret* (zweimal).
- ⬜ **Play App Signing:** Beim ersten Upload in der Play Console „Google verwaltet den App-Signaturschlüssel“ wählen; `atmeo-upload.jks` ist dann der Upload-Schlüssel.
  Hinweis: Aus dem Play Store installierte Versionen sind von Google signiert – sie lassen sich nicht über GitHub-APKs aktualisieren (und umgekehrt).
- ✅ **Ziel-API:** `targetSdk = 36` (Android 16, ab 3.20.1); Google hebt die Mindest-Ziel-API jährlich an.
- ✅ **athletedata gefragt:** Der Betreiber hat bestätigt, dass Apps auf dem MCP mit eigenem Key ausdrücklich erwünscht sind (keine feste Grenze bei normaler Nutzung). Offen: Wie bekommen Freunde/Nutzer ihren eigenen Key – das klären, bevor die App öffentlich wird.
- ✅ **Datenschutzerklärung öffentlich:** https://gist.github.com/nG64/519fffc3e84d0661fadc5ba681c15ac5 (Kontakt atmeosupport@gmail.com; Quelle: `play/datenschutz.md`)

## Store-Eintrag

**App-Name (max. 30 Zeichen):** `atmeo – Athlete Metrics`

**Kurzbeschreibung (max. 80 Zeichen)**
- DE: `Triathlon-Training, Erholung und Schlaf aus all deinen Apps – auf einen Blick.`
- EN: `Triathlon training, recovery and sleep from all your apps – at a glance.`

**Vollständige Beschreibung – Deutsch**

> atmeo bündelt dein Training aus Garmin, WHOOP, Withings, Hevy, Rouvy und weiteren Apps – über dein Konto bei athletedata.health.
>
> **Heute:** Bereitschaft, Schlaf und Form als Kugeln, Empfehlung für den Tag, deine Einheiten, Kalender-Check und Notizen zu Wehwehchen. Fehlt die Nacht noch, sagt atmeo das klar und lädt von selbst nach.
> **Plan:** Wochenplan mit Intervall-Grafik, Pendel-Wetter mit Kleidungstipp, Schwimmzeiten, Verpflegung – und Einheiten direkt auf die Uhr senden. Passt eine harte Einheit heute nicht, schlägt atmeo leichtere Alternativen vor.
> **Ernährung:** Energiebilanz mit geplantem Training, Makros mit Erklärung, Mahlzeiten mit einem Tipp eintragen, Trinken mit typischen Mengen.
> **Schlaf:** Phasen, Schlafschuld, Bilanz pro Nacht und ein Schlafenszeit-Tipp vor frühen Einheiten.
> **Fortschritt:** Wochen- und Jahresrückblick als Story, Sportarten-Verteilung, Bestwerte für Rad, Laufen und Schwimmen, Kraft, Körper, Trends.
> **Saison:** Trainingsbogen zum Zielrennen, geschätzte Zielzeit, Verpflegungsplan mit Schweißtest, Hitze-Vorbereitung, Rennwoche und Rückblick mit Erholungsempfehlung nach dem Rennen.
>
> Deutsch und Englisch, Widgets (Heute, Ernährung, nächste Einheit, Countdown), Benachrichtigungen, Erklärungen zu jedem Wert, optionale App-Sperre.
> Kein Tracking, keine Werbung. Voraussetzung: ein Konto bei athletedata.health.
> Keine medizinische Beratung.

**Full description – English**

> atmeo brings together your training from Garmin, WHOOP, Withings, Hevy, Rouvy and more – through your athletedata.health account.
>
> **Today:** readiness, sleep and form as orbs, a recommendation for the day, your sessions, a calendar check and notes on niggles. If last night hasn't synced yet, atmeo says so and reloads by itself.
> **Plan:** weekly plan with interval graphics, commute weather with a clothing tip, swim times, fueling – and send sessions straight to your watch. If a hard session doesn't fit today, atmeo suggests easier alternatives.
> **Nutrition:** energy balance including planned training, macros explained, one-tap meal logging, drinks with typical amounts.
> **Sleep:** stages, sleep debt, nightly balance and a bedtime tip before early sessions.
> **Progress:** weekly and yearly recap as a story, sport split, bests for bike, run and swim, strength, body, trends.
> **Season:** training arc to your goal race, estimated finish time, race fueling plan with sweat test, heat preparation, race week and a review with recovery advice after the race.
>
> German and English, widgets (today, nutrition, next session, countdown), notifications, explanations for every value, optional app lock.
> No tracking, no ads. Requires an athletedata.health account. Not medical advice.

**Kategorie:** Gesundheit & Fitness · **Tags:** Triathlon, Training, Schlaf

## Grafiken

| Was | Datei | Vorgabe |
|---|---|---|
| App-Symbol | `screenshots/store/icon_512.png` | 512 × 512 PNG |
| Grafik für den Eintrag | `screenshots/store/feature_graphic.png` | 1024 × 500 |
| Screenshots Handy | `play/screenshots/de/01–08.jpg`, `play/screenshots/en/01–08.jpg` | 1080 × 1920 (Play erlaubt höchstens 2:1 – die Roh-Screens mit 1200 × 2598 sind zu schmal) |

## Formulare in der Play Console

**Datensicherheit (Data safety)**
- Werden Daten erhoben? **Ja** – Gesundheits- und Fitnessdaten, Kalenderereignisse, ungefährer Standort über den Wohnort bei athletedata.
- Werden Daten mit Dritten geteilt? **Nein** (athletedata ist der Dienst, den der Nutzer selbst verbindet; Übertragung nur auf Nutzeraktion).
- Verschlüsselung bei der Übertragung: **Ja** (HTTPS).
- Kann der Nutzer die Löschung beantragen? **Ja** – App-Daten durch Deinstallieren; Kontodaten bei athletedata.
- Absturzberichte: nur lokal, optional, Teilen durch den Nutzer selbst.

**Gesundheits-Apps (Health apps declaration):** Fitness/Training, Schlaf, keine medizinischen Funktionen, kein Health Connect.
**Inhaltsbewertung:** Fragebogen ausfüllen – keine Gewalt, keine nutzergenerierten öffentlichen Inhalte → „Jeder“ / PEGI 3.
**Zielgruppe:** ab 18 (Trainingsdaten, Gesundheitswerte).
**Werbung:** Nein. **App-Zugriff:** „Alle oder einige Funktionen sind eingeschränkt“ → Anleitung hinzufügen
(Name `Demo mode`, Nutzername und Passwort leer). Seit 3.23.0 brauchen die Prüfer keinen Key – sie nutzen den Demo-Modus:

```
atmeo shows data from the user's athletedata.health account (API key required).
For review, no account is needed: on the first screen tap
"Try without an account (demo)". The app then runs with built-in
sample data; all screens and features are available. Nothing is sent
to any server in demo mode.
```

## Ablauf

1. Google-Play-Entwicklerkonto (einmalig 25 USD, Identitätsprüfung).
2. Offene Punkte oben erledigen (Secrets, Datenschutz-URL, athletedata).
3. Das `.aab` aus dem GitHub-Release (aktuell `atmeo-3.23.2.aab`; Play App Signing aktivieren, der Upload-Schlüssel bleibt deiner) hochladen.
4. Für neue private Konten: **geschlossener Test** mit mindestens 12 Testern über 14 Tage, bevor eine öffentliche Freigabe möglich ist.
5. Store-Eintrag, Grafiken und Formulare ausfüllen, zur Prüfung einreichen.

## Automatisch zu Google Play hochladen

Der Workflow „Releases veröffentlichen“ lädt das App-Bundle der neuesten Version (`dist/atmeo.aab`) in Google Play hoch, sobald das Secret `PLAY_SERVICE_ACCOUNT_JSON` gesetzt ist. Ziel ist der Track `internal`; ein anderer Track wird über die Repository-Variable `PLAY_TRACK` gesetzt (`alpha` = geschlossener Test, `production`; mehrere mit Komma, z. B. `internal,alpha`). Versionshinweise DE/EN kommen aus `releases/releases.json`. Ist die versionCode schon hochgeladen, wird sie nur in den gewählten Track gesetzt. Solange die App noch nie veröffentlicht wurde, erlaubt Google außerhalb des internen Tests nur Entwürfe: der Workflow legt dann einen Entwurf an, den du in der Play Console einführst.

Einmalig einrichten:
1. Google Cloud Console → Projekt anlegen → „Google Play Android Developer API“ aktivieren.
2. IAM → Dienstkonten → Dienstkonto anlegen → Schlüssel → JSON herunterladen.
3. Play Console → Nutzer und Berechtigungen → Neue Nutzer einladen → E-Mail des Dienstkontos → App atmeo → Rechte „Releases verwalten“ (Test-Tracks, ggf. Produktion).
4. GitHub → Repository → Settings → Secrets and variables → Actions → New repository secret `PLAY_SERVICE_ACCOUNT_JSON` = Inhalt der JSON-Datei.
