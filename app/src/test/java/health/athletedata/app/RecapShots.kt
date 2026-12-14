package health.athletedata.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import health.athletedata.app.ui.AthleteTheme
import health.athletedata.app.ui.Bg
import health.athletedata.app.ui.ThemeState
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.YearMonth

/** Vorschauen: Wochenrückblick als Story, Archiv, Monat, Studio mit mehreren Karten, Karten mit Abzeichen, Benachrichtigungsbild. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xxhdpi")
class RecapShots {
    @Before fun setUp() { I18n.lang = "de"; ThemeState.mode = "dark"; ThemeState.dynamic = false; health.athletedata.app.ui.Motion.enabled = false }

    private fun shot(file: String, content: @Composable () -> Unit) =
        captureRoboImage("build/screenshots/$file.png") {
            AthleteTheme { Column(Modifier.fillMaxSize().background(Bg)) { content() } }
        }

    private fun save(name: String, b: android.graphics.Bitmap) {
        val f = java.io.File("build/screenshots/$name.png"); f.parentFile!!.mkdirs()
        f.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    private val ctx get() = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
    private val pages by lazy { RecapTest.allPages() }
    private val week by lazy {
        WeekShareBuilder.build(RecapTest.week(), RecapTest.sessions(), null, RecapTest.PMC, RecapTest.START, "Langdistanz Musterstadt",
            LocalDate.now().plusDays(195), RecapTest.ctx(rideBest = "2026-12-12"))!!
    }

    private fun story(file: String, key: String) = shot(file) {
        health.athletedata.app.ui.RecapStory(pages, startPage = pages.indexOfFirst { it.key == key }, week = week,
            title = "Woche 50 · ${week.range}", onArchive = {}, previewProgress = 0.4f)
    }

    @Test fun storyWeek() = story("140a_story_woche", "week")
    @Test fun storyDays() = story("140b_story_tage", "days")
    @Test fun storyIntensity() = story("140c_story_locker_hart", "intensity")
    @Test fun storySleep() = story("140d_story_erholung", "sleep")
    @Test fun storyBadges() = story("140e_story_erfolge", "badges")
    @Test fun storyOutlook() = story("140f_story_ausblick", "outlook")

    private fun reveal(file: String, page: RecapPage, at: Float) = shot(file) {
        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().background(Bg).padding(horizontal = 16.dp, vertical = 24.dp)) {
            health.athletedata.app.ui.RecapReveal(page, page.hero!!, true, revealAt = at, onShare = {})
        }
    }

    @Test fun revealWeek() {
        val p = pages.first { it.key == "week" }
        listOf(0.1f, 0.24f, 0.4f, 0.62f, 1f).forEachIndexed { i, at -> reveal("145${"abcde"[i]}_enthuellung_woche", p, at) }
    }

    /** Einzelbilder für ein kurzes Vorschauvideo (nur mit -Dframes=true). */
    @Test fun revealFrames() {
        if (System.getProperty("frames") == null && System.getenv("FRAMES") == null) return
        val p = pages.first { it.key == "week" }
        for (i in 0..44) reveal("frames/f%03d".format(i), p, i / 44f)
    }

    @Test fun revealYear() {
        fun json(n: String) = org.json.JSONObject(javaClass.classLoader!!.getResource(n)!!.readText())
        // ganzes Jahr: 50 Wochen zwischen 2 und 17 h
        val weeks = org.json.JSONArray().apply {
            val rnd = java.util.Random(7)
            for (i in 0 until 50) put(org.json.JSONObject().put("week", LocalDate.parse("2025-12-29").plusWeeks(i.toLong()).toString())
                .put("hours", if (i == 30) 17.2 else 2.0 + rnd.nextDouble() * 12))
        }
        val older = json("year_older.json").put("weekly_volume", weeks)
        val p = YearRecap.pages(json("year.json"), older, 2026, today = LocalDate.parse("2026-12-14")).first()
        reveal("145f_enthuellung_jahr_funken", p, 0.3f)
        reveal("145g_enthuellung_jahr", p, 1f)
    }

    @Test fun archive() = shot("141_archiv") {
        health.athletedata.app.ui.RecapArchiveContent(WeekStory.weeks(RecapTest.ctx()), LocalDate.parse("2026-12-14"), {}, {})
    }

    @Test fun month() = shot("142_monat") {
        val m = org.json.JSONObject(RecapTest.week().toString()).put("weekly_volume", RecapTest.ctx().getJSONArray("weekly_volume"))
            .put("wellness", org.json.JSONObject().put("hrv_avg", 52.0).put("rhr_avg", 49.0).put("sleep_avg_hours", 7.4))
        val prev = org.json.JSONObject().put("range_totals", org.json.JSONObject().put("hours", 12.0))
        val p = WeekStory.monthPages(m, prev, YearMonth.of(2026, 11))
        health.athletedata.app.ui.RecapStory(p, title = "Monatsrückblick · November 2026", onArchive = {}, previewProgress = 0.7f)
    }

    @Test fun studio() = shot("143_studio_rueckblick") {
        health.athletedata.app.ui.ShareStudio(health.athletedata.app.ui.recapShareContent(pages, pages[0], week, null, null))
    }

    @Test fun studioPoster() = shot("143b_studio_poster") {
        health.athletedata.app.ui.ShareStudio(health.athletedata.app.ui.recapShareContent(pages, pages[0], week, null, null), OverlayStyle.CARD)
    }

    @Test fun cards() {
        save("144a_karte_seite_woche", Share.page(ctx, pages[0], week))
        save("144b_karte_seite_erholung", Share.page(ctx, pages.first { it.key == "sleep" }, week))
        save("144c_karte_seite_erfolge", Share.page(ctx, pages.first { it.key == "badges" }, week))
        save("144d_woche_dashboard", Share.week(ctx, week, WeekStyle.DASHBOARD))
        save("144e_woche_poster", Share.week(ctx, week, WeekStyle.POSTER))
        save("144f_woche_kompakt", Share.week(ctx, week, WeekStyle.COMPACT))
        save("144g_benachrichtigung_bild", Share.weekBanner(ctx, week))
    }
}
