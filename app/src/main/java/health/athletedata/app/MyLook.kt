package health.athletedata.app

import android.content.SharedPreferences

/** „Dein Look“: eigene Akzentfarbe und Name oder Verein auf jeder geteilten Karte. */
object MyLook {
    /** Gedeckte Töne, je einer für dunklen und für hellen Grund; [key] steht in den Einstellungen. */
    enum class Tone(val key: String, val dark: Int, val light: Int) {
        GREEN("green", 0xFF56BD93.toInt(), 0xFF1F7A58.toInt()), TEAL("teal", 0xFF55B9BC.toInt(), 0xFF1B7478.toInt()), BLUE("blue", 0xFF6FA8DC.toInt(), 0xFF2A5F96.toInt()),
        VIOLET("violet", 0xFFA596DC.toInt(), 0xFF5F4B9E.toInt()), ROSE("rose", 0xFFD48BA6.toInt(), 0xFF97466A.toInt()), RED("red", 0xFFDB7F78.toInt(), 0xFFA33B36.toInt()),
        COPPER("copper", 0xFFE0986A.toInt(), 0xFFB2561F.toInt()), GOLD("gold", 0xFFD9BD74.toInt(), 0xFF8C6A14.toInt());

        val title get() = when (this) { GREEN -> t("Grün", "Green"); TEAL -> t("Petrol", "Teal"); BLUE -> t("Blau", "Blue"); VIOLET -> t("Violett", "Violet"); ROSE -> t("Altrosa", "Dusty rose"); RED -> t("Rot", "Red"); COPPER -> t("Kupfer", "Copper"); GOLD -> "Gold" }
        fun on(light: Boolean) = if (light) this.light else dark
    }

    const val MAX = 28
    @Volatile var tone: Tone? = null; private set
    @Volatile var name: String = ""; private set

    fun load(p: SharedPreferences) { tone = p.getString("look_tone", null)?.let { k -> Tone.entries.firstOrNull { it.key == k } }; name = p.getString("look_name", "").orEmpty() }
    fun setTone(p: SharedPreferences, t: Tone?) { tone = t; p.edit().apply { if (t == null) remove("look_tone") else putString("look_tone", t.key) }.apply() }
    fun setName(p: SharedPreferences, s: String) { name = clean(s); p.edit().putString("look_name", name).apply() }
    internal fun clean(s: String) = s.replace(Regex("\\s+"), " ").trim().take(MAX).trim()

    fun accent(light: Boolean): Int? = tone?.on(light)
    /** Von locker nach hart in der eigenen Farbe; null = Farbe der Sportart. */
    fun ramp(light: Boolean): IntArray? = accent(light)?.let { b -> if (light) intArrayOf(Ramps.mix(b, -1, 0.62f), Ramps.mix(b, -1, 0.32f), b, Ramps.mix(b, BLACK, 0.45f)) else intArrayOf(Ramps.mix(b, BLACK, 0.55f), Ramps.mix(b, BLACK, 0.22f), Ramps.mix(b, -1, 0.22f), Ramps.mix(b, -1, 0.78f)) }
    /** Schmückt die durchsichtigen Stile. */
    fun dress(d: OverlayData): OverlayData = d.copy(accent = accent(false) ?: d.accent, kicker = if (name.isBlank()) d.kicker else name.uppercase(I18n.locale) + " · " + d.kicker)
    private const val BLACK = 0xFF000000.toInt()
}
