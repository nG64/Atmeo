package health.athletedata.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import health.athletedata.app.DiskCache
import health.athletedata.app.MainActivity
import health.athletedata.app.R
import health.athletedata.app.Season
import health.athletedata.app.appPrefs
import org.json.JSONObject
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Was der Countdown zeigt – aus App-Cache und eigenen Angaben in den Einstellungen. */
data class CountdownData(
    val name: String, val date: LocalDate, val days: Long,
    val phase: String?, val ctl: Double?, val target: Double?, val type: String?,
)

object CountdownDataSource {
    private val months = listOf("Jan.", "Feb.", "März", "Apr.", "Mai", "Juni", "Juli", "Aug.", "Sep.", "Okt.", "Nov.", "Dez.")

    fun dateText(d: LocalDate) = "${d.dayOfMonth}. ${months[d.monthValue - 1]} ${d.year}"

    fun read(context: Context, today: LocalDate = LocalDate.now()): CountdownData? {
        val prefs = appPrefs(context)
        val cache = DiskCache(context)
        val goal = Season.parseGoal(cache.get("goals")?.first?.let { runCatching { JSONObject(it) }.getOrNull() })
        val ovName = prefs.getString("season_name", "").orEmpty()
        val ovDate = prefs.getString("season_date", "").orEmpty()
        val ovTarget = prefs.getString("season_target", "").orEmpty()
        val date = parseDate(ovDate) ?: goal.date ?: return null
        val target = ovTarget.replace(',', '.').toDoubleOrNull() ?: goal.targetCtl
        val history = cache.get("history")?.first?.let { runCatching { JSONObject(it) }.getOrNull() }
        val rows = history?.optJSONArray("rows")
        val ctl = (0 until (rows?.length() ?: 0)).map { rows!!.getJSONObject(it) }
            .filter { !it.isNull("ctl") }.maxByOrNull { it.optString("date") }?.optDouble("ctl")?.takeIf { !it.isNaN() }
        val start = prefs.getString("season_start", null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: Season.monday(today)
        val phase = Season.phases(date, start).firstOrNull { !today.isBefore(it.start) && !today.isAfter(it.end) }?.phase?.title
        return CountdownData(ovName.ifBlank { goal.name ?: "Zielrennen" }, date, ChronoUnit.DAYS.between(today, date),
            phase, ctl, target, goal.type)
    }

    private fun parseDate(s: String): LocalDate? = runCatching {
        if (s.isBlank()) return null
        if (s.contains('.')) {
            val (d, m, y) = s.split('.').map { it.trim().toInt() }
            LocalDate.of(if (y < 100) 2000 + y else y, m, d)
        } else LocalDate.parse(s)
    }.getOrNull()
}

class CountdownWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = CountdownDataSource.read(context)
        val bg = runCatching {
            val f = backgroundFile(context)
            if (f.exists()) android.graphics.BitmapFactory.decodeFile(f.absolutePath) else null
        }.getOrNull()
        provideContent { CountdownContent(data, bg) }
    }

    companion object {
        /** Eigenes Hintergrundbild (verkleinerte Kopie aus der Galerie). */
        fun backgroundFile(context: Context) = java.io.File(context.filesDir, "countdown_bg.jpg")

        /** Speichert ein Bild aus der Galerie verkleinert (max. 900 px Breite) als Widget-Hintergrund. */
        fun saveBackground(context: Context, uri: android.net.Uri): Boolean = runCatching {
            val src = context.contentResolver.openInputStream(uri)!!.use { android.graphics.BitmapFactory.decodeStream(it) }
            val scale = (900f / src.width).coerceAtMost(1f)
            val bmp = android.graphics.Bitmap.createScaledBitmap(src, (src.width * scale).toInt(), (src.height * scale).toInt(), true)
            backgroundFile(context).outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, it) }
            true
        }.getOrDefault(false)

        fun removeBackground(context: Context) { backgroundFile(context).delete() }

        suspend fun refresh(context: Context) = runCatching { CountdownWidget().updateAll(context) }
    }
}

