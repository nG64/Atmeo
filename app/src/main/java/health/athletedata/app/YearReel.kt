package health.athletedata.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import health.athletedata.app.SharePoster.Kit
import health.athletedata.app.SharePoster.alpha
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Jahresrückblick in Szenen, in drei Stilen. Dieselben Szenen sind die Seiten in der App, das Reel und das Titelbild.
 * Alles liegt auf 1080 × 1920; oben 220 und unten 320 Bildpunkte bleiben frei, dort blendet Instagram seine Knöpfe ein.
 */
object YearReel {
    enum class Style(val key: String, private val de: String, private val en: String) {
        GLOW("glow", "Leuchtspur", "Light trail"), MAG("mag", "Magazin", "Magazine"), CLOCK("clock", "Jahresuhr", "Year clock");
        val title get() = t(de, en)
        companion object { fun of(key: String?) = entries.firstOrNull { it.key == key } ?: GLOW }
    }
    class Scene(val key: String, val kicker: String, val big: String = "", val unit: String = "", val text: String = "", val facts: List<Pair<String, String>> = emptyList(), val photo: Bitmap? = null) {
        /** Name in der Auswahl. */ val title get() = when (key) { "hours" -> t("Stunden", "Hours"); "sports" -> t("Sportarten", "Sports"); else -> kicker }
        /** Alles, was auf der Seite steht, für Screenreader. */ val spoken get() = (listOf(kicker, "$big $unit".trim(), text) + facts.map { "${it.first} ${it.second}" }).filter { it.isNotBlank() }.joinToString(". ")
    }
    class Data(val year: Int, val share: YearShare, val pages: List<RecapPage>, val legs: List<YearFilm.Leg> = emptyList(), /** Rolle gegen Straße und die Orte auf der Rolle. */ val inside: YearInside? = null) {
        private val drawn = legs.filter { it.way.size > 2 }
        /** Die Strecke zum längsten Tag, aber nur, wenn sie wirklich dazugehört. */
        val longest = share.longestKm?.let { km -> drawn.filter { it.sport == share.longestSport && it.km in km * 0.97..km * 1.03 }.maxByOrNull { it.km } }
        val tour = drawn.filter { it !== longest }.maxByOrNull { it.km } ?: longest
        val ways = drawn.sortedByDescending { it.km }.take(150)
        val best = share.weeks.indices.maxByOrNull { share.weeks[it].values.sum() } ?: -1
    }

    /** Diese Szenen sind im Reel zuerst aus: Werte zum Körper und Dinge, die nur für einen selbst sind. */
    val QUIET = setOf("fitness", "bests", "sleep", "plan", "ahead")
    const val PHOTOS = 3
    private const val W = 1080f; private const val H = 1920f; private const val M = 80f; private const val CROSS = 0.45

    fun scenes(d: Data, photos: List<Bitmap> = emptyList(), off: Set<String> = emptySet()): List<Scene> {
        val by = d.pages.associateBy { it.key }; val out = mutableListOf<Scene>(); val y = d.year; val s = d.share
        fun page(key: String) = by[key]?.let { p -> Scene(key, p.kicker, p.big, p.unit, p.text, p.lines.take(3)) }
        out += Scene("open", "$y", "$y", "", t("Mein Jahr im Sport", "My year in sport"))
        by["year"]?.let { out += Scene("hours", t("Trainingszeit", "Training time"), it.big, it.unit, it.text) }
        page("bestweek")?.let { out += it }
        by["km"]?.let { out += Scene("km", it.kicker, it.big, it.unit, it.text) }
        if (s.sports.isNotEmpty()) out += Scene("sports", t("Sportarten", "Sports"), facts = s.sports.take(4).map { (k, h) -> name(k) to "${int(h)} h" + (km(s, k)?.let { " · $it" } ?: "") })
        page("longest")?.let { p -> val l = d.longest
            out += if (l == null) p else Scene("longest", p.kicker, p.big, p.unit, p.text, listOfNotNull(t("Zeit", "Time") to Math.round(l.minutes).toInt().let { "%d:%02d h".format(it / 60, it % 60) },
                l.up.takeIf { it >= 50 }?.let { t("Anstieg", "Ascent") to "${int(it)} m" })) }
        d.inside?.let { x -> x.percent?.let { p -> out += Scene("inout", t("Drinnen und draußen", "Indoors and outdoors"), "$p", "%", t("deiner Radkilometer waren drinnen", "of your bike kilometres were indoors"),
                listOf(t("Draußen", "Outdoors") to "${int(x.outKm)} km", t("Drinnen", "Indoors") to "${int(x.inKm)} km", t("Meist drinnen", "Most indoors") to YearInside.month(x.top))) }
            if (x.places.isNotEmpty()) { val n = x.places.size; val c = x.countries; out += Scene("world", t("Virtuell um die Welt", "Around the world, virtually"), "$n", if (n == 1) t("Ort", "place") else t("Orte", "places"),
                if (c <= 1) t("besucht, ohne das Haus zu verlassen", "visited without leaving the house") else t("in $c Ländern, ohne das Haus zu verlassen", "in $c countries without leaving the house")) } }
        photos.take(PHOTOS).forEachIndexed { i, b -> out += Scene("photo$i", t("Momente", "Moments"), photo = b) }
        listOf("fitness", "bests", "sleep", "plan", "ahead").forEach { k -> page(k)?.let { out += it } }
        out += Scene("end", t("Geschafft", "Done"), facts = listOfNotNull(
            s.totalKm.takeIf { it >= 1 }?.let { t("Kilometer", "Kilometres") to int(it) }, t("Stunden", "Hours") to int(s.hours), t("Einheiten", "Sessions") to "${s.sessions}",
            s.longestKm?.takeIf { s.longestSport != "swim" }?.let { t("Längster Tag", "Longest day") to "${int(it)} km" }, s.bestWeekHours?.let { t("Stärkste Woche", "Biggest week") to "${Share.hm(it * 60)} h" }).take(4))
        return out.filter { it.key !in off }
    }
    private fun int(v: Double) = ShareReport.int(v)
    private fun name(k: String) = Share.sportNames[k] ?: if (k == "other") t("Sonstiges", "Other") else k.replaceFirstChar { it.uppercase() }
    private fun km(s: YearShare, k: String) = s.km.firstOrNull { it.first == k }?.second?.let { if (k == "swim") Units.meters(it) else "${int(it)} km" }
    private fun long(s: Scene) = when { s.key == "open" -> 2.8; s.key == "end" -> 3.6; s.photo != null -> 2.4; s.key == "hours" || s.key == "sports" -> 3.2; else -> 2.9 }

