package health.athletedata.app

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Sprache der App (Deutsch oder Englisch). Texte stehen als Paar im Code: t("Deutsch", "English").
 * Der Wert ist ein Compose-State, daher wechselt die Oberfläche sofort.
 */
object I18n {
    var lang by mutableStateOf("de")
    val en: Boolean get() = lang == "en"

    fun load(p: SharedPreferences) {
        lang = p.getString("lang", null) ?: if (java.util.Locale.getDefault().language == "de") "de" else "en"
    }

    fun save(p: SharedPreferences, l: String) { p.edit().putString("lang", l).apply(); lang = l }

    val locale: java.util.Locale get() = if (en) java.util.Locale.UK else java.util.Locale.GERMANY

    /** Zahl mit Dezimalpunkt („30.09 km“) für die Anzeige: auf Deutsch mit Komma, auf Englisch bleibt der Punkt. */
    fun decimal(s: String): String = if (en) s else s.replace('.', ',')
}

/** Text in der aktuellen Sprache. */
fun t(de: String, en: String): String = if (I18n.en) en else de
