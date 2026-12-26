package health.athletedata.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import java.time.LocalDate

/** Bildformat zum Teilen. */
enum class ShareFormat(val w: Int, val h: Int, private val de: String, private val en: String) {
    STORY(1080, 1920, "Story 9:16", "Story 9:16"),
    FEED(1080, 1350, "Feed 4:5", "Feed 4:5"),
    SQUARE(1080, 1080, "Quadrat", "Square");
    val title get() = t(de, en)
    val ratio get() = w.toFloat() / h
}

/** Lage eines Overlays auf dem Bild: Mitte als Anteil von Breite/Höhe, Breite als Anteil der Bildbreite. */
data class Placement(val cx: Float, val cy: Float, val width: Float) {
    companion object {
        fun default(style: OverlayStyle, f: ShareFormat) = when (style) {
            OverlayStyle.STICKER -> Placement(0.5f, if (f == ShareFormat.STORY) 0.8f else 0.76f, 0.78f)
            OverlayStyle.BAR -> Placement(0.5f, 0.72f, 1.0f)
            else -> Placement(0.5f, 0.5f, if (f == ShareFormat.STORY) 0.8f else 0.62f)
        }
    }
}

/**
 * Setzt das fertige Teilen-Bild zusammen: Format, eigenes Foto und Lage des Overlays.
 * [base] ist die Karte (deckend, 1080 × 1920) oder ein durchsichtiges Overlay.
 */
