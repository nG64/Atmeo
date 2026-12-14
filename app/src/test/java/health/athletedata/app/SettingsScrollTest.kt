package health.athletedata.app

import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.test.core.app.ActivityScenario
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/**
 * Einstellungen: langsames Wischen scrollt sofort, Berührungen gehen nicht an die App dahinter.
 * Bewusst ohne Compose-Testregel: Deren Start wartet auf „alles still“ und blieb in der vollen
 * Testreihe an Animationen früherer Tests hängen. Hier wird die Zeit von Hand weitergedreht.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h866dp-xxhdpi")
class SettingsScrollTest {
    @Before fun de() {
        I18n.lang = "de"
        health.athletedata.app.ui.Motion.enabled = false
        runCatching { androidx.work.WorkManager.initialize(RuntimeEnvironment.getApplication(), androidx.work.Configuration.Builder().setExecutor { it.run() }.build()) }
    }
    @After fun motion() { health.athletedata.app.ui.Motion.enabled = true }

    private fun idle(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    private fun composeRoot(v: View): ViewRootForTest? {
        if (v is ViewRootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) composeRoot(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun find(n: SemanticsNode, text: String): SemanticsNode? {
        if (n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true) return n
        n.children.forEach { c -> find(c, text)?.let { return it } }
        return null
    }

    private fun titleTop(root: ViewRootForTest): Float =
        find(root.semanticsOwner.unmergedRootSemanticsNode, "Einstellungen").also { assertNotNull("Titel fehlt", it) }!!.positionInRoot.y

    @Test fun slowSwipeScrollsAndNothingLeaksBehind() {
        var behind = 0
        // Läuft in der App-Activity (auch im Release-Test ohne Test-Manifest)
        appPrefs(RuntimeEnvironment.getApplication()).edit().clear().putString("lang", "de").putBoolean("onboarded", true).commit()
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        var view: View? = null
        scenario.onActivity { a ->
            a.setContent {
                Box(Modifier.fillMaxSize().clickable { behind++ })
                health.athletedata.app.ui.SettingsDialog("sk_soma_test", health.athletedata.app.notify.NotifySettings(), {}, { _, _ -> }, {})
            }
            view = a.window.decorView
        }
        idle(500)
        val decor = view!!
        val root = composeRoot(decor).also { assertNotNull("keine Compose-Ansicht", it) }!!
        val top0 = titleTop(root)
        val density = decor.resources.displayMetrics.density
        val h = decor.height.toFloat()
        val x = decor.width / 2f

        // langsam, wie mit dem Finger: viele kleine Schritte über 1,2 s
        val down = SystemClock.uptimeMillis()
        fun send(action: Int, y: Float, t: Long) {
            val e = MotionEvent.obtain(down, t, action, x, y, 0)
            decor.dispatchTouchEvent(e); e.recycle()
        }
        val y0 = h * 0.8f; val y1 = h * 0.4f; val steps = 75
        send(MotionEvent.ACTION_DOWN, y0, down)
        for (i in 1..steps) {
            idle(16)
            send(MotionEvent.ACTION_MOVE, y0 + (y1 - y0) * i / steps, down + i * 16L)
        }
        send(MotionEvent.ACTION_UP, y1, down + steps * 16L + 16)
        idle(1000)
        val top1 = titleTop(root)
        assertTrue("nicht gescrollt: $top0 → $top1", top1 < top0 - 100 * density)

        // Tipp in die Mitte darf nicht bei der App dahinter ankommen
        val t = SystemClock.uptimeMillis()
        MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, h / 2, 0).also { decor.dispatchTouchEvent(it); it.recycle() }
        idle(50)
        MotionEvent.obtain(t, t + 50, MotionEvent.ACTION_UP, x, h / 2, 0).also { decor.dispatchTouchEvent(it); it.recycle() }
        idle(500)
        assertEquals(0, behind)
        scenario.close()
    }
}
