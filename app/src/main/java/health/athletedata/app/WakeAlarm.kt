package health.athletedata.app

import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import java.time.LocalDate
import java.time.LocalTime

/** Reicht die Aufstehzeit an die Uhr-App des Handys weiter. Den Wecker selbst verwaltet danach die Uhr-App. */
object WakeAlarm {
    private const val KEY = "alarm_set"

    fun intent(at: LocalTime): Intent = Intent(AlarmClock.ACTION_SET_ALARM)
        .putExtra(AlarmClock.EXTRA_HOUR, at.hour).putExtra(AlarmClock.EXTRA_MINUTES, at.minute)
        .putExtra(AlarmClock.EXTRA_MESSAGE, "atmeo").putExtra(AlarmClock.EXTRA_SKIP_UI, true)

    private fun mark(day: LocalDate, at: LocalTime) = "$day|${Pool.fmt(at)}"
    /** Für [day] schon mit dieser Uhrzeit gestellt? Bei einer neuen Aufstehzeit erscheint der Knopf wieder. */
    fun isSet(ctx: Context, day: LocalDate, at: LocalTime) = appPrefs(ctx).getString(KEY, null) == mark(day, at)

    /** false = Auf dem Handy nimmt keine Uhr-App den Wecker an. */
    fun set(ctx: Context, day: LocalDate, at: LocalTime): Boolean = runCatching {
        ctx.startActivity(intent(at).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); appPrefs(ctx).edit().putString(KEY, mark(day, at)).apply()
    }.isSuccess
}
