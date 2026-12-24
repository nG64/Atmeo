package health.athletedata.app

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/** Die echte App im Demo-Modus auf breiten Bildschirmen: Navigation links, Karten zweispaltig. Bilder in build/demo/<name>_*.png. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class WideShots {
    @get:Rule(order = -1) val freshCompose = FreshCompose()
    @get:Rule val compose = createEmptyComposeRule()

    @org.junit.Before fun work() {
        val ctx = RuntimeEnvironment.getApplication()
        // Die ViewModel-Fabrik merkt sich die Application des ersten Tests im Prozess – sonst läse die App dessen Einstellungen
        val f = androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory::class.java
        f.declaredFields.filter { java.lang.reflect.Modifier.isStatic(it.modifiers) && it.type == f }.forEach { it.isAccessible = true; it.set(null, null) }
        runCatching { androidx.work.WorkManager.initialize(ctx, androidx.work.Configuration.Builder().setExecutor { it.run() }.build()) }
    }

    private fun settle(n: Int = 12) = repeat(n) { ShadowLooper.idleMainLooper(); Thread.sleep(100); compose.waitForIdle() }

    private fun wide(name: String, open: String? = null, body: (shot: (String) -> Unit) -> Unit) {
        val ctx = RuntimeEnvironment.getApplication()
        val p = appPrefs(ctx)
        p.edit().clear().putString("lang", "de").putInt("tour_v", 99).putBoolean("onboarded", true).putBoolean(Demo.PREF, true).commit()
        val i = android.content.Intent(ctx, MainActivity::class.java).apply { open?.let { putExtra("open", it) } }
        ActivityScenario.launch<MainActivity>(i).use {
            settle(20)
            body { n -> compose.onRoot().captureRoboImage("build/demo/${name}_$n.png") }
        }
        Demo.end(p)
    }

    private fun tab(name: String) { compose.onAllNodesWithText(name)[0].performClick(); settle() }

    private fun tabs(name: String) = wide(name) { shot ->
        shot("1_heute")
        tab("Plan"); shot("2_plan")
        tab("Ernährung"); shot("3_ernaehrung")
        tab("Schlaf"); shot("4_schlaf")
        tab("Fortschritt"); shot("5_fortschritt")
        compose.onAllNodesWithContentDescription("Einstellungen")[0].performClick(); settle(); shot("6_einstellungen")
    }

    @Config(qualifiers = "w1280dp-h800dp-land-xhdpi") @Test fun tablet() = tabs("tablet")
    @Config(qualifiers = "w800dp-h1280dp-port-xhdpi") @Test fun tabletPortrait() = tabs("tablethoch")
    @Config(qualifiers = "w891dp-h411dp-land-xhdpi") @Test fun landscape() = tabs("quer")
    @Config(qualifiers = "w891dp-h411dp-land-xhdpi") @Test fun landscapeStory() = wide("quer", "recap") { it("7_story") }
    @Config(qualifiers = "w1280dp-h800dp-land-xhdpi") @Test fun tabletStory() = wide("tablet", "recap") { it("7_story") }
}
