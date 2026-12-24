package health.athletedata.app

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.util.Base64
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import health.athletedata.app.ui.AthleteTheme
import health.athletedata.app.ui.FoodSheet
import health.athletedata.app.ui.MealSheet
import health.athletedata.app.ui.NutritionUi
import health.athletedata.app.ui.ShareContent
import health.athletedata.app.ui.ShareStudioDialog
import health.athletedata.app.ui.activityShareContent
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/**
 * Vollbild-Fenster auf einem echten Bildschirm mit Statusleiste, Kamera-Aussparung und Gestenleiste: Alle Knöpfe müssen zu sehen sein.
 * In den normalen Tests gibt es weder Leisten noch Aussparung, dort fällt ein abgeschnittener Rand nicht auf.
 */
@RunWith(AndroidJUnit4::class)
class FullWindowDeviceTest {
    private val ins get() = InstrumentationRegistry.getInstrumentation()
    private lateinit var act: ComponentActivity
    private val open = mutableStateOf(true)

    @Before fun de() { I18n.lang = "de" }
    @After fun close() { if (::act.isInitialized) ins.runOnMainSync { act.finish() } }

    private fun show(content: @Composable () -> Unit) {
        act = ins.startActivitySync(Intent(ins.targetContext, ComponentActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as ComponentActivity
        ins.runOnMainSync { act.enableEdgeToEdge(); act.setContent { AthleteTheme { if (open.value) content() } } }
    }

    private fun studio(ctx: Context): ShareContent {
        val demo = Demo({ n -> ctx.assets.open("demo/$n").bufferedReader().use { it.readText() } }, { LocalDate.now() }, {})
        fun call(n: String, channels: String? = null) = JSONObject(demo.respond(n, JSONObject().put("source_activity_id", "10000000001").apply { channels?.let { put("channels", it) } }))
        return activityShareContent(call("get_activity_detail"), RouteShape.parse(call("get_activity_stream", "lat,lng")), trace = RideStream.parse(call("get_activity_stream", "power,hr")))
    }

    private fun all(n: AccessibilityNodeInfo?, out: MutableList<AccessibilityNodeInfo> = mutableListOf()): List<AccessibilityNodeInfo> {
        if (n != null) { out += n; for (i in 0 until n.childCount) all(n.getChild(i), out) }
        return out
    }
    private fun nodes(text: String) = all(ins.uiAutomation.rootInActiveWindow).filter { it.text?.toString() == text || it.contentDescription?.toString() == text }
    private fun rects(text: String) = nodes(text).map { Rect().also(it::getBoundsInScreen) }
    private fun await(text: String, s: Int = 20): List<Rect> { repeat(s * 4) { rects(text).takeIf { it.isNotEmpty() }?.let { r -> Thread.sleep(700); return rects(text).ifEmpty { r } }; Thread.sleep(250) }; return emptyList() }

    /** Sichtbarer Bereich zwischen Statusleiste und Gestenleiste, aus dem Fenster der App. */
    private fun area(): Rect {
        val r = Rect(); ins.runOnMainSync {
            val v = act.window.decorView; val b = ViewCompat.getRootWindowInsets(v)!!.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            r.set(b.left, b.top, v.width - b.right, v.height - b.bottom) }
        return r
    }

    /** Verkleinertes Bildschirmfoto ins Protokoll, damit man es auch ohne Gerät ansehen kann. */
    private fun photo(name: String) {
        val b = ins.uiAutomation.takeScreenshot()?.copy(Bitmap.Config.ARGB_8888, false) ?: return
        val o = java.io.ByteArrayOutputStream(); Bitmap.createScaledBitmap(b, 480, 480 * b.height / b.width, true).compress(Bitmap.CompressFormat.JPEG, 60, o)
        Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP).chunked(3000).forEachIndexed { i, s -> Log.i(TAG, "BILD $name $i $s"); Thread.sleep(8) }
    }

    private fun check(name: String, vararg texts: String) {
        val found = texts.associateWith { await(it) }; val a = area(); photo(name)
        found.forEach { (t, r) -> Log.i(TAG, "$name: $t $r, sichtbar $a") }
        found.forEach { (t, r) -> assertTrue("$name: $t fehlt", r.isNotEmpty()); r.forEach { assertTrue("$name: $t $it liegt nicht in $a", a.contains(it) && it.height() > 20) } }
    }

    @Test fun studioShowsAllButtons() {
        val c = studio(ins.targetContext); show { ShareStudioDialog(c, onDismiss = { open.value = false }) }
        check("studio", "Einheit teilen", "Speichern", "Video", "Teilen")
        // Mit Tastatur rutscht die Leiste nach oben
        val field = nodes("Titel").ifEmpty { all(ins.uiAutomation.rootInActiveWindow).filter { it.isEditable } }.first(); val before = rects("Speichern").first()
        field.performAction(AccessibilityNodeInfo.ACTION_CLICK); Thread.sleep(2500); photo("studio_tastatur")
        Log.i(TAG, "Tastatur: Speichern $before -> ${rects("Speichern")}")
        ins.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK); Thread.sleep(1200)
        if (!open.value) return
        ins.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK); Thread.sleep(1200)
        assertFalse("Zurück schließt das Studio", open.value); assertEquals(0, nodes("Speichern").size)
    }

    @Test fun videoFromStudio() {
        val c = studio(ins.targetContext); show { ShareStudioDialog(c, onDismiss = { open.value = false }) }
        await("Video"); var n: AccessibilityNodeInfo? = nodes("Video").first(); while (n != null && !n.isClickable) n = n.parent
        assertNotNull(n); n!!.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        assertTrue("Video fertig", await("Dein Video ist fertig", 90).isNotEmpty()); check("video", "Dein Video ist fertig", "Speichern", "Teilen", "Schließen")
    }

    @Test fun foodSheets() {
        val ui = NutritionUi(null); show { FoodSheet(ui) { open.value = false } }
        Thread.sleep(2500); photo("essen"); val a = area(); val r = all(ins.uiAutomation.rootInActiveWindow).filter { it.text != null }.map { it.text to Rect().also(it::getBoundsInScreen) }
        Log.i(TAG, "essen: $a $r"); assertTrue(r.isNotEmpty() && r.all { it.second.isEmpty || a.contains(it.second) })
    }

    @Test fun mealSheet() {
        val m = Nutrition.Meal(java.time.LocalTime.of(12, 30), "lunch", "Nudeln mit Tomatensoße", 620.0, 22.0, 98.0, 14.0, id = "1")
        show { MealSheet(m, NutritionUi(null)) { open.value = false } }
        Thread.sleep(2500); photo("mahlzeit"); val a = area(); val r = all(ins.uiAutomation.rootInActiveWindow).filter { it.text != null }.map { it.text to Rect().also(it::getBoundsInScreen) }
        Log.i(TAG, "mahlzeit: $a $r"); assertTrue(r.isNotEmpty() && r.all { it.second.isEmpty || a.contains(it.second) })
    }

    /** Vorläufig: so sah es bis 3.50.0 aus (zum Vergleich, ohne Bewertung). */
    @Test fun before() {
        val c = studio(ins.targetContext)
        show { androidx.compose.ui.window.Dialog(onDismissRequest = {}, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
            val view = androidx.compose.ui.platform.LocalView.current
            androidx.compose.runtime.SideEffect { (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window?.setLayout(-1, -1) }
            health.athletedata.app.ui.ShareStudio(c) } }
        val r = await("Speichern"); photo("vorher"); Log.i(TAG, "vorher: Speichern $r, sichtbar ${area()}")
    }

    private companion object { const val TAG = "atmeo-fenster" }
}