    /** Länge des Films in Sekunden. */ fun length(scenes: List<Scene>) = scenes.sumOf(::long) + CROSS

    fun film(ctx: Context, d: Data, style: Style, scenes: List<Scene>): ShareFilm { val r = Reel(ctx, d, style, scenes); val p = Clock(r.total)
        return ShareFilm(p, r.total, steady = false) { val out = p.sheet ?: Bitmap.createBitmap(W.toInt(), H.toInt(), Bitmap.Config.ARGB_8888).also { b -> p.sheet = b }; r.frame(p.now, out) } }
    private class Clock(val total: Double) : Play(null) { override fun seek(s: Double) { now = s; whole = (s / total).toFloat().coerceIn(0f, 1f) } }
    fun picture(ctx: Context, d: Data, style: Style, s: Scene): Bitmap = Reel(ctx, d, style, listOf(s)).still(0, Bitmap.createBitmap(W.toInt(), H.toInt(), Bitmap.Config.ARGB_8888))

    private const val GREEN = 0xFF1ED68A.toInt(); private const val ORANGE = 0xFFFF8A3D.toInt(); private const val BLUE = 0xFF46B4F0.toInt(); private const val VIOLET = 0xFFA698FF.toInt()
    private const val GOLD = 0xFFFFC95A.toInt(); private const val GREY = 0xFF93A0AC.toInt(); private const val WHITE = -1
    private const val CREAM = 0xFFECE7DD.toInt(); private const val NIGHT = 0xFF1B2A26.toInt(); private const val PINE = 0xFF1F3D36.toInt(); private const val RUST = 0xFFC4583A.toInt(); private const val SEA = 0xFF2F6E8C.toInt(); private const val SAND = 0xFFD9C7A3.toInt()
    /** Breite und Helligkeit eines Scheins ohne Unschärfe, für die Kamerafahrt. */ private val GLOW = List(16) { 4.2f - it * 0.19f to 4 + it / 2 }
    private val ORDER = listOf("ride", "run", "swim", "strength")
    private fun neon(k: String) = when (k) { "ride" -> GREEN; "run" -> ORANGE; "swim" -> BLUE; "strength" -> VIOLET; else -> GREY }

    /** Farben einer Szene. */
    private class Tint(val bg: Int, val ink: Int, val sub: Int, val hot: Int)
    private fun tint(style: Style, key: String): Tint = if (style == Style.MAG) when (key) {
        "open", "end", "bests" -> Tint(CREAM, NIGHT, 0xFF6E6A5E.toInt(), RUST); "hours", "km", "plan" -> Tint(PINE, CREAM, 0xFFB9C4B8.toInt(), 0xFFE9B44C.toInt())
        "bestweek" -> Tint(0xFFE3B04B.toInt(), NIGHT, 0xFF5A4A20.toInt(), RUST); "longest", "ahead", "world" -> Tint(RUST, 0xFFFFF3E8.toInt(), 0xFFFFD9A8.toInt(), 0xFFFFE3B8.toInt())
        "sleep" -> Tint(0xFF2A3350.toInt(), CREAM, 0xFFB4BAD0.toInt(), 0xFFE9B44C.toInt()); "fitness", "inout" -> Tint(SEA, 0xFFEAF4F8.toInt(), 0xFFB5D3E0.toInt(), 0xFFFFD98A.toInt()); "sports" -> Tint(PINE, CREAM, 0xFFB9C4B8.toInt(), RUST); else -> Tint(NIGHT, CREAM, 0xFFB9C4B8.toInt(), RUST) }
    else { val hot = when (key) { "bestweek", "longest", "ahead" -> GOLD; "sleep", "inout" -> VIOLET; "fitness", "sports", "end" -> BLUE; "bests" -> 0xFFFF6E93.toInt(); else -> GREEN }; Tint(0xFF07090C.toInt(), WHITE, GREY, hot) }

