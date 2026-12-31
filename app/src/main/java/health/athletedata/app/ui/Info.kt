package health.athletedata.app.ui

import health.athletedata.app.t
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Erklärungen, die per ⓘ bzw. Antippen als kleines Fenster aufgehen. */
enum class Info(val titleDe: String, val bodyDe: String) {
    SLEEP_SCORE("Schlaf-Score",
        "Die Bewertung deiner Nacht von 0 bis 100, berechnet von deinem Gerät (z. B. Garmin). Sie fasst Dauer, Tief- und REM-Schlaf, Unterbrechungen und Stress in der Nacht zusammen.\n\n80–100: gut erholsam · 60–79: okay · unter 60: eher schlecht."),
    READINESS("Bereitschaft",
        "athletedatas Antwort auf die Frage: Wie hart kannst du heute trainieren?\n\nSie startet bei deiner Erholung und zieht Punkte ab, wenn deine Trainingsbelastung zuletzt sehr hoch war.\n\n90+: hart trainieren · 57–89: normal · 50–56: locker · unter 50: Erholung priorisieren.\n\nWichtig: Die Skala ist auf dich zugeschnitten – etwa 65 ist dein Normalwert, nicht „halb fit“."),
    RECOVERY("Erholung",
        "Wie gut sich dein Körper erholt hat – nur aus Körpersignalen: HRV und Ruhepuls im Vergleich zu deinem 60-Tage-Durchschnitt, dazu Schlaf und Schlafschuld. Das Training der letzten Tage fließt hier nicht ein, das macht erst die Bereitschaft."),
    INFLUENCES("Was deine Erholung beeinflusst",
        "Wie viele Punkte (P.) jeder Faktor zu deiner Erholung beiträgt. Grüne Balken heben sie an, rote ziehen sie nach unten. Die Zahlen rechts sind Punkte, keine Stunden – der echte Messwert steht klein unter dem Namen.\n\nBeispiel: Eine HRV deutlich über deinem Durchschnitt bringt Plus, eine hohe Schlafschuld kostet Punkte."),
    RECOMMENDATION("Empfehlung",
        "Die Tagesempfehlung von athletedata aus HRV, Ruhepuls und Schlaf. Sie sagt, ob du deinen Plan wie geschrieben durchziehen kannst oder lieber reduzieren solltest.\n\nWie du dich fühlst, zählt mehr als die Zahl – sie ist eine Orientierung."),
    FITNESS("Fitness (CTL)",
        "Dein durchschnittliches Training der letzten rund 6 Wochen. Sie steigt langsam, wenn du regelmäßig trainierst, und sinkt langsam bei Pausen – sozusagen die Größe deines „Motors“.\n\nDie Zahl hat kein Maximum und ist nur mit deinen eigenen Werten vergleichbar."),
    FATIGUE("Ermüdung (ATL)",
        "Dein durchschnittliches Training der letzten rund 7 Tage. Sie reagiert schnell: Nach harten Tagen steigt sie stark, nach ruhigen Tagen fällt sie schnell wieder."),
    FORM("Form (TSB)",
        "Form = Fitness − Ermüdung. Sie zeigt, wie frisch oder müde du gerade bist.\n\nüber +25: sehr frisch (auf Dauer Fitnessverlust)\n+5 bis +25: frisch, ideal für Wettkämpfe\n−10 bis +5: neutral\n−30 bis −10: produktiver Trainingsbereich\nunter −30: hohe Belastung, Überlastungsrisiko\n\nDer Ring zeigt die Form zu Tagesbeginn – das Training von heute ist darin noch nicht enthalten."),
    PMC("Trainingszustand",
        "Fitness, Ermüdung und Form zusammen beschreiben deinen Trainingszustand.\n\n„Rampe“ ist, wie stark deine Fitness pro Woche steigt. Bis etwa +5 pro Woche gilt als gut verträglich, deutlich mehr erhöht das Verletzungsrisiko.\n\n„Fitness im Jahresvergleich“ zeigt, wo du heute zwischen deinem tiefsten und höchsten Wert der letzten 12 Monate stehst."),
    ZONES("Deine Zonen heute",
        "Deine Puls- und Leistungsbereiche für heute. Bist du gut erholt, werden sie leicht (max. 5 %) nach oben verschoben, bist du müde, etwas nach unten.\n\nZ1 Regeneration · Z2 Grundlage · Z3 Tempo · Z4 Schwelle · Z5+ hart.\nHat deine geplante Einheit eigene Vorgaben, gelten diese."),
    LOAD("Belastung",
        "Wie anstrengend eine Einheit für deinen Körper war, ähnlich dem TSS aus TrainingPeaks. Sie hängt von Dauer und Intensität ab: Eine Stunde genau an deiner Schwelle ergibt etwa 100.\n\nAus dieser Belastung werden Fitness, Ermüdung und Form berechnet. Garmin zeigt eine andere Skala (Trainingsbelastung) – beide sind richtig."),
    SESSIONS("Einheiten heute",
        "Alle heute aufgezeichneten Einheiten aus deinen verbundenen Apps (z. B. Garmin, Rouvy, Hevy), doppelte Aufzeichnungen werden zusammengefasst. Antippen öffnet die Details.\n\n„✓ Plan“ markiert die Einheit, die zu deinem Trainingsplan gehört."),
    SEASON("Zielrennen",
        "Fitness: dein aktueller Wert.\nSoll heute: wo du laut Soll-Kurve heute stehen solltest.\nZiel: die Fitness, die du zum Rennen erreichen willst.\n\nDie Soll-Kurve steigt gleichmäßig vom Saisonstart bis zum Ziel am Ende der Spitzenphase. Ein paar Punkte darunter sind normal, z. B. nach Erholungswochen."),
    ARC("Trainingsbogen",
        "Durchgezogene Linie: deine tatsächliche Fitness.\nGestrichelt: die Soll-Kurve bis zum Rennen.\nGrüne Linie: dein Ziel.\nBalken: Belastung pro Woche – weiß erledigt, grau geplant.\nFarbige Flächen: Trainingsphasen."),
    PHASES("Trainingsphasen",
        "Grundlage: viel lockeres Training, um den Motor aufzubauen.\nAufbau: mehr wettkampfnahe, intensive Einheiten.\nSpitze: höchste Belastung, rennspezifisch.\nTapering: weniger Umfang, damit du frisch wirst.\nRennwoche: nur noch kurze Aktivierung."),
    ON_TRACK("Auf Kurs?",
        "Nötig: wie viel deine Fitness ab jetzt pro Woche steigen muss, um das Ziel rechtzeitig zu erreichen.\nZuletzt: wie viel sie in den letzten 4 Wochen tatsächlich gestiegen ist.\nAbstand: wie weit du gerade über (+) oder unter (−) der Soll-Kurve liegst."),
    STAGES("Schlafphasen",
        "Tiefschlaf: körperliche Erholung, Reparatur der Muskeln.\nLeichtschlaf: der größte Anteil, Übergang zwischen den Phasen.\nREM: Traumschlaf, wichtig für Kopf und Lernen.\nWach: kurze Wachphasen sind völlig normal.\n\nTypisch: 15–25 % Tief, 20–25 % REM."),
    HYPNOGRAM("Schlafverlauf",
        "Zeigt, wann du in der Nacht in welcher Phase warst. Normal sind 4–6 Zyklen pro Nacht: Tiefschlaf vor allem in der ersten Nachthälfte, REM-Phasen werden zum Morgen hin länger."),
    SLEEP_RATING("Bewertung",
        "Die Einschätzung deines Geräts zu den einzelnen Teilen deiner Nacht – von „Schwach“ über „Mittel“ und „Gut“ bis „Sehr gut“."),
    HR_ZONES("Pulszonen",
        "Wie viel Zeit du in welchem Pulsbereich verbracht hast.\n\nZone 1 Regeneration · Zone 2 Grundlage · Zone 3 Tempo · Zone 4 Schwelle · Zone 5 Maximal.\n\nFür lange Rennen zählt vor allem viel Zeit in Zone 1–2."),
    POWER_ZONES("Leistungszonen",
        "Wie viel Zeit du in welchem Wattbereich gefahren bist, berechnet aus deiner FTP.\n\nZone 2 ist dein Grundlagenbereich, Zone 4 rund um die Schwelle, ab Zone 5 wird es richtig hart."),
    BEST_POWER("Beste Leistung",
        "Deine höchste Durchschnittsleistung über verschiedene Zeitspannen in dieser Einheit – z. B. die stärksten 5 Minuten. Persönliche Bestwerte siehst du erst im Vergleich mit allen Fahrten."),
    ACTIVITY_METRICS("Kennzahlen",
        "NP (normalisierte Leistung): Watt, die die Belastung besser abbilden als der Durchschnitt, weil harte Abschnitte stärker zählen.\n\nIntensität (IF): NP geteilt durch deine FTP. 0,75 ist locker, 0,85–0,95 zügig, 1,0 entspricht einer Stunde Vollgas.\n\nBelastung: siehe ⓘ bei „Einheiten heute“."),
    WIND("Wind",
        "Woher der Wind relativ zu deiner Fahrtrichtung kam, als Anteil der Strecke – berechnet aus Winddaten am Ort und deiner GPS-Richtung. Gegenwind = innerhalb von 60° von vorne, Rückenwind = innerhalb von 60° von hinten."),
    DISCIPLINES("Sportarten",
        "Pro Sportart im gewählten Zeitraum: Umfang pro Woche, dein längster Trainingstag und die Gesamtmenge.\n\n„Längster Tag“ zählt alle Einheiten eines Tages zusammen – zwei Pendelfahrten an einem Tag ergeben einen Tag.\n\nHast du ein Zielrennen hinterlegt, siehst du zusätzlich, wie nah dein längster Tag schon an der Renndistanz ist. Beim Laufen gilt ein kürzerer Richtwert, weil man die volle Renndistanz im Training meist nicht läuft.\n\nAntippen zeigt alle Einheiten dieser Sportart."),
    BEST_PACE("Beste Pace",
        "Deine schnellste Durchschnitts-Pace über verschiedene Zeitspannen beim Laufen – auch wenn der Abschnitt Teil eines längeren Laufs war. Ein langsamer Wert heißt nicht, dass du nicht schneller kannst, nur dass du in dem Zeitraum nicht schneller gelaufen bist."),
    STRENGTH("Kraft",
        "Aus deinen Hevy-Workouts. Pro Übung wird der beste Arbeitssatz jeder Einheit genommen und daraus ein geschätztes Maximalgewicht für eine Wiederholung (1RM) berechnet. Steigt es, wirst du stärker – auch wenn du mehr Wiederholungen statt mehr Gewicht machst.\n\nÜbungen ohne Gewicht (z. B. mit Band) zeigen die meisten Wiederholungen. Aufwärmsätze zählen nicht."),
    BODY("Körper",
        "Wochenschnitte der letzten 13 Wochen. Gewicht kommt nur von einer verbundenen Waage, nicht aus Profilangaben. Ein sinkender Ruhepuls und eine steigende HRV über Wochen sind typische Zeichen wachsender Ausdauerfitness."),
    ROUTES("Strecken",
        "Fahrten und Läufe mit gleichem Namen in Garmin und ähnlicher Länge (±10 %) werden als eine Strecke erkannt – z. B. dein Arbeitsweg. So siehst du direkt, ob du auf derselben Strecke schneller oder effizienter wirst. Die Bestzeit ist die schnellste Einheit nach Durchschnittstempo, weil die Längen leicht abweichen. Wind und Ampeln beeinflussen das Tempo natürlich mit."),
    GEAR("Material",
        "atmeo zählt die Kilometer seit dem Tag, an dem du ein Teil anlegst: Läufe für Schuhe, Fahrten für Kette und Rad, auch auf der Rolle. Mehrere Teile derselben Art teilen sich die Kilometer zu gleichen Teilen. Den Stand kannst du jederzeit anpassen.\n\nDie Grenzen sind übliche Richtwerte: Laufschuhe halten meist 500 bis 800 km, Ketten je nach Pflege 2000 bis 5000 km.\n\nDie Angaben bleiben auf deinem Handy."),
    FORM_CURVE("Form zum Renntag",
        "Fitness ist der Schnitt deiner Belastung über etwa sechs Wochen, Ermüdung der über eine Woche. Form ist die Differenz: Am Renntag soll sie zwischen +5 und +25 liegen.\n\nBis zum Ende deines Plans rechnet atmeo mit den geplanten Belastungen, danach mit dem Weg zu deiner Ziel-Fitness und zwei ruhigeren Wochen vor dem Rennen. Krankheit, Schlaf und Tagesform kennt die Rechnung nicht."),
    ROUTE_PICTURE("Alle Strecken",
        "Alle deine Fahrten und Läufe mit GPS aus dem gewählten Zeitraum, übereinander gezeichnet. Wo du oft unterwegs bist, wird die Linie heller.\n\nBeim ersten Mal lädt atmeo jede Strecke einmal und speichert sie danach auf deinem Handy. Vorher schneidet die App Anfang und Ende ab, bei jeder Strecke unterschiedlich weit. Dein Startpunkt ist deshalb weder im Bild noch im Speicher dieser Seite.\n\nFehlen Strecken aus der Zeit vor athletedata, kannst du sie aus deinem Garmin-Export ergänzen.\n\nDer Film fliegt nach Datum durch dieselben Strecken und hält kurz bei deinen Rennen und bei Höhepunkten wie der längsten Fahrt. Die Namen der Rennen kommen aus deinen Zielen. „Längste“ und „Erste“ stehen nur da, wenn keine Einheit ohne Strecke dagegen spricht.\n\nIndoor-Einheiten sind dabei, wenn es zu ihnen eine Strecke gibt, zum Beispiel von Rouvy. Ausgeblendete Einheiten fehlen."),
    EFFICIENCY("Effizienz",
        "Durchschnittliche Leistung geteilt durch den durchschnittlichen Puls. Trittst du bei gleichem Puls mehr Watt, steigt der Wert – ein gutes Zeichen für wachsende Grundlagenausdauer, weitgehend unabhängig vom Wind."),
    SLEEP_DEBT("Schlafschuld",
        "Wie viel Schlaf dir gegenüber deinem persönlichen Schlafbedarf in den letzten Tagen gefehlt hat – berechnet von deinem Gerät (z. B. Garmin).\n\nKurze Nächte bauen Schlafschuld auf, längere Nächte und Nickerchen bauen sie wieder ab. Der Wert gilt jeweils für den Morgen nach der Nacht.\n\nunter 1 h: kaum Nachholbedarf · 1–3 h: etwas · über 3 h: deutlich – dann leiden Erholung und Leistung spürbar.\n\nDas Diagramm zeigt jede Nacht einzeln: wie viel du mehr (über der Null, grün) oder weniger (unter der Null, gelb) geschlafen hast als dein persönlicher Schlafbedarf. Rot wird es, wenn mehr als 1,5 Stunden gefehlt haben."),
    POOL("Schwimmzeiten",
        "Wann du im Bad schwimmen kannst. Die App nutzt das bei geplanten Schwimmeinheiten: Sie zeigt die Öffnungszeiten an, warnt, wenn das Bad an dem Tag zu ist, und sucht auf „Heute“ ein Zeitfenster, das zu deinen Terminen passt.\n\nZeiten ändern sich? Einfach hier anpassen – sie werden nur auf deinem Handy gespeichert."),
    FUELING("Verpflegung",
        "Richtwerte für lange Einheiten nach gängigen sportwissenschaftlichen Empfehlungen: bis 2 Stunden 30–60 g Kohlenhydrate pro Stunde, darüber 60–90 g (beim Laufen etwas weniger, weil der Magen mehr durchgeschüttelt wird). Dazu 500–750 ml pro Stunde trinken, drinnen mehr.\n\nDeine eigenen Produkte (z. B. Kohlenhydrat-Pulver oder Elektrolyt-Tabletten) trägst du in den Einstellungen unter „Meine Verpflegung“ ein. Teste neue Mengen im Training, nicht am Wettkampftag – der Magen muss sich daran gewöhnen."),
    DAY_CHECK("Dein Tag",
        "Deine Termine von heute aus dem Google-Kalender (die Plan-Einträge von athletedata zählen nicht als Termin). Daraus berechnet die App freie Zeitfenster zwischen 6:00 und 21:30 – und bei Schwimmeinheiten, welches Bad-Fenster noch passt (inklusive 10 Minuten zum Umziehen)."),
    PREDICTION("Lauf-Prognose",
        "Die Zeitspanne, die athletedata dir für die Laufstrecke deines Zielrennens zutraut – gerechnet für einen frischen Lauf, aus deiner Schwellenpace und deinen langen Läufen. Im Triathlon läufst du nach dem Schwimmen und Radfahren deutlich langsamer.\n\nDie App merkt sich jeden Tag die Mitte der Spanne. So siehst du über die Monate, ob du schneller wirst."),
    TRI_ESTIMATE("Geschätzte Zielzeit",
        "Eine eigene Schätzung von atmeo für die ganze Strecke – athletedata selbst liefert nur eine Prognose fürs Laufen.\n\nSchwimmen: deine Schwellen-Pace im Wasser plus etwas Zuschlag für die lange Strecke.\nRad: ein Anteil deiner FTP, der von der Renndauer abhängt, umgerechnet in Geschwindigkeit über Luftwiderstand, Rollwiderstand, Gewicht und die Höhenmeter der Strecke.\nLaufen: die Lauf-Prognose plus ein Zuschlag für die Ermüdung nach dem Rad.\nDazu die Wechselzeiten.\n\nDie Spanne ist bewusst breit. Pacing, Verpflegung, Wetter und Tagesform machen am Renntag viel aus. Die App merkt sich jeden Tag die Mitte – so siehst du, wie die Schätzung mit deinem Training sinkt."),
    RACE_FUEL("Verpflegung im Rennen",
        "Wie viel du im Rennen essen und trinken solltest – berechnet aus deiner geschätzten Zielzeit und deinen Daten.\n\nKohlenhydrate: Aus der geschätzten Radleistung ergibt sich dein Energieverbrauch (Watt × 3,6 ≈ kcal pro Stunde). Je näher an deiner FTP, desto mehr davon kommt aus Kohlenhydraten. Beim Laufen rechnet die App mit etwa 1 kcal pro kg und km. Empfohlen wird so viel, wie du verbrauchst – höchstens so viel, wie der Magen gut schafft (je nach Dauer 30, 60 oder 90 g pro Stunde, beim Laufen höchstens 60).\n\nFlüssigkeit: Deine Schweißrate hängt von Belastung und Temperatur ab. Mit Schweißtests wird sie an dich angepasst. Empfohlen wird, etwa drei Viertel davon auf dem Rad und gut die Hälfte beim Laufen zu ersetzen.\n\nNatrium: Schweißrate × Salzgehalt im Schweiß (Durchschnitt 900 mg pro Liter, eigener Laborwert in den Einstellungen).\n\nAlles sind Richtwerte. Teste die Mengen im Training – der Magen lässt sich trainieren, am Renntag gilt: nichts Neues."),
    BEST_SWIM("Schwimmen · beste Zeiten",
        "Deine schnellsten Zeiten über 100 m bis 1,5 km – berechnet aus den einzelnen Bahnen, die deine Uhr im Becken aufzeichnet.\n\nGezählt werden nur Kraul-Bahnen, die du am Stück geschwommen bist. Eine Pause, eine andere Lage oder eine offensichtliche Fehlmessung der Uhr (z. B. ein zu früh erkannter Wendepunkt) unterbricht die Strecke. Innerhalb eines längeren Blocks zählt auch der schnellste Abschnitt – deine besten 400 m können also mitten in einem 1000er liegen.\n\n„Am Stück“ ist die längste Strecke ohne Pause, „Schwelle“ die Schwimm-Schwelle, die bei athletedata hinterlegt ist."),
    CSS("CSS (Critical Swim Speed)",
        "Ein Schätzwert für deine Schwellen-Pace im Wasser: (Zeit 400 m − Zeit 200 m) ÷ 2, hier aus deinen Bestzeiten.\n\nAm genauesten ist er, wenn beide Zeiten aus einem echten Test stammen (400 m und 200 m jeweils voll, mit Pause dazwischen). Aus Trainingsbahnen ist er eine Orientierung – liegt er deutlich unter deiner Schwelle bei athletedata, lohnt sich ein CSS-Test."),
    BEDTIME("Schlafenszeit",
        "Wann du heute ins Bett solltest, damit du vor dem ersten Termin morgen genug schläfst.\n\nDie App schaut auf den Kalender (Termine und Einheiten mit Uhrzeit) und – bei Schwimmeinheiten – auf das erste Bad-Fenster am Morgen. Vor dem ersten Termin plant sie 60 Minuten zum Aufstehen, Frühstücken und Hinkommen ein. Steht nichts Frühes an, gilt deine normale Weckzeit aus den Einstellungen.\n\nSchlafdauer: dein Schlafbedarf (laut Uhr, sonst 8 h) plus ein Viertel deiner Schlafschuld, höchstens 45 Minuten extra – Schlaf lässt sich nur in Etappen nachholen. Dazu 15 Minuten zum Einschlafen.\n\nEtwa 45 Minuten vorher kommt auf Wunsch eine Benachrichtigung."),
    NOTES("Befinden",
        "Halte fest, wenn etwas zwickt, du krank oder schlapp bist – mit Stärke von 1 (kaum spürbar) bis 5 (stark). Tippe später auf das Thema, um einzutragen, wie es dir heute geht, bis es „wieder gut“ ist.\n\nPro Thema gibt es einen Eintrag am Tag. Speicherst du am selben Tag noch einmal, wird der Eintrag von heute geändert. Die Balken zeigen die letzten Tage: hoch und orange heißt stark, flach und grün heißt gut.\n\nDie Einträge bleiben auf deinem Handy. Ist „An den Coach senden“ an, wird der Eintrag zusätzlich als Coaching-Notiz bei athletedata gespeichert – mit deinen eigenen Worten –, aber nur, wenn sich Stärke oder Text geändert haben. So kann der Coach-Plan ihn berücksichtigen, z. B. Laufeinheiten schonender planen.\n\nOffene Themen der letzten drei Wochen stehen auf „Heute“. „Wieder gut“ bleibt bis zum Ende des Tages stehen."),
    SPORT_SPLIT("Verteilung",
        "Wie sich deine Trainingszeit im gewählten Zeitraum auf Schwimmen, Rad und Laufen verteilt – Kraft und anderes zählen hier nicht mit.\n\nDie hellen Bereiche sind übliche Richtwerte. Für Mittel- und Langdistanz: Schwimmen 15–20 %, Rad 50–58 %, Laufen 25–30 %. Für Sprint und Kurzdistanz: Schwimmen 20–25 %, Rad 40–50 %, Laufen 30–35 %. Welche gelten, richtet sich nach deinem Zielrennen.\n\nKurze Ausreißer sind normal, z. B. in einem Radblock. Bleibt eine Disziplin über Wochen deutlich darunter, weist die App darauf hin. Bei Verletzungen kann das bewusst so sein."),
    HEAT("Hitze-Vorbereitung",
        "Bei einem Sommerrennen hilft es, wenn der Körper an Wärme gewöhnt ist: Er schwitzt früher und mehr, verliert weniger Salz und der Puls bleibt niedriger.\n\nDafür reichen etwa 10 Einheiten bei Wärme in den Wochen vor dem Rennen, jeweils 45–90 Minuten locker bis mittel. Der Effekt hält rund 2–3 Wochen.\n\nDie App zählt automatisch Einheiten ab 30 Minuten an Tagen mit mindestens 24 °C an deinem Wohnort, auf Wunsch auch Indoor-Einheiten. Sauna nach dem Training (20–30 min) kannst du selbst eintragen.\n\nDie Karte erscheint ab 10 Wochen vor einem Rennen zwischen Mai und September."),
    STRENGTH_NEXT("Nächstes Mal",
        "Vorschläge aus deinen letzten Krafteinheiten bei Hevy.\n\n+ Gewicht: Du hast alle Sätze mit dem höchsten Gewicht zweimal hintereinander sauber geschafft (höchstens eine Wiederholung weniger als im ersten Satz). Ab 20 kg schlägt atmeo 2,5 kg mehr vor, darunter 1 kg.\n+1 Wdh.: Einmal sauber geschafft – erst die Wiederholungen festigen.\nHalten: In den letzten Sätzen deutlich weniger Wiederholungen als im ersten.\n\nÜbungen ohne Gewicht werden über die Wiederholungen gesteigert. Die Vorschläge sind eine Orientierung – Technik geht vor."),
    POWER_WEIGHT("Gewicht & Watt pro kg",
        "Dein Gewicht aus der Waage (z. B. Withings) als Wochenschnitt und deine Leistung pro Kilogramm: FTP ÷ aktuelles Gewicht.\n\nWatt pro kg entscheidet am Berg und bei Gegenwind mit – sie steigt, wenn die FTP wächst oder das Gewicht sinkt.\n\nDas Wunschgewicht ist optional und wird nur als grüner Bereich gezeigt. Gesundheit und Energie für das Training gehen vor."),
    INSIGHTS("Was dir guttut",
        "Muster vom athletedata-Server über die letzten 12 Monate:\n• Harte Einheiten und Krafttraining: Wie weit liegt deine HRV am Tag danach unter deinem 14-Tage-Normalwert – getrennt nach leichteren, mittleren und härteren Einheiten.\n• Spät ins Bett: HRV nach Nächten, in denen du mindestens eine Stunde später als sonst ins Bett gegangen bist.\n• Lange Einheiten ab 90 Minuten: HRV am Tag danach.\n• Schlafdauer und HRV sowie Schlaf nach Wochentag.\nEine Stufe wird erst ab 5 Einheiten gedeutet; ein Wochentag wird nur genannt, wenn er wirklich heraussticht.\n\nDazu vergleicht atmeo deine Tage der letzten 12 Monate miteinander, zum Beispiel: Wie hoch ist deine HRV am Morgen nach einem harten Trainingstag im Vergleich zu normalen Tagen? Und wie bereit bist du nach Nächten unter 7 Stunden?\n\nGezeigt wird ein Zusammenhang nur, wenn es in beiden Gruppen mindestens 8 Tage gibt und der Unterschied spürbar ist.\n\nDas sind Beobachtungen, kein Beweis: Ein harter Tag fällt oft auch mit wenig Schlaf zusammen. Als Hinweis, worauf du achten kannst, sind sie aber sehr persönlich."),
    RACE_REPORT("Rennbericht",
        "Nach einem Rennen sucht atmeo die Einheiten vom Renntag – Schwimmen, Rad und Laufen, bei einer Multisport-Aufzeichnung auch die Wechsel – und vergleicht sie mit deiner geschätzten Zielzeit.\n\nMit dem Teilen-Knopf entsteht eine Story-Karte mit Gesamtzeit und Splits.\n\nDer Bericht steht 30 Tage lang oben in der Saison."),
    RACE_RECOVERY("Erholung nach dem Rennen",
        "In den 14 Tagen nach einem Rennen zeigt atmeo, wie sich HRV, Ruhepuls und Schlaf erholen – jeweils gegenüber deinem Normalwert der letzten 60 Tage.\n\nDie erwartete Dauer richtet sich grob nach der Distanz: Sprint etwa 2 Tage, Kurzdistanz 4, Mitteldistanz 7, Langdistanz rund 14.\n\n„Wieder bereit“ heißt: an zwei Tagen hintereinander HRV höchstens 3 ms unter und Ruhepuls höchstens 2 Schläge über dem Normalwert."),
    NUTRITION("Ernährung",
        "Wie viel du heute verbrauchst und gegessen hast.\n\nVerbrauch = Grundumsatz + Training + Alltag. Der Grundumsatz stammt vom letzten vollständigen Tag deiner Uhr. Training sind die aktiven Kalorien deiner Einheiten. Alltag ist die übrige Bewegung. Heute zählt der Verbrauch noch bis Mitternacht weiter.\n\nDie Mahlzeiten kommen aus deinem Ernährungsprotokoll bei athletedata: aus einer verbundenen Ernährungs-App, vom WhatsApp-Coach oder direkt aus atmeo.\n\nHast du bei athletedata eigene Ziele hinterlegt, gelten diese. Sonst nutzt atmeo Richtwerte: Eiweiß 1,6 g pro kg (1,8 an Kraft- und langen Tagen), Kohlenhydrate 3–7 g pro kg je nach Trainingszeit, Fett den Rest, mindestens 1 g pro kg.\n\nAlle Werte sind Schätzungen deiner Geräte und Apps."),
    SWAP("Einheit tauschen",
        "Passt die geplante Einheit heute nicht, schlägt atmeo zwei leichtere Alternativen vor: dieselbe Sportart kürzer und locker (Zone 2) und eine schonendere andere Bewegung.\n\nVon selbst erscheint der Vorschlag, wenn athletedata „reduzieren“ oder „Pause“ empfiehlt und heute eine fordernde Einheit geplant ist (Intervalle, hohe Zone oder sehr lang).\n\nDie gewählte Einheit geht auf die Uhr, die alte wird dort entfernt. Dein Plan bei athletedata bleibt unverändert."),
    HYDRATION("Trinken",
        "Dein Trinkziel für heute: Grundbedarf von 35 ml pro kg Körpergewicht (ohne Gewicht 2,5 l), dazu der Schweißverlust im Training – erledigte und noch geplante Einheiten.\n\nPro Trainingsstunde rechnet atmeo mit etwa 0,6 l Schweiß, bei Wärme mehr. Hast du Schweißtests eingetragen, gilt dein persönlicher Wert. Davon trinkst du etwa 80 % nach.\n\nEin Tipp auf eine Menge trägt sie ein, „Rückgängig“ nimmt den letzten Eintrag zurück. Eigene Größen löschst du durch langes Drücken.\n\nDie Einträge bleiben nur auf deinem Handy. Essen enthält ebenfalls Wasser – das Ziel ist ein Richtwert, kein Muss."),
    NUTRITION_TREND("Ernährungstrend",
        "Wochen-Schnitt aus deinem Ernährungsprotokoll gegen deinen Verbrauch.\n\nGegessen zählt nur an Tagen mit Einträgen, Verbrauch (Grundumsatz + aktive Kalorien deiner Uhr) nur an vollständigen Tagen. Wochen mit weniger als drei Tagen mit Einträgen sind blass – da fehlt meist etwas im Protokoll.\n\nDie Linie zeigt dein Gewicht. Passen Bilanz und Gewicht über Wochen nicht zusammen, liegt das oft an fehlenden Einträgen oder an der Kalorienschätzung der Uhr.\n\nRichtwerte für Ausdauersport: Eiweiß 1,6–2,0 g pro kg, Kohlenhydrate 5–7 g pro kg (an langen Tagen mehr)."),
    INFECTION("Anzeichen für einen Infekt",
        "Die Karte erscheint, wenn athletedata selbst ein Krankheits-Signal meldet oder mindestens zwei Werte deutlich von deinem 60-Tage-Normal abweichen: Ruhepuls mindestens 5 Schläge höher, HRV mindestens 8 ms niedriger oder Atemfrequenz deutlich erhöht.\n\nSolche Muster zeigen sich oft 1–2 Tage, bevor man einen Infekt spürt. Sie können aber auch von Alkohol, wenig Schlaf, Stress oder einer sehr harten Einheit kommen.\n\nKeine Diagnose – bei Fieber oder Beschwerden ärztlich abklären. Training mit Fieber ist gefährlich."),
    SLEEP_REGULARITY("Schlaf-Regelmäßigkeit",
        "Wie stark deine Einschlaf- und Aufstehzeiten in den letzten 14 Nächten schwanken – als mittlere Abweichung von deiner typischen Zeit.\n\nBis etwa 30 Minuten gilt als regelmäßig. Regelmäßige Zeiten hängen eng mit besserer HRV, Erholung und Leistung zusammen, oft mehr als eine einzelne lange Nacht.\n\nDie gelben Balken sind Nächte vor Samstag und Sonntag. Verschiebt sich das Wochenende stark, fällt der Montag schwerer („sozialer Jetlag“)."),
    ALL_RACES("Alle Rennen",
        "Alle kommenden Rennen aus deinen Zielen bei athletedata, nach Datum – auch die nach deinem Zielrennen.\n\nA ist dein Hauptrennen, B und C sind Vorbereitungs- oder Spaßrennen. Es muss kein Triathlon sein: Lauf-, Rad- und Schwimmrennen gehen genauso.\n\nTipp auf die Distanz, um sie zu wählen oder zu ändern. Sie bleibt nur auf deinem Handy und wird für die geschätzte Zielzeit und die Erholung nach dem Rennen genutzt.\n\nNeue Rennen trägst du bei athletedata ein, z. B. im Chat mit deinem Coach."),
    PREP_RACE("Vorbereitungsrennen",
        "Weitere Rennen vor deinem Hauptrennen, so wie du sie bei athletedata eingetragen hast (B- oder C-Priorität). Sie erscheinen auch als gelbe Markierung im Trainingsbogen.\n\nEin Vorbereitungsrennen ist ideal, um Wechsel, Verpflegung und Pacing unter Rennbedingungen zu testen."),
    MILESTONES("Meilensteine",
        "Kleine Erfolge, die die App automatisch erkennt:\n\n• Countdown-Marken bis zu deinem Zielrennen (z. B. noch 100 Tage)\n• Leistungswerte der letzten 90 Tage, die so gut sind wie die besten des ganzen Jahres\n• Deine längste Radfahrt, dein längster Lauf oder dein längstes Schwimmen der letzten 4 Wochen – wenn es diese Woche war\n• Wenn du in den letzten 4 Wochen mindestens 90 % deines Plans umgesetzt hast\n\nNeue Meilensteine bekommst du auch als Benachrichtigung."),
    RATING("Wie war's?",
        "Deine eigene Einschätzung der Einheit. Anstrengung (RPE): 1–3 locker, 4–6 mittel, 7–8 hart, 9–10 maximal. Dazu, wie du dich danach gefühlt hast.\n\nDie Bewertung wird bei athletedata gespeichert. Dein athletedata-Coach liest sie mit, und sie fließt in die Einschätzung deiner Bereitschaft ein."),
    WARNING("Frühwarnung",
        "Erscheint nur, wenn deine HRV deutlich unter oder dein Ruhepuls deutlich über deinem 60-Tage-Normalbereich liegt (bzw. der Schlaf-Score deutlich darunter) – in den letzten zwei Tagen.\n\nSo etwas ist oft das erste Zeichen eines Infekts oder von zu viel Belastung, manchmal auch nur Alkohol, Hitze oder eine kurze Nacht. Wie du dich fühlst, zählt mehr als die Zahl."),
    WEATHER("Pendel-Wetter",
        "Die Vorhersage für deine Arbeitswege: morgens (5–9 Uhr) und nachmittags (15–19 Uhr). Vor 9 Uhr siehst du heute, danach morgen.\n\nDer Ort kommt aus deinem athletedata-Profil. „Gefühlt“ berücksichtigt Wind und Luftfeuchtigkeit – beim Radfahren fühlt es sich durch den Fahrtwind oft noch kälter an."),
    PLAN("Trainingsplan",
        "Wie viele deiner geplanten Einheiten du im Zeitraum erledigt hast. Ab etwa 85 % gilt der Plan als eingehalten.\n\nSchlüsseleinheiten sind die wichtigsten Einheiten der Woche."),
    INTENSITY("Locker vs. hart",
        "Wie sich die Zeit deiner Rad-, Lauf- und Schwimmeinheiten auf die Pulszonen verteilt: locker (Zone 1–2), mittel (Zone 3) und hart (Zone 4 und höher).\n\nViele Ausdauersportler trainieren nach der 80/20-Regel: rund 80 % locker, 20 % mittel bis hart. Zu viel Zeit im mittleren Bereich ermüdet, ohne so viel zu bringen wie wirklich harte Einheiten.\n\nNur Einheiten mit Pulsdaten zählen. Hat weniger als die Hälfte der Einheiten Pulszonen, zeigt atmeo nur die gemessenen Wochen und keine Gesamtaussage. Kraft und Sonstiges zählen nicht mit."),
    LOAD_BALANCE("Belastungsbalance",
        "Akut : Chronisch vergleicht die Belastung der letzten 7 Tage mit dem Schnitt der letzten 4 Wochen. 0,8–1,3 ist der übliche grüne Bereich. Deutlich darüber steigt die Belastung schneller, als der Körper gewohnt ist; darunter erholst du dich oder trainierst weniger.\n\nGleichförmigkeit zeigt, wie ähnlich die Tage einer Woche sind. Ab 2 fehlt der Wechsel zwischen leichten und harten Tagen.\n\nAlle Sportarten fließen zusammen ein. Die Verteilung zeigt, aus welchen Sportarten die Belastung kommt."),
    EF_TREND("Effizienz-Trend",
        "Wie viel Leistung du pro Herzschlag bringst: auf dem Rad Watt geteilt durch Puls, beim Laufen Tempo (Meter pro Minute) geteilt durch Puls. Steigt der Wert, wirst du bei gleichem Puls schneller oder stärker.\n\nVerglichen werden die ruhigen Einheiten der ersten und der letzten 4 Wochen; Rennen, Intervalle und lange Pausen bleiben außen vor.\n\nDer Wert schwankt auch mit Wetter, Gelände, Müdigkeit und damit, wie locker du unterwegs warst. Rad und Laufen haben verschiedene Einheiten und lassen sich nicht vergleichen."),
    GOAL_CHECK("Ziel-Check",
        "Gib deinen aktuellen Wert, dein Ziel und die Zeit bis dahin ein. atmeo rechnet aus, wie viel Verbesserung pro Woche nötig ist, und vergleicht das mit üblichen Werten für trainierte Freizeitsportler.\n\nFTP: etwa 1–2 % pro Woche in einem gezielten Aufbaublock. Laufzeiten: etwa 0,25–0,5 % pro Woche.\n\nDazu kommen deine Daten aus athletedata: Trainingsstunden der letzten 4 Wochen, Fitness (CTL) und was du schon gezeigt hast. Einsteiger verbessern sich oft schneller, sehr erfahrene Sportler langsamer."),
    RACE_RESULT("Offizielles Ergebnis",
        "Sucht dein offizielles Ergebnis in den Ergebnis-Datenbanken: Endzeit, Splits und Platzierung.\n\nVerfügbar für IRONMAN und IRONMAN 70.3, HYROX sowie die Marathons in Berlin, Boston, Chicago, London und New York. Andere Rennen haben keine Datenbank dahinter.\n\nGib deinen Namen so ein, wie er in der Ergebnisliste steht. Der Name wird nur für die Suche verwendet und auf dem Gerät gespeichert.");

