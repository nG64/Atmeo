package health.athletedata.app

import health.athletedata.app.ui.str
import org.json.JSONObject

/** Reine Hilfsfunktionen für „Heute“ (testbar ohne Android). */
object Today {
    /** IDs heute erledigter, verknüpfter Plan-Einheiten, die in den Einheiten des Tages (noch) fehlen. */
    fun linkedMissing(plan: JSONObject?, activities: JSONObject?, today: String): List<String> {
        val linked = plan?.optJSONArray("sessions").objects()
            .filter { it.str("date") == today && it.str("status") == "completed" }
            .mapNotNull { it.str("linkedActivityId") }
        if (linked.isEmpty()) return emptyList()
        val a = activities?.optJSONObject("activity")
        val known = buildSet {
            if (a?.str("date") == today) a.str("sourceActivityId")?.let(::add)
            activities?.optJSONArray("other_activities_on_date").objects().forEach { o -> o.str("source_activity_id")?.let(::add) }
            activities?.optJSONArray("merged_with").objects().forEach { o -> o.str("source_activity_id")?.let(::add) }
        }
        return linked.filter { it !in known }
    }
}
