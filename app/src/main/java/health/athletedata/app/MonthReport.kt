package health.athletedata.app

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.roundToInt

/** Vergleich mit derselben Woche im Vorjahr. */
data class YearAgo(
    val hoursThen: Double, val hoursNow: Double, val kmThen: Double?, val kmNow: Double?, val ctlThen: Double?, val ctlNow: Double?,
    /** Bei leerer Vorjahreswoche: Schnitt der Wochen drumherum, z. B. „Schnitt KW 47–51 2025“ (Werte dann pro Woche). */
    val label: String? = null,
    /** Auch drumherum kein Training gespeichert. */
    val none: Boolean = false,
)

object Compare {
    private fun JSONObject?.d(k: String) = this?.takeIf { it.has(k) && !it.isNull(k) }?.optDouble(k)?.takeIf { !it.isNaN() }
    private fun km(s: String?) = s?.let { Regex("([\\d.]+)\\s*km").find(it)?.groupValues?.get(1)?.toDoubleOrNull() }

    fun totalKm(summary: JSONObject?): Double? {
        val dist = summary?.optJSONObject("range_totals")?.optJSONObject("by_sport_distance_display") ?: return null
        return listOf("Ride", "Run", "Swim").mapNotNull { km(dist.optString(it)) }.takeIf { it.isNotEmpty() }?.sum()
    }

    fun ctlEnd(summary: JSONObject?) = summary?.optJSONObject("pmc")?.optJSONObject("window")?.optJSONObject("end").d("ctl")

    /** Null, wenn es im Vorjahr keine Einheiten in dieser Woche gab. */
    fun yearAgo(now: JSONObject?, then: JSONObject?): YearAgo? {
        val h0 = then?.optJSONObject("range_totals").d("hours")?.takeIf { it > 0 } ?: return null
        val h1 = now?.optJSONObject("range_totals").d("hours") ?: 0.0
        return YearAgo(h0, h1, totalKm(then), totalKm(now), ctlEnd(then), ctlEnd(now))
    }

    /**
     * Ersatz, wenn die Vorjahreswoche leer war: Schnitt von 5 Vorjahreswochen um diesen Zeitpunkt gegen den Schnitt
     * der letzten 4 Wochen (beides pro Woche). Ohne Training auch drumherum: none = true.
     */
    fun yearAgoAround(recent4: JSONObject?, around5: JSONObject?, fromWeek: Int, toWeek: Int, year: Int): YearAgo {
        val h0 = around5?.optJSONObject("range_totals").d("hours") ?: 0.0
        if (h0 <= 0) return YearAgo(0.0, 0.0, null, null, null, null, none = true)
        val h1 = recent4?.optJSONObject("range_totals").d("hours") ?: 0.0
        return YearAgo(h0 / 5, h1 / 4, totalKm(around5)?.div(5), totalKm(recent4)?.div(4), ctlEnd(around5), ctlEnd(recent4),
            label = t("Schnitt KW $fromWeek–$toWeek $year", "Avg weeks $fromWeek–$toWeek $year"))
    }

    fun page(y: YearAgo, week: Int): RecapPage {
        fun pct(a: Double, b: Double) = if (a > 0) ((b / a - 1) * 100).roundToInt() else 0
        fun f1(v: Double) = String.format(I18n.locale, "%.1f", v)
        val p = pct(y.hoursThen, y.hoursNow)
        return RecapPage(t("Vor einem Jahr · KW $week", "A year ago · week $week"), (if (p >= 0) "+" else "") + p, "%",
            t("Trainingszeit gegenüber derselben Woche im Vorjahr.", "Training time compared with the same week last year."),
            listOfNotNull(
                t("Stunden", "Hours") to "${Share.hm(y.hoursThen * 60)} → ${Share.hm(y.hoursNow * 60)}",
                if (y.kmThen != null && y.kmNow != null) t("Kilometer", "Kilometres") to "${y.kmThen.roundToInt()} → ${y.kmNow.roundToInt()}" else null,
                if (y.ctlThen != null && y.ctlNow != null) "Fitness" to "${y.ctlThen.roundToInt()} → ${y.ctlNow.roundToInt()}" else null,
            ), 0xFF9AA3AD, key = "yearago")
    }
}

/** Monatsbericht als PDF (A4): Umfang, Sportarten, Fitness, Plan, Schlaf, Ernährung und ein kurzer Text. */
object MonthReport {
    data class Data(
        val month: YearMonth, val hours: Double, val sessions: Int, val km: Double?,
        val sports: List<Pair<String, Double>>, val ctlStart: Double?, val ctlEnd: Double?,
        val planPct: Int?, val sleepMin: Double?, val hrv: Double?,
        val kcal: Double?, val proteinPerKg: Double?, val carbsPerKg: Double?, val weeks: List<Double>,
    )