    /** Zeichnet die Szenen; gehört immer nur einem Thread. */
    class Reel(private val ctx: Context, private val d: Data, private val style: Style, val scenes: List<Scene>) {
        private val starts: List<Double>; val total: Double
        init { var at = 0.0; starts = scenes.map { s -> at.also { at += long(s) } }; total = at + CROSS }
        private val mist = Bitmap.createBitmap(270, 480, Bitmap.Config.ARGB_8888); private val add = PorterDuffXfermode(PorterDuff.Mode.ADD)
        private val plus = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = add }; private val soft = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG); private val tab = Play(null)
        private lateinit var g: Kit; private lateinit var c: Canvas; private lateinit var k: Tint
        /** Sekunden seit Beginn der Szene. */ private var p = 0.0
        private val mag get() = style == Style.MAG
        private fun e(from: Double, long: Double) = Play.ease(((p - from) / long).toFloat())

        fun seconds(i: Int) = long(scenes[i])
        private fun open(out: Bitmap) { g = Kit(ctx, out, SharePoster.Look(false, "ride"), out.height, tab); c = g.c; c.scale(out.width / W, out.height / H) }
        /** Ein Bild des ganzen Films. */
        fun frame(t: Double, out: Bitmap): Bitmap { open(out)
            val i = starts.indexOfLast { it <= t }.coerceAtLeast(0); val at = t - starts[i]
            if (i == 0 || at >= CROSS) { scene(i, at); return out }
            val f = Play.ease((at / CROSS).toFloat())
            if (mag) { c.save(); c.translate(0f, -H * 0.3f * f); scene(i - 1, t - starts[i - 1]); c.restore(); c.save(); c.translate(0f, H * (1f - f)); c.clipRect(0f, 0f, W, H); scene(i, at); c.restore() }
            else { val z = 1f + 0.08f * f; c.save(); c.scale(z, z, W / 2, H * 0.45f); scene(i - 1, t - starts[i - 1]); c.restore()
                c.saveLayerAlpha(0f, 0f, W, H, (f * 255).toInt()); val q = 0.94f + 0.06f * f; c.save(); c.drawColor(tint(style, scenes[i].key).bg); c.scale(q, q, W / 2, H * 0.45f); scene(i, at); c.restore(); c.restore() }
            return out }
        /** Szene [i] nach [t] Sekunden, ohne Übergang. */
        fun part(i: Int, t: Double, out: Bitmap): Bitmap { open(out); scene(i, t); return out }
        fun still(i: Int, out: Bitmap) = part(i, 99.0, out)

        // ---------- Werkzeug ----------

        private fun paint(color: Int) { g.fill(color) }
        private fun fit(s: String, size: Float, maxW: Float, font: android.graphics.Typeface = g.num): Float { var z = size; while (z > 24f && g.width(s, z, font) > maxW) z -= max(1f, z * 0.03f); return z }
        /** Leuchtlinie, im Magazin eine satte Linie ohne Schein. */
        private fun line(path: Path, color: Int, w: Float, a: Float = 1f) {
            if (a <= 0.01f) return
            if (mag) { g.stroke(alpha(color, (a * 255).toInt()), w * 1.5f); c.drawPath(path, g.p); return }
            mist.eraseColor(0); val m = Canvas(mist); m.scale(0.25f, 0.25f); val q = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; this.color = alpha(color, (a * 130).toInt()); strokeWidth = w * 3f; maskFilter = BlurMaskFilter(w * 5f, BlurMaskFilter.Blur.NORMAL) }
            m.drawPath(path, q); q.color = alpha(color, (a * 150).toInt()); q.strokeWidth = w * 1.8f; q.maskFilter = BlurMaskFilter(w * 1.6f, BlurMaskFilter.Blur.NORMAL); m.drawPath(path, q)
            c.drawBitmap(mist, null, RectF(0f, 0f, W, H), plus)
            g.stroke(alpha(color, (a * 255).toInt()), w); c.drawPath(path, g.p); g.stroke(alpha(Ramps.mix(color, WHITE, 0.8f), (a * 235).toInt()), w * 0.42f); c.drawPath(path, g.p)
        }
        /** Das Stück 0..[f] einer Linie; [tip] bekommt ihr Ende. */
        private fun part(path: Path, f: Float, tip: FloatArray? = null): Path { val m = PathMeasure(path, false); val n = m.length * f.coerceIn(0f, 1f); tip?.let { m.getPosTan(n, it, null) }; return Path().also { m.getSegment(0f, n, it, true) } }
        private fun dot(x: Float, y: Float, a: Float = 1f, r: Float = 15f) {
            if (!mag) { paint(WHITE); g.p.shader = RadialGradient(x, y, r * 5, intArrayOf(alpha(WHITE, (a * 140).toInt()), alpha(WHITE, 0)), null, Shader.TileMode.CLAMP); c.drawCircle(x, y, r * 5, g.p) }
            paint(alpha(k.ink, (a * 255).toInt())); c.drawCircle(x, y, r, g.p) }
        private fun way(l: YearFilm.Leg, cx: Float, cy: Float, w: Float, h: Float) = way(l.way, cx, cy, w, h)
        private fun way(p: List<RouteShape.Point>, cx: Float, cy: Float, w: Float, h: Float): Path { val f = cos(Math.toRadians(p.first().lat)); val x = p.map { it.lng * f }; val y = p.map { -it.lat }
            val z = min(w / max(1e-9, x.max() - x.min()), h / max(1e-9, y.max() - y.min())); val mx = (x.max() + x.min()) / 2; val my = (y.max() + y.min()) / 2
            return Path().apply { for (i in x.indices) { val a = (cx + (x[i] - mx) * z).toFloat(); val b = (cy + (y[i] - my) * z).toFloat(); if (i == 0) moveTo(a, b) else lineTo(a, b) } } }
        /** Alle Strecken übereinander, jede in ähnlicher Größe um dieselbe Mitte; einmal gezeichnet, dann nur noch bewegt. */
        private val tangle by lazy { if (d.ways.size < 8) null else Bitmap.createBitmap(540, 540, Bitmap.Config.ARGB_8888).also { b -> val q = Canvas(b); val r = java.util.Random(7); val a = (3200f / d.ways.size).coerceIn(34f, 120f)
            val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.style = Paint.Style.STROKE; strokeWidth = 1.5f; strokeJoin = Paint.Join.ROUND; xfermode = add }
            d.ways.forEach { l -> val z = 200f + r.nextFloat() * 260f; pen.color = alpha(neon(l.sport), a.toInt()); q.drawPath(way(l, 270f + (r.nextFloat() - 0.5f) * 130f, 270f + (r.nextFloat() - 0.5f) * 130f, z, z), pen) } } }
        private fun tangle(cx: Float, cy: Float, size: Float, a: Float, turn: Float) { val b = tangle ?: return; plus.alpha = (a * 255).toInt().coerceIn(0, 255); val s = size / b.width
            c.drawBitmap(b, Matrix().apply { postTranslate(-b.width / 2f, -b.height / 2f); postScale(s, s); postRotate(turn); postTranslate(cx, cy) }, plus); plus.alpha = 255 }
        private fun wrap(s: String, size: Float, maxW: Float, font: android.graphics.Typeface): List<String> { val out = mutableListOf(""); s.split(" ").forEach { w -> val x = (out.last() + " " + w).trim(); if (out.last().isEmpty() || g.width(x, size, font) <= maxW) out[out.lastIndex] = x else out += w }; return out }
        private fun say(s: String, y: Float, color: Int = Ramps.mix(k.ink, k.sub, 0.4f)) = wrap(s, 45f, W - 2 * M - 60f, g.med).take(2).forEachIndexed { i, x -> g.text(x, M, y + i * 56f, 45f, color, g.med, maxW = W - 2 * M) }
        private fun facts(f: List<Pair<String, String>>, y: Float) { if (f.isEmpty()) return; val w = (W - 2 * M - 30f * (f.size - 1)) / f.size
            f.forEachIndexed { i, (l, v) -> val x = M + i * (w + 30f); val a = e(0.7 + i * 0.12, 0.5); val d = (1 - a) * 24f; g.text(l, x, y + d, 31f, alpha(k.sub, (a * 255).toInt()), g.med, maxW = w); g.text(v, x, y + 62f + d, fit(v, 58f, w), alpha(k.ink, (a * 255).toInt()), g.num) } }
        private fun head(s: Scene) { if (mag) g.text(s.kicker, M, 300f, 54f, k.ink, g.med, maxW = W - 2 * M) else { g.text("${d.year}", M, 300f, 54f, k.ink); g.text(s.kicker.uppercase(I18n.locale), W - M, 300f, 54f, k.ink, g.num, Paint.Align.RIGHT, W - 2 * M - 150f) } }
        /** Große Zahl mit Einheit; zählt hoch. */
        private fun number(s: Scene, y: Float, most: Float) { val us = 0.30f; var z = most; while (z > 60f && g.width(s.big, z, g.num) + (if (s.unit.isEmpty()) 0f else z * 0.07f + g.width(s.unit, z * us, g.semi)) > W - 2 * M) z -= 4f
            val a = e(0.05, 0.35); val now = health.athletedata.app.ui.countShown(s.big, e(0.1, 1.2)); g.text(now, M - z * 0.02f, y, z, alpha(k.ink, (a * 255).toInt())); val w = g.width(now, z, g.num)
            if (s.unit.isNotEmpty()) g.text(s.unit, M + w + z * 0.05f, y, z * us, alpha(if (mag) k.hot else k.sub, (a * 255).toInt()), g.semi) }
        private fun mark(x: Float, y: Float, a: Float) { val col = alpha(k.ink, (a * 255).toInt()); val w = 76f + g.width("atmeo", 58f, g.semi); g.logo(x - w / 2, y - 62f, 78f, col); g.text("atmeo", x - w / 2 + 78f, y, 58f, col, g.semi) }

        // ---------- Motive ----------

        private val weeks = d.share.weeks; private val sums = weeks.map { it.values.sum() }; /** Bis hierhin gibt es Daten; danach endet die Linie, statt auf null zu fallen. */ private val seen = sums.indexOfLast { it > 0 } + 1
        private val top = sums.maxOrNull()?.takeIf { it > 0 } ?: 1.0
        private fun months(y: Float, color: Int, x0: Float = M, x1: Float = W - M) { val f = DateTimeFormatter.ofPattern("MMM", I18n.locale); for (m in 0 until 12) g.text(java.time.LocalDate.of(d.year, m + 1, 1).format(f).take(1).uppercase(), x0 + (x1 - x0) * (m + 0.5f) / 12, y, 32f, color, g.semi, Paint.Align.CENTER) }
        /** Das Jahr als Linie: eine Welle je Sportart oder für alles zusammen. */
        private fun wave(v: List<Double>, y: Float, h: Float, most: Double): Path = Path().apply { val n = seen.coerceIn(2, max(2, v.size)); val all = v.size.coerceAtLeast(2)
            fun x(i: Int) = W * i / (all - 1f)
            fun yy(i: Int) = y - (h * (v.getOrElse(i) { 0.0 } / most)).toFloat()
            moveTo(0f, yy(0)); for (i in 1 until n) { val m = (x(i - 1) + x(i)) / 2; cubicTo(m, yy(i - 1), m, yy(i), x(i), yy(i)) } }
        /** 52 Wochen als Balken. */
        private fun bars(x0: Float, x1: Float, y: Float, h: Float, f: Float, color: (Int) -> Int) { val n = weeks.size.coerceAtLeast(1); val w = (x1 - x0) / n
            sums.forEachIndexed { i, v -> val a = ((f * (n + 8) - i) / 8f).coerceIn(0f, 1f); val b = max(4f, (h * v / top).toFloat() * Play.ease(a)); paint(color(i)); c.drawRect(x0 + i * w, y - b, x0 + i * w + w * 0.62f, y, g.p) } }
        /** Die Jahresuhr: jede Woche ein Strahl, gestapelt nach Sportart. */
        private fun ring(cx: Float, cy: Float, r0: Float, reach: Float, f: Float, only: Int = -1, a: Float = 1f) { val n = weeks.size.coerceAtLeast(52); val lw = 0.72f * 2 * PI.toFloat() * r0 / n
            for (i in 0 until n) { val w = (i + 0.5) / n * 2 * PI - PI / 2; val cs = cos(w).toFloat(); val sn = sin(w).toFloat(); val on = ((f * n - i)).coerceIn(0f, 1f); val hot = i == only
                fun ray(from: Float, to: Float, col: Int) { g.stroke(col, lw, Paint.Cap.BUTT); c.drawLine(cx + cs * from, cy + sn * from, cx + cs * to, cy + sn * to, g.p) }
                val sum = sums.getOrElse(i) { 0.0 }; val full = max(6f, (reach * sum / top).toFloat()); if (on < 1f) ray(r0, r0 + full, alpha(WHITE, (22 * a).toInt())); if (on <= 0f || sum <= 0) continue
                if (hot) { val q = Path().apply { moveTo(cx + cs * r0, cy + sn * r0); lineTo(cx + cs * (r0 + full), cy + sn * (r0 + full)) }; for ((z, l) in GLOW) { g.stroke(alpha(GOLD, (l * a).toInt()), lw * z); c.drawPath(q, g.p) }; ray(r0, r0 + full, alpha(GOLD, (a * 255).toInt())); continue }
                var r = r0; weeks[i].entries.sortedBy { ORDER.indexOf(it.key).let { q -> if (q < 0) 9 else q } }.forEach { (s, h) -> val l = (full * h / sum).toFloat() * on; if (l > 0.5f) ray(r, r + max(1f, l - 2f), alpha(neon(s), (a * (if (only >= 0) 70 else 255)).toInt())); r += l } } }
        private fun arc(cx: Float, cy: Float, r: Float, w: Float, f: Float, color: Int) { g.stroke(alpha(k.ink, if (mag) 40 else 26), w); c.drawCircle(cx, cy, r, g.p); if (f > 0.002f) line(Path().apply { addArc(RectF(cx - r, cy - r, cx + r, cy + r), -90f, 359.9f * f.coerceAtMost(1f)) }, color, if (mag) w / 1.5f else w) }
        /** Die Erde mit dem geschafften Teil ihres Umfangs. */
        private fun globe(cx: Float, cy: Float, r: Float, km: Double) { g.stroke(alpha(k.ink, 34), 3f); for (q in listOf(0.35f, 0.75f)) c.drawOval(RectF(cx - r * q, cy - r, cx + r * q, cy + r), g.p); for (q in listOf(-0.5f, 0f, 0.5f)) { val h = r * kotlin.math.sqrt(1 - q * q); c.drawLine(cx - h, cy + r * q, cx + h, cy + r * q, g.p) }
            arc(cx, cy, r, 12f, (km / 40075).toFloat() * e(0.2, 1.4), k.hot) }

        private fun scene(i: Int, t: Double) { val s = scenes[i]; p = t; k = tint(style, s.key); c.drawColor(k.bg)
            if (!mag) { paint(WHITE); g.p.shader = RadialGradient(W / 2, 780f, 1150f, intArrayOf(alpha(k.hot, 46), alpha(k.hot, 0)), null, Shader.TileMode.CLAMP); c.drawRect(-60f, -120f, W + 60f, H + 120f, g.p); g.p.shader = null }
            if (s.photo != null) { photo(s, s.photo); return }
            when (s.key) { "open" -> open(s); "end" -> end(s); "sports" -> sports(s); else -> value(s) } }

        private fun open(s: Scene) { val f = e(0.1, 0.6); val drift = min(p, 6.0).toFloat(); val a = (f * 255).toInt()
            when (style) {
                Style.MAG -> { g.text(t("Mein Sportjahr", "My year in sport").uppercase(I18n.locale), M, 300f, 56f, k.ink, spacing = 0.08f); val yy = "${d.year}"
                    c.save(); c.clipRect(0f, 330f, W, 905f); g.text(yy.take(2), 50f, 905f + (1 - e(0.05, 0.6)) * 600f, 800f, k.ink); c.restore(); c.save(); c.clipRect(0f, 930f, W, 1510f); g.text(yy.drop(2), 50f, 1500f + (1 - e(0.2, 0.6)) * 620f, 800f, k.hot); c.restore()
                    bars(M, 900f, 1610f, 86f, e(0.6, 1.2)) { if (it == d.best) k.hot else k.ink }; g.logo(900f, 236f, 92f, alpha(k.ink, a)) }
                Style.CLOCK -> { ring(W / 2, 830f, 300f, 170f, 0f, a = f); g.text(s.big, W / 2, 905f, 250f, alpha(k.ink, a), align = Paint.Align.CENTER); title(s, 1400f, a) ; mark(W / 2, 1560f, f) }
                Style.GLOW -> { tangle(W / 2, 860f, 1240f + 40f * drift, 0.35f + 0.65f * f, drift * 1.6f)
                    val hot = listOfNotNull(d.ways.firstOrNull { it.sport == "ride" }, d.ways.firstOrNull { it.sport == "run" }, d.ways.filter { it.sport == "ride" }.getOrNull(3)).distinct()
                    if (hot.isEmpty()) year(0.25f) else hot.forEachIndexed { i, l -> val z = 940f - i * 130f; line(part(way(l, W / 2 + (i - 1) * 24f, 860f, z, z), e(0.15 + i * 0.2, 1.5)), listOf(GREEN, ORANGE, BLUE)[i], 10f) }
                    // Dunkler Hof, damit die Jahreszahl auf den Linien ruhig steht
                    paint(WHITE); g.p.shader = RadialGradient(W / 2, 860f, 480f, intArrayOf(alpha(k.bg, (f * 170).toInt()), alpha(k.bg, 0)), null, Shader.TileMode.CLAMP); c.drawRect(0f, 380f, W, 1340f, g.p); g.p.shader = null
                    val z = 0.92f + 0.08f * f; c.save(); c.scale(z, z, W / 2, 860f); g.text(s.big, W / 2, 1010f, 430f, alpha(k.ink, a), align = Paint.Align.CENTER); c.restore(); title(s, 1470f, a); mark(W / 2, 1590f, f) } } }
        private fun title(s: Scene, y: Float, a: Int) { g.text(s.text.uppercase(I18n.locale), W / 2, y, 70f, alpha(k.ink, a), align = Paint.Align.CENTER, spacing = 0.12f) }
        /** Das Jahr als geschlossene Linie um die Mitte: je mehr Stunden, desto weiter außen. */
        private fun year(f: Float) { if (sums.size < 3) return; val n = max(52, sums.size); val q = Path(); for (i in 0..n) { val v = (sums.getOrElse(i % n) { 0.0 } / top).toFloat(); val w = i / n.toFloat() * 2 * PI - PI / 2; val r = 330f + 130f * v; val x = W / 2 + (cos(w) * r).toFloat(); val y = 860f + (sin(w) * r).toFloat(); if (i == 0) q.moveTo(x, y) else q.lineTo(x, y) }
            line(part(q, max(f, e(0.2, 1.7))), GREEN, 10f) }

        private fun end(s: Scene) { val f = e(0.0, 0.5)
            if (mag) { g.text(s.kicker, M, 330f, 54f, k.ink, g.med); g.text("${d.year}", M - 8f, 700f, 440f, k.hot); s.facts.forEachIndexed { i, (l, v) -> val y = 860f + i * 170f; val a = e(0.25 + i * 0.15, 0.5); g.fill(alpha(k.ink, (a * 60).toInt())); c.drawRect(M, y - 90f, M + (W - 2 * M) * a, y - 87f, g.p)
                g.text(l, M, y + 30f, 46f, alpha(k.ink, (a * 255).toInt()), g.med); g.text(v, W - M, y + 45f, 130f, alpha(k.ink, (a * 255).toInt()), align = Paint.Align.RIGHT) }; mark(W / 2, 1610f, f); return }
            head(s); if (style == Style.CLOCK || tangle == null) { if (style == Style.CLOCK) ring(W / 2, 680f, 200f, 110f, 1f, a = f) else { c.save(); c.scale(0.55f, 0.55f, W / 2, 480f); year(0f); c.restore() } } else { tangle(W / 2, 690f, 900f, f, min(p, 6.0).toFloat() * 2f); d.tour?.let { line(part(way(it, W / 2, 690f, 540f, 540f), e(0.2, 1.4)), GREEN, 9f) } }
            s.facts.forEachIndexed { i, (l, v) -> val a = e(0.3 + i * 0.14, 0.5); val x = if (i % 2 == 0) M else 575f; val y = 1190f + i / 2 * 190f + (1 - a) * 30f; val col = (a * 255).toInt(); g.text(v, x, y, fit(v, 132f, 430f), alpha(k.ink, col)); g.text(l, x, y + 50f, 40f, alpha(k.sub, col), g.med, maxW = 430f) }
            mark(W / 2, 1590f, e(0.9, 0.6)) }

        private fun sports(s: Scene) { val list = d.share.sports.take(4); if (list.isEmpty()) return; val sum = list.sumOf { it.second }
            when (style) {
                Style.MAG -> { // Fläche nach Stunden; auch die kleinste bleibt lesbar
                    val low = 215f; val first = 560f; val rest = H - 230f - first - low * (list.size - 1); var y = 0f
                    list.forEachIndexed { i, (n, h) -> val hh = (if (i == 0) first else low) + (rest * h / sum).toFloat() + (if (i == list.lastIndex) 230f else 0f); val bg = when (n) { "ride" -> PINE; "run" -> RUST; "swim" -> SEA; "strength" -> SAND; else -> NIGHT }; val ink = if (bg == SAND) NIGHT else 0xFFFFF3E8.toInt()
                        val a = if (i == 0) 1f else e(0.15 + i * 0.14, 0.55); c.save(); c.translate(W * (1 - a), 0f); paint(bg); c.drawRect(0f, y, W + 4, y + hh + 2, g.p); val v = "${int(h)} h"
                        // Unten bleibt Platz für die Knöpfe von Instagram
                        val km = km(d.share, n); if (i == 0) { g.text(name(n), M, 300f, 54f, ink, g.med); km?.let { g.text(it, M, 372f, 50f, ink, g.med) }; g.text(v, M - 8f, y + hh - 70f, fit(v, min(400f, (hh - 420f) * 1.3f).coerceAtLeast(150f), 850f), ink) }
                        else { val room = if (i == list.lastIndex) hh - 230f else hh; val mid = y + room / 2; val z = (room * 0.55f).coerceIn(120f, 230f); g.text(v, M - 4f, mid + z * 0.36f, z, ink); g.text(name(n), 560f, mid + (if (km == null) 16f else -8f), 48f, ink, g.med); km?.let { g.text(it, 560f, mid + 52f, 44f, ink, g.med) } }
                        c.restore(); y += hh } }
                Style.CLOCK -> { head(s); list.forEachIndexed { i, (n, h) -> arc(W / 2, 750f, 350f - i * 78f, 34f, (h / sum).toFloat() * e(0.15 + i * 0.15, 1.2), neon(n)) }; rows(list, 1250f, 95f) }
                Style.GLOW -> { head(s); val gap = 1150f / list.size; list.forEachIndexed { i, (n, h) -> val y = 400f + gap * i; val v = weeks.map { it[n] ?: 0.0 }; val most = v.maxOrNull()?.takeIf { it > 0 } ?: 1.0; val big = 0.45f + 0.55f * (h / list[0].second).toFloat()
                        if (v.size > 2) line(part(wave(v, y + gap * 0.5f, gap * 0.42f * big, most), e(0.1 + i * 0.15, 1.6)), neon(n), 8f); val a = (e(0.4 + i * 0.15, 0.5) * 255).toInt()
                        g.text(name(n), M, y + gap * 0.5f + 62f, 48f, alpha(neon(n), a)); val km = km(d.share, n); g.text(km ?: "${int(h)} h", M, y + gap * 0.5f + 138f, 80f, alpha(k.ink, a)); if (km != null) g.text("${int(h)} h", W - M, y + gap * 0.5f + 138f, 62f, alpha(k.sub, a), g.semi, Paint.Align.RIGHT) } } } }
        private fun rows(list: List<Pair<String, Double>>, y: Float, step: Float) = list.forEachIndexed { i, (n, h) -> val a = (e(0.4 + i * 0.13, 0.5) * 255).toInt(); val yy = y + i * step; paint(alpha(neon(n), a)); c.drawCircle(M + 14f, yy - 20f, 14f, g.p); g.text(name(n), M + 50f, yy, 50f, alpha(k.ink, a), g.med)
            km(d.share, n)?.let { g.text(it, 760f, yy, 58f, alpha(k.sub, a), g.semi, Paint.Align.RIGHT) }; g.text("${int(h)} h", W - M, yy, 70f, alpha(k.ink, a), align = Paint.Align.RIGHT) }

        /** Alle übrigen Szenen: Motiv, große Zahl, ein Satz und bis zu drei Werte. */
        private fun value(s: Scene) {
            if (s.key == "hours" && style == Style.CLOCK) { head(s); ring(W / 2, 830f, 300f, 170f, e(0.1, 2.1)); g.text(health.athletedata.app.ui.countShown(s.big, e(0.1, 2.1)), W / 2, 880f, fit(s.big, 210f, 460f), k.ink, align = Paint.Align.CENTER); g.text(t("Stunden", "Hours"), W / 2, 945f, 44f, k.sub, g.med, Paint.Align.CENTER)
                val on = ORDER.filter { o -> weeks.any { (it[o] ?: 0.0) > 0 } }; val gap = 36f; val w = on.sumOf { 36.0 + g.width(name(it), 40f, g.med) }.toFloat() + gap * (on.size - 1); var x = (W - w) / 2
                on.forEach { o -> paint(neon(o)); c.drawCircle(x + 12f, 1396f, 12f, g.p); x += 36f + g.text(name(o), x + 36f, 1410f, 40f, k.sub, g.med) + gap }; val a = (e(1.2, 0.6) * 255).toInt(); g.text(s.text, W / 2, 1520f, fit(s.text, 62f, W - 2 * M), alpha(k.ink, a), align = Paint.Align.CENTER); return }
            // Im Magazin steht die Zahl mal oben, mal unten
            val above = mag && s.key in setOf("bestweek", "longest", "ahead", "sleep"); val y0 = if (above) 1010f else 360f; val y1 = if (above) 1440f else 1040f; val cy = (y0 + y1) / 2; val r = (y1 - y0) / 2 - 20f
            c.save(); art(s, y0, y1, cy, r); c.restore(); head(s)
            val base = if (above) 740f else if (s.facts.isEmpty()) 1400f else 1330f; number(s, base, if (mag && s.key != "world" && s.key != "inout") (if (above) 520f else 400f) else 320f)
            c.save(); val a = e(0.45, 0.5); say(s.text, base + (if (above) 118f else 84f), alpha(if (mag) k.ink else Ramps.mix(k.ink, k.sub, 0.4f), (a * 255).toInt())); c.restore(); facts(s.facts, 1536f) }

        private fun art(s: Scene, y0: Float, y1: Float, cy: Float, r: Float) { val f = e(0.15, 1.7); val tip = FloatArray(2)
            fun trace(l: YearFilm.Leg, w: Float) { val q = way(l, W / 2, cy, W - 2 * M - 60f, y1 - y0 - 60f); if (!mag) line(q, k.hot, w, 0.18f); val x = part(q, f, tip); line(x, k.hot, w); dot(tip[0], tip[1]) }
            when (s.key) {
                "hours" -> if (mag) bars(M, W - M, 1000f, 560f, e(0.1, 1.6)) { if (it == d.best) k.hot else k.ink }.also { months(1060f, k.sub) }
                    else { if (sums.size > 2) { months(1040f, k.sub, 0f, W); val q = wave(sums, 970f, 480f, top); val area = Path(part(q, f, tip)).apply { lineTo(tip[0], 985f); lineTo(0f, 985f); close() }; paint(WHITE); g.p.shader = LinearGradient(0f, 480f, 0f, 985f, alpha(k.hot, 80), alpha(k.hot, 0), Shader.TileMode.CLAMP); c.drawPath(area, g.p); g.p.shader = null; line(part(q, f, tip), k.hot, 10f); if (f < 1f) dot(tip[0], tip[1]) } }
                "bestweek" -> when (style) {
                    Style.MAG -> bars(M, W - M, y1, y1 - y0, e(0.1, 1.4)) { if (it == d.best) k.hot else alpha(k.ink, 90) }
                    // Die Kamera fährt vom ganzen Ring auf die stärkste Woche zu
                    Style.CLOCK -> if (d.best >= 0) { val z = e(0.1, 1.3); val n = weeks.size.coerceAtLeast(52); val w = (d.best + 0.5) / n * 360.0 - 90; c.translate(W / 2, 830f - 180f * z); c.scale(1f + 1.5f * z, 1f + 1.5f * z); c.rotate(((90 - w) * z).toFloat()); c.translate(-(cos(Math.toRadians(w)) * 385 * z).toFloat(), -(sin(Math.toRadians(w)) * 385 * z).toFloat())
                        ring(0f, 0f, 300f, 170f, 1f, if (z > 0.3f) d.best else -1) }
                    Style.GLOW -> { if (sums.size > 2) { months(1040f, k.sub, 0f, W); val q = wave(sums, 970f, 480f, top); line(part(q, e(0.0, 0.9)), GREEN, 7f, 0.5f); val x = W * d.best / (sums.size - 1f); val h = 480f * e(0.7, 0.8); line(Path().apply { moveTo(x, 970f); lineTo(x, 969f - h) }, k.hot, 13f); dot(x, 969f - h, e(0.7, 0.3)) } } }
                "km" -> d.tour?.takeIf { style != Style.CLOCK }?.let { l -> if (mag) contours(l, cy, r) else tangle(W / 2, cy, 1050f, 0.28f, 0f); trace(l, 11f) } ?: globe(W / 2, cy, r - 10f, d.share.totalKm)
                "longest" -> d.longest?.let { trace(it, 12f) } ?: road(cy, f)
                "inout" -> d.inside?.let { x -> val most = (0 until 12).maxOf { x.out[it] + x.inside[it] }.coerceAtLeast(1.0); val hh = y1 - y0 - 130f; val step = (W - 2 * M) / 12; months(y1 + 6f, k.sub)
                    for (m in 0 until 12) { val a = Play.ease(((f * 18 - m) / 6f).coerceIn(0f, 1f)); val u = (hh * x.out[m] / most).toFloat() * a; val o = (hh * x.inside[m] / most).toFloat() * a; val l = M + m * step + step * 0.19f; val rr = l + step * 0.62f; val b = y1 - 60f
                        if (u > 1f) { paint(if (mag) alpha(k.ink, 150) else GREEN); c.drawRoundRect(l, b - u, rr, b, 10f, 10f, g.p) }; if (o > 1f) { paint(if (mag) k.hot else VIOLET); c.drawRoundRect(l, b - u - o - (if (u > 1f) 6f else 0f), rr, b - u - (if (u > 1f) 6f else 0f), 10f, 10f, g.p) } }
                    val names = listOf(t("Draußen", "Outdoors") to (if (mag) alpha(k.ink, 150) else GREEN), t("Drinnen", "Indoors") to (if (mag) k.hot else VIOLET)); var lx = M
                    names.forEach { (n, col) -> paint(col); c.drawCircle(lx + 12f, y0 + 6f, 12f, g.p); lx += 36f + g.text(n, lx + 36f, y0 + 20f, 40f, k.sub, g.med) + 40f } }
                "world" -> d.inside?.let { world(it, y0, f) }
                "fitness" -> { val a = d.share.ctlStart; val b = d.share.ctlEnd; if (a != null && b != null) { val hi = max(a, b).coerceAtLeast(1.0); fun yy(v: Double) = (y1 - 110f - (y1 - y0 - 260f) * (v / hi)).toFloat()
                    line(part(Path().apply { moveTo(M + 60f, yy(a)); lineTo(W - M - 60f, yy(b)) }, f, tip), k.hot, 11f); dot(M + 60f, yy(a)); dot(tip[0], tip[1]); g.text("${Math.round(a)}", M + 60f, yy(a) - 50f, 90f, k.sub, g.num, Paint.Align.CENTER); val z = (e(1.3, 0.5) * 255).toInt(); g.text("${Math.round(b)}", W - M - 60f, yy(b) - 50f, 110f, alpha(k.ink, z), g.num, Paint.Align.CENTER) } }
                "sleep" -> (s.big.split(":").let { q -> (q.getOrNull(0)?.toFloatOrNull() ?: 0f) + (q.getOrNull(1)?.toFloatOrNull() ?: 0f) / 60 }).let { h -> arc(W / 2, cy, r - 20f, 34f, h / 24 * f, k.hot); g.text("24 h", W / 2, cy + 28f, 80f, k.sub, g.semi, Paint.Align.CENTER) }
                "plan" -> arc(W / 2, cy, r - 20f, 40f, (s.big.toFloatOrNull() ?: 0f) / 100 * f, k.hot)
                // Ein Punkt je Tag bis zum Rennen
                "ahead" -> { val n = (s.big.filter { it.isDigit() }.toIntOrNull() ?: 0).coerceIn(1, 400); val area = (W - 2 * M) * (y1 - y0 - 40f) / n; val cols = max(1, Math.ceil(((W - 2 * M) / kotlin.math.sqrt(area)).toDouble()).toInt()); val z = min((W - 2 * M) / cols, 90f)
                    for (i in 0 until n) { val a = ((f * (n + 40) - i) / 40f).coerceIn(0f, 1f); if (a <= 0f) break; val x = M + (i % cols + 0.5f) * z; val y = y0 + 20f + (i / cols + 0.5f) * z; paint(alpha(if (i == n - 1) k.ink else k.hot, (a * (if (i == n - 1) 255 else 190)).toInt())); c.drawCircle(x, y, z * (if (i == n - 1) 0.42f else 0.26f), g.p) } }
                "bests" -> for (i in 0 until 5) { val q = 1f - i * 0.17f; val a = e(0.1 + (4 - i) * 0.12, 0.7); arc(W / 2, cy, (r - 20f) * q, 6f + i * 5f, (0.35f + 0.13f * i) * a, Ramps.mix(k.hot, if (mag) k.ink else GOLD, i / 5f)) }
            } }
        /** Alle Länder als eine Fläche, von 72° Nord bis 56° Süd über die ganze Breite. */
        private val land by lazy { Path().apply { World.all(ctx).forEach { x -> x.rings.forEach { r -> for (i in 0 until r.size - 1 step 2) { val a = mx(r[i].toDouble()); val b = my(r[i + 1].toDouble()); if (i == 0) moveTo(a, b) else lineTo(a, b) }; close() } } } }
        private fun mx(lng: Double) = ((lng + 180) / 360 * W).toFloat()
        private fun my(lat: Double) = ((74 - lat) / 360 * W * 1.12f).toFloat()
        /** Die Weltkarte mit den Orten von der Rolle, verbunden in der Reihenfolge des ersten Besuchs; darunter ihre Umrisse. */
        private fun world(x: YearInside, y0: Float, f: Float) { val top = y0 - 10f; val h = my(-56.0); val glow = if (mag) k.hot else GREEN
            c.save(); c.translate(0f, top); c.clipRect(0f, 0f, W, h); paint(if (mag) alpha(k.ink, 46) else 0xFF1E3A33.toInt()); c.drawPath(land, g.p); g.stroke(if (mag) alpha(k.bg, 120) else 0xFF3C6A5D.toInt(), 1.2f); c.drawPath(land, g.p); c.restore()
            fun at(p: YearInside.Place) = mx(p.lng) to top + my(p.lat).coerceIn(12f, h - 12f)
            x.places.zipWithNext().forEachIndexed { i, (a, b) -> val (ax, ay) = at(a); val (bx, by) = at(b); val q = Path().apply { moveTo(ax, ay); quadTo((ax + bx) / 2, max(top + 6f, min(ay, by) - kotlin.math.abs(ax - bx) * 0.22f), bx, by) }
                line(part(q, e(0.4 + 1.0 * i / x.places.size, 0.8)), glow, 3.5f, 0.75f) }
            x.places.forEachIndexed { i, p -> val (px, py) = at(p); val a = e(0.2 + 1.0 * i / x.places.size, 0.4); if (!mag) { paint(WHITE); g.p.shader = RadialGradient(px, py, 46f, intArrayOf(alpha(glow, (a * 190).toInt()), alpha(glow, 0)), null, Shader.TileMode.CLAMP); c.drawCircle(px, py, 46f, g.p); g.p.shader = null }
                paint(alpha(if (mag) k.hot else 0xFFD9FFE9.toInt(), (a * 255).toInt())); c.drawCircle(px, py, 9f, g.p) }
            // Namen nur, wo Platz ist; alle stehen noch einmal bei den Umrissen
            val taken = mutableListOf<RectF>(); x.groups.take(8).forEach { q -> val (px, py) = at(x.places.first { it.name == q.name }); val w = g.width(q.name, 32f, g.semi); val l = (px - w / 2).coerceIn(12f, W - w - 12f)
                val r = listOf(RectF(l, py - 58f, l + w, py - 20f), RectF(l, py + 18f, l + w, py + 56f)).firstOrNull { b -> b.top > top && taken.none { RectF.intersects(it, b) } } ?: return@forEach; taken += r; g.text(q.name, r.left, r.bottom - 8f, 32f, alpha(k.ink, (e(0.9, 0.5) * 255).toInt()), g.semi) }
            val some = x.groups.take(4); val w = (W - 2 * M) / some.size.coerceAtLeast(1); val y = top + h + 150f
            some.forEachIndexed { i, q -> val cx = M + w * (i + 0.5f); val a = e(0.7 + i * 0.15, 0.6); line(part(way(q.way, cx, y, min(w - 60f, 190f), 150f), max(0.01f, a)), glow, 5f, a); val col = (a * 255).toInt()
                g.text(q.name, cx, y + 130f, 34f, alpha(k.ink, col), g.semi, Paint.Align.CENTER, w - 16f); g.text("${int(q.km)} km", cx, y + 174f, 32f, alpha(k.sub, col), g.med, Paint.Align.CENTER, w - 16f) } }
        /** Höhenlinien um die Strecke, als ruhiger Grund im Magazin. */
        private fun contours(l: YearFilm.Leg, cy: Float, r: Float) { for (i in 1..12) { g.stroke(alpha(k.ink, 20 + i), 2.5f); c.drawPath(way(l, W / 2, cy, r * 0.45f * i, r * 0.45f * i), g.p) } }
        /** Ohne Aufzeichnung: ein Weg mit Marken, den der Punkt abfährt. */
        private fun road(cy: Float, f: Float) { val x1 = W - M; g.stroke(alpha(k.ink, 60), 4f); for (i in 0..10) { val x = M + (x1 - M) * i / 10; c.drawLine(x, cy + 34f, x, cy + (if (i % 5 == 0) 80f else 58f), g.p) }; val q = Path().apply { moveTo(M, cy); lineTo(x1, cy) }; line(q, k.hot, 12f, 0.2f); line(part(q, max(0.001f, f)), k.hot, 12f); dot(M + (x1 - M) * f, cy) }

        private fun photo(s: Scene, b: Bitmap) { val z = 1.03f + 0.03f * min(p, 3.0).toFloat()
            fun fill(r: RectF) { val f = max(r.width() / b.width, r.height() / b.height) * z; val w = b.width * f; val h = b.height * f; c.drawBitmap(b, Rect(0, 0, b.width, b.height), RectF(r.centerX() - w / 2, r.centerY() - h / 2, r.centerX() + w / 2, r.centerY() + h / 2), soft) }
            when (style) {
                Style.MAG -> { val r = RectF(M, 350f, W - M, 1570f); head(s); c.save(); c.clipRect(r); fill(r); c.restore() }
                Style.CLOCK -> { c.save(); c.clipPath(Path().apply { addCircle(W / 2, 860f, 392f, Path.Direction.CW) }); fill(RectF(W / 2 - 392f, 468f, W / 2 + 392f, 1252f)); c.restore(); ring(W / 2, 860f, 410f, 110f, 1f); head(s) }
                Style.GLOW -> { fill(RectF(0f, 0f, W, H)); g.fill(WHITE); g.p.shader = LinearGradient(0f, 0f, 0f, 480f, 0xB0000000.toInt(), 0, Shader.TileMode.CLAMP); c.drawRect(0f, 0f, W, 480f, g.p); g.p.shader = null; head(s) } } }
    }
}
