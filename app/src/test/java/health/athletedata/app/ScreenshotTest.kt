package health.athletedata.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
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
