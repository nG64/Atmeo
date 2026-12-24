package health.athletedata.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CrashLoopTest {
    private val ctx = RuntimeEnvironment.getApplication()
    private val p = ctx.getSharedPreferences("crash_test", 0).also { it.edit().clear().commit() }

    @Test fun twoEarlyCrashesClearTheCache() {
        var cleared = 0
        CrashLog.countCrash(p, 3_000)
        assertFalse(CrashLog.recoverIfLooping(p) { cleared++ })
        CrashLog.countCrash(p, 60_000)          // später Absturz zählt nicht
        assertFalse(CrashLog.recoverIfLooping(p) { cleared++ })
        CrashLog.countCrash(p, 5_000)
        assertTrue(CrashLog.recoverIfLooping(p) { cleared++ })
        assertEquals(1, cleared)
        assertEquals(0, p.getInt(CrashLog.STREAK, -1))
        assertTrue(p.getBoolean(CrashLog.RECOVERED, false))
    }

    @Test fun stableRunResetsTheCounter() {
        CrashLog.countCrash(p, 1_000)
        CrashLog.stable(p)
        CrashLog.countCrash(p, 1_000)
        assertFalse(CrashLog.recoverIfLooping(p) {})
    }

    @Test fun reportIsOfferedOnce() {
        appPrefs(ctx).edit().clear().commit()
        java.io.File(ctx.filesDir, "crash.txt").writeText("atmeo 3.25.0 · Fehler")
        assertTrue(CrashLog.enabled(ctx))
        assertEquals("atmeo 3.25.0 · Fehler", CrashLog.pending(ctx))
        CrashLog.markSeen(ctx)
        assertNull(CrashLog.pending(ctx))
    }
}
