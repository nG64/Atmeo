package health.athletedata.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat

/** Abkürzungen beim langen Drücken aufs App-Icon: Favorit eintragen, Mahlzeit eintragen, Wochenrückblick. */
object Shortcuts {
    private fun token(ctx: Context): String {
        val p = appPrefs(ctx)
        return p.getString("shortcut_token", null) ?: java.util.UUID.randomUUID().toString().also { p.edit().putString("shortcut_token", it).apply() }
    }

    fun update(ctx: Context) {
        runCatching {
            val open = { what: String -> Intent(ctx, MainActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra(MainActivity.EXTRA_OPEN, what) }
            val list = mutableListOf<ShortcutInfoCompat>()
            Nutrition.loadFavorites(appPrefs(ctx)).firstOrNull()?.let { f ->
                list += ShortcutInfoCompat.Builder(ctx, "fav").setShortLabel(t("${f.name} eintragen", "Log ${f.name}").take(25))
                    .setLongLabel(t("${f.name} eintragen", "Log ${f.name}"))
                    .setIcon(IconCompat.createWithResource(ctx, R.drawable.ic_shortcut_food))
                    .setIntent(Intent(ctx, ShortcutActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra("token", token(ctx))).build()
            }
            list += ShortcutInfoCompat.Builder(ctx, "food").setShortLabel(t("Mahlzeit eintragen", "Log a meal"))
                .setIcon(IconCompat.createWithResource(ctx, R.drawable.ic_shortcut_meal)).setIntent(open("food")).build()
            list += ShortcutInfoCompat.Builder(ctx, "recap").setShortLabel(t("Wochenrückblick", "Weekly recap"))
                .setIcon(IconCompat.createWithResource(ctx, R.drawable.ic_shortcut_recap)).setIntent(open("recap")).build()
            ShortcutManagerCompat.setDynamicShortcuts(ctx, list)
        }
    }
}

/** Trägt den ersten Favoriten im Hintergrund ein, ohne die App zu zeigen. */
class ShortcutActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val p = appPrefs(this)
        I18n.load(p)
        val f = Nutrition.loadFavorites(p).firstOrNull()
        if (f != null && intent.getStringExtra("token") == p.getString("shortcut_token", null)) {
            val data = androidx.work.Data.Builder().putString("fav", f.json().toString()).putInt("notif", 7301).build()
            androidx.work.WorkManager.getInstance(this).enqueue(
                androidx.work.OneTimeWorkRequestBuilder<health.athletedata.app.notify.FoodWorker>().setInputData(data)
                    .setConstraints(androidx.work.Constraints.Builder().setRequiredNetworkType(androidx.work.NetworkType.CONNECTED).build()).build())
            Toast.makeText(this, t("${f.name} wird eingetragen …", "Logging ${f.name} …"), Toast.LENGTH_SHORT).show()
        }
        finish()
    }
}
