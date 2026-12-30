# Projektkarte

Wo finde ich was? Alle 268 Kotlin-Dateien der App, nach Themen sortiert. Die Rechnungen liegen in
[`app`](app/src/main/java/health/athletedata/app/), die Oberfläche in [`app/ui`](app/src/main/java/health/athletedata/app/ui).

Grundlage ist eine Karte des Quellcodes, erzeugt mit [graphify](https://github.com/Graphify-Labs/graphify). Einteilung und
Beschreibungen sind von Hand gemacht. Kommt eine Datei dazu, gehört sie hier in die passende Tabelle.

## Der Weg der Daten

```mermaid
flowchart TD
  S[athletedata-Server] --> M[McpClient<br/>holt die Antworten]
  D[Demo<br/>erfundene Daten] --> V
  M --> W[Whole<br/>holt Gekürztes nach]
  W --> V[AppViewModel<br/>Stand aller Seiten]
  V <--> C[(Storage<br/>Zwischenspeicher)]
  R[Rechnungen<br/>z. B. Season, Nutrition, RouteBook] --> V
  V --> U[Seiten in app/ui]
  U --> T[Teilen und Filme]
  C --> N[Widgets]
  W --> B[Mitteilungen]
```

## Bereiche

| Bereich | Inhalt | Dateien | Größe |
| --- | --- | ---: | ---: |
| [Start und Rahmen](#start-und-rahmen) | Was beim Öffnen passiert und alle Seiten zusammenhält | 19 | 312 KB |
| [Daten von athletedata](#daten-von-athletedata) | Verbindung zum Server, Vollständigkeit und Demo | 12 | 141 KB |
| [Heute](#heute) | Der erste Reiter | 21 | 226 KB |
| [Plan und Kalender](#plan-und-kalender) | Der Reiter „Plan“ und alles rund um geplante Einheiten | 20 | 170 KB |
| [Einheiten](#einheiten) | Liste, Detailseite, Vergleich | 32 | 353 KB |
| [Strecken](#strecken) | GPS, Anstiege, Wind und eigene Dateien | 20 | 178 KB |
| [Saison und Rennen](#saison-und-rennen) | Vom Aufbau bis zum Rennbericht | 25 | 249 KB |
| [Fortschritt](#fortschritt) | Der Reiter „Fortschritt“ und die Auswertungen | 27 | 317 KB |
| [Rückblicke](#rückblicke) | Woche, Monat und Jahr | 8 | 201 KB |
| [Teilen und Filme](#teilen-und-filme) | Bilder und Videos zum Verschicken | 30 | 538 KB |
| [Ernährung](#ernährung) | Der Reiter „Ernährung“ | 13 | 133 KB |
| [Schlaf und Körper](#schlaf-und-körper) | Der Reiter „Schlaf“ und das Befinden | 17 | 152 KB |
| [Mitteilungen und Widgets](#mitteilungen-und-widgets) | Was außerhalb der App erscheint | 11 | 105 KB |
| [Einstellungen und Daten](#einstellungen-und-daten) | Anpassen, sichern, melden | 7 | 93 KB |
| [Gemeinsame Bausteine](#gemeinsame-bausteine) | Was fast jede Seite benutzt | 6 | 152 KB |

## Start und Rahmen

Was beim Öffnen passiert und alle Seiten zusammenhält.

| Datei | Aufgabe |
| --- | --- |
| [MainActivity](app/src/main/java/health/athletedata/app/MainActivity.kt) | Einstieg der App, Reiter unten, Wechsel zwischen den Seiten |
| [AppViewModel](app/src/main/java/health/athletedata/app/AppViewModel.kt) | Zentrale: lädt alle Daten und hält den Stand jeder Seite |
| [Storage](app/src/main/java/health/athletedata/app/Storage.kt) | Zwischenspeicher für Antworten und die Einstellungen der App |
| [I18n](app/src/main/java/health/athletedata/app/I18n.kt) | Deutsch und Englisch, `t("…", "…")` |
| [AppLock](app/src/main/java/health/athletedata/app/AppLock.kt) | App-Sperre per Fingerabdruck |
| [AppUpdates](app/src/main/java/health/athletedata/app/AppUpdates.kt) | Update suchen, laden und starten |
| [GithubRelease](app/src/main/java/health/athletedata/app/GithubRelease.kt) | Neueste Version auf GitHub lesen |
| [WhatsNew](app/src/main/java/health/athletedata/app/WhatsNew.kt) | Karte „Was ist neu“ nach einem Update |
| [CrashLog](app/src/main/java/health/athletedata/app/CrashLog.kt) | Absturzbericht, nur auf Wunsch und nur auf dem Handy |
| [Shortcuts](app/src/main/java/health/athletedata/app/Shortcuts.kt) | Abkürzungen am App-Symbol |
| [AppInfo](app/src/main/java/health/athletedata/app/AppInfo.kt) | Rechtliche Angaben |
| [Json](app/src/main/java/health/athletedata/app/Json.kt) | Kleine Helfer zum Lesen von JSON |
| [Onboarding](app/src/main/java/health/athletedata/app/Onboarding.kt) | Hilfen für die Einrichtung |

| Oberfläche | Aufgabe |
| --- | --- |
| [Chrome](app/src/main/java/health/athletedata/app/ui/Chrome.kt) | Kopfzeile und Leiste |
| [OnboardingScreen](app/src/main/java/health/athletedata/app/ui/OnboardingScreen.kt) | Einrichtung beim ersten Start |
| [Tour](app/src/main/java/health/athletedata/app/ui/Tour.kt) | Rundgang durch die App |
| [UpdateBanner](app/src/main/java/health/athletedata/app/ui/UpdateBanner.kt) | Hinweis auf ein Update |
| [CrashPrompt](app/src/main/java/health/athletedata/app/ui/CrashPrompt.kt) | Nachfrage nach einem Absturz |
| [ExtraPages](app/src/main/java/health/athletedata/app/ui/ExtraPages.kt) | Zugang zu den zusätzlichen Seiten |

## Daten von athletedata

Verbindung zum Server, Vollständigkeit und Demo.

| Datei | Aufgabe |
| --- | --- |
| [McpClient](app/src/main/java/health/athletedata/app/McpClient.kt) | Verbindung zum athletedata-Server |
| [ApiKey](app/src/main/java/health/athletedata/app/ApiKey.kt) | Verschlüsselter API-Key |
| [Whole](app/src/main/java/health/athletedata/app/Whole.kt) | Holt gekürzte Antworten vollständig nach |
| [GarminRow](app/src/main/java/health/athletedata/app/GarminRow.kt) | Eine Zeile aus der Garmin-Liste, auch in Kurzform |
| [DataCheck](app/src/main/java/health/athletedata/app/DataCheck.kt) | Liefern alle Quellen noch? |
| [Demo](app/src/main/java/health/athletedata/app/Demo.kt) | Demo-Modus mit erfundenen Daten |
| [DemoEnglish](app/src/main/java/health/athletedata/app/DemoEnglish.kt) | Demo auf Englisch |
| [ToolCatalog](app/src/main/java/health/athletedata/app/ToolCatalog.kt) | Funktionen des Servers nach Themen |
| [ToolTexts](app/src/main/java/health/athletedata/app/ToolTexts.kt) | Texte zu den Funktionen |

| Oberfläche | Aufgabe |
| --- | --- |
| [DataCheckUi](app/src/main/java/health/athletedata/app/ui/DataCheckUi.kt) | Hinweis, wenn eine Quelle schweigt |
| [DemoBar](app/src/main/java/health/athletedata/app/ui/DemoBar.kt) | Hinweis im Demo-Modus |
| [ToolsScreen](app/src/main/java/health/athletedata/app/ui/ToolsScreen.kt) | Seite mit allen Funktionen |

## Heute

Der erste Reiter.

| Datei | Aufgabe |
| --- | --- |
| [Today](app/src/main/java/health/athletedata/app/Today.kt) | Rechenhilfen für „Heute“ |
| [TodayLayout](app/src/main/java/health/athletedata/app/TodayLayout.kt) | Eigene Reihenfolge der Karten |
| [Greeting](app/src/main/java/health/athletedata/app/Greeting.kt) | Begrüßung mit Satz zum Tag |
| [MorningData](app/src/main/java/health/athletedata/app/MorningData.kt) | Sind die Daten der Nacht schon da? |
| [Briefing](app/src/main/java/health/athletedata/app/Briefing.kt) | Der Morgen zum Anhören |
| [Speaker](app/src/main/java/health/athletedata/app/Speaker.kt) | Liest Sätze vor |
| [DayRing](app/src/main/java/health/athletedata/app/DayRing.kt) | Der Tag als Ring |
| [RingDays](app/src/main/java/health/athletedata/app/RingDays.kt) | Vergangene Tage im Ring |
| [RingArt](app/src/main/java/health/athletedata/app/RingArt.kt) | Ring als einfache Zeichnung |
| [DayCheck](app/src/main/java/health/athletedata/app/DayCheck.kt) | Termine und freie Zeitfenster |
| [Weather](app/src/main/java/health/athletedata/app/Weather.kt) | Pendelwetter und Frühwarnung |
| [Milestones](app/src/main/java/health/athletedata/app/Milestones.kt) | Kleine Erfolge |
| [Finder](app/src/main/java/health/athletedata/app/Finder.kt) | Suche über alles |
| [Inbox](app/src/main/java/health/athletedata/app/Inbox.kt) | Mitteilungen zum Nachlesen |

| Oberfläche | Aufgabe |
| --- | --- |
| [TodayScreen](app/src/main/java/health/athletedata/app/ui/TodayScreen.kt) | Seite „Heute“ |
| [TodayLayoutScreen](app/src/main/java/health/athletedata/app/ui/TodayLayoutScreen.kt) | Karten anordnen |
| [DayRingCard](app/src/main/java/health/athletedata/app/ui/DayRingCard.kt) | Tagesring |
| [Delight](app/src/main/java/health/athletedata/app/ui/Delight.kt) | Begrüßung und Erfolge |
| [CommuteCard](app/src/main/java/health/athletedata/app/ui/CommuteCard.kt) | Pendelwetter |
| [SearchScreen](app/src/main/java/health/athletedata/app/ui/SearchScreen.kt) | Suche |
| [InboxScreen](app/src/main/java/health/athletedata/app/ui/InboxScreen.kt) | Glocke und Mitteilungen |

## Plan und Kalender

Der Reiter „Plan“ und alles rund um geplante Einheiten.

| Datei | Aufgabe |
| --- | --- |
| [Workout](app/src/main/java/health/athletedata/app/Workout.kt) | Geplante Einheiten als Grafik und Schritte |
| [MonthPlan](app/src/main/java/health/athletedata/app/MonthPlan.kt) | Monatsansicht |
| [PlanDiff](app/src/main/java/health/athletedata/app/PlanDiff.kt) | Was sich am Plan geändert hat |
| [SessionSwap](app/src/main/java/health/athletedata/app/SessionSwap.kt) | Einheit gegen eine leichtere tauschen |
| [WeekCheck](app/src/main/java/health/athletedata/app/WeekCheck.kt) | Passt die Woche zwischen die Termine? |
| [CalendarPlan](app/src/main/java/health/athletedata/app/CalendarPlan.kt) | Einheiten im Google Kalender |
| [WatchPush](app/src/main/java/health/athletedata/app/WatchPush.kt) | Einheit auf die Uhr schicken |
| [Rouvy](app/src/main/java/health/athletedata/app/Rouvy.kt) | Radeinheiten als Rouvy-Datei |
| [RouvyKit](app/src/main/java/health/athletedata/app/RouvyKit.kt) | Rouvy-Automatik über Intervals.icu |
| [CompanionLogic](app/src/main/java/health/athletedata/app/CompanionLogic.kt) | Begleiter durch die Einheit |
| [Pool](app/src/main/java/health/athletedata/app/Pool.kt) | Schwimmzeiten im Bad |
| [TrainingKit](app/src/main/java/health/athletedata/app/TrainingKit.kt) | Abläufe für Begleiter, Nachtragen, Monatsplan |

| Oberfläche | Aufgabe |
| --- | --- |
| [PlanScreen](app/src/main/java/health/athletedata/app/ui/PlanScreen.kt) | Seite „Plan“ |
| [MonthPlanScreen](app/src/main/java/health/athletedata/app/ui/MonthPlanScreen.kt) | Monatsplan |
| [PlanChangesScreen](app/src/main/java/health/athletedata/app/ui/PlanChangesScreen.kt) | Planänderungen |
| [SwapCard](app/src/main/java/health/athletedata/app/ui/SwapCard.kt) | Einheit tauschen |
| [WeekCheckScreen](app/src/main/java/health/athletedata/app/ui/WeekCheckScreen.kt) | Wochen-Check |
| [RouvyScreen](app/src/main/java/health/athletedata/app/ui/RouvyScreen.kt) | Radeinheiten nach Rouvy |
| [CompanionScreen](app/src/main/java/health/athletedata/app/ui/CompanionScreen.kt) | Trainings-Begleiter |
| [TrainingPages](app/src/main/java/health/athletedata/app/ui/TrainingPages.kt) | Verteilt die Seiten dieses Bereichs |

## Einheiten

Liste, Detailseite, Vergleich.

| Datei | Aufgabe |
| --- | --- |
| [AllSessions](app/src/main/java/health/athletedata/app/AllSessions.kt) | Alle Einheiten mit Filter und Suche |
| [RideStream](app/src/main/java/health/athletedata/app/RideStream.kt) | Verlauf einer Einheit |
| [Intervals](app/src/main/java/health/athletedata/app/Intervals.kt) | Intervalle gegen den Plan |
| [LapReps](app/src/main/java/health/athletedata/app/LapReps.kt) | Wiederholungen aus den Runden der Uhr |
| [PlanCompare](app/src/main/java/health/athletedata/app/PlanCompare.kt) | Soll und Ist im Verlauf |
| [SessionCompare](app/src/main/java/health/athletedata/app/SessionCompare.kt) | Zwei Einheiten übereinander |
| [SameRoute](app/src/main/java/health/athletedata/app/SameRoute.kt) | Gleiche Runde vor einem Jahr |
| [SessionWeather](app/src/main/java/health/athletedata/app/SessionWeather.kt) | Wetter während der Einheit |
| [Bricks](app/src/main/java/health/athletedata/app/Bricks.kt) | Koppeltage erkennen |
| [Hidden](app/src/main/java/health/athletedata/app/Hidden.kt) | Ausgeblendete Einheiten |
| [Starred](app/src/main/java/health/athletedata/app/Starred.kt) | Gemerkte Einheiten |
| [LogSession](app/src/main/java/health/athletedata/app/LogSession.kt) | Einheit nachtragen |
| [OneLine](app/src/main/java/health/athletedata/app/OneLine.kt) | Eine Einheit in einem Satz |
| [MiniArt](app/src/main/java/health/athletedata/app/MiniArt.kt) | Kleines Bild für die Liste |
| [Diary](app/src/main/java/health/athletedata/app/Diary.kt) | Trainingstagebuch |
| [RunZones](app/src/main/java/health/athletedata/app/RunZones.kt) | Pulszonen fürs Laufen |
| [TyrePressure](app/src/main/java/health/athletedata/app/TyrePressure.kt) | Reifendruck |
| [Gear](app/src/main/java/health/athletedata/app/Gear.kt) | Schuhe, Kette und Rad |

| Oberfläche | Aufgabe |
| --- | --- |
| [AllSessionsScreen](app/src/main/java/health/athletedata/app/ui/AllSessionsScreen.kt) | Alle Einheiten |
| [ActivityScreen](app/src/main/java/health/athletedata/app/ui/ActivityScreen.kt) | Detailseite |
| [RideDetail](app/src/main/java/health/athletedata/app/ui/RideDetail.kt) | Detailseite Rad |
| [RunSwimDetail](app/src/main/java/health/athletedata/app/ui/RunSwimDetail.kt) | Detailseite Laufen und Schwimmen |
| [CompareScreen](app/src/main/java/health/athletedata/app/ui/CompareScreen.kt) | Einheiten vergleichen |
| [PlanCompareScreen](app/src/main/java/health/athletedata/app/ui/PlanCompareScreen.kt) | Soll und Ist |
| [SportSessionsScreen](app/src/main/java/health/athletedata/app/ui/SportSessionsScreen.kt) | Einheiten einer Sportart |
| [StarredScreen](app/src/main/java/health/athletedata/app/ui/StarredScreen.kt) | Gemerkte Einheiten |
| [LogSessionScreen](app/src/main/java/health/athletedata/app/ui/LogSessionScreen.kt) | Einheit nachtragen |
| [DiaryScreen](app/src/main/java/health/athletedata/app/ui/DiaryScreen.kt) | Trainingstagebuch |
| [MiniPicture](app/src/main/java/health/athletedata/app/ui/MiniPicture.kt) | Kleines Bild in der Liste |
| [SessionNav](app/src/main/java/health/athletedata/app/ui/SessionNav.kt) | Sprungleiste und Wischen |
| [TyreScreen](app/src/main/java/health/athletedata/app/ui/TyreScreen.kt) | Reifendruck |
| [GearScreen](app/src/main/java/health/athletedata/app/ui/GearScreen.kt) | Material |

## Strecken

GPS, Anstiege, Wind und eigene Dateien.

| Datei | Aufgabe |
| --- | --- |
| [RouteShape](app/src/main/java/health/athletedata/app/RouteShape.kt) | Verlauf einer Strecke |
| [RouteBook](app/src/main/java/health/athletedata/app/RouteBook.kt) | Alle Strecken eines Zeitraums |
| [RouteLog](app/src/main/java/health/athletedata/app/RouteLog.kt) | Bestzeiten je Runde |
| [OwnRoute](app/src/main/java/health/athletedata/app/OwnRoute.kt) | Strecke aus GPX oder TCX |
| [Tracks](app/src/main/java/health/athletedata/app/Tracks.kt) | Strecken aus dem Garmin-Export |
| [Fit](app/src/main/java/health/athletedata/app/Fit.kt) | Liest Garmins FIT-Dateien |
| [Climbs](app/src/main/java/health/athletedata/app/Climbs.kt) | Anstiege |
| [Segments](app/src/main/java/health/athletedata/app/Segments.kt) | Eigene Abschnitte |
| [WindLoop](app/src/main/java/health/athletedata/app/WindLoop.kt) | Wind auf der Runde |
| [Places](app/src/main/java/health/athletedata/app/Places.kt) | Ortsnamen für den Überflug |
| [MapTiles](app/src/main/java/health/athletedata/app/MapTiles.kt) | Kartenhintergrund |
| [RideKit](app/src/main/java/health/athletedata/app/RideKit.kt) | Abläufe für Anstiege, Abschnitte, Wind |

| Oberfläche | Aufgabe |
| --- | --- |
| [RouteHero](app/src/main/java/health/athletedata/app/ui/RouteHero.kt) | Strecke zum Anfassen |
| [RoutesPictureScreen](app/src/main/java/health/athletedata/app/ui/RoutesPictureScreen.kt) | Alle Strecken |
| [OwnRouteUi](app/src/main/java/health/athletedata/app/ui/OwnRouteUi.kt) | Eigene Strecke wählen |
| [TracksUi](app/src/main/java/health/athletedata/app/ui/TracksUi.kt) | Garmin-Export einlesen |
| [ClimbsScreen](app/src/main/java/health/athletedata/app/ui/ClimbsScreen.kt) | Anstiege |
| [SegmentsScreen](app/src/main/java/health/athletedata/app/ui/SegmentsScreen.kt) | Abschnitte |
| [WindScreen](app/src/main/java/health/athletedata/app/ui/WindScreen.kt) | Wind |
| [RidePages](app/src/main/java/health/athletedata/app/ui/RidePages.kt) | Verteilt die Seiten dieses Bereichs |

## Saison und Rennen

Vom Aufbau bis zum Rennbericht.

| Datei | Aufgabe |
| --- | --- |
| [Season](app/src/main/java/health/athletedata/app/Season.kt) | Trainingsphasen bis zum Renntag |
| [SeasonHistory](app/src/main/java/health/athletedata/app/SeasonHistory.kt) | Verlauf der Zielzeit |
| [TriEstimate](app/src/main/java/health/athletedata/app/TriEstimate.kt) | Geschätzte Zielzeit |
| [RaceDistances](app/src/main/java/health/athletedata/app/RaceDistances.kt) | Streckenlängen |
| [RaceWeek](app/src/main/java/health/athletedata/app/RaceWeek.kt) | Rennwoche mit Packliste |
| [RaceFuel](app/src/main/java/health/athletedata/app/RaceFuel.kt) | Verpflegungsplan fürs Rennen |
| [RaceReport](app/src/main/java/health/athletedata/app/RaceReport.kt) | Rennbericht und Erholung |
| [RaceKit](app/src/main/java/health/athletedata/app/RaceKit.kt) | Abläufe für Spickzettel, Fans, Vorbereitung |
| [Course](app/src/main/java/health/athletedata/app/Course.kt) | Rennstrecke und Tempoplan |
| [CheatSheet](app/src/main/java/health/athletedata/app/CheatSheet.kt) | Spickzettel |
| [FanCard](app/src/main/java/health/athletedata/app/FanCard.kt) | Karte für die Fans |
| [PrepCompare](app/src/main/java/health/athletedata/app/PrepCompare.kt) | Vorbereitung im Vergleich |
| [FormCurve](app/src/main/java/health/athletedata/app/FormCurve.kt) | Fitness und Form bis zum Rennen |
| [HeatPrep](app/src/main/java/health/athletedata/app/HeatPrep.kt) | Vorbereitung auf Hitze |

| Oberfläche | Aufgabe |
| --- | --- |
| [SeasonScreen](app/src/main/java/health/athletedata/app/ui/SeasonScreen.kt) | Seite „Saison“ |
| [AllRacesCard](app/src/main/java/health/athletedata/app/ui/AllRacesCard.kt) | Alle Rennen |
| [RaceCards](app/src/main/java/health/athletedata/app/ui/RaceCards.kt) | Rennbericht |
| [RaceFuelCard](app/src/main/java/health/athletedata/app/ui/RaceFuelCard.kt) | Verpflegung im Rennen |
| [RacePages](app/src/main/java/health/athletedata/app/ui/RacePages.kt) | Verteilt die Seiten dieses Bereichs |
| [CourseScreen](app/src/main/java/health/athletedata/app/ui/CourseScreen.kt) | Rennstrecke |
| [CheatSheetScreen](app/src/main/java/health/athletedata/app/ui/CheatSheetScreen.kt) | Spickzettel |
| [FanScreen](app/src/main/java/health/athletedata/app/ui/FanScreen.kt) | Für deine Fans |
| [PrepCompareScreen](app/src/main/java/health/athletedata/app/ui/PrepCompareScreen.kt) | Vorbereitung im Vergleich |
| [FormCurveCard](app/src/main/java/health/athletedata/app/ui/FormCurveCard.kt) | Formkurve |
| [HeatCard](app/src/main/java/health/athletedata/app/ui/HeatCard.kt) | Hitze |

## Fortschritt

Der Reiter „Fortschritt“ und die Auswertungen.

| Datei | Aufgabe |
| --- | --- |
| [Progress](app/src/main/java/health/athletedata/app/Progress.kt) | Rechnungen für den Reiter |
| [Analysis](app/src/main/java/health/athletedata/app/Analysis.kt) | Intensität, Belastung, Effizienz |
| [Pins](app/src/main/java/health/athletedata/app/Pins.kt) | Deine Werte |
| [OwnGoals](app/src/main/java/health/athletedata/app/OwnGoals.kt) | Eigene Ziele |
| [SportSplit](app/src/main/java/health/athletedata/app/SportSplit.kt) | Verteilung der Sportarten |
| [KeySessions](app/src/main/java/health/athletedata/app/KeySessions.kt) | Schlüsseleinheiten |
| [SwimBests](app/src/main/java/health/athletedata/app/SwimBests.kt) | Bestzeiten im Schwimmen |
| [TestDay](app/src/main/java/health/athletedata/app/TestDay.kt) | Testtag für Schwellenwerte |
| [YearCurve](app/src/main/java/health/athletedata/app/YearCurve.kt) | Jahr gegen Jahr |
| [WhenTrain](app/src/main/java/health/athletedata/app/WhenTrain.kt) | Wochentage und Uhrzeiten |
| [Patterns](app/src/main/java/health/athletedata/app/Patterns.kt) | Was dir guttut |
| [Insights](app/src/main/java/health/athletedata/app/Insights.kt) | Zusammenhänge aus Tageswerten |
| [Units](app/src/main/java/health/athletedata/app/Units.kt) | Entfernungen anzeigen |

| Oberfläche | Aufgabe |
| --- | --- |
| [ProgressScreen](app/src/main/java/health/athletedata/app/ui/ProgressScreen.kt) | Seite „Fortschritt“ |
| [TrainingScreen](app/src/main/java/health/athletedata/app/ui/TrainingScreen.kt) | Unterseite „Übersicht“ |
| [AnalysisCards](app/src/main/java/health/athletedata/app/ui/AnalysisCards.kt) | Auswertungskarten |
| [BestsContent](app/src/main/java/health/athletedata/app/ui/BestsContent.kt) | Bestwerte |
| [PinsCard](app/src/main/java/health/athletedata/app/ui/PinsCard.kt) | Deine Werte |
| [GoalsCard](app/src/main/java/health/athletedata/app/ui/GoalsCard.kt) | Ziele |
| [PatternCards](app/src/main/java/health/athletedata/app/ui/PatternCards.kt) | Muster |
| [KeySessionsScreen](app/src/main/java/health/athletedata/app/ui/KeySessionsScreen.kt) | Schlüsseleinheiten |
| [TestDayScreen](app/src/main/java/health/athletedata/app/ui/TestDayScreen.kt) | Testtag |
| [MetricScreen](app/src/main/java/health/athletedata/app/ui/MetricScreen.kt) | Ein Wert im Detail |
| [YearCurveScreen](app/src/main/java/health/athletedata/app/ui/YearCurveScreen.kt) | Jahreskurve |
| [WhenTrainScreen](app/src/main/java/health/athletedata/app/ui/WhenTrainScreen.kt) | Trainingszeiten |
| [Coaching](app/src/main/java/health/athletedata/app/ui/Coaching.kt) | Rennwoche, Verpflegung, Intervalle und Vorjahr als Karten |
| [Extras](app/src/main/java/health/athletedata/app/ui/Extras.kt) | Schwimmzeiten, Prognose, Trends und Zielzeit als Karten |

## Rückblicke

Woche, Monat und Jahr.

| Datei | Aufgabe |
| --- | --- |
| [WeekRecap](app/src/main/java/health/athletedata/app/WeekRecap.kt) | Wochenrückblick |
| [WeekStory](app/src/main/java/health/athletedata/app/WeekStory.kt) | Seiten der Story, auch für den Monat |
| [MonthReport](app/src/main/java/health/athletedata/app/MonthReport.kt) | Monatsbericht als PDF |
| [YearRecap](app/src/main/java/health/athletedata/app/YearRecap.kt) | Jahresrückblick |
| [YearReel](app/src/main/java/health/athletedata/app/YearReel.kt) | Jahresrückblick als Reel in drei Stilen |
| [YearFilm](app/src/main/java/health/athletedata/app/YearFilm.kt) | Jahresfilm durch die eigenen Strecken |

| Oberfläche | Aufgabe |
| --- | --- |
| [RecapUi](app/src/main/java/health/athletedata/app/ui/RecapUi.kt) | Story und Archiv |
| [YearReelUi](app/src/main/java/health/athletedata/app/ui/YearReelUi.kt) | Jahresrückblick und Reel |

## Teilen und Filme

Bilder und Videos zum Verschicken.

| Datei | Aufgabe |
| --- | --- |
| [Share](app/src/main/java/health/athletedata/app/Share.kt) | Inhalt einer Karte |
| [ShareStudio](app/src/main/java/health/athletedata/app/ShareStudio.kt) | Formate und gemerkte Auswahl |
| [ShareReport](app/src/main/java/health/athletedata/app/ShareReport.kt) | Karte im Bericht-Stil |
| [SharePoster](app/src/main/java/health/athletedata/app/SharePoster.kt) | Karte als Poster |
| [PosterCards](app/src/main/java/health/athletedata/app/PosterCards.kt) | Weitere Poster, etwa „Alle Strecken“ und 3D |
| [SeriesCards](app/src/main/java/health/athletedata/app/SeriesCards.kt) | Bilderreihe zum Wischen |
| [ShareSets](app/src/main/java/health/athletedata/app/ShareSets.kt) | Inhalt für Karten mit mehreren Einheiten |
| [ShareTips](app/src/main/java/health/athletedata/app/ShareTips.kt) | Drei Vorschläge beim Teilen |
| [MyLook](app/src/main/java/health/athletedata/app/MyLook.kt) | Eigene Farbe und eigener Name |
| [Ramps](app/src/main/java/health/athletedata/app/Ramps.kt) | Farben je Sportart |
| [Relief](app/src/main/java/health/athletedata/app/Relief.kt) | Strecke im Raum |
| [SwimWave](app/src/main/java/health/athletedata/app/SwimWave.kt) | Bahnen als Welle |
| [DuelCard](app/src/main/java/health/athletedata/app/DuelCard.kt) | Duell zweier Einheiten |
| [RaceFilm](app/src/main/java/health/athletedata/app/RaceFilm.kt) | Rennen als Film |
| [Gallery](app/src/main/java/health/athletedata/app/Gallery.kt) | Alles Teilbare an einem Ort |
| [Play](app/src/main/java/health/athletedata/app/Play.kt) | Stand beim Abspielen einer Karte |
| [VideoMaker](app/src/main/java/health/athletedata/app/VideoMaker.kt) | Erstellt das Video |
| [VideoClip](app/src/main/java/health/athletedata/app/VideoClip.kt) | Eigenes Video als Hintergrund |
| [FilmJob](app/src/main/java/health/athletedata/app/FilmJob.kt) | Erstellt Filme im Hintergrund |
| [Flight](app/src/main/java/health/athletedata/app/Flight.kt) | Kamera und Rechnung für den Überflug |
| [FlightCard](app/src/main/java/health/athletedata/app/FlightCard.kt) | Überflug als Film und Bild |
| [FlightGl](app/src/main/java/health/athletedata/app/FlightGl.kt) | Zeichnet das Gelände |
| [FlightHead](app/src/main/java/health/athletedata/app/FlightHead.kt) | Werte über dem Überflug |
| [FlightMarks](app/src/main/java/health/athletedata/app/FlightMarks.kt) | Tempo und Höhepunkte im Überflug |
| [FlightTiles](app/src/main/java/health/athletedata/app/FlightTiles.kt) | Luftbilder und Höhen laden |
| [AirState](app/src/main/java/health/athletedata/app/AirState.kt) | Luftbild-Dienste der Bundesländer |

| Oberfläche | Aufgabe |
| --- | --- |
| [ShareStudioUi](app/src/main/java/health/athletedata/app/ui/ShareStudioUi.kt) | Teilen-Studio |
| [FilmDialog](app/src/main/java/health/athletedata/app/ui/FilmDialog.kt) | Fortschritt beim Video |
| [GalleryScreen](app/src/main/java/health/athletedata/app/ui/GalleryScreen.kt) | Galerie |
| [VersusShare](app/src/main/java/health/athletedata/app/ui/VersusShare.kt) | Vergleich teilen |

## Ernährung

Der Reiter „Ernährung“.

| Datei | Aufgabe |
| --- | --- |
| [Nutrition](app/src/main/java/health/athletedata/app/Nutrition.kt) | Verbrauch, Bedarf und Mahlzeiten |
| [Hydration](app/src/main/java/health/athletedata/app/Hydration.kt) | Trinken |
| [Fueling](app/src/main/java/health/athletedata/app/Fueling.kt) | Richtwerte für lange Einheiten |
| [TrainingFuel](app/src/main/java/health/athletedata/app/TrainingFuel.kt) | Verpflegung während der Einheit |
| [Frequent](app/src/main/java/health/athletedata/app/Frequent.kt) | Oft gegessene Mahlzeiten |
| [Gut](app/src/main/java/health/athletedata/app/Gut.kt) | Was der Magen verträgt |
| [Shopping](app/src/main/java/health/athletedata/app/Shopping.kt) | Einkaufsliste |

| Oberfläche | Aufgabe |
| --- | --- |
| [NutritionScreen](app/src/main/java/health/athletedata/app/ui/NutritionScreen.kt) | Seite „Ernährung“ |
| [NutritionCard](app/src/main/java/health/athletedata/app/ui/NutritionCard.kt) | Mahlzeiten und Nährwerte |
| [HydrationCard](app/src/main/java/health/athletedata/app/ui/HydrationCard.kt) | Trinken |
| [FrequentCard](app/src/main/java/health/athletedata/app/ui/FrequentCard.kt) | Oft gegessen |
| [GutCard](app/src/main/java/health/athletedata/app/ui/GutCard.kt) | Verträglichkeit |
| [ShoppingScreen](app/src/main/java/health/athletedata/app/ui/ShoppingScreen.kt) | Einkaufsliste |

## Schlaf und Körper

Der Reiter „Schlaf“ und das Befinden.

| Datei | Aufgabe |
| --- | --- |
| [Bedtime](app/src/main/java/health/athletedata/app/Bedtime.kt) | Wann ins Bett? |
| [NightCurve](app/src/main/java/health/athletedata/app/NightCurve.kt) | Verlauf einer Nacht |
| [Wellbeing](app/src/main/java/health/athletedata/app/Wellbeing.kt) | Rhythmus und Infekt-Frühwarnung |
| [Notes](app/src/main/java/health/athletedata/app/Notes.kt) | Notizen und Wehwehchen |
| [BodyMap](app/src/main/java/health/athletedata/app/BodyMap.kt) | Wo es zwickt |
| [Muscles](app/src/main/java/health/athletedata/app/Muscles.kt) | Beanspruchte Muskeln |
| [Spoken](app/src/main/java/health/athletedata/app/Spoken.kt) | Gesprochene Eingaben verstehen |
| [EverydayKit](app/src/main/java/health/athletedata/app/EverydayKit.kt) | Abläufe für Muskelkarte, Einkaufsliste, Einsprechen |

| Oberfläche | Aufgabe |
| --- | --- |
| [SleepScreen](app/src/main/java/health/athletedata/app/ui/SleepScreen.kt) | Seite „Schlaf“ |
| [NightScreen](app/src/main/java/health/athletedata/app/ui/NightScreen.kt) | Eine Nacht im Detail |
| [NightPicture](app/src/main/java/health/athletedata/app/ui/NightPicture.kt) | Die Nacht als Bild |
| [WellbeingCards](app/src/main/java/health/athletedata/app/ui/WellbeingCards.kt) | Frühwarnung |
| [NotesCard](app/src/main/java/health/athletedata/app/ui/NotesCard.kt) | Befinden |
| [BodyScreen](app/src/main/java/health/athletedata/app/ui/BodyScreen.kt) | Körperkarte |
| [MusclesScreen](app/src/main/java/health/athletedata/app/ui/MusclesScreen.kt) | Muskelkarte |
| [SpeakScreen](app/src/main/java/health/athletedata/app/ui/SpeakScreen.kt) | Einsprechen |
| [EverydayPages](app/src/main/java/health/athletedata/app/ui/EverydayPages.kt) | Verteilt die Seiten dieses Bereichs |

## Mitteilungen und Widgets

Was außerhalb der App erscheint.

| Datei | Aufgabe |
| --- | --- |
| [Alarms](app/src/main/java/health/athletedata/app/notify/Alarms.kt) | Stündlicher Wecker |
| [NotifyWorker](app/src/main/java/health/athletedata/app/notify/NotifyWorker.kt) | Prüfung im Hintergrund |
| [NotificationPlanner](app/src/main/java/health/athletedata/app/notify/NotificationPlanner.kt) | Was wann gemeldet wird |
| [Notifier](app/src/main/java/health/athletedata/app/notify/Notifier.kt) | Zeigt die Mitteilung |
| [NotifySettings](app/src/main/java/health/athletedata/app/notify/NotifySettings.kt) | Einstellungen dazu |
| [TodayWidget](app/src/main/java/health/athletedata/app/widget/TodayWidget.kt) | Heute |
| [RingWidget](app/src/main/java/health/athletedata/app/widget/RingWidget.kt) | Tagesring |
| [CountdownWidget](app/src/main/java/health/athletedata/app/widget/CountdownWidget.kt) | Countdown zum Rennen |
| [NutritionWidget](app/src/main/java/health/athletedata/app/widget/NutritionWidget.kt) | Ernährung |
| [MoreWidgets](app/src/main/java/health/athletedata/app/widget/MoreWidgets.kt) | Weitere Widgets |
| [OrbBitmap](app/src/main/java/health/athletedata/app/widget/OrbBitmap.kt) | Glaskugel als Bild |

## Einstellungen und Daten

Anpassen, sichern, melden.

| Datei | Aufgabe |
| --- | --- |
| [Backup](app/src/main/java/health/athletedata/app/Backup.kt) | Eigene Eingaben sichern |
| [Export](app/src/main/java/health/athletedata/app/Export.kt) | Einheiten als Tabelle oder GPX |
| [Detail](app/src/main/java/health/athletedata/app/Detail.kt) | Einfach oder Ausführlich |
| [Feedback](app/src/main/java/health/athletedata/app/Feedback.kt) | Rückmeldung per Mail |

| Oberfläche | Aufgabe |
| --- | --- |
| [SettingsScreen](app/src/main/java/health/athletedata/app/ui/SettingsScreen.kt) | Seite „Einstellungen“ |
| [DetailCard](app/src/main/java/health/athletedata/app/ui/DetailCard.kt) | Einfach oder Ausführlich |
| [ExportCard](app/src/main/java/health/athletedata/app/ui/ExportCard.kt) | Daten mitnehmen |

## Gemeinsame Bausteine

Was fast jede Seite benutzt.

| Oberfläche | Aufgabe |
| --- | --- |
| [Common](app/src/main/java/health/athletedata/app/ui/Common.kt) | Farben, Schrift, Karten, Knöpfe und Diagramme |
| [Orb](app/src/main/java/health/athletedata/app/ui/Orb.kt) | Glaskugel als Anzeige für einen Wert |
| [Cards](app/src/main/java/health/athletedata/app/ui/Cards.kt) | Anordnung der Karten, auch zweispaltig |
| [FullWindow](app/src/main/java/health/athletedata/app/ui/FullWindow.kt) | Fenster über den ganzen Bildschirm |
| [Info](app/src/main/java/health/athletedata/app/ui/Info.kt) | Erklärungen hinter dem ⓘ |
| [InfoEn](app/src/main/java/health/athletedata/app/ui/InfoEn.kt) | Erklärungen auf Englisch |

## Wo es noch eng ist

- **AppViewModel** ist mit 156 KB die größte Datei und kennt über 40 Themen. Neuere Bereiche haben schon eigene Dateien
  (`TrainingKit`, `RideKit`, `RaceKit`, `RouvyKit`, `EverydayKit`). Neue Abläufe gehören dorthin oder in ein weiteres Kit.
- **Coaching und Extras** sammeln Karten aus mehreren Bereichen. Neue Karten bekommen eine eigene Datei.
- Einige Rechnungen greifen auf kleine Helfer in `ui` zurück (`Analysis`, `Nutrition`, `Today`, `Units`, `YearReel`).
  Neue Rechnungen sollten ohne `ui` auskommen.
