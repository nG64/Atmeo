package health.athletedata.app

import org.json.JSONObject
import java.time.Instant
import java.util.Locale

/** Eigene Daten mitnehmen: alle Einheiten als Tabelle, eine Einheit mit Strecke als GPX. */
object Export {
    /** Tabelle für Excel & Co.: auf Deutsch mit Semikolon und Dezimalkomma, auf Englisch mit Komma und Punkt. */
    fun csv(list: List<Progress.Session>, en: Boolean = I18n.en): String {
        val sep = if (en) "," else ";"
        fun cell(s: String): String { // Beginnt ein Name wie eine Formel, soll die Tabelle ihn nicht ausführen
            val x = if (s.isNotEmpty() && s[0] in "=+-@\t\r") "'$s" else s; return if (x.any { it == '"' || it == '\n' || it == '\r' || it == ';' || it == ',' }) "\"" + x.replace("\"", "\"\"") + "\"" else x }
        fun num(v: Double?, digits: Int) = v?.let { String.format(Locale.ROOT, "%.${digits}f", it).let { s -> if (en) s else s.replace('.', ',') } }.orEmpty()
        val out = StringBuilder("\uFEFF"); out.append((if (en) listOf("Date", "Sport", "Name", "Duration", "Minutes", "Kilometres", "km/h") else listOf("Datum", "Sportart", "Name", "Dauer", "Minuten", "Kilometer", "km/h")).joinToString(sep)).append("\r\n")
        list.sortedByDescending { it.date }.forEach { s ->
            val sec = s.minutes?.let { Math.round(it * 60) }; val speed = if (s.km != null && s.minutes != null && s.minutes > 0 && s.km > 0) s.km / (s.minutes / 60) else null
            out.append(listOf(s.date.take(10), cell(sportName(AllSessions.group(s), en)), cell(s.name), sec?.let { "%d:%02d:%02d".format(Locale.ROOT, it / 3600, it / 60 % 60, it % 60) }.orEmpty(), num(s.minutes, 1), num(s.km, 2), num(speed, 1)).joinToString(sep)).append("\r\n")
        }
        return out.toString()
    }
    private fun sportName(k: String, en: Boolean) = when (k) { "run" -> if (en) "Running" else "Laufen"; "ride" -> if (en) "Cycling" else "Rad"; "swim" -> if (en) "Swimming" else "Schwimmen"; "strength" -> if (en) "Strength" else "Kraft"; "walk" -> if (en) "Walking" else "Gehen"; else -> if (en) "Other" else "Sonstiges" }

    /** Strecke mit Zeit, Höhe, Puls, Trittfrequenz und Leistung; [stream] im Format von get_activity_stream. null = zu wenig GPS-Punkte. */
    fun gpx(name: String, sport: String?, startSec: Long?, stream: JSONObject?): String? {
        val arr = stream?.optJSONObject("stream")?.optJSONArray("samples") ?: return null
        fun x(s: String) = s.replace(Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F]"), "").replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
        val tRe = Regex("(?:^|\\s)t=(\\d+)"); val pos = Regex("pos(-?\\d+(?:\\.\\d+)?),(-?\\d+(?:\\.\\d+)?)"); val alt = Regex("alt(-?\\d+(?:\\.\\d+)?)m?"); val hr = Regex("(?:^|\\s)hr(\\d+)"); val cad = Regex("(?:^|\\s)cad(\\d+)"); val w = Regex("(?:^|\\s)(\\d+)(?:\\.\\d+)?W(?:\\s|$)")
        val body = StringBuilder(); var n = 0
        for (i in 0 until arr.length()) { val l = arr.optString(i); fun g(r: Regex) = r.find(l)?.groupValues?.get(1)
            val p = pos.find(l)?.groupValues ?: continue; if (p[1].toDouble() == 0.0 && p[2].toDouble() == 0.0) continue; n++
            body.append("      <trkpt lat=\"").append(p[1]).append("\" lon=\"").append(p[2]).append("\">"); g(alt)?.let { body.append("<ele>").append(it).append("</ele>") }
            val sec = g(tRe)?.toLongOrNull(); if (startSec != null && sec != null) body.append("<time>").append(Instant.ofEpochSecond(startSec + sec)).append("</time>")
            val ext = listOfNotNull(g(w)?.let { "<power>$it</power>" }, listOfNotNull(g(hr)?.let { "<gpxtpx:hr>$it</gpxtpx:hr>" }, g(cad)?.let { "<gpxtpx:cad>$it</gpxtpx:cad>" }).takeIf { it.isNotEmpty() }?.joinToString("", "<gpxtpx:TrackPointExtension>", "</gpxtpx:TrackPointExtension>"))
            if (ext.isNotEmpty()) body.append(ext.joinToString("", "<extensions>", "</extensions>")); body.append("</trkpt>\n")
        }
        if (n < 2) return null
        val type = when (WeekShareBuilder.sportKey(sport)) { "run" -> "running"; "ride" -> "cycling"; "swim" -> "swimming"; else -> null }
        return buildString {
            append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<gpx version=\"1.1\" creator=\"atmeo\" xmlns=\"http://www.topografix.com/GPX/1/1\" xmlns:gpxtpx=\"http://www.garmin.com/xmlschemas/TrackPointExtension/v1\">\n")
            if (startSec != null) append("  <metadata><time>").append(Instant.ofEpochSecond(startSec)).append("</time></metadata>\n")
            append("  <trk>\n    <name>").append(x(name)).append("</name>\n"); type?.let { append("    <type>").append(it).append("</type>\n") }; append("    <trkseg>\n").append(body).append("    </trkseg>\n  </trk>\n</gpx>\n")
        }
    }

    /** Dateiname ohne Zeichen, die ein Speicherort ablehnt. */
    fun file(date: String, name: String, ext: String) = "atmeo-${date.take(10)}-" + name.lowercase(Locale.ROOT).replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss").replace(Regex("[^a-z0-9]+"), "-").trim('-').take(40).ifEmpty { "einheit" } + ".$ext"
}
