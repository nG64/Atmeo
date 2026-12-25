package health.athletedata.app

/** Drei passende Vorschläge beim Teilen einer Einheit: was an ihr besonders ist, entscheidet über das Motiv. */
object ShareTips {
    data class Tip(val key: String, val why: String, val film: Boolean, val score: Int)

    /** Was über die Einheit bekannt ist. [gain] = Sekunden schneller als beim letzten Mal auf derselben Strecke; null = kein letztes Mal. */
    class Facts(val sport: String, val km: Double?, val up: Double?, val reps: String?, val badge: String?, val gain: Int? = null, val lastDay: String? = null, val legs: Int = 1, /** Zuletzt geteilte Karte. */ val taste: String? = null)

    fun of(f: Facts, keys: Set<String>): List<Tip> = buildList {
        fun tip(key: String, score: Int, film: Boolean = false, why: String) { if (key in keys) add(Tip(key, why, film, score)) }
        if (f.legs >= 2) tip("brick", 100, true, if (f.legs >= 3) t("Dein ganzes Rennen als Film", "Your whole race as a film") else t("Beide Einheiten als Film", "Both sessions as a film"))
        f.gain?.let { g -> val day = f.lastDay.orEmpty()
            val s = Math.abs(g).let { if (it >= 3600) "%d:%02d h".format(it / 3600, it % 3600 / 60) else "%d:%02d min".format(it / 60, it % 60) }
            tip("duel", if (g > 5) 96 else 46, true, if (g > 5) t("$s schneller als am $day", "$s faster than on $day") else t("Heute gegen den $day", "Today against $day")) }
        f.badge?.let { tip("poster", 88, why = it) }
        f.reps?.let { tip("full", 86, why = t("Mit deinen Intervallen: $it", "With your intervals: $it")) }
        val steep = f.up != null && f.km != null && f.km > 0 && f.up / f.km >= 8 && f.up >= 100; val long = (f.km ?: 0.0) >= if (f.sport == "run") 15 else 40
        val km = f.km?.let { ShareReport.int(it) }; val up = f.up?.let { ShareReport.int(it) }
        tip("flight", if (steep) 90 else if (long) 82 else 56, true, if (steep) t("$up Höhenmeter aus der Luft", "$up m of climbing from above") else if (long) t("$km km aus der Luft", "$km km from above") else t("Deine Runde aus der Luft", "Your route from above"))
        if (steep) tip("relief", 72, why = t("Deine Anstiege im Raum", "Your climbs in 3D"))
        f.taste?.let { tip(it, 58, why = t("Dein letzter Stil", "Your last style")) }
        tip("full", 60, why = t("Alles auf einen Blick", "Everything at a glance"))
        tip("series", 50, why = t("Mehrere Bilder zum Wischen", "Several images to swipe"))
        tip("poster", 40, why = t("Deine Daten als Bild", "Your data as artwork"))
        tip("light", 20, why = t("Ausführlicher Bericht", "Detailed report"))
    }.sortedByDescending { it.score }.distinctBy { it.key.removeSuffix("_light") }.take(3)
}
