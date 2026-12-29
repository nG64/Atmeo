package health.athletedata.app

import health.athletedata.app.ui.*
import org.junit.Test
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalTime

class RaceShots : IdeaBase() {
    private val today = LocalDate.of(2027, 1, 16)
    private fun page(title: String, content: @androidx.compose.runtime.Composable () -> Unit) = show { ExtraFrame(title, {}, content) }

    @Config(qualifiers = "w411dp-h900dp-420dpi")
    @Test fun n11() {
        val ride = CheatSheet.slip("ride", "Langdistanz Musterstadt", 180.0, 5.4 * 3600, 185, null, 80, CheatSheet.Food("Gel", 25.0))
        page("Spickzettel") { CheatSheetContent(ride, CheatSheet.slip("run", "Langdistanz Musterstadt", 42.2, 4.0 * 3600, null, 341.0, 60, null)) }
        snap("n11_zettel")
    }

    @Config(qualifiers = "w411dp-h900dp-420dpi")
    @Test fun n12() {
        ThemeState.mode = "light"
        val points = FanCard.points(listOf("swim" to 4400.0, "t1" to 420.0, "ride" to 19500.0, "t2" to 270.0, "run" to 15400.0), 180.0, 42.2)
        page("Für deine Fans") { FanContent("Langdistanz Musterstadt", LocalDate.of(2027, 7, 4), LocalTime.of(6, 45), points,
            FanCard.Setup(mapOf("swim" to "Wechselzone am See", "ride1" to "Ortsmitte", "finish" to "Stadion"), true, "1234"), "Alex") }
        snap("n12_fans")
    }

    private fun sessions(end: LocalDate, scale: Double) = (0L..300L step 2).map { i ->
        val d = end.minusDays(i); val (sport, km) = when ((i / 2 % 3).toInt()) { 0 -> "ride" to 60.0 + i % 50; 1 -> "run" to 12.0 + i % 9; else -> "swim" to 2.5 }
        Progress.Session(d.toString(), "Einheit", km * scale, 95.0 * scale, sport)
    }

    @Config(qualifiers = "w411dp-h1000dp-420dpi")
    @Test fun n13() {
        val goal = LocalDate.of(2027, 7, 4); val past = LocalDate.of(2026, 7, 5)
        fun days(race: LocalDate, end: LocalDate, add: Double) = generateSequence(race.minusWeeks(40)) { it.plusDays(1) }.takeWhile { it <= end }
            .mapIndexed { i, d -> DayPoint(d, 38 + i * 0.18 + add + 3 * kotlin.math.sin(i / 9.0), null) }.toList()
        page("Vorbereitung im Vergleich") { PrepContent(goal, past, today, days(goal, today, 7.0), sessions(today, 1.1), days(past, past, 0.0), sessions(past, 1.0)) }
        snap("n13_vergleich")
    }

    @Config(qualifiers = "w411dp-h900dp-420dpi")
    @Test fun n14() {
        ThemeState.mode = "light"
        val day = LocalDate.of(2027, 9, 20)
        val list = (0L..990L step 2).map { i -> val d = day.minusDays(i); Progress.Session(d.toString(), "Fahrt", (20.0 + 40 * kotlin.math.max(0.0, kotlin.math.sin((d.dayOfYear - 60) / 365.0 * 6.28)) + i % 37) * (1 + (d.year - 2025) * 0.18), 90.0, "ride") }
        page("Dein Jahr als Kurve") { YearCurveContent(list, day, LocalDate.of(2025, 1, 1), false, false, null, listOf(OwnGoals.Goal(OwnGoals.What.HOURS, true, 350.0))) }
        snap("n14_jahr")
    }

    @Config(qualifiers = "w411dp-h640dp-420dpi")
    @Test fun n15() {
        val times = (0..200).map { i ->
            val d = today.minusDays(i.toLong())
            val hour = if (d.dayOfWeek.value >= 6) 9 + i % 3 else listOf(6, 17, 18, 18, 19)[i % 5]
            d.atTime(hour, 15).atZone(java.time.ZoneId.systemDefault())
        }
        page("Wann du trainierst") { WhenTrainContent(WhenTrain.Data(times, 214)) }
        snap("n15_zeiten")
    }
}
