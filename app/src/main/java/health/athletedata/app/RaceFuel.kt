package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Verpflegungsplan fürs Rennen – berechnet aus der geschätzten Zielzeit, Radleistung, FTP, Gewicht,
 * Temperatur und (falls vorhanden) eigenen Schweißtests. Richtwerte, keine Ernährungsberatung.
 */
object RaceFuel {

    /** Ein Schweißtest: gemessene Schweißrate bei Temperatur und Belastung (kcal/h, null = unbekannt). */
    data class SweatTest(val date: String, val name: String, val rateLph: Double, val tempC: Double, val kcalPerH: Double?) {
        fun toJson(): JSONObject = JSONObject().put("date", date).put("name", name).put("rate", rateLph).put("temp", tempC)
            .put("kcal", kcalPerH ?: JSONObject.NULL)

        companion object {
            fun fromJson(o: JSONObject) = SweatTest(o.optString("date"), o.optString("name"), o.optDouble("rate"), o.optDouble("temp", 20.0),
                o.optDouble("kcal").takeIf { !it.isNaN() })

            /** Schweißrate in l/h: (Gewicht vorher − nachher + getrunken) ÷ Dauer. */
            fun rate(before: Double, after: Double, drankL: Double, hours: Double): Double? =
                ((before - after + drankL) / hours).takeIf { hours > 0.25 && it in 0.1..3.5 }
        }
    }

    fun loadTests(p: android.content.SharedPreferences): List<SweatTest> = runCatching {
        JSONArray(p.getString("sweat_tests", "[]")).let { a -> (0 until a.length()).map { SweatTest.fromJson(a.getJSONObject(it)) } }
    }.getOrDefault(emptyList())

    fun saveTests(p: android.content.SharedPreferences, tests: List<SweatTest>) =
        p.edit().putString("sweat_tests", JSONArray().apply { tests.forEach { put(it.toJson()) } }.toString()).apply()

    /** Schweißrate laut Modell (l/h): Grundwert + Wärme aus der Belastung + Hitze. */
    fun modelSweat(kcalPerH: Double, tempC: Double) = (0.25 + kcalPerH / 1000 * 0.75 + max(0.0, tempC - 12) * 0.03).coerceIn(0.3, 2.2)

    /** Persönlicher Faktor aus den Schweißtests (gemessen ÷ Modell); 1.0 ohne Tests. */
    fun personalFactor(tests: List<SweatTest>): Double? = tests.takeIf { it.isNotEmpty() }
        ?.map { (it.rateLph / modelSweat(it.kcalPerH ?: 600.0, it.tempC)).coerceIn(0.5, 2.0) }?.average()

    data class Phase(val key: String, val title: String, val time: String, val rate: String, val lines: List<String>, val ticks: Int = 0, val sec: Double = 0.0, /** Kohlenhydrate je Stunde in g. */ val carbsPerH: Int = 0)

    data class Plan(
        val carbsG: Int, val fluidL: Double, val sodiumMg: Int,
        val phases: List<Phase>,
        val basis: String, val sweatMeasured: Boolean,
        /** Kurzfassung für kleine Karten: Überschrift und eine Zeile. */
        val short: Pair<String, String>,
    )

    private fun r5(v: Double) = (v / 5).roundToInt() * 5
    private fun r10(v: Double) = (v / 10).roundToInt() * 10
    private fun r50(v: Double) = (v / 50).roundToInt() * 50
    private fun l1(v: Double) = String.format(I18n.locale, "%.1f", v)
    private fun hm(sec: Double) = TriEstimate.hm(sec)

    /** Obergrenze, die der Magen gut schafft (g/h), nach Dauer des Abschnitts. */
    private fun cap(hours: Double, run: Boolean) = when {
        hours < 1.25 -> 30.0
        hours < 2.5 -> 60.0
        run -> 60.0
        else -> 90.0
    }

