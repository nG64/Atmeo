package health.athletedata.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.github.takahirom.roborazzi.captureRoboImage
import health.athletedata.app.ui.AthleteTheme
import health.athletedata.app.ui.Bg
import health.athletedata.app.ui.SleepContent
import health.athletedata.app.ui.TodayContent
import health.athletedata.app.ui.ToolsList
import health.athletedata.app.ui.TrainingContent
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h1800dp-xxhdpi")
class ScreenshotTest {
    private fun res(name: String) = javaClass.classLoader!!.getResource(name)!!.readText()
    private fun json(name: String) = JSONObject(res(name))

    private fun shot(file: String, content: @Composable () -> Unit) =
        captureRoboImage("build/screenshots/$file.png") {
            AthleteTheme { Column(Modifier.fillMaxSize().background(Bg)) { content() } }
        }

    @Test fun today() = shot("1_heute") {
        val sleep = json("sleep.json").getJSONArray("nights").getJSONObject(0)
        TodayContent(TodayData(json("readiness.json"), json("pmc.json"), sleep, emptyList()))
    }

    /** Wie in der App: mit oberer Leiste, damit der Abstand geprüft wird. */
    @OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
    @Test fun todayWithTopBar() = shot("0_heute_mit_leiste") {
        val r = json("readiness.json").put("readiness_score", 83).put("recovery_score", 86).put("verdict", "steady")
            .put("recovery_components", JSONObject("{\"hrv\":12.9,\"rhr\":8.7,\"sleepContribution\":6.6,\"sleepDebt\":-7.3}"))
        val p = json("pmc.json").put("form_status", "slightly fresh").put("tsb", 10.9)
        val sleep = json("sleep.json").getJSONArray("nights").getJSONObject(1)
        androidx.compose.material3.Scaffold(
            containerColor = Bg,
            topBar = { androidx.compose.material3.TopAppBar(title = { androidx.compose.material3.Text("Heute") }) },
        ) { pad ->
            val today = java.time.LocalDate.now().toString()
            val acts = JSONObject(res("activities.json").replace("TODAY", today))
            val plan = JSONObject(res("plan.json").replace("TODAY", today).replace("TOMORROW", java.time.LocalDate.now().plusDays(1).toString()))
            health.athletedata.app.ui.LoadContent(Load.Ok(TodayData(r, p, sleep, emptyList(), acts, plan)), Modifier.padding(pad), onRetry = {}) {
                TodayContent(it)
            }
        }
    }

    @Test fun rideDetail() = shot("5_einheit_rad") {
        health.athletedata.app.ui.ActivityContent(json("ride_detail.json"))
    }

    @Test fun rideDetailTailwind() = shot("5b_einheit_rueckenwind") {
        health.athletedata.app.ui.ActivityContent(json("ride_detail_tail.json"))
    }

    @Test fun strengthDetail() = shot("6_einheit_kraft") {
        health.athletedata.app.ui.ActivityContent(json("strength_detail.json"))
    }

