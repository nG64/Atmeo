package health.athletedata.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.takahirom.roborazzi.captureRoboImage
import health.athletedata.app.ui.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Entwurf: Verpflegungsplan fürs Rennen (nur Ansicht, noch ohne Logik). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h1400dp-xxhdpi")
class RaceFuelMock {
    private val swim = Color(0xFF3FC1E8); private val run = Color(0xFFFF8A3D)

    @Composable private fun Phase(color: Color, title: String, time: String, rate: String, lines: List<String>) {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            Box(Modifier.padding(top = 5.dp).size(10.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(title, color = TextPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Text(rate, color = TextPrimary, fontSize = 15.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
                }
                Text(time, color = TextSecondary, fontSize = 11.sp)
                lines.forEach { Text("• $it", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp)) }
            }
        }
    }

    /** Zeitleiste: Abschnitte wie bei der Zielzeit, Striche = etwas nehmen. */
    @Composable private fun Timeline() {
        val legs = listOf(Triple(swim, 74f, 0), Triple(TextSecondary, 7f, 0), Triple(RecGreen, 396f, 19), Triple(TextSecondary, 5f, 0), Triple(run, 281f, 14))
        Row(Modifier.fillMaxWidth().height(22.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            legs.forEach { (c, w, ticks) ->
                Box(Modifier.weight(w).fillMaxHeight().padding(vertical = 4.dp).clip(RoundedCornerShape(4.dp)).background(c.copy(alpha = 0.35f))) {
                    if (ticks > 0) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        repeat(ticks) { Box(Modifier.width(2.dp).height(10.dp).background(c)) }
                    }
                }
            }
        }
        Text("Jeder Strich = etwas nehmen (Rad alle 20 min, Laufen an jeder Verpflegung)", color = TextSecondary, fontSize = 11.sp)
    }

    @Composable private fun RaceCard() = DarkCard {
        Caps("Verpflegung im Rennen")
        Spacer(Modifier.height(8.dp))
        Text("≈ 800 g Kohlenhydrate", color = TextPrimary, fontSize = 30.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
        Text("7–9 l trinken · 6–8 g Natrium · für 11:47–13:39 h", color = TextSecondary, fontSize = 13.sp)
        Spacer(Modifier.height(12.dp))
        Timeline()
        Spacer(Modifier.height(6.dp))
        Phase(TextPrimary, "Vorher", "Renntag-Morgen", "", listOf(
            "Frühstück 3 h vor dem Start: 150–200 g Kohlenhydrate (z. B. Toast, Honig, Banane)",
            "15 min vor dem Start: 1 Gel und ein paar Schlucke"))
        Phase(swim, "Schwimmen", "1:11–1:17", "–", listOf("Nichts – im Wechsel direkt trinken"))
        Phase(RecGreen, "Rad", "6:26–6:47 · hier wird am meisten gegessen", "80 g/h", listOf(
            "≈ 530 g Kohlenhydrate → 9 × Maltodextrin (60 g)",
            "0,6–0,8 l pro Stunde → 4–5 l, also an jeder Verpflegung eine Flasche",
            "≈ 600 mg Natrium pro Stunde → 13 × Salztablette (300 mg)"))
        Phase(run, "Laufen", "4:02–5:20", "60 g/h", listOf(
            "≈ 270 g Kohlenhydrate – Gels, Cola oder Iso an den Verpflegungsstellen",
            "An jeder Station 150–250 ml trinken, bei Hitze mehr",
            "Magen streikt? Auf Cola und Wasser umsteigen"))
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(CardBg2).padding(12.dp)) {
            Text("🧪  Im Training testen: lange Radeinheiten mit genau dieser Menge fahren – am Renntag nichts Neues.",
                color = TextPrimary, fontSize = 12.sp)
        }
        Spacer(Modifier.height(6.dp))
        Text("Richtwerte aus Sportwissenschaft und deiner geschätzten Zielzeit, keine Ernährungsberatung.", color = TextSecondary, fontSize = 11.sp)
    }

    @Composable private fun PrepCard() = DarkCard {
        Caps("Vorbereitungsrennen")
        Spacer(Modifier.height(10.dp))
        Row {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(RecYellow.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                Text("B", color = RecYellow, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(14.dp))
            Column {
                Text("Volkstriathlon Musterstadt", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text("So, 6. Jun 2027 · noch 189 Tage", color = TextSecondary, fontSize = 12.sp)
                Spacer(Modifier.height(10.dp))
                Text("1,5 / 40 / 10 km", color = TextPrimary, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                Text("Geschätzt 2:35–2:52 h", color = RecYellow, fontSize = 17.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
                Text("Schwimmen 0:28–0:30 · Rad 1:16–1:19 · Laufen 0:49–0:57", color = TextSecondary, fontSize = 11.sp)
                Spacer(Modifier.height(10.dp))
                Row(Modifier.clip(RoundedCornerShape(10.dp)).background(CardBg2).padding(horizontal = 10.dp, vertical = 8.dp)) {
                    Text("🍌", fontSize = 14.sp); Spacer(Modifier.width(8.dp))
                    Column {
                        Text("Verpflegung ≈ 120 g Kohlenhydrate", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text("Rad: 2 × Maltodextrin + 1 Flasche · Laufen: Wasser/Cola an der Station", color = TextSecondary, fontSize = 11.sp)
                    }
                }
            }
        }
    }

    @Test fun mock() = captureRoboImage("build/mock/race_fuel.png") {
        AthleteTheme {
            Column(Modifier.background(Bg).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                PrepCard()
                RaceCard()
            }
        }
    }
}
