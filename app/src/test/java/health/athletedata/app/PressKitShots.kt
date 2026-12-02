package health.athletedata.app

import org.json.JSONObject
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Teilen-Karten auf Englisch (Beispieldaten) für Vorstellungen der App – nach build/presskit. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class PressKitShots {
    private fun json(name: String) = JSONObject(javaClass.classLoader!!.getResource(name)!!.readText())
    private fun save(name: String, b: android.graphics.Bitmap) {
        val f = java.io.File("build/presskit/$name.png"); f.parentFile!!.mkdirs()
        f.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }
    @Before fun en() { I18n.lang = "en" }
    @After fun de() { I18n.lang = "de" }

    @Test fun shareCards() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        save("share_session", Share.activity(ctx, health.athletedata.app.ui.activityShareCard(json("ride_detail.json")).copy(route = RouteShape.trim(RouteShapeTest.loop()))))
        save("share_year", Share.year(ctx, YearRecap.share(json("year.json"), json("year_older.json"), 2026, json("curves.json"))!!, WeekStyle.DASHBOARD))
    }
}