private val white = Color(0xFFFFFFFF)
private val grey = Color(0xFFB4BAC2)
private val lime = Color(0xFFB5E550)
private val blue = Color(0xFF3D8BFF)

@Composable
private fun CountdownContent(d: CountdownData?, bg: android.graphics.Bitmap?) {
    Box(GlanceModifier.fillMaxSize().cornerRadius(24.dp).clickable(actionStartActivity<MainActivity>())) {
        if (bg != null) {
            androidx.glance.Image(
                ImageProvider(bg), contentDescription = null,
                contentScale = androidx.glance.layout.ContentScale.Crop, modifier = GlanceModifier.fillMaxSize(),
            )
            // Abdunklung, damit die Schrift auf jedem Foto lesbar bleibt
            Box(GlanceModifier.fillMaxSize().background(Color(0x8C000000))) {}
        } else {
            Box(GlanceModifier.fillMaxSize().background(ImageProvider(R.drawable.widget_countdown_bg))) {}
        }
        Box(GlanceModifier.fillMaxSize().padding(16.dp)) { CountdownInner(d) }
    }
}

@Composable
private fun CountdownInner(d: CountdownData?) {
    run {
        if (d == null) {
            Text("Öffne die App einmal, damit dein Zielrennen geladen wird.",
                style = TextStyle(color = ColorProvider(white), fontSize = 13.sp))
            return@run
        }
        Column(GlanceModifier.fillMaxSize()) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.CenterVertically) {
                Box(GlanceModifier.background(lime).cornerRadius(6.dp).padding(horizontal = 7.dp, vertical = 2.dp)) {
                    Text("A-RENNEN", style = TextStyle(color = ColorProvider(Color.Black), fontSize = 10.sp, fontWeight = FontWeight.Bold))
                }
                Spacer(GlanceModifier.width(8.dp))
                Text(d.phase?.uppercase() ?: "", style = TextStyle(color = ColorProvider(grey), fontSize = 10.sp, fontWeight = FontWeight.Bold))
            }
            Spacer(GlanceModifier.height(6.dp))
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.Bottom) {
                Text(
                    if (d.days >= 0) "${d.days}" else "✓",
                    style = TextStyle(color = ColorProvider(white), fontSize = 52.sp, fontWeight = FontWeight.Bold),
                )
                Spacer(GlanceModifier.width(8.dp))
                Column(GlanceModifier.padding(bottom = 8.dp)) {
                    Text(
                        when { d.days == 0L -> "Heute ist Renntag!"; d.days < 0 -> "geschafft"; d.days == 1L -> "Tag bis"; else -> "Tage bis" },
                        style = TextStyle(color = ColorProvider(grey), fontSize = 12.sp),
                    )
                    Text(d.name, maxLines = 1, style = TextStyle(color = ColorProvider(white), fontSize = 17.sp, fontWeight = FontWeight.Bold))
                    Text(CountdownDataSource.dateText(d.date), style = TextStyle(color = ColorProvider(grey), fontSize = 12.sp))
                }
            }
            if (d.ctl != null && d.target != null && d.target > 0) {
                Spacer(GlanceModifier.height(6.dp))
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.CenterVertically) {
                    Text("Fitness ${Math.round(d.ctl)} / ${Math.round(d.target)}",
                        style = TextStyle(color = ColorProvider(white), fontSize = 11.sp))
                    Spacer(GlanceModifier.width(8.dp))
                    LinearProgressIndicator(
                        progress = (d.ctl / d.target).toFloat().coerceIn(0f, 1f),
                        modifier = GlanceModifier.defaultWeight().height(6.dp),
                        color = ColorProvider(blue), backgroundColor = ColorProvider(Color(0x33FFFFFF)),
                    )
                }
            }
        }
    }
}

class CountdownWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CountdownWidget()
}