    @org.junit.Before fun berlin() { java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/Berlin")) }

    @Test fun hrvTrend() = shot("7_verlauf_hrv") {
        health.athletedata.app.ui.MetricContent(json("daily.json"), health.athletedata.app.ui.KeyMetric.HRV)
    }

    @Test fun sleepTrend() = shot("8_verlauf_schlaf") {
        health.athletedata.app.ui.MetricContent(json("daily.json"), health.athletedata.app.ui.KeyMetric.SLEEP)
    }

    @Test fun nightDetail() = shot("9_nacht") {
        health.athletedata.app.ui.NightContent(json("night.json"), Load.Ok(json("night_timeline.json")))
    }

    @Test fun settings() = shot("10_einstellungen") {
        health.athletedata.app.ui.SettingsContent("sk_soma_test", health.athletedata.app.notify.NotifySettings(), {}, { _, _ -> }, {})
    }

    private fun season(): Season {
        val rows = json("history.json").getJSONArray("rows").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
        // Ziel 110 wie in der athletedata-App, Saisonstart 23.11. mit echtem CTL 75,1
        return Season("Challenge Roth", "Langdistanz-Triathlon", java.time.LocalDate.of(2027, 7, 4), 110.0,
            java.time.LocalDate.of(2026, 11, 23), 75.1, Season.dayPoints(rows), Season.plannedWeekly(json("plan120.json")))
    }

    @Test fun seasonScreen() = shot("11_saison") { health.athletedata.app.ui.SeasonContent(season()) }

    @Test fun infoForm() = shot("12_info_form") {
        val ctx = JSONObject().put("tsb", -14.9).put("ctl", 73).put("atl", 87.9)
        androidx.compose.foundation.layout.Box(Modifier.padding(24.dp)) {
            androidx.compose.foundation.layout.Column(
                Modifier.background(health.athletedata.app.ui.CardBg2, androidx.compose.foundation.shape.RoundedCornerShape(24.dp)).padding(24.dp)
            ) {
                androidx.compose.material3.Text("Form (TSB)", color = health.athletedata.app.ui.TextPrimary, fontSize = 22.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                androidx.compose.foundation.layout.Spacer(Modifier.padding(8.dp))
                health.athletedata.app.ui.InfoContent(health.athletedata.app.ui.Info.FORM, health.athletedata.app.ui.formExtra(10.9, ctx))
            }
        }
    }

    @Test fun coachWelcome() = shot("13_coach_start") {
        health.athletedata.app.ui.CoachChat(CoachState(), {}, {})
    }

    @Test fun coachChat() = shot("14_coach_chat") {
        val answer = "Ja, heute passt ein normales bis forderndes Training. Deine **Bereitschaft liegt bei 83 %** – " +
            "deine HRV ist mit 55 ms deutlich über deinem Schnitt (49), der Ruhepuls mit 44 etwas darunter. Beides spricht für gute Erholung.\n\n" +
            "Worauf ich achten würde:\n" +
            "- **Schlafschuld 3:40 h** – geh heute möglichst früh ins Bett.\n" +
            "- Mit 4:16 h Rad und Kraft hast du heute schon viel gemacht; deine Form fällt dadurch auf etwa −15. Das ist ein guter Trainingsreiz, morgen also eher locker.\n" +
            "- Für Roth bist du in der **Grundlagenphase**: viel ruhiges Training in Zone 2 bringt dich gerade am weitesten."
        health.athletedata.app.ui.CoachChat(
            CoachState(
                messages = listOf(
                    ChatMessage(true, "Soll ich heute hart trainieren?"),
                    ChatMessage(false, answer, listOf("get_athlete_context", "get_readiness_today", "get_activity_detail", "get_pmc_status")),
                    ChatMessage(false, "Ältere Teile des Gesprächs wurden zusammengefasst – der Coach erinnert sich an das Wichtigste.", note = true),
                    ChatMessage(true, "Und was steht morgen an?"),
                    ChatMessage(false, ""),
                ),
                busy = true, currentTool = "get_planned_workouts",
                since = java.time.LocalDate.of(2026, 11, 28).atStartOfDay(java.time.ZoneId.of("Europe/Berlin")).toInstant().toEpochMilli(),
            ),
            {}, {},
        )
    }

    @Test fun sleep() = shot("2_schlaf") { SleepContent(json("sleep.json")) }

    @Test fun training() = shot("3_training") { TrainingContent(json("training.json")) }

    @Test fun tools() = shot("4_tools") {
        val tools = res("tools.txt").trim().split(Regex("\\s+")).map { ToolInfo(it, "", null) }
        ToolsList(
            ToolsData(tools, setOf("garmin", "google_calendar", "google_health", "hevy", "rouvy", "whoop", "withings")),
            onSelect = {}, initiallyExpanded = listOf("f_SLEEP"),
        )
    }
}
