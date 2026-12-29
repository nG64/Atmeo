package health.athletedata.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.*
import health.athletedata.app.TyrePressure.Surface
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun TyreScreen(vm: AppViewModel, onBack: () -> Unit) {
    val setup by vm.rideKit.tyres.collectAsState(); val season by vm.season.collectAsState(); val forecast by vm.forecast.collectAsState()
    LaunchedEffect(Unit) { vm.loadSeason(); vm.loadWeather() }
    val scale = remember(season) { vm.rideKit.weight() }
    val rain = remember(forecast) { TyrePressure.rainSoon(forecast, java.time.LocalDateTime.now()) }
    TyreContent(setup, scale, rain, vm.rideKit::setTyres, onBack)
}

@Composable
private fun Stepper(name: String, value: String, less: () -> Unit, more: () -> Unit) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Text(name, color = TextPrimary, fontSize = TextSize.Body, modifier = Modifier.weight(1f))
    IconButton(onClick = less) { Icon(Icons.Filled.Remove, t("$name verringern", "Decrease $name"), tint = TextSecondary) }
    Text(value, color = TextPrimary, fontSize = TextSize.Body, fontFamily = NumberFont, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.width(72.dp))
    IconButton(onClick = more) { Icon(Icons.Filled.Add, t("$name erhöhen", "Increase $name"), tint = TextSecondary) }
}

/** [scale] = letzter Wert der Waage; gilt, solange nichts eingegeben ist. */
@Composable
internal fun TyreContent(setup: TyrePressure.Setup, scale: Double?, rain: Boolean, onChange: (TyrePressure.Setup) -> Unit, onBack: () -> Unit) = ExtraFrame(t("Reifendruck", "Tyre pressure"), onBack) {
    val rider = setup.riderKg ?: scale
    val used = setup.copy(riderKg = rider)
    DarkCard {
        Stepper(t("Du", "You"), rider?.let { "${it.fmt()} kg" } ?: "– kg", { onChange(setup.copy(riderKg = ((rider ?: 75.0) - 1).coerceAtLeast(30.0))) }, { onChange(setup.copy(riderKg = ((rider ?: 74.0) + 1).coerceAtMost(200.0))) })
        Stepper(t("Rad", "Bike"), "${setup.bikeKg.fmt()} kg", { onChange(setup.copy(bikeKg = (setup.bikeKg - 1).coerceAtLeast(5.0))) }, { onChange(setup.copy(bikeKg = (setup.bikeKg + 1).coerceAtMost(30.0))) })
        val widths = listOf(23, 25, 28, 30, 32, 35, 38, 40, 45, 50)
        Stepper(t("Reifenbreite", "Tyre width"), "${setup.widthMm} mm", { onChange(setup.copy(widthMm = widths.lastOrNull { it < setup.widthMm } ?: 23)) }, { onChange(setup.copy(widthMm = widths.firstOrNull { it > setup.widthMm } ?: 50)) })
        @Composable fun chips(items: List<Triple<String, Boolean, TyrePressure.Setup>>) = Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items.forEach { (n, on, next) -> RideChip(n, on, Modifier.weight(1f)) { onChange(next) } }
        }
        chips(listOf(Triple("Tubeless", setup.tubeless, setup.copy(tubeless = true)), Triple(t("Schlauch", "Tube"), !setup.tubeless, setup.copy(tubeless = false))))
        chips(listOf(Surface.SMOOTH to t("Glatt", "Smooth"), Surface.NORMAL to "Normal", Surface.ROUGH to t("Rau", "Rough")).map { (s, n) -> Triple(n, setup.surface == s, setup.copy(surface = s)) })
        chips(listOf(Triple(t("Trocken", "Dry"), !setup.wet, setup.copy(wet = false)), Triple(t("Nass", "Wet"), setup.wet, setup.copy(wet = true))))
    }
    val r = TyrePressure.of(used)
    DarkCard {
        if (r == null) RideText(t("Stell oben dein Gewicht ein, dann steht hier ein Startwert.", "Set your weight above to get a starting point."), color = TextPrimary)
        else {
            Bike()
            Spacer(Modifier.height(10.dp))
            // Hinterrad links, Vorderrad rechts (Fahrtrichtung rechts)
            Row(Modifier.fillMaxWidth()) {
                listOf(t("hinten", "rear") to r.rear, t("vorne", "front") to r.front).forEach { (where, bar) ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { RideText(where); RideNumber(bar.fmt(1), "bar", 36.sp) }
                }
            }
            Spacer(Modifier.height(12.dp))
            RideText(t("Startwert zum Ausprobieren. Beachte immer den Höchstdruck auf Reifen und Felge.", "A starting point to try. Always respect the maximum pressure printed on tyre and rim."))
            RideText(t("Hakenlose Felgen: höchstens 5,0 bar.", "Hookless rims: 5.0 bar at most."), Modifier.padding(top = 4.dp))
            if (rain) {
                Spacer(Modifier.height(12.dp))
                val wet = TyrePressure.of(used.copy(wet = true))!!; val dry = TyrePressure.of(used.copy(wet = false))!!
                RideHint(if (setup.wet) t("In den nächsten 24 Stunden ist Regen wahrscheinlich. „Nass“ ist schon eingerechnet.", "Rain is likely in the next 24 hours. “Wet” is already included.")
                    else t("In den nächsten 24 Stunden ist Regen wahrscheinlich: etwa ${(dry.rear - wet.rear).fmt(1)} bar weniger.", "Rain is likely in the next 24 hours: about ${(dry.rear - wet.rear).fmt(1)} bar less."), LoadBlue, Sym.Drop)
            }
        }
    }
    RideText(t("Deine Eingaben bleiben auf diesem Handy gespeichert.", "Your entries stay saved on this phone."))
}