object ShareStudio {
    /** Kleinstes Rechteck um alle nicht durchsichtigen Pixel (für Overlays mit viel leerem Rand). */
    fun opaqueBounds(b: Bitmap): Rect {
        val step = 4
        var l = b.width; var t = b.height; var r = -1; var bt = -1
        var y = 0
        while (y < b.height) {
            var x = 0
            while (x < b.width) {
                if ((b.getPixel(x, y) ushr 24) > 8) { if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > bt) bt = y }
                x += step
            }
            y += step
        }
        if (r < 0) return Rect(0, 0, b.width, b.height)
        val pad = 24
        return Rect((l - pad).coerceAtLeast(0), (t - pad).coerceAtLeast(0), (r + pad + step).coerceAtMost(b.width), (bt + pad + step).coerceAtMost(b.height))
    }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    /** Zeichnet [src] so, dass es [dst] ganz füllt (mittig beschnitten). */
    private fun cover(c: Canvas, src: Bitmap, dst: RectF) {
        val s = maxOf(dst.width() / src.width, dst.height() / src.height)
        val w = dst.width() / s; val h = dst.height() / s
        val l = ((src.width - w) / 2).toInt(); val t = ((src.height - h) / 2).toInt()
        c.drawBitmap(src, Rect(l, t, (l + w).toInt(), (t + h).toInt()), dst, paint)
    }

    /** [src] im Format [f], mittig beschnitten. */
    fun fill(src: Bitmap, f: ShareFormat): Bitmap = Bitmap.createBitmap(f.w, f.h, Bitmap.Config.ARGB_8888).also { cover(Canvas(it), src, RectF(0f, 0f, f.w.toFloat(), f.h.toFloat())) }

    fun compose(base: Bitmap, transparent: Boolean, format: ShareFormat, photo: Bitmap?, place: Placement): Bitmap {
        // Karten, die ihr Format selbst füllen, bleiben unverändert
        if (photo == null && (format == ShareFormat.STORY || !transparent && base.width == format.w && base.height == format.h)) return base
        val out = Bitmap.createBitmap(format.w, format.h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val full = RectF(0f, 0f, format.w.toFloat(), format.h.toFloat())
        if (!transparent) {
            // Deckende Karte: im Format einpassen, Rand mit weichgezeichneter, abgedunkelter Kopie füllen
            val small = Bitmap.createScaledBitmap(base, base.width / 60, base.height / 60, true)
            cover(c, small, full); small.recycle()
            c.drawColor(0xB3000000.toInt())
            val s = minOf(format.w.toFloat() / base.width, format.h.toFloat() / base.height)
            val w = base.width * s; val h = base.height * s
            val l = (format.w - w) / 2; val t = (format.h - h) / 2
            c.drawBitmap(base, null, RectF(l, t, l + w, t + h), paint)
            return out
        }
        photo?.let { cover(c, it, full) }
        val src = opaqueBounds(base)
        val p = fit(place, src.width().toFloat() / src.height(), format)
        val w = format.w * p.width
        val h = w * src.height() / src.width()
        val cx = format.w * p.cx; val cy = format.h * p.cy
        c.drawBitmap(base, src, RectF(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2), paint)
        return out
    }

    /** Overlay höchstens 94 % der Bildhöhe groß und ganz im Bild (Mitte wird nötigenfalls verschoben). */
    fun fit(p: Placement, aspect: Float, f: ShareFormat): Placement {
        val maxW = 0.94f * f.h * aspect / f.w
        val w = p.width.coerceAtMost(maxW)
        val hFrac = w * f.w / aspect / f.h
        val cy = if (hFrac >= 1f) 0.5f else p.cy.coerceIn(hFrac / 2, 1 - hFrac / 2)
        return Placement(p.cx, cy, w)
    }

    /** Lädt ein Foto verkleinert (längste Seite ≤ [max] px), mit richtiger Drehung ab Android 9. */
    fun loadPhoto(ctx: android.content.Context, uri: android.net.Uri, max: Int = 2160): Bitmap? = runCatching {
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            val src = android.graphics.ImageDecoder.createSource(ctx.contentResolver, uri)
            android.graphics.ImageDecoder.decodeBitmap(src) { d, info, _ ->
                val big = maxOf(info.size.width, info.size.height)
                if (big > max) d.setTargetSize(info.size.width * max / big, info.size.height * max / big)
                d.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            ctx.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, o) }
            var sample = 1
            while (maxOf(o.outWidth, o.outHeight) / (sample * 2) >= max) sample *= 2
            ctx.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }) }
        }
    }.getOrNull()

    // ---------- Gewählte Werte merken ----------

    private const val SEP = "\u001f"
    fun savedStats(p: android.content.SharedPreferences, key: String): List<String>? =
        p.getString("share_stats_$key", null)?.split(SEP)?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() }
    fun saveStats(p: android.content.SharedPreferences, key: String, labels: List<String>) { p.edit().putString("share_stats_$key", labels.joinToString(SEP)).apply() }

    /** Werte in Auswahl-Reihenfolge; gemerkte Auswahl nur, soweit die Werte hier vorhanden sind. */
    fun pick(all: List<Pair<String, String>>, chosen: List<String>?, n: Int): List<String> {
        val have = all.map { it.first }
        val keep = chosen?.filter { it in have }.orEmpty()
        return if (keep.isNotEmpty()) keep.take(n) else have.take(n)
    }

    fun lastStyle(p: android.content.SharedPreferences) = runCatching { OverlayStyle.valueOf(p.getString("share_last_style", "") ?: "") }.getOrNull()
    fun saveLastStyle(p: android.content.SharedPreferences, s: OverlayStyle) { p.edit().putString("share_last_style", s.name).apply() }
    /** Zuletzt geteilte Karte: „light“ oder „dark“. */
    fun lastCard(p: android.content.SharedPreferences): String? = p.getString("share_last_card", null)
    fun saveLastCard(p: android.content.SharedPreferences, key: String) { p.edit().putString("share_last_card", key).apply() }

    // ---------- Lieblingsstil je Inhalt ([kind] = Sportart, „week“ …), sonst der zuletzt überhaupt geteilte ----------

    data class Taste(val style: OverlayStyle?, val card: String?, val format: ShareFormat?, val length: FilmLength?)
    fun taste(p: android.content.SharedPreferences, kind: String): Taste {
        fun <T : Enum<T>> of(k: String, all: List<T>) = p.getString("share_${k}_$kind", null)?.let { n -> all.firstOrNull { it.name == n } }
        val style = of("style", OverlayStyle.entries)
        return Taste(style ?: lastStyle(p), if (style != null) p.getString("share_card_$kind", null) else lastCard(p), of("format", ShareFormat.entries), of("length", FilmLength.entries))
    }
    fun saveTaste(p: android.content.SharedPreferences, kind: String, style: OverlayStyle, card: String?, format: ShareFormat, length: FilmLength) {
        saveLastStyle(p, style); card?.let { saveLastCard(p, it) }
        p.edit().putString("share_style_$kind", style.name).putString("share_card_$kind", card).putString("share_format_$kind", format.name).putString("share_length_$kind", length.name).apply()
    }
    fun copyCaption(p: android.content.SharedPreferences) = p.getBoolean("share_copy_caption", true)
    fun setCopyCaption(p: android.content.SharedPreferences, on: Boolean) { p.edit().putBoolean("share_copy_caption", on).apply() }
    fun marks(p: android.content.SharedPreferences) = p.getBoolean("share_marks", true)
    fun places(p: android.content.SharedPreferences) = p.getBoolean("share_places", true)
    fun setPlaces(p: android.content.SharedPreferences, on: Boolean) { p.edit().putBoolean("share_places", on).apply() }
    fun setMarks(p: android.content.SharedPreferences, on: Boolean) { p.edit().putBoolean("share_marks", on).apply() }

    // ---------- Abzeichen ----------

    /**
     * Auszeichnungen für eine Einheit: längste Einheit der Sportart (aus den Meilensteinen),
     * Renntag und schneller als vor einem Jahr auf derselben Runde.
     */
    fun badges(sport: String, date: LocalDate?, milestones: List<Milestone>, race: Pair<String, LocalDate>?, same: SameRoute.Compare?): List<String> = buildList {
        if (date != null && race != null && race.second == date) add(t("Renntag: ${race.first}", "Race day: ${race.first}"))
        if (date != null) milestones.filter { it.id == "longest:$sport:$date" }.forEach { add(it.title) }
        same?.takeIf { it.minutesDelta <= -1 }?.let { add(t("${Math.round(-it.minutesDelta)} min schneller als vor einem Jahr", "${Math.round(-it.minutesDelta)} min faster than a year ago")) }
    }

    // ---------- Bildtext ----------

    private fun tags(sport: String) = when (sport) {
        "ride" -> t("#Radfahren #Rennrad #Ausdauersport", "#Cycling #RoadCycling #Endurance")
        "run" -> t("#Laufen #Running #Ausdauersport", "#Running #Runner #Endurance")
        "swim" -> t("#Schwimmen #Swimming #Ausdauersport", "#Swimming #Swim #Endurance")
        "strength" -> t("#Krafttraining #Gym #Athletik", "#StrengthTraining #Gym #Athlete")
        else -> t("#Training #Ausdauersport", "#Training #Endurance")
    }

    private val emoji = mapOf("ride" to "🚴", "run" to "🏃", "swim" to "🏊", "strength" to "🏋️")

    /** Bildunterschrift für eine Einheit: Hook, Werte, Auszeichnung, höchstens 5 Hashtags. */
    fun captionActivity(a: ActivityShare, stats: List<Pair<String, String>>, title: String?, triathlete: Boolean): String {
        val e = emoji[a.sport] ?: "💪"
        val what = when (a.sport) {
            "ride" -> t("auf dem Rad", "on the bike"); "run" -> t("gelaufen", "run"); "swim" -> t("geschwommen", "swum")
            "strength" -> t("Krafttraining", "strength session"); else -> t("Training", "training")
        }
        val big = "${a.big} ${a.unit}".trim()
        val hook = if (a.sport == "strength") t("$big $what erledigt $e", "$big $what done $e") else "$big $what $e"
        val lines = mutableListOf(hook)
        title?.takeIf { it.isNotBlank() }?.let { lines += it }
        if (stats.isNotEmpty()) lines += stats.joinToString(" · ") { "${it.first} ${it.second}" }
        a.badges.firstOrNull()?.let { lines += "🏅 $it" }
        val tg = (tags(a.sport) + if (triathlete) " #Triathlon" else "").split(" ").take(5).joinToString(" ")
        return lines.joinToString("\n") + "\n\n" + tg
    }

    fun captionWeek(w: WeekShare, badges: List<String> = w.badges): String {
        val lines = mutableListOf(t("Woche ${w.weekNo}: ${Share.hm(w.hours * 60)} h Training in ${w.sessions} Einheiten 💪",
            "Week ${w.weekNo}: ${Share.hm(w.hours * 60)} h of training in ${w.sessions} sessions 💪"))
        w.planPct?.let { lines += t("Plan zu $it % erfüllt", "Plan $it % completed") }
        badges.take(2).forEach { lines += "★ $it" }
        return lines.joinToString("\n") + "\n\n" + t("#Trainingswoche #Ausdauersport #Triathlon", "#TrainingWeek #Endurance #Triathlon")
    }

    fun captionResult(r: Analysis.RaceResult, event: String): String {
        val lines = mutableListOf(t("Finisher! 🏁 $event in ${r.finish ?: "–"}", "Finisher! 🏁 $event in ${r.finish ?: "–"}"))
        r.placement.lastOrNull()?.takeIf { r.placement.size > 2 }?.let { (k, v) -> lines += t("Platz $v in $k", "$v. place in $k") }
        r.splits.filter { it.name.lowercase() in setOf("swim", "bike", "run") }.takeIf { it.isNotEmpty() }
            ?.let { lines += it.joinToString(" · ") { s -> "${Analysis.splitLabel(s.name)} ${s.time}" } }
        val tag = when (r.provider?.lowercase()) { "hyrox" -> "#HYROX"; "marathon" -> "#Marathon"; else -> "#IRONMAN #Triathlon" }
        return lines.joinToString("\n") + "\n\n" + "$tag ${t("#Finisher #Wettkampf", "#Finisher #RaceDay")}"
    }

    fun captionCountdown(race: String, days: Long, stats: List<Pair<String, String>>): String {
        val lines = mutableListOf(t("Noch $days Tage bis $race ⏳", "$days days to go until $race ⏳"))
        if (stats.isNotEmpty()) lines += stats.joinToString(" · ") { "${it.first} ${it.second}" }
        return lines.joinToString("\n") + "\n\n" + t("#Countdown #Wettkampfvorbereitung #Triathlon", "#Countdown #RacePrep #Triathlon")
    }

    /** Soll nach einer neuen Einheit zum Teilen eingeladen werden? Lange oder weite Einheiten. */
    fun worthSharing(sport: String?, minutes: Double?, km: Double?, load: Double?): Boolean {
        val s = sport?.lowercase().orEmpty()
        return (minutes ?: 0.0) >= 90 || (load ?: 0.0) >= 150 || when {
            "swim" in s -> (km ?: 0.0) >= 2.5
            "run" in s -> (km ?: 0.0) >= 15
            "ride" in s || "cycl" in s || "bike" in s -> (km ?: 0.0) >= 60
            else -> false
        }
    }
}