    private fun JSONObject?.d(k: String) = this?.takeIf { it.has(k) && !it.isNull(k) }?.optDouble(k)?.takeIf { !it.isNaN() }

    fun data(month: YearMonth, summary: JSONObject?, food: JSONObject?, weightKg: Double?): Data? {
        val tot = summary?.optJSONObject("range_totals") ?: return null
        val by = tot.optJSONObject("by_sport")
        val sports = by?.keys()?.asSequence()?.map { WeekShareBuilder.sportKey(it) to (by.d(it) ?: 0.0) }?.toList().orEmpty()
            .groupBy({ it.first }, { it.second }).map { (k, v) -> k to v.sum() }.filter { it.second >= 0.5 }.sortedByDescending { it.second }
        val win = summary.optJSONObject("pmc")?.optJSONObject("window")
        val well = summary.optJSONObject("wellness")
        val weeks = summary.optJSONArray("weekly_volume")?.let { a -> (0 until a.length()).map { a.optJSONObject(it).d("hours") ?: 0.0 } }.orEmpty()
        // Ernährung: Wochen-Schnitt (aggregate=weekly) pro Tag mit Einträgen
        val fw = Nutrition.weeks(food)
        val days = fw.sumOf { it.days }.takeIf { it > 0 }
        fun avg(f: (Nutrition.FoodWeek) -> Double?) = days?.let { n -> fw.sumOf { (f(it) ?: 0.0) * it.days } / n }
        val kcal = avg { it.kcal }
        val prot = avg { it.protein }
        val carb = avg { it.carbs }
        return Data(month, tot.d("hours") ?: 0.0, tot.optInt("sessions"), Compare.totalKm(summary), sports,
            win?.optJSONObject("start").d("ctl"), win?.optJSONObject("end").d("ctl"),
            summary.optJSONObject("plan_adherence")?.takeIf { it.optInt("planned_graded") > 0 }?.optInt("completion_pct"),
            well.d("sleep_avg_hours")?.times(60), well.d("hrv_avg"), kcal,
            weightKg?.let { kg -> prot?.div(kg) }, weightKg?.let { kg -> carb?.div(kg) }, weeks)
    }

    fun monthName(m: YearMonth) = m.month.getDisplayName(java.time.format.TextStyle.FULL, I18n.locale) + " " + m.year

    /** Ein Satz zum Monat aus den Zahlen. */
    fun summaryText(d: Data): String {
        val parts = mutableListOf<String>()
        val main = d.sports.firstOrNull()
        val total = d.sports.sumOf { it.second }.coerceAtLeast(0.01)
        if (main != null) parts += t("${Share.sportNames[main.first]} trägt ${(main.second / total * 100).roundToInt()} % der Zeit.",
            "${Share.sportNames[main.first]} makes up ${(main.second / total * 100).roundToInt()} % of the time.")
        if (d.ctlStart != null && d.ctlEnd != null) {
            val diff = (d.ctlEnd - d.ctlStart).roundToInt()
            parts += if (diff >= 0) t("Fitness +$diff.", "Fitness +$diff.") else t("Fitness $diff – eher ein ruhiger Monat.", "Fitness $diff – a quieter month.")
        }
        d.planPct?.let { parts += t("Plan zu $it % erfüllt.", "Plan $it % completed.") }
        return parts.joinToString(" ")
    }

