package health.athletedata.app

import android.graphics.Bitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ShareStudioTest {
    private fun overlay(): Bitmap = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888).apply {
        for (y in 800 until 1100) for (x in 200 until 880) setPixel(x, y, 0xFFFFFFFF.toInt())
    }

    @Test fun storyWithoutPhotoKeepsOriginal() {
        val b = overlay()
        assertSame(b, ShareStudio.compose(b, true, ShareFormat.STORY, null, Placement(0.5f, 0.5f, 0.8f)))
    }

    @Test fun formatsHaveRightSize() {
        val card = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF102030.toInt()) }
        ShareFormat.entries.forEach { f ->
            val out = ShareStudio.compose(card, false, f, null, Placement(0.5f, 0.5f, 1f))
            assertEquals(f.w, out.width); assertEquals(f.h, out.height)
            assertFalse("Karte bleibt deckend", Share.hasAlpha(out))
        }
    }

    @Test fun photoMakesImageOpaqueAndPlacesOverlay() {
        val photo = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF336699.toInt()) }
        val out = ShareStudio.compose(overlay(), true, ShareFormat.FEED, photo, Placement(0.5f, 0.5f, 0.5f))
        assertNotSame(photo, out)
        assertFalse(Share.hasAlpha(out))
        assertEquals(0xFFFFFFFF.toInt(), out.getPixel(540, 675))            // Overlay in der Mitte
        assertEquals(0xFF336699.toInt(), out.getPixel(20, 20))             // Foto am Rand
    }

    @Test fun opaqueBoundsTrimsEmptyBorder() {
        val r = ShareStudio.opaqueBounds(overlay())
        assertTrue(r.left in 170..200 && r.right in 880..915)
        assertTrue(r.top in 770..800 && r.bottom in 1100..1135)
    }

    @Test fun pickKeepsOnlyAvailableStats() {
        val all = listOf("Zeit" to "1:00", "Ø Watt" to "200", "Ø Puls" to "140", "Höhenm." to "300")
        assertEquals(listOf("Höhenm.", "Zeit"), ShareStudio.pick(all, listOf("Höhenm.", "Pace", "Zeit"), 6))
        assertEquals(listOf("Zeit", "Ø Watt", "Ø Puls"), ShareStudio.pick(all, null, 3))
    }

    @Test fun badges() {
        val d = LocalDate.parse("2026-11-21")
        val ms = listOf(Milestone("longest:ride:2026-11-21", "🏅", "Längste Radfahrt seit 4 Wochen: 118,4 km", ""), Milestone("longest:run:2026-11-21", "🏅", "x", ""))
        val b = ShareStudio.badges("ride", d, ms, "Langdistanz Musterstadt" to d, null)
        assertEquals(2, b.size)
        assertTrue(b[0].contains("Musterstadt")); assertTrue(b[1].startsWith("Längste Radfahrt"))
        assertTrue(ShareStudio.badges("ride", d.plusDays(1), ms, null, null).isEmpty())
    }

    @Test fun captionHasAtMostFiveHashtags() {
        val a = ActivityShare("ride", "RADFAHREN", "Runde", "118,4", "km", listOf("Zeit" to "4:38"), emptyList(), emptyList(), null, "", badges = listOf("Längste Radfahrt seit 4 Wochen"))
        val c = ShareStudio.captionActivity(a, a.stats, null, triathlete = true)
        assertTrue(c.startsWith("118,4 km"))
        assertTrue(c.contains("🏅 Längste Radfahrt")); assertTrue(c.contains("#Triathlon"))
        assertTrue(Regex("#\\w+").findAll(c).count() <= 5)
    }

    @Test fun worthSharing() {
        assertTrue(ShareStudio.worthSharing("cycling", 120.0, 55.0, null))
        assertTrue(ShareStudio.worthSharing("running", 70.0, 16.0, null))
        assertFalse(ShareStudio.worthSharing("running", 40.0, 8.0, 60.0))
        assertTrue(ShareStudio.worthSharing("lap_swimming", 60.0, 3.0, null))
    }

    @Test fun longSessionNotificationOpensShare() {
        val m = health.athletedata.app.notify.NotificationPlanner.newActivity(health.athletedata.app.notify.NotificationPlanner.Activity("a1", "garmin", "cycling", "Lange Runde", "3h05m", "92.4km", 180.0))
        assertTrue(m.open!!.startsWith("share:a1|"))
        val short = health.athletedata.app.notify.NotificationPlanner.newActivity(health.athletedata.app.notify.NotificationPlanner.Activity("a2", "garmin", "running", "Locker", "35m", "6.1km", 40.0))
        assertTrue(short.open!!.startsWith("activity:"))
    }
}