/** Schlichtes Rennrad als Strichzeichnung. */
@Composable
private fun Bike() {
    val line = TextSecondary; val tyre = Teal
    Canvas(Modifier.fillMaxWidth().height(150.dp)) {
        val r = 56.dp.toPx(); val y = size.height - r - 4.dp.toPx()
        val h = Offset(size.width * 0.25f, y); val v = Offset(size.width * 0.75f, y)
        for (m in listOf(h, v)) {
            for (i in 0 until 12) { val a = i * PI.toFloat() / 6f; drawLine(line.copy(alpha = 0.3f), m, m + Offset(cos(a), sin(a)) * (r - 6.dp.toPx()), 1.dp.toPx()) }
            drawCircle(tyre, r, m, style = Stroke(5.dp.toPx()))
            drawCircle(line, 4.dp.toPx(), m)
        }
        val d = v.x - h.x
        val crank = Offset(h.x + d * 0.40f, y); val saddle = Offset(h.x + d * 0.30f, y - r * 1.15f); val bar = Offset(h.x + d * 0.79f, y - r * 1.10f)
        fun l(a: Offset, b: Offset) = drawLine(line, a, b, 3.dp.toPx(), StrokeCap.Round)
        l(h, crank); l(crank, saddle); l(saddle, h); l(saddle, bar); l(crank, bar); l(bar, v)
        val post = saddle + Offset(-4.dp.toPx(), -12.dp.toPx())
        l(saddle, post); l(post + Offset(-10.dp.toPx(), 0f), post + Offset(12.dp.toPx(), 0f))
        val stem = bar + Offset(-3.dp.toPx(), -10.dp.toPx())
        l(bar, stem); l(stem, stem + Offset(18.dp.toPx(), 0f)); l(stem + Offset(18.dp.toPx(), 0f), stem + Offset(18.dp.toPx(), 12.dp.toPx()))
        drawCircle(line, 9.dp.toPx(), crank, style = Stroke(2.dp.toPx()))
    }
}
