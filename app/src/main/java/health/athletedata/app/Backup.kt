package health.athletedata.app

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * Sicherung der eigenen Eingaben als Datei (für ein neues Handy). Der API-Key und interne Merker
 * (z. B. welche Benachrichtigungen schon kamen) sind bewusst nicht enthalten.
 */
object Backup {
    private val skipExact = setOf("api_key", "api_key_enc", "shortcut_token", "app_lock", "n_new_hours", "n_seeded", "n_milestones_seeded", "n_known_day", "n_known_ids", "n_seen_milestones", "n_last_run")
    private val skipPrefix = listOf("n_last_", "crash_", "mcp_")

    /** Echte Sicherungen sind ein paar KB groß – größere Dateien werden gar nicht gelesen. */
    const val MAX_BYTES = 2 * 1024 * 1024
    private const val MAX_STRING = 256 * 1024

    fun included(key: String) = key !in skipExact && skipPrefix.none { key.startsWith(it) }

    fun export(p: SharedPreferences, now: Long = System.currentTimeMillis()): JSONObject {
        val data = JSONObject()
        p.all.forEach { (k, v) ->
            if (!included(k) || v == null) return@forEach
            val e = when (v) {
                is String -> JSONObject().put("t", "s").put("v", v)
                is Boolean -> JSONObject().put("t", "b").put("v", v)
                is Int -> JSONObject().put("t", "i").put("v", v)
                is Long -> JSONObject().put("t", "l").put("v", v)
                is Float -> JSONObject().put("t", "f").put("v", v.toDouble())
                is Set<*> -> JSONObject().put("t", "set").put("v", JSONArray(v.map { it.toString() }))
                else -> null
            } ?: return@forEach
            data.put(k, e)
        }
        return JSONObject().put("atmeo_backup", 1).put("created", now).put("prefs", data)
    }

    /** Was steckt in der Datei? Für die Rückfrage vor dem Import. Null, wenn es keine atmeo-Sicherung ist. */
    fun summary(json: JSONObject): List<String>? {
        if (json.optInt("atmeo_backup") != 1) return null
        val keys = json.optJSONObject("prefs")?.keys()?.asSequence()?.toList().orEmpty()
        fun has(vararg pre: String) = keys.any { k -> pre.any { k.startsWith(it) } }
        return listOfNotNull(
            if (has("food_favorites")) t("Favoriten (Mahlzeiten)", "Favourites (meals)") else null,
            if (has("pack_")) t("Packliste", "Packing list") else null,
            if (has("pool")) t("Schwimmzeiten", "Swim times") else null,
            if (has("wake_time")) t("Weckzeit", "Wake-up time") else null,
            if (has("fuel", "sweat")) t("Verpflegung & Schweißtests", "Fueling & sweat tests") else null,
            if (has("race_dist_", "race_start_", "race_temp_")) t("Renndaten", "Race data") else null,
            if (has("notes")) t("Notizen", "Notes") else null,
            if (has("n_")) t("Benachrichtigungen", "Notifications") else null,
            if (has("theme", "lang")) t("Design & Sprache", "Design & language") else null,
            if (has("gear_")) t("Schuhe und Rad", "Shoes and bike") else null,
            if (has("route_fav")) t("Lieblingsrunden", "Favourite routes") else null,
            if (has("own_routes")) t("Eigene Strecken", "Your own routes") else null,
            if (has("year_")) t("Stil des Jahresrückblicks", "Year in review style") else null,
            if (has("look_")) t("Dein Look", "Your look") else null,
            if (has("calendar_plan")) t("Eingetragene Kalendertermine", "Calendar entries") else null,
            if (has("gut_log")) t("Was dein Magen verträgt", "What your stomach tolerates") else null,
            if (has("segments")) t("Eigene Abschnitte", "Your segments") else null,
            if (has("session_marks")) t("Gemerkte Einheiten und Schlagworte", "Starred sessions and tags") else null,
            if (has("tyre_")) t("Reifendruck", "Tyre pressure") else null,
            if (has("shopping_")) t("Einkaufsliste", "Shopping list") else null,
            if (has("own_goals")) t("Eigene Ziele", "Your goals") else null,
            if (has("race_courses")) t("Rennstrecken", "Race courses") else null,
            if (has("bag_own")) t("Eigene Sachen für die Tasche", "Your own bag items") else null,
            if (has("pins")) t("Angepinnte Werte", "Pinned values") else null,
            if (has("today_layout", "today_top")) t("Karten auf „Heute“", "Cards on Today") else null,
            if (has("tri_est_", "pred_hist_")) t("Verlauf der Schätzungen", "Estimate history") else null,
        )
    }

    /** Schreibt die Sicherung zurück; vorhandene Werte mit gleichem Schlüssel werden ersetzt. Gibt die Anzahl zurück. */
    fun restore(p: SharedPreferences, json: JSONObject): Int {
        val data = json.optJSONObject("prefs") ?: return 0
        val e = p.edit(); var n = 0
        data.keys().forEach { k ->
            if (!included(k)) return@forEach
            val o = data.optJSONObject(k) ?: return@forEach
            // Typ muss zum vorhandenen Wert passen – sonst stürzt die App beim Lesen ab
            val cur = p.all[k]
            val type = o.optString("t")
            val fits = cur == null || when (type) {
                "s" -> cur is String; "b" -> cur is Boolean; "i" -> cur is Int; "l" -> cur is Long; "f" -> cur is Float; "set" -> cur is Set<*>; else -> false
            }
            if (!fits) return@forEach
            if (type == "s" && o.optString("v").length > MAX_STRING) return@forEach
            when (type) {
                "s" -> e.putString(k, o.optString("v"))
                "b" -> e.putBoolean(k, o.optBoolean("v"))
                "i" -> e.putInt(k, o.optInt("v"))
                "l" -> e.putLong(k, o.optLong("v"))
                "f" -> e.putFloat(k, o.optDouble("v").toFloat())
                "set" -> e.putStringSet(k, o.optJSONArray("v")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } ?: emptySet())
                else -> return@forEach
            }
            n++
        }
        e.apply()
        return n
    }
}

/** InputStream.readNBytes gibt es erst ab Android 13 – liest höchstens [max] Bytes. */
fun java.io.InputStream.readNBytesCompat(max: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream(); val buf = ByteArray(8192)
    while (out.size() < max) { val n = read(buf, 0, minOf(buf.size, max - out.size())); if (n < 0) break; out.write(buf, 0, n) }
    return out.toByteArray()
}
