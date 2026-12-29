package health.athletedata.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import health.athletedata.app.ui.*
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Gemeinsames Gerüst für Bild- und Ablauf-Tests der zusätzlichen Seiten. Alle Daten erfunden. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h900dp-420dpi")
abstract class IdeaBase {
    @get:Rule(order = -1) val freshCompose = FreshCompose()
    @get:Rule(order = 0) val testActivity = object : org.junit.rules.ExternalResource() {
        override fun before() {
            val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
            val cn = android.content.ComponentName(app, androidx.activity.ComponentActivity::class.java)
            val pm = org.robolectric.Shadows.shadowOf(app.packageManager)
            pm.addActivityIfNotPresent(cn)
            pm.addIntentFilterForActivity(cn, android.content.IntentFilter(android.content.Intent.ACTION_MAIN).apply { addCategory(android.content.Intent.CATEGORY_LAUNCHER) })
        }
    }
    @get:Rule(order = 1) val rule = createComposeRule()
    protected val app: android.app.Application get() = RuntimeEnvironment.getApplication()

    @Before fun baseBefore() { I18n.lang = System.getenv("ATMEO_LANG") ?: "de"; ThemeState.mode = "dark"; ThemeState.dynamic = false; Motion.enabled = false; Detail.preview(false) }
    @After fun baseAfter() { I18n.lang = "de"; ThemeState.mode = "dark"; Motion.enabled = true; Detail.preview(false); appPrefs(app).edit().clear().commit() }

    /** ViewModel mit den Demo-Daten. */
    protected fun demo(): AppViewModel { Demo.begin(appPrefs(app)); return AppViewModel(app) }
    /** Zeigt [content] mit Zugang zum ViewModel; zusätzliche Seiten (vm.openExtra) liegen darüber. Nur einmal je Test aufrufen. */
    protected fun show(vm: AppViewModel? = null, content: @Composable () -> Unit) = rule.setContent { AthleteTheme {
        CompositionLocalProvider(LocalVm provides vm) { Column(Modifier.fillMaxSize().background(Bg)) { content() }; vm?.let { ExtraHost(it) } } } }
    protected fun snap(file: String) { rule.waitForIdle(); rule.onRoot().captureRoboImage("build/screenshots/$file.png") }
    protected fun until(what: String, ok: () -> Boolean) { repeat(200) { rule.waitForIdle(); if (ok()) return; Thread.sleep(50) }; throw AssertionError("nicht erreicht: $what") }
    protected fun shows(m: SemanticsMatcher) = rule.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()
    protected fun back() { rule.onAllNodes(hasContentDescription(t("Zurück", "Back"))).onFirst().performClick(); rule.waitForIdle() }
}
