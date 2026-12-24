package health.athletedata.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CrashLogTest {
    @Test fun reportAndOptIn() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val r = CrashLog.report(IllegalStateException("kaputt"), "3.8.0")
        assertTrue(r.startsWith("atmeo 3.8.0 · Android"))
        assertTrue(r.contains("IllegalStateException: kaputt"))
        assertEquals(true, CrashLog.enabled(ctx))  // standardmäßig an, abschaltbar
        CrashLog.setEnabled(ctx, true); assertTrue(CrashLog.enabled(ctx))
        CrashLog.setEnabled(ctx, false); assertNull(CrashLog.last(ctx))
        assertTrue(AppInfo.PRIVACY.contains("Absturzberichte"))
    }
}
