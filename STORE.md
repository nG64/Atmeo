# atmeo im Google Play Store – Vorbereitung

Alles, was für einen Eintrag im Play Store gebraucht wird: Texte, Grafiken, Formular-Antworten und eine Checkliste.
Grafiken liegen in `screenshots/store/` und `screenshots/landing/`.

## Vor dem ersten Hochladen entscheiden

1. **Paket-ID:** Die App heißt intern noch `health.athletedata.app`. Die Paket-ID kann nach dem ersten Upload nie mehr geändert werden,
   und sie sollte nicht wie die Domain eines anderen Unternehmens aussehen. Vorschlag: `app.atmeo` oder `de.<dein-name>.atmeo`.
   Achtung: Eine neue ID ist für Android eine neue App – die jetzt installierte Version müsste einmal deinstalliert werden.
2. **Signatur:** Die Release-APK ist mit dem Debug-Schlüssel signiert. Für Google Play brauchst du einen eigenen **Upload-Schlüssel**
   (Keystore, sicher aufbewahren, nicht ins Repository) und Play App Signing. Updates über GitHub-APKs und über den Store passen danach
   nicht mehr zusammen – man installiert entweder aus dem Store oder von GitHub.
3. **Format:** Google Play möchte ein **App Bundle** (`./gradlew bundleRelease` → `.aab`), keine APK.
4. **Ziel-API:** Die App nutzt `targetSdk = 35`. Google hebt die Mindest-Ziel-API jährlich an – vor dem Upload in der Play Console prüfen.
5. **athletedata fragen:** Die App lebt von der athletedata-Schnittstelle. Vor einer Veröffentlichung kurz mit dem Entwickler klären,
   ob das so in Ordnung ist (Name, Nennung, Nutzung des MCP-Keys durch eine Dritt-App).
6. **Datenschutzerklärung öffentlich machen:** Der Store verlangt eine öffentlich erreichbare URL. Das Repository ist privat –
   `PRIVACY.md` also z. B. als GitHub-Gist, auf einer eigenen Seite oder per GitHub Pages veröffentlichen.
   Darin noch die **Kontakt-E-Mail** ergänzen (Platzhalter in Abschnitt 1). In der App selbst wird der Text direkt angezeigt.

## Store-Eintrag

**App-Name (max. 30 Zeichen):** `atmeo – Athlete Metrics`

**Kurzbeschreibung (max. 80 Zeichen)**
- DE: `Triathlon-Training, Erholung und Schlaf aus all deinen Apps – auf einen Blick.`
- EN: `Triathlon training, recovery and sleep from all your apps – at a glance.`

**Vollständige Beschreibung – Deutsch**

> atmeo bündelt dein Training aus Garmin, WHOOP, Withings, Hevy, Rouvy und weiteren Apps – über dein Konto bei athletedata.health.
>
> **Heute:** Bereitschaft, Schlaf und Form als Kugeln, Empfehlung für den Tag, deine Einheiten, Kalender-Check und Notizen zu Wehwehchen.
> **Plan:** Wochenplan mit Intervall-Grafik, Pendel-Wetter mit Kleidungstipp, Schwimmzeiten, Verpflegung – und Einheiten direkt auf die Uhr senden.
> **Schlaf:** Phasen, Schlafschuld, Bilanz pro Nacht und ein Schlafenszeit-Tipp vor frühen Einheiten.
> **Fortschritt:** Wochen- und Jahresrückblick als Story, Sportarten-Verteilung, Bestwerte für Rad, Laufen und Schwimmen, Kraft, Körper, Trends.
> **Saison:** Trainingsbogen zum Zielrennen, geschätzte Zielzeit, Verpflegungsplan mit Schweißtest und Hitze-Vorbereitung.
>
> Deutsch und Englisch, Widgets, Benachrichtigungen, Erklärungen zu jedem Wert, optionale App-Sperre.
> Kein Tracking, keine Werbung. Voraussetzung: ein Konto bei athletedata.health.
> Keine medizinische Beratung.

**Full description – English**

> atmeo brings together your training from Garmin, WHOOP, Withings, Hevy, Rouvy and more – through your athletedata.health account.
>
> **Today:** readiness, sleep and form as orbs, a recommendation for the day, your sessions, a calendar check and notes on niggles.
> **Plan:** weekly plan with interval graphics, commute weather with a clothing tip, swim times, fueling – and send sessions straight to your watch.
> **Sleep:** stages, sleep debt, nightly balance and a bedtime tip before early sessions.
> **Progress:** weekly and yearly recap as a story, sport split, bests for bike, run and swim, strength, body, trends.
> **Season:** training arc to your goal race, estimated finish time, race fueling plan with sweat test and heat preparation.
>
> German and English, widgets, notifications, explanations for every value, optional app lock.
> No tracking, no ads. Requires an athletedata.health account. Not medical advice.

**Kategorie:** Gesundheit & Fitness · **Tags:** Triathlon, Training, Schlaf

## Grafiken

| Was | Datei | Vorgabe |
|---|---|---|
| App-Symbol | `screenshots/store/icon_512.png` | 512 × 512 PNG |
| Grafik für den Eintrag | `screenshots/store/feature_graphic.png` | 1024 × 500 |
| Screenshots Handy | `screenshots/landing/1_heute.png` … `9_tools.png`, `1_today_en.png` | 2–8 Stück, mit Beispieldaten |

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
**Werbung:** Nein. **App-Zugriff:** Für die Prüfung braucht Google einen Zugang – einen Test-API-Key bei athletedata anfragen
oder die Prüfung mit Hinweis „benötigt athletedata-Konto“ einreichen.

## Ablauf

1. Google-Play-Entwicklerkonto (einmalig 25 USD, Identitätsprüfung).
2. Punkte oben entscheiden (Paket-ID, Upload-Schlüssel, Datenschutz-URL).
3. `./gradlew bundleRelease` mit Upload-Schlüssel → `.aab` hochladen.
4. Für neue private Konten: **geschlossener Test** mit mindestens 12 Testern über 14 Tage, bevor eine öffentliche Freigabe möglich ist.
5. Store-Eintrag, Grafiken und Formulare ausfüllen, zur Prüfung einreichen.
