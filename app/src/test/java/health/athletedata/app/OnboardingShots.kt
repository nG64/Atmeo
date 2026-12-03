package health.athletedata.app

import com.github.takahirom.roborazzi.captureRoboImage
import health.athletedata.app.ui.AthleteTheme
import org.json.JSONObject
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import androidx.compose.ui.unit.sp
import health.athletedata.app.ui.tourTarget
import androidx.compose.ui.unit.dp
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** Bilder vom Einrichtungs-Assistenten in Handy-Größe (Beispieldaten). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h866dp-xxhdpi")
class OnboardingShots {
    private val apps = listOf("garmin", "google-calendar", "hevy", "rouvy", "withings")
    private fun season(): Season {
        val rows = JSONObject(javaClass.classLoader!!.getResource("history.json")!!.readText()).getJSONArray("rows").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
        return Season("Langdistanz Musterstadt", "Langdistanz-Triathlon", LocalDate.of(2027, 7, 4), 110.0, LocalDate.of(2026, 11, 23), 75.1, Season.dayPoints(rows), emptyMap())
    }

    private fun step(i: Int, key: String = "", apps: List<String>? = null) = captureRoboImage("build/onboarding/${i + 1}.png") {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        appPrefs(app).edit().clear().apply(); I18n.lang = "de"; health.athletedata.app.ui.Motion.enabled = false; health.athletedata.app.ui.ThemeState.mode = "dark"
        AthleteTheme { health.athletedata.app.ui.OnboardingScreen(AppViewModel(app), i, key, apps, Load.Ok(season())) {} }
    }

    @Test fun s1() = step(0)
    @Test fun s2() = step(1, "sk_soma_beispiel1234567890", apps)
    @Test fun s3() = step(2, "sk_soma_beispiel1234567890", apps)
    @Test fun s4() = step(3, "sk_soma_beispiel1234567890", apps)
    @Test fun s5() = step(4, "sk_soma_beispiel1234567890", apps)
    @Test fun s4b() = captureRoboImage("build/onboarding/4b.png") {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        appPrefs(app).edit().clear().apply(); I18n.lang = "de"; health.athletedata.app.ui.Motion.enabled = false; health.athletedata.app.ui.ThemeState.mode = "dark"
        AthleteTheme { health.athletedata.app.ui.OnboardingScreen(AppViewModel(app), 3, "sk_soma_x", apps, Load.Error("keins")) {} }
    }
    @Test fun s6() = captureRoboImage("build/onboarding/6.png") {
        I18n.lang = "de"; health.athletedata.app.ui.Motion.enabled = false; health.athletedata.app.ui.ThemeState.mode = "dark"
        AthleteTheme { health.athletedata.app.ui.FinishOverlay(true) {} }
    }
    private fun tour(file: String, page: Int, warn: Boolean) = captureRoboImage("build/onboarding/$file.png") {
        I18n.lang = "de"; health.athletedata.app.ui.Motion.enabled = false; health.athletedata.app.ui.ThemeState.mode = "dark"
        val r = JSONObject(javaClass.classLoader!!.getResource("readiness.json")!!.readText()).put("readiness_score", 83).put("recovery_score", 86)
        val p = JSONObject(javaClass.classLoader!!.getResource("pmc.json")!!.readText())
        val sl = JSONObject(javaClass.classLoader!!.getResource("sleep.json")!!.readText()).getJSONArray("nights").getJSONObject(1)
        val w = if (warn) Weather.Warning("Schlaf-Score auffällig", "Schlaf-Score liegt deutlich außerhalb deines Normalbereichs. Achte auf Anzeichen wie Halskratzen oder Müdigkeit und trainiere heute eher locker.", emptyList()) else null
        AthleteTheme {
            androidx.compose.foundation.layout.Box {
                androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.padding(top = 30.dp)) {
                    health.athletedata.app.ui.TodayContent(TodayData(r, p, sl, emptyList(), null, null), name = "Alex", season = season(), hour = 7, warning = w)
                }
                // Platzhalter für die Navigationsleiste mit dem Ernährungs-Tab
                androidx.compose.foundation.layout.Row(androidx.compose.ui.Modifier.align(androidx.compose.ui.Alignment.BottomCenter).fillMaxWidth().height(80.dp).background(health.athletedata.app.ui.CardBg)) {
                    repeat(5) { k -> androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.weight(1f).fillMaxHeight().then(if (k == 2) androidx.compose.ui.Modifier.tourTarget("nutrition") else androidx.compose.ui.Modifier), contentAlignment = androidx.compose.ui.Alignment.Center) {
                        androidx.compose.material3.Text(listOf("Heute", "Plan", "Ernährung", "Schlaf", "Fortschritt")[k], color = health.athletedata.app.ui.TextSecondary, fontSize = 12.sp)
                    } }
                }
                health.athletedata.app.ui.TourOverlay(0, startAt = page) {}
            }
        }
    }
    @Test fun s7() = tour("7", 0, false)
    @Test fun tour4() = tour("7d", 2, true)
    @Test fun tour5() = tour("7e", 4, true)
    @Test fun tour5ohne() = tour("7f", 4, false)
}
