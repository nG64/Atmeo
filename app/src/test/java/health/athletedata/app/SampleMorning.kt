package health.athletedata.app

import org.json.JSONObject

/** Der Morgen des erfundenen Beispielsportlers in den Bildtests: dieselben Werte wie im Demo-Modus. */
object SampleMorning {
    fun readiness(j: JSONObject): JSONObject = j.put("readiness_score", 84).put("recovery_score", 81).put("verdict", "steady")
        .put("recovery_components", JSONObject().put("hrv", 1.8).put("rhr", 1.1).put("sleepContribution", 4.2).put("sleepDebt", -3.1))
        .also { it.getJSONObject("context").put("sleep_debt_min", 95).put("hrv", 66).put("hrv_z", 0.8).put("resting_hr", 51).put("rhr_z", -0.4).put("respiratory_rate", 13.6) }
}
