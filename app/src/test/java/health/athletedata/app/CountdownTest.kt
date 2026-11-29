package health.athletedata.app

import androidx.test.core.app.ApplicationProvider
import android.content.Context
import health.athletedata.app.widget.CountdownDataSource
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CountdownTest {
    private fun res(n: String) = javaClass.classLoader!!.getResource(n)!!.readText()

    @Test fun countdownFromCacheAndSettings() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val cache = DiskCache(ctx)
        cache.put("goals", res("goals.json"))
        cache.put("history", res("history.json"))
        appPrefs(ctx).edit().putString("season_target", "110").putString("season_start", "2026-11-23").apply()
        val d = CountdownDataSource.read(ctx, LocalDate.of(2026, 11, 28))!!
        println(d)
        assertEquals("Langdistanz Musterstadt", d.name)
        assertEquals(218, d.days)
        assertEquals(110.0, d.target!!, 0.01)
        assertEquals(73.0, d.ctl!!, 0.01)
        assertEquals("Grundlage", d.phase)
        assertEquals("4. Juli 2027", CountdownDataSource.dateText(d.date))
    }
}