    fun plan(
        e: TriEstimate.Result, tempC: Double, tests: List<SweatTest> = emptyList(),
        products: List<Fueling.Product> = emptyList(), sweatSodiumMgPerL: Double? = null,
        /** Was der Magen im Training vertragen hat, je Sportart. */ gut: Map<String, Gut.Summary> = emptyMap(),
    ): Plan? {
        val bike = e.leg("ride") ?: return null
        val run = e.leg("run") ?: return null
        val swim = e.leg("swim")
        val ftp = e.ftp ?: return null
        val watts = e.bikeWatts?.let { (it.low + it.high) / 2 } ?: return null
        val kg = e.weightKg ?: 75.0
        val factor = personalFactor(tests)
        val sodiumConc = sweatSodiumMgPerL ?: 900.0
        val totalH = e.total.mid / 3600

        // Rad: Energie ≈ Leistung · 3,6 (kcal/h); Kohlenhydrat-Anteil steigt mit der Intensität
        val bikeH = bike.time.mid / 3600
        val bikeKcal = watts * 3.6
        val iF = watts / ftp
        val bikeBurn = bikeKcal * (0.45 + (iF - 0.55) * 1.5).coerceIn(0.4, 0.95) / 4
        val bikeRate = r5(minOf(bikeBurn, cap(bikeH, false), gut["ride"]?.limit?.toDouble() ?: 999.0).coerceAtLeast(30.0))
        val bikeCarbs = r10(bikeRate * bikeH)
        val bikeSweat = modelSweat(bikeKcal, tempC) * (factor ?: 1.0)
        val bikeDrink = (bikeSweat * 0.75).coerceIn(0.4, 1.0)
        val bikeNa = r50((bikeSweat * sodiumConc * 0.6).coerceIn(200.0, 1200.0))

        // Laufen: ≈ 1 kcal pro kg und km
        val runH = run.time.mid / 3600
        val runKcal = kg * (e.runKm / runH)
        val runBurn = runKcal * 0.7 / 4
        val runRate = r5(minOf(runBurn, cap(runH, true), gut["run"]?.limit?.toDouble() ?: 999.0).coerceAtLeast(30.0))
        val runCarbs = r10(runRate * runH)
        val runSweat = modelSweat(runKcal, tempC) * (factor ?: 1.0)
        val runDrink = (runSweat * 0.55).coerceIn(0.3, 0.8)
        val runNa = r50((runSweat * sodiumConc * 0.5).coerceIn(200.0, 1000.0))

        val carbs = bikeCarbs + runCarbs
        val fluid = bikeDrink * bikeH + runDrink * runH
        val withSalt = totalH >= 2.0
        val sodium = if (withSalt) r50(bikeNa * bikeH + runNa * runH) else 0
        val stations = max(1, (e.runKm / 2.5).roundToInt())

        val carbP = products.firstOrNull { it.carbsG != null }
        val saltP = products.firstOrNull { it.sodiumMg != null }

        val phases = mutableListOf<Phase>()
        val breakfast = r10(kg * when { totalH > 4 -> 2.5; totalH > 2 -> 1.5; else -> 1.0 })
        phases += Phase("pre", t("Vorher", "Before"), t("Renntag-Morgen", "Race morning"), "", listOfNotNull(
            t("Frühstück ${if (totalH > 2) 3 else 2} h vor dem Start: ca. $breakfast g Kohlenhydrate (z. B. Toast, Honig, Banane)",
                "Breakfast ${if (totalH > 2) 3 else 2} h before the start: about $breakfast g carbs (e.g. toast, honey, banana)"),
            if (totalH > 1.5) t("15 min vor dem Start: 1 Gel und ein paar Schlucke", "15 min before the start: 1 gel and a few sips") else null,
        ))
        swim?.let { phases += Phase("swim", t("Schwimmen", "Swim"), "${hm(it.time.low)}–${hm(it.time.high)}", "–",
            listOf(t("Nichts – im Wechsel direkt trinken", "Nothing – drink right away in transition")), sec = it.time.mid) }
        phases += Phase("ride", t("Rad", "Bike"), "${hm(bike.time.low)}–${hm(bike.time.high)} · ${watts.roundToInt()} W", "$bikeRate g/h", listOfNotNull(
            t("≈ $bikeCarbs g Kohlenhydrate", "≈ $bikeCarbs g carbs") +
                (carbP?.let { p -> t(" → ${ceil(bikeCarbs / p.carbsG!!).toInt()} × ${p.name} (${p.carbsG.roundToInt()} g)", " → ${ceil(bikeCarbs / p.carbsG!!).toInt()} × ${p.name} (${p.carbsG.roundToInt()} g)") } ?: ""),
            t("${l1(bikeDrink)} l pro Stunde → ca. ${l1(bikeDrink * bikeH)} l (${ceil(bikeDrink * bikeH / 0.75).toInt()} Flaschen à 0,75 l)",
                "${l1(bikeDrink)} l per hour → about ${l1(bikeDrink * bikeH)} l (${ceil(bikeDrink * bikeH / 0.75).toInt()} bottles of 0.75 l)"),
            if (withSalt) t("≈ $bikeNa mg Natrium pro Stunde", "≈ $bikeNa mg sodium per hour") +
                (saltP?.let { p -> " → ${ceil(bikeNa * bikeH / p.sodiumMg!!).toInt()} × ${p.name} (${p.sodiumMg.roundToInt()} mg)" } ?: "") else null,
            if (bikeH >= 1.0) t("Alle 20 min etwas nehmen, ab der ersten Viertelstunde", "Take something every 20 min, from the first quarter hour on") else null,
            gut["ride"]?.let { Gut.advice(it, bikeRate) },
        ), ticks = max(1, (bike.time.mid / 1200).roundToInt()), sec = bike.time.mid, carbsPerH = bikeRate)
        phases += Phase("run", t("Laufen", "Run"), "${hm(run.time.low)}–${hm(run.time.high)}", "$runRate g/h", listOfNotNull(
            t("≈ $runCarbs g Kohlenhydrate – Gels, Cola oder Iso an den Verpflegungsstellen", "≈ $runCarbs g carbs – gels, cola or sports drink at the aid stations"),
            t("An jeder Station 150–250 ml trinken (≈ ${l1(runDrink)} l pro Stunde)", "Drink 150–250 ml at every station (≈ ${l1(runDrink)} l per hour)"),
            if (withSalt) t("≈ $runNa mg Natrium pro Stunde", "≈ $runNa mg sodium per hour") else null,
            if (runH > 1.5) t("Magen streikt? Auf Cola und Wasser umsteigen", "Stomach acting up? Switch to cola and water") else null,
            gut["run"]?.let { Gut.advice(it, runRate) },
        ), ticks = stations, sec = run.time.mid, carbsPerH = runRate)
        e.leg("t1")?.let { phases.add(phases.indexOfFirst { it.key == "ride" }, Phase("t1", "", "", "", emptyList(), sec = it.time.mid)) }
        e.leg("t2")?.let { phases.add(phases.indexOfFirst { it.key == "run" }, Phase("t2", "", "", "", emptyList(), sec = it.time.mid)) }

        val basis = listOf(
            if (e.weightKg != null) "${e.weightKg.roundToInt()} kg" else t("75 kg angenommen", "75 kg assumed"),
            "${watts.roundToInt()} W",
            "${tempC.roundToInt()} °C",
            if (factor != null) t("Schweißrate gemessen (${tests.size}×)", "sweat rate measured (${tests.size}×)") else t("Schweißrate geschätzt", "sweat rate estimated"),
        ).joinToString(" · ")

        val bottles = ceil(bikeDrink * bikeH / 0.75).toInt()
        val short = t("Verpflegung ≈ $carbs g Kohlenhydrate · ${l1(fluid)} l", "Fueling ≈ $carbs g carbs · ${l1(fluid)} l") to (
            t("Rad: ", "Bike: ") + (carbP?.let { "${ceil(bikeCarbs / it.carbsG!!).toInt()} × ${it.name}" } ?: "$bikeCarbs g") +
                t(" + $bottles ${if (bottles == 1) "Flasche" else "Flaschen"}", " + $bottles ${if (bottles == 1) "bottle" else "bottles"}") +
                t(" · Laufen: ", " · Run: ") + (if (runCarbs <= 40) t("Wasser/Cola an der Station", "water/cola at the station") else t("$runCarbs g, Gels/Cola", "$runCarbs g, gels/cola"))
            )
        return Plan(carbs, fluid, sodium, phases, basis, factor != null, short)
    }

