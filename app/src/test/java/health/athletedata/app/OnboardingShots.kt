package health.athletedata.app

import com.github.takahirom.roborazzi.captureRoboImage
import health.athletedata.app.ui.AthleteTheme
import org.json.JSONObject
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
        appPrefs(app).edit().clear().apply(); I18n.lang = "de"
        AthleteTheme { health.athletedata.app.ui.OnboardingScreen(AppViewModel(app), i, key, apps, Load.Ok(season())) {} }
    }

    @Test fun s1() = step(0)
    @Test fun s2() = step(1, "sk_soma_beispiel1234567890", apps)
    @Test fun s3() = step(2, "sk_soma_beispiel1234567890", apps)
    @Test fun s4() = step(3, "sk_soma_beispiel1234567890", apps)
    @Test fun s5() = step(4, "sk_soma_beispiel1234567890", apps)
}