    val title: String get() = if (health.athletedata.app.I18n.en) InfoEn.map[this]?.first ?: titleDe else titleDe
    val body: String get() = if (health.athletedata.app.I18n.en) InfoEn.map[this]?.second ?: bodyDe else bodyDe
}

/** Kleines Fenster mit der Erklärung, optional mit einem persönlichen Zusatz. */
@Composable
fun InfoDialog(info: Info, extra: String? = null, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardBg2,
        shape = RoundedCornerShape(Corner.Card),
        title = { Text(info.title, color = TextPrimary, fontWeight = FontWeight.Bold) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { InfoContent(info, extra) } },
        confirmButton = { TextButton(onClick = onDismiss) { Text(t("Verstanden", "Got it"), color = TextPrimary) } },
    )
}

/** ⓘ-Symbol, das beim Antippen die Erklärung öffnet. */
@Composable
fun InfoIcon(info: Info, extra: String? = null, color: Color = TextSecondary, size: Int = 14) {
    var show by remember { mutableStateOf(false) }
    Icon(
        Icons.Outlined.Info, t("Erklärung: ${info.title}", "Explanation: ${info.title}"), tint = color.copy(alpha = 0.8f),
        modifier = Modifier.size(size.dp + 10.dp).clickable { show = true }.padding(5.dp),
    )
    if (show) InfoDialog(info, extra) { show = false }
}


/** Inhalt des Info-Fensters (eigener Baustein, damit er auch ohne Dialog testbar ist). */
@Composable
fun InfoContent(info: Info, extra: String?) {
    if (extra != null) {
        Column(
            Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(Corner.Tile))
                .background(CardBg2).padding(12.dp),
        ) {
            Text(t("DEINE WERTE", "YOUR VALUES"), color = TextSecondary, fontSize = TextSize.Label, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
            Spacer(Modifier.height(4.dp))
            Text(extra, color = TextPrimary, fontSize = TextSize.Body, lineHeight = 20.sp)
        }
        Spacer(Modifier.height(14.dp))
    }
    Text(info.body, color = TextSecondary, fontSize = TextSize.Body, lineHeight = 20.sp)
}
