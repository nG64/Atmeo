package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * Einheit tauschen: zwei leichtere Alternativen zu einer geplanten Einheit, im Format des Plans
 * (damit sie wie jede Plan-Einheit auf die Uhr gehen). Der Plan bei athletedata bleibt unverändert.
 */
object SessionSwap {
    data class Alt(val session: JSONObject, val title: String, val detail: String, val kcal: Int)

    private fun r5(v: Double) = ((v / 5).roundToInt() * 5).coerceAtLeast(20)

    private fun steady(sec: Int) = JSONObject().put("blocks", JSONArray().put(
        JSONObject().put("kind", "steady").put("targetRpe", JSONArray().put(2).put(3)).put("durationSec", sec)))

    private fun swimEasy(meters: Int) = JSONObject().put("blocks", JSONArray()
        .put(JSONObject().put("kind", "warmup").put("targetRpe", JSONArray().put(2).put(3)).put("distanceMeters", 200))
        .put(JSONObject().put("kind", "steady").put("targetRpe", JSONArray().put(2).put(3)).put("swimStroke", "freestyle").put("distanceMeters", (meters - 400).coerceAtLeast(200)))
        .put(JSONObject().put("kind", "cooldown").put("targetRpe", JSONArray().put(2)).put("distanceMeters", 200)))

    private fun make(date: String, sport: String, title: String, minutes: Int, desc: String, blocks: JSONObject): Alt {
        val kcal = (minutes * Nutrition.perMinute(sport) * 0.7 / 10).roundToInt() * 10
        val s = JSONObject().put("date", date).put("sport", sport).put("title", title).put("description", desc)
            .put("targetDurationMin", minutes).put("status", "planned").put("workoutBlocks", blocks).put("swap", true)
        return Alt(s, title, desc, kcal)
    }

    /** Zwei Alternativen: dieselbe Sportart locker und kürzer, dazu eine schonendere andere. */
    fun alternatives(s: JSONObject): List<Alt> {
        val date = s.optString("date")
        val min = s.optDouble("targetDurationMin").takeIf { !it.isNaN() } ?: 60.0
        val easy = r5((min * 0.6).coerceIn(30.0, 60.0))
        val z2 = t("Zone 2, keine Intervalle", "Zone 2, no intervals")
        return when (WeekShareBuilder.sportKey(s.optString("sport"))) {
            "run" -> listOf(
                make(date, "Run", t("Locker laufen $easy min", "Easy run $easy min"), easy, z2, steady(easy * 60)),
                make(date, "Ride", t("Rad locker 45 min", "Easy ride 45 min"), 45, t("Drinnen oder draußen, ganz ruhig treten", "Indoors or outdoors, very easy spinning"), steady(45 * 60)),
            )
            "ride" -> listOf(
                make(date, "Ride", t("Rad locker $easy min", "Easy ride $easy min"), easy, z2, steady(easy * 60)),
                make(date, "Mobility", t("Mobilität 30 min", "Mobility 30 min"), 30, t("Dehnen, Faszienrolle, ruhige Bewegung", "Stretching, foam rolling, gentle movement"), steady(30 * 60)),
            )
            "swim" -> listOf(
                make(date, "Swim", t("Locker schwimmen 1.200 m", "Easy swim 1,200 m"), 30, t("Ruhig kraulen, nach Gefühl Pausen", "Easy freestyle, rest as you like"), swimEasy(1200)),
                make(date, "Mobility", t("Mobilität 25 min", "Mobility 25 min"), 25, t("Schultern und Rücken lockern", "Loosen shoulders and back"), steady(25 * 60)),
            )
            "strength" -> listOf(
                make(date, "Mobility", t("Mobilität 25 min", "Mobility 25 min"), 25, t("Statt Kraft: dehnen und lockern", "Instead of strength: stretch and loosen up"), steady(25 * 60)),
                make(date, "Ride", t("Rad locker 40 min", "Easy ride 40 min"), 40, z2, steady(40 * 60)),
            )
            else -> listOf(
                make(date, "Mobility", t("Mobilität 30 min", "Mobility 30 min"), 30, t("Dehnen, Faszienrolle, ruhige Bewegung", "Stretching, foam rolling, gentle movement"), steady(30 * 60)),
            )
        }
    }

    /** Hart genug, dass sich ein Tausch bei schlechter Erholung lohnt: Intervalle mit RPE ab 6, Zone ab 4 oder sehr lang. */
    fun isDemanding(s: JSONObject): Boolean {
        if ((s.optDouble("targetDurationMin").takeIf { !it.isNaN() } ?: 0.0) >= 150) return true
        val blocks = s.optJSONObject("workoutBlocks")?.optJSONArray("blocks") ?: return false
        fun hard(b: JSONObject?): Boolean {
            if (b == null) return false
            val rpe = b.optJSONArray("targetRpe")?.let { it.optInt(it.length() - 1) } ?: 0
            return rpe >= 6 || b.optInt("targetHrZone") >= 4 || b.optInt("targetPowerZone") >= 4 || hard(b.optJSONObject("work"))
        }
        return (0 until blocks.length()).any { hard(blocks.optJSONObject(it)) }
    }

    /** Vorschlag von selbst zeigen: Empfehlung „reduzieren“ oder „Pause“ und eine fordernde Einheit heute. */
    fun suggest(readiness: JSONObject?, plan: JSONObject?, today: String): JSONObject? {
        val call = readiness?.optJSONObject("readiness_call")?.optString("call")
        if (readiness?.optString("as_of") != today || call !in setOf("reduce", "rest")) return null
        val arr = plan?.optJSONArray("sessions") ?: return null
        return (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
            .firstOrNull { it.optString("date") == today && it.optString("status") == "planned" && it.optString("sport") != "Rest" && isDemanding(it) }
    }

    /** workout_id der alten Einheit auf der Uhr (gleicher Tag und Titel), um sie nach dem Tausch zu entfernen. */
    fun watchId(list: JSONObject?, old: JSONObject): String? {
        val arr = list?.optJSONArray("workouts") ?: return null
        return (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
            .firstOrNull { it.optString("date") == old.optString("date") && it.optString("title") == old.optString("title") }
            ?.optString("workout_id")?.takeIf { it.isNotBlank() }
    }
}
