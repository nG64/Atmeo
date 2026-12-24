package health.athletedata.app

import android.content.Intent
import health.athletedata.app.notify.AlarmReceiver
import org.json.JSONObject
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
class SecurityTest {
    private fun prefs(n: String) = RuntimeEnvironment.getApplication().getSharedPreferences(n, 0).apply { edit().clear().commit() }

    @Test fun sessionStoreKeepsOnlyFingerprint() {
        val p = prefs("s1")
        p.edit().putString("mcp_session", "alt").putString("mcp_session_key", "sk_soma_geheim").commit()
        val store = PrefsSessionStore(p)
        assertNull(store.load())                                   // alte Ablage mit Klartext-Key: verworfen …
        assertFalse(p.contains("mcp_session_key"))                 // … und gelöscht
        store.save("abc", "sk_soma_geheim")
        assertFalse(p.all.values.any { it.toString().contains("sk_soma_geheim") })
        assertEquals("abc" to ApiKey.fingerprint("sk_soma_geheim"), store.load())
    }

    @Test fun backupNeverContainsKeyOrSession() {
        val p = prefs("s2")
        p.edit().putString("api_key", "sk_soma_geheim").putString("api_key_enc", "xyz").putString("mcp_session", "s")
            .putString("mcp_session_key", "sk_soma_geheim").putString("mcp_session_fp", "fp").putBoolean("app_lock", true)
            .putString("wake_time", "06:00").commit()
        val json = Backup.export(p).toString()
        assertFalse(json.contains("sk_soma_geheim"))
        listOf("api_key_enc", "mcp_session", "mcp_session_fp", "app_lock").forEach { assertFalse(it, json.contains("\"$it\"")) }
        assertTrue(json.contains("wake_time"))
        // Eine fremde Datei kann weder Key noch App-Sperre setzen
        val evil = JSONObject().put("atmeo_backup", 1).put("prefs", JSONObject()
            .put("api_key", JSONObject().put("t", "s").put("v", "sk_fremd"))
            .put("app_lock", JSONObject().put("t", "b").put("v", false))
            .put("mcp_session", JSONObject().put("t", "s").put("v", "x")))
        val q = prefs("s3"); q.edit().putBoolean("app_lock", true).commit()
        assertEquals(0, Backup.restore(q, evil))
        assertTrue(q.getBoolean("app_lock", false)); assertFalse(q.contains("api_key")); assertFalse(q.contains("mcp_session"))
    }

    @Test fun apiKeyRoundTripAndMigration() {
        val p = prefs("s4")
        p.edit().putString("api_key", "sk_soma_alt").commit()
        assertEquals("sk_soma_alt", ApiKey.load(p))
        assertTrue(ApiKey.isSet(p))
        ApiKey.save(p, "  sk_soma_neu ")
        assertEquals("sk_soma_neu", ApiKey.load(p))
        ApiKey.save(p, "")
        assertFalse(ApiKey.isSet(p)); assertEquals("", ApiKey.load(p))
        assertEquals(64, ApiKey.fingerprint("x").length)
    }

    @Test fun publicReceiverIgnoresForeignActions() {
        assertTrue(Intent.ACTION_BOOT_COMPLETED in AlarmReceiver.SYSTEM)
        assertFalse("health.athletedata.app.NOTIFY_ALARM" in AlarmReceiver.SYSTEM)
    }

    @Test fun onlyTrustedUpdateUrls() {
        assertTrue(GithubRelease.trustedUrl("https://github.com/nG64/Atmeo/releases/download/v3.28.0/atmeo-3.28.0.apk"))
        assertFalse(GithubRelease.trustedUrl("http://github.com/nG64/Atmeo/releases/download/v3.28.0/atmeo.apk"))
        assertFalse(GithubRelease.trustedUrl("https://github.com/andere/Atmeo/releases/download/v1/a.apk"))
        assertFalse(GithubRelease.trustedUrl("https://github.com.evil.example/nG64/Atmeo/releases/download/v1/a.apk"))
    }

    @Test fun restoreSkipsWrongTypesAndHugeValues() {
        val p = prefs("s5"); p.edit().putString("wake_time", "06:00").commit()
        val json = JSONObject().put("atmeo_backup", 1).put("prefs", JSONObject()
            .put("wake_time", JSONObject().put("t", "i").put("v", 5))
            .put("notes", JSONObject().put("t", "s").put("v", "x".repeat(300_000)))
            .put("theme", JSONObject().put("t", "s").put("v", "dark")))
        assertEquals(1, Backup.restore(p, json))
        assertEquals("06:00", p.getString("wake_time", null)); assertFalse(p.contains("notes"))
    }

    @Test fun limitedRead() {
        assertEquals(10, java.io.ByteArrayInputStream(ByteArray(100)).readNBytesCompat(10).size)
        assertEquals(5, java.io.ByteArrayInputStream(ByteArray(5)).readNBytesCompat(10).size)
    }
}
