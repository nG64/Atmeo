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
import health.athletedata.app.ui.GearContent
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

    /** Gespeichert, weil Hintergrundaufgaben der App die Sprache mitten im Test neu laden. */
    @Before fun de() = I18n.save(appPrefs(ins.targetContext), "de")
    @After fun close() { if (::act.isInitialized) ins.runOnMainSync { act.finish() } }

    private fun show(content: @Composable () -> Unit) {
        act = ins.startActivitySync(Intent(ins.targetContext, ComponentActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as ComponentActivity
        // Beim allerersten Start liest die App ihre Sprache im Hintergrund ein: erst danach festlegen
        Thread.sleep(1500); ins.runOnMainSync { I18n.lang = "de"; act.enableEdgeToEdge(); act.setContent { AthleteTheme { if (open.value) content() } } }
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
    /** Ab Android 14 merkt sich die Abfrage alte Stände der Oberfläche. */
    private fun root(): AccessibilityNodeInfo? { if (android.os.Build.VERSION.SDK_INT >= 34) ins.uiAutomation.clearCache(); return ins.uiAutomation.rootInActiveWindow }
    /** Mit dem Finger ein Stück nach oben wischen, wie in der Hand. */
    private fun swipeUp() { val a = area(); val x = a.centerX(); val y = a.top + a.height() * 7 / 10
        ins.uiAutomation.executeShellCommand("input swipe $x $y $x ${y - a.height() / 5} 400").use { android.os.ParcelFileDescriptor.AutoCloseInputStream(it).readBytes() }; Thread.sleep(900) }
    /** Alle Texte mit ihrer Lage; direkt nach dem Bildschirmfoto antwortet der Emulator manchmal noch leer. */
    private fun texts(): List<Pair<CharSequence, Rect>> { fun now() = all(root()).filter { it.text != null }.map { it.text to Rect().also(it::getBoundsInScreen) }
        val end = System.currentTimeMillis() + 15_000; var r = now(); while (r.isEmpty() && System.currentTimeMillis() < end) { Thread.sleep(250); r = now() }; return r }
    private fun nodes(text: String) = all(root()).filter { it.text?.toString() == text || it.contentDescription?.toString() == text }
    private fun rects(text: String) = nodes(text).map { Rect().also(it::getBoundsInScreen) }
    private fun await(text: String, s: Int = 20): List<Rect> { repeat(s * 4) { rects(text).takeIf { it.isNotEmpty() }?.let { r -> Thread.sleep(700); return rects(text).ifEmpty { r } }; Thread.sleep(250) }; return emptyList() }

    /** Sichtbarer Bereich zwischen Statusleiste und Gestenleiste, aus dem Fenster der App. */
    private fun area(): Rect {
        val r = Rect(); ins.runOnMainSync {
            val v = act.window.decorView; val b = ViewCompat.getRootWindowInsets(v)!!.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            r.set(b.left, b.top, v.width - b.right, v.height - b.bottom) }
        return r
    }

    private fun tap(text: String) { await(text); var n: AccessibilityNodeInfo? = nodes(text).first(); while (n != null && !n.isClickable) n = n.parent
        assertNotNull(text, n); n!!.performAction(AccessibilityNodeInfo.ACTION_CLICK); Thread.sleep(900) }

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

    /** In die Galerie speichern geht ab Android 10. */
    private val save = if (Share.canSave) arrayOf("Speichern") else emptyArray()

    /** Zuerst stehen drei fertige Vorschläge da; ein Tipp darunter öffnet das ganze Studio. */
    private fun toStudio() { assertTrue("Vorschläge", await("Alle Stile, Foto und Anpassen", 20).isNotEmpty()); Thread.sleep(1500); photo("vorschlaege"); tap("Alle Stile, Foto und Anpassen"); assertTrue("Studio", await("Format", 20).isNotEmpty()); Thread.sleep(800) }

    @Test fun studioShowsAllButtons() {
        val c = studio(ins.targetContext); show { ShareStudioDialog(c, onDismiss = { open.value = false }) }
        toStudio(); check("studio", "Einheit teilen", "Stil", "Format", "Inhalt", "Foto", *save, "Video", "Teilen")
        // Jeder Bereich öffnet sich, die Knöpfe bleiben stehen; Zurück schließt erst den Bereich
        for (x in listOf("Format", "Foto", "Stil", "Inhalt")) { tap(x); check("studio_${x.lowercase()}", *save, "Video", "Teilen", if (x == "Stil") "Komplett hell" else x) }
        ins.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK); Thread.sleep(1200); assertTrue("Zurück schließt nur den Bereich", open.value); tap("Inhalt")
        // Mit Tastatur rutscht die Leiste nach oben
        fun fields() = all(root()).filter { it.isEditable && it.isVisibleToUser }
        repeat(8) { if (fields().isEmpty()) swipeUp() }
        photo("studio_unten"); assertTrue("Textfeld nach dem Scrollen", fields().isNotEmpty())
        val field = fields().first(); val before = rects("Video").first()
        field.performAction(AccessibilityNodeInfo.ACTION_CLICK); Thread.sleep(2500); photo("studio_tastatur")
        Log.i(TAG, "Tastatur: Video $before -> ${rects("Video")}")
        assertTrue("Teilen bleibt über der Tastatur", rects("Teilen").isNotEmpty())
        // Tastatur, Bereich und Studio schließen sich nacheinander
        repeat(3) { if (open.value) { ins.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK); Thread.sleep(1200) } }
        assertFalse("Zurück schließt das Studio", open.value); assertEquals(0, nodes("Video").size)
    }

    @Test fun videoFromStudio() {
        val c = studio(ins.targetContext); show { ShareStudioDialog(c, onDismiss = { open.value = false }) }
        toStudio(); tap("Video")
        assertTrue("Video fertig", await("Dein Video ist fertig", 90).isNotEmpty()); check("video", "Dein Video ist fertig", *save, "Teilen", "Schließen")
    }

    /** App verlassen, während der Film entsteht: Er wird trotzdem fertig, und eine Nachricht meldet es. */
    @Test fun videoGoesOnInBackground() {
        val ctx = ins.targetContext; val nm = ctx.getSystemService(android.app.NotificationManager::class.java); nm.cancelAll()
        if (android.os.Build.VERSION.SDK_INT >= 33) ins.uiAutomation.grantRuntimePermission(ctx.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
        val c = studio(ctx); show { ShareStudioDialog(c, onDismiss = { open.value = false }) }
        toStudio(); tap("Video"); val started = System.currentTimeMillis(); while (!FilmJob.working && System.currentTimeMillis() - started < 15_000) Thread.sleep(50)
        assertTrue("Film läuft", FilmJob.working); ins.uiAutomation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME)
        var service = false; val end = System.currentTimeMillis() + 120_000
        while (nm.activeNotifications.none { it.id == FilmService.DONE } && System.currentTimeMillis() < end) { service = service || nm.activeNotifications.any { it.id == 7301 }; Thread.sleep(200) }
        val done = nm.activeNotifications.firstOrNull { it.id == FilmService.DONE }; Log.i(TAG, "hintergrund: dienst=$service fertig nach ${System.currentTimeMillis() - started} ms, ${FilmJob.now.value?.state}")
        assertEquals("Dein Video ist fertig", done?.notification?.extras?.getCharSequence("android.title")?.toString()); assertTrue(((FilmJob.now.value?.state as? health.athletedata.app.ui.FilmState.Ready)?.file?.length() ?: 0) > 50_000)
        nm.cancelAll(); FilmJob.stop()
    }

    @Test fun foodSheets() {
        val ui = NutritionUi(null); show { FoodSheet(ui) { open.value = false } }
        Thread.sleep(2500); photo("essen"); val a = area(); val r = texts()
        Log.i(TAG, "essen: $a $r"); assertTrue(r.isNotEmpty() && r.all { it.second.isEmpty || a.contains(it.second) })
    }

    @Test fun gearDialog() {
        show { GearContent(emptyList(), editing = true) }
        Thread.sleep(2500); photo("material"); val a = area(); val r = texts()
        Log.i(TAG, "material: $a $r"); assertTrue(r.any { "${it.first}" == "Speichern" } && r.all { it.second.isEmpty || a.contains(it.second) })
    }

    @Test fun mealSheet() {
        val m = Nutrition.Meal(java.time.LocalTime.of(12, 30), "lunch", "Nudeln mit Tomatensoße", 620.0, 22.0, 98.0, 14.0, id = "1")
        show { MealSheet(m, NutritionUi(null)) { open.value = false } }
        Thread.sleep(2500); photo("mahlzeit"); val a = area(); val r = texts()
        Log.i(TAG, "mahlzeit: $a $r"); assertTrue(r.isNotEmpty() && r.all { it.second.isEmpty || a.contains(it.second) })
    }

    private companion object { const val TAG = "atmeo-fenster" }
}
