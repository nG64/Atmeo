package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject

/** Die Demo-Daten sind auf Deutsch erfunden; ist die App auf Englisch, werden Namen und Beschreibungen hier übersetzt. */
object DemoEnglish {
    private val exact = mapOf(
        "Arbeitsweg" to "Commute", "Arbeitsweg zurück" to "Commute home", "Morgenrunde" to "Morning loop", "Feierabendrunde" to "After-work loop",
        "Lange Ausfahrt" to "Long ride", "Indoor-Intervalle" to "Indoor intervals", "Schwelle 3 × 10 min" to "Threshold 3 × 10 min",
        "Lauf" to "Run", "Lauf (35 min)" to "Run (35 min)", "Lockerer Lauf" to "Easy run", "Langer Lauf" to "Long run", "Koppellauf" to "Brick run", "Tempodauerlauf – 10 km" to "Tempo run – 10 km",
        "Dauerlauf mit 6×20 s Steigerungen" to "Endurance run with 6×20 s strides", "Lockerer Lauf – 40 min" to "Easy run – 40 min",
        "Dauerlauf – 40 min" to "Endurance run – 40 min", "Dauerlauf – 45 min" to "Endurance run – 45 min",
        "Grundlage auf der Rolle – 1:15 h" to "Endurance on the trainer – 1:15 h", "Lange Ausfahrt – 3:45 h" to "Long ride – 3:45 h",
        "Lockere Radausfahrt – 1:30 h" to "Easy ride – 1:30 h", "Lockere Radausfahrt – 1:45 h" to "Easy ride – 1:45 h", "Tempofahrt – 4×8 min" to "Tempo ride – 4×8 min",
        "Schwimmbad" to "Pool swim", "Ruhiges Schwimmen – 1.400 m" to "Steady swim – 1,400 m", "Ruhiges Schwimmen – 1.400 m (35 min)" to "Steady swim – 1,400 m (35 min)",
        "Intervalle im Wasser – 8×100 m" to "Swim intervals – 8×100 m", "Technik im Wasser – 1.600 m" to "Swim drills – 1,600 m",
        "Technik im Wasser – 2.000 m" to "Swim drills – 2,000 m", "Abschlag / Faustschwimmen im Wechsel" to "Catch-up / fist drill, alternating",
        "1.600 m mit viel Technik: 400 m einschwimmen, 6×50 m Abschlag und Faustschwimmen im Wechsel, 5×150 m ruhiges Kraul, 150 m ausschwimmen. Zwischen den Bahnen je 20 s Pause."
            to "1,600 m with lots of drills: 400 m warm-up, 6×50 m alternating catch-up and fist drill, 5×150 m steady freestyle, 150 m cool-down. 20 s rest between lengths.",
        "4×8 min zügig (RPE 6–7), dazwischen je 4 min locker rollen." to "4×8 min brisk (RPE 6–7), with 4 min easy spinning in between.",
        "Steigerung" to "Stride", "Ruhetag" to "Rest day",
        "Kraft – Ganzkörper" to "Strength – full body", "Kraft – Oberkörper" to "Strength – upper body", "Kraft – Beine & Rumpf" to "Strength – legs & core",
        "Beinpresse (Maschine)" to "Leg Press (Machine)", "Kurzhantelrudern" to "Dumbbell Row", "Bankdrücken (Kurzhantel)" to "Bench Press (Dumbbell)",
        "Schulterdrücken (Kurzhantel)" to "Shoulder Press (Dumbbell)", "Seitheben (Kurzhantel)" to "Lateral Raise (Dumbbell)", "Bizepscurl (Kurzhantel)" to "Biceps Curl (Dumbbell)",
        "Latzug (Kabel)" to "Lat Pulldown (Cable)", "Face Pull (Kabel)" to "Face Pull (Cable)", "Liegestütze" to "Push Up", "Beinpresse" to "Leg press", "Wadenheben sitzend" to "Seated calf raise",
        "Zahnarzt" to "Dentist", "Familienessen" to "Family dinner",
        "Haferflocken mit Banane und Joghurt" to "Porridge with banana and yoghurt", "Nudeln mit Hähnchen und Gemüse" to "Pasta with chicken and vegetables",
        "Proteinshake und Apfel" to "Protein shake and apple", "Reis mit Lachs und Brokkoli" to "Rice with salmon and broccoli", "Magerquark mit Beeren" to "Low-fat quark with berries",
    )

    /** Übersetzt nur ganze Texte, die in der Liste stehen – Kennungen und eigene Eingaben bleiben unverändert. */
    fun translate(json: String): String = runCatching {
        if (json.trimStart().startsWith("[")) JSONArray(json).also { walk(it) }.toString() else JSONObject(json).also { walk(it) }.toString()
    }.getOrDefault(json)

    fun text(s: String): String = exact[s] ?: s

    private fun walk(x: Any?) {
        when (x) {
            is JSONObject -> x.keys().asSequence().toList().forEach { k -> val v = x.opt(k); if (v is String) exact[v]?.let { x.put(k, it) } else walk(v) }
            is JSONArray -> for (i in 0 until x.length()) { val v = x.opt(i); if (v is String) exact[v]?.let { x.put(i, it) } else walk(v) }
        }
    }
}
