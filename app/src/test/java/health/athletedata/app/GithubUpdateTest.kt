package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GithubUpdateTest {
    private val body = "## Neue Karte\n\n- Erstens\n- Zweitens\n\n**Installation:** `atmeo-3.26.0.apk` herunterladen\n\n---\n\n## 🇬🇧 New card\n\n- First\n- Second\n\n**Install:** download"
    private fun release(tag: String = "v3.26.0", apk: Boolean = true, prerelease: Boolean = false) = JSONObject().put("tag_name", tag).put("prerelease", prerelease).put("body", body)
        .put("assets", JSONArray().apply {
            put(JSONObject().put("name", "atmeo-3.26.0.aab").put("browser_download_url", "https://github.com/x/atmeo-3.26.0.aab"))
            if (apk) put(JSONObject().put("name", "atmeo-3.26.0.apk").put("size", 4_000_000).put("browser_download_url", "https://github.com/x/atmeo-3.26.0.apk"))
        })

    @Test fun versions() {
        assertTrue(GithubRelease.newer("3.26.0", "3.25.0"))
        assertTrue(GithubRelease.newer("v3.25.10", "3.25.9"))
        assertTrue(GithubRelease.newer("4.0", "3.99.99"))
        assertFalse(GithubRelease.newer("3.25.0", "3.25.0"))
        assertFalse(GithubRelease.newer("3.24.2", "3.25.0"))
        assertEquals(32600, GithubRelease.code("v3.26.0"))
    }

    @Test fun parsesChangelogInAppLanguage() {
        val de = GithubRelease.parse(release(), "de")!!
        assertEquals("3.26.0", de.version)
        assertTrue(de.apkUrl.endsWith(".apk"))
        assertEquals("Neue Karte", de.title)
        assertEquals(listOf("Erstens", "Zweitens"), de.notes)
        val en = GithubRelease.parse(release(), "en")!!
        assertEquals("New card", en.title)
        assertEquals(listOf("First", "Second"), en.notes)
    }

    @Test fun ignoresUnusableReleases() {
        assertNull(GithubRelease.parse(release(apk = false)))
        assertNull(GithubRelease.parse(release(prerelease = true)))
        assertNull(GithubRelease.parse(JSONObject()))
    }
}