    /** Zeichnet den Bericht als einseitiges A4-PDF. */
    fun pdf(ctx: Context, d: Data): File {
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
        val c = page.canvas
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        fun text(s: String, x: Float, y: Float, size: Float, color: Int = 0xFF111316.toInt(), bold: Boolean = false, right: Boolean = false) {
            p.reset(); p.isAntiAlias = true; p.textSize = size; p.color = color
            p.typeface = if (bold) android.graphics.Typeface.DEFAULT_BOLD else android.graphics.Typeface.DEFAULT
            p.textAlign = if (right) Paint.Align.RIGHT else Paint.Align.LEFT
            c.drawText(s, x, y, p)
        }
        val grey = 0xFF6B7280.toInt(); val l = 40f; val r = 555f
        p.color = 0xFF1ED67A.toInt(); c.drawRect(0f, 0f, 595f, 8f, p)
        text("atmeo · ${monthName(d.month)}", l, 52f, 22f, bold = true)
        text(t("Monatsbericht", "Monthly report"), r, 52f, 12f, grey, right = true)
        fun f1(v: Double) = String.format(I18n.locale, "%.1f", v)
        val tiles = listOfNotNull(
            t("Stunden", "Hours") to Share.hm(d.hours * 60), t("Einheiten", "Sessions") to d.sessions.toString(),
            d.km?.let { t("Kilometer", "Kilometres") to String.format(I18n.locale, "%,d", it.roundToInt()) },
            if (d.ctlStart != null && d.ctlEnd != null) "Fitness" to "${d.ctlStart.roundToInt()} → ${d.ctlEnd.roundToInt()}" else null,
            d.planPct?.let { "Plan" to "$it %" },
            d.sleepMin?.let { t("Ø Schlaf", "Avg sleep") to "${(it / 60).toInt()}:${"%02d".format((it % 60).roundToInt().coerceAtMost(59))} h" },
        )
        val tw = (r - l - 20) / 3
        tiles.forEachIndexed { i, (lab, v) ->
            val x = l + (i % 3) * (tw + 10); val y = 76f + (i / 3) * 70
            p.reset(); p.color = 0xFFF1F3F6.toInt(); c.drawRoundRect(RectF(x, y, x + tw, y + 60), 8f, 8f, p)
            text(lab, x + 12, y + 20, 10f, grey); text(v, x + 12, y + 46, 20f, bold = true)
        }
        var y = 76f + ((tiles.size + 2) / 3) * 70 + 20
        // Wochenstunden
        text(t("Stunden pro Woche", "Hours per week"), l, y, 12f, bold = true); y += 10
        val mx = (d.weeks.maxOrNull() ?: 1.0).coerceAtLeast(1.0)
        val bw = if (d.weeks.isEmpty()) 0f else (r - l) / d.weeks.size
        d.weeks.forEachIndexed { i, h ->
            val bh = (h / mx * 90).toFloat()
            p.reset(); p.color = 0xFF1ED67A.toInt(); c.drawRoundRect(RectF(l + i * bw + 6, y + 100 - bh, l + (i + 1) * bw - 6, y + 100), 4f, 4f, p)
            text(f1(h), l + i * bw + bw / 2 - 10, y + 96 - bh, 9f, grey)
        }
        y += 124
        text(t("Sportarten", "Sports"), l, y, 12f, bold = true); y += 18
        d.sports.take(5).forEach { (k, h) ->
            p.reset(); p.color = Share.sportColors[k] ?: grey; c.drawCircle(l + 5, y - 4, 5f, p)
            text("${Share.sportNames[k] ?: k}", l + 16, y, 11f); text("${Share.hm(h * 60)} h", r, y, 11f, right = true); y += 18
        }
        y += 10
        if (d.kcal != null || d.proteinPerKg != null) {
            text(t("Ernährung (Tage mit Einträgen)", "Nutrition (days with entries)"), l, y, 12f, bold = true); y += 18
            text(listOfNotNull(d.kcal?.let { t("Ø ${String.format(I18n.locale, "%,d", it.roundToInt())} kcal", "Avg ${String.format(I18n.locale, "%,d", it.roundToInt())} kcal") },
                d.proteinPerKg?.let { t("Eiweiß ${f1(it)} g/kg", "Protein ${f1(it)} g/kg") },
                d.carbsPerKg?.let { t("Kohlenhydrate ${f1(it)} g/kg", "Carbs ${f1(it)} g/kg") }).joinToString(" · "), l, y, 11f); y += 26
        }
        d.hrv?.let { text(t("Ø HRV ${it.roundToInt()} ms", "Avg HRV ${it.roundToInt()} ms"), l, y, 11f); y += 26 }
        text(t("Zusammenfassung", "Summary"), l, y, 12f, bold = true); y += 18
        // Zeilenumbruch
        p.textSize = 11f
        var line = ""
        summaryText(d).split(" ").forEach { w -> if (p.measureText("$line $w") > r - l) { text(line.trim(), l, y, 11f); y += 16; line = w } else line += " $w" }
        if (line.isNotBlank()) text(line.trim(), l, y, 11f)
        text(t("Erstellt mit atmeo · Werte aus athletedata", "Created with atmeo · values from athletedata"), l, 815f, 9f, grey)
        doc.finishPage(page)
        val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
        val f = File(dir, "atmeo-${d.month}.pdf")
        f.outputStream().use { doc.writeTo(it) }
        doc.close()
        return f
    }

    fun share(ctx: Context, f: File) {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".share", f)
        val send = Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(send, t("Monatsbericht teilen", "Share monthly report")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Welcher Monat: in den ersten 5 Tagen der Vormonat, sonst der laufende. */
    fun defaultMonth(today: LocalDate): YearMonth = if (today.dayOfMonth <= 5) YearMonth.from(today).minusMonths(1) else YearMonth.from(today)
}
