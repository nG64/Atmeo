package health.athletedata.app

import android.graphics.Bitmap
import kotlin.math.PI
import kotlin.math.cos

/**
 * Stand beim Abspielen einer Karte: Alles wird nur bis zur Stelle [at] (0..1 der Einheit, nach Zeit) gezeichnet.
 * Bei 1 entsteht genau die fertige Karte. Der ruhende Grund (Karte, Höhenlinien) wird einmal gezeichnet und behalten.
 */
open class Play(private val d: RideStream.Data?, /** Dehnt den Ablauf: 0,6 = kürzer, 1,5 = länger. */ private val pace: Double = 1.0) {
    val length get() = LENGTH * pace
    /** Sekunde des Videos. */
    var now = 0.0; protected set
    var at = 0f; protected set
    /** 0..1: wie weit Beschriftungen, die erst zum Schluss dazukommen, schon da sind. */
    var rest = 0f; protected set
    /** 0..1 über das ganze Video, für ruhige Bewegungen wie die Drehung der 3D-Strecke. */
    var whole = 0f; protected set
    internal var ground: Bitmap? = null
    internal var xy: List<Pair<Float, Float>>? = null
    internal var mapped = false
    /** Einmal berechnete Grundlage des Motivs, z. B. die Strecke im Raum. */
    internal var keep: Any? = null
    /** Bild, in das jedes Einzelbild gezeichnet wird, statt jedes Mal ein neues anzulegen. */
    internal var sheet: Bitmap? = null

    /** Setzt den Stand für die Sekunde [s] des Videos. */
    open fun seek(s: Double) = run(s / pace).also { now = s }
    private fun run(s: Double) {
        at = ease(((s - LEAD) / RUN).toFloat()); rest = ease(((s - LEAD - RUN) / 0.7).toFloat()); whole = (s / LENGTH).toFloat().coerceIn(0f, 1f)
    }

    private val i get() = d?.let { x -> (at * (x.t.size - 1)).toInt().coerceIn(0, x.t.lastIndex) } ?: 0
    private val total = d?.km?.lastOrNull { it != null } ?: 0.0

    /** Anteil der Strecke, der an dieser Stelle zurückgelegt ist. */
    val way: Float get() = wayAt(at)
    /** Umkehrung von [way]: der Zeitpunkt (0..1), zu dem der Anteil [f] der Strecke zurückgelegt war. */
    fun moment(f: Float): Float { var a = 0f; var b = 1f; repeat(22) { val m = (a + b) / 2; if (wayAt(m) < f) a = m else b = m }; return (a + b) / 2 }
    private fun wayAt(at: Float): Float = when {
        at >= 1f || at <= 0f -> at
        d == null || total <= 0 -> at
        else -> { val x = at * (d.t.size - 1); val a = x.toInt(); val k0 = d.km[a] ?: (at * total); val k1 = d.km.getOrNull(a + 1) ?: k0; ((k0 + (k1 - k0) * (x - a)) / total).toFloat().coerceIn(0f, 1f) }
    }

    /** Zwischenstände, die das Motiv selbst kennt (z. B. der bisher höchste Punkt), nach Beschriftung. */
    internal var own: Map<String, String> = emptyMap()

    /** Zwischenstand eines Werts mit der Beschriftung [label]: laufender Mittelwert, bisherige Zeit und Strecke. */
    fun value(label: String, value: String): String {
        if (at >= 1f) return value
        own[label]?.let { return it }
        val f: Float = when (label) {
            t("Distanz", "Distance") -> way
            t("Zeit", "Time") -> at
            t("Ø Leistung", "Avg power"), "NP" -> mean(d?.watts)
            t("Ø Puls", "Avg HR") -> mean(d?.hr)
            t("Ø Tempo", "Avg speed") -> if (at > 0.02f) way / at else 0f
            t("Ø Pace", "Avg pace") -> if (way > 0.02f && d != null && total > 0) at / way else 1f
            t("Anstieg", "Ascent") -> climb()
            else -> at
        }
        return Count.at(value, f)
    }

    private fun mean(ch: List<Double?>?): Float {
        if (ch == null || at <= 0f) return if (at <= 0f) 0f else 1f
        val all = ch.filterNotNull(); val part = ch.take(i + 1).filterNotNull(); if (all.isEmpty() || part.isEmpty()) return at
        return (part.average() / all.average().coerceAtLeast(1e-6)).toFloat()
    }
    private val ups: DoubleArray? by lazy { d?.alt?.takeIf { a -> d.has(a) }?.let { a -> var last: Double? = null; var sum = 0.0
        DoubleArray(a.size) { q -> val v = a[q]; if (v != null) { last?.let { if (v > it) sum += v - it }; last = v }; sum } } }
    private fun climb(): Float = ups?.let { if (it.last() > 0) (it[i] / it.last()).toFloat() else at } ?: at

    companion object {
        /** Vorlauf, Fahrt, Standbild in Sekunden. */
        const val LEAD = 0.5
        const val RUN = 5.6
        const val HOLD = 1.9
        const val LENGTH = LEAD + RUN + HOLD
        fun ease(x: Float): Float { val v = x.coerceIn(0f, 1f); return ((1 - cos(v * PI)) / 2).toFloat() }
    }
}

/** Zahlen als Text hoch- oder herunterzählen, ohne ihre Schreibweise zu ändern. */
object Count {
    fun at(value: String, f: Float): String {
        if (f == 1f) return value
        if (Regex("\\d+(:\\d\\d)+").matches(value)) {
            val p = value.split(":").map { it.toInt() }; var x = Math.round(p.fold(0) { a, b -> a * 60 + b } * f.toDouble()).toInt()
            val out = ArrayDeque<String>()
            repeat(p.size - 1) { out.addFirst("%02d".format(x % 60)); x /= 60 }
            return (listOf("$x") + out).joinToString(":")
        }
        val sym = java.text.DecimalFormatSymbols.getInstance(I18n.locale)
        val g = sym.groupingSeparator; val c = sym.decimalSeparator
        if (!Regex("\\d{1,3}(${Regex.escape("$g")}\\d{3})+(${Regex.escape("$c")}\\d+)?|\\d+(${Regex.escape("$c")}\\d+)?").matches(value)) return value
        val v = value.replace("$g", "").replace(c, '.').toDoubleOrNull() ?: return value
        val digits = value.substringAfter(c, "").length
        return String.format(I18n.locale, (if (g in value) "%,." else "%.") + "${digits}f", v * f)
    }
}