    /** Ein Kandidat für den Schweißtest: Einheit mit Wiegung direkt davor und danach. */
    data class Candidate(val date: String, val name: String, val hours: Double, val before: Double, val after: Double, val kcalPerH: Double?, val tempC: Double?)

    /**
     * Sucht zur Einheit ([startSec], [durSec]) eine Wiegung bis 2 h vorher und bis 2 h nachher.
     * [weighIns]: (Epoch-Sekunden, kg).
     */
    fun match(weighIns: List<Pair<Long, Double>>, startSec: Long, durSec: Long): Pair<Double, Double>? {
        val end = startSec + durSec
        val before = weighIns.filter { it.first in (startSec - 7200)..startSec }.maxByOrNull { it.first } ?: return null
        val after = weighIns.filter { it.first in end..(end + 7200) }.minByOrNull { it.first } ?: return null
        return before.second to after.second
    }

    /** Wiegungen aus withings_get_measurements: (Epoch-Sekunden, kg). */
    fun weighIns(j: JSONObject?): List<Pair<Long, Double>> {
        val a = j?.optJSONArray("measurements") ?: return emptyList()
        return (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val kg = o.optDouble("weight_kg").takeIf { !it.isNaN() } ?: return@mapNotNull null
            val t = runCatching { java.time.Instant.parse(o.optString("date")).epochSecond }.getOrNull() ?: return@mapNotNull null
            t to kg
        }
    }

    /** Tagestemperatur aus get_weather_forecast / get_historical_weather (eher tagsüber: (min + 2·max) / 3). */
    fun dayTemp(j: JSONObject?, date: String): Double? {
        val d = j?.optJSONObject("daily") ?: return null
        val i = d.optJSONArray("time")?.let { a -> (0 until a.length()).firstOrNull { a.optString(it) == date } } ?: return null
        val mx = d.optJSONArray("temperature_2m_max")?.optDouble(i)?.takeIf { !it.isNaN() } ?: return null
        val mn = d.optJSONArray("temperature_2m_min")?.optDouble(i)?.takeIf { !it.isNaN() } ?: return mx
        return (mn + 2 * mx) / 3
    }
}
