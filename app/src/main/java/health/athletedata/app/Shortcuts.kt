package health.athletedata.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import kotlinx.coroutines.launch

/** Abkürzungen beim langen Drücken aufs App-Icon. Die meisten Startbildschirme zeigen nur die ersten vier oder fünf. */
object Shortcuts {
    private fun token(ctx: Context): String {
        val p = appPrefs(ctx)
        return p.getString("shortcut_token", null) ?: java.util.UUID.randomUUID().toString().also { p.edit().putString("shortcut_token", it).apply() }
    }

    fun update(ctx: Context) {
        runCatching {
            val open = { what: String -> Intent(ctx, MainActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra(MainActivity.EXTRA_OPEN, what) }
            val quiet = { what: String -> Intent(ctx, ShortcutActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra("token", token(ctx)).putExtra("what", what) }
            val list = mutableListOf<ShortcutInfoCompat>()
            fun add(id: String, label: String, icon: Int, intent: Intent) { list += ShortcutInfoCompat.Builder(ctx, id).setShortLabel(label.take(25)).setLongLabel(label)
                .setIcon(IconCompat.createWithResource(ctx, icon)).setIntent(intent).setRank(list.size).build() }
            add("water", t("Glas Wasser eintragen", "Log a glass of water"), R.drawable.ic_shortcut_water, quiet("water"))
            add("speak", t("Einfach einsprechen", "Just say it"), R.drawable.ic_shortcut_mic, open("x:speak"))
            health.athletedata.app.widget.LastActivity.read(ctx)?.let { add("share", t("Letzte Einheit teilen", "Share last session"), R.drawable.ic_shortcut_share, open("share:${it.id}|${it.source ?: ""}")) }
            add("plan", t("Plan öffnen", "Open plan"), R.drawable.ic_shortcut_plan, open("plan"))
            Nutrition.loadFavorites(appPrefs(ctx)).firstOrNull()?.let { f -> add("fav", t("${f.name} eintragen", "Log ${f.name}"), R.drawable.ic_shortcut_food, quiet("fav")) }
            add("food", t("Mahlzeit eintragen", "Log a meal"), R.drawable.ic_shortcut_meal, open("food"))
            add("recap", t("Wochenrückblick", "Weekly recap"), R.drawable.ic_shortcut_recap, open("recap"))
            ShortcutManagerCompat.setDynamicShortcuts(ctx, list.take(ShortcutManagerCompat.getMaxShortcutCountPerActivity(ctx).coerceAtLeast(1)))
        }
    }
}

/** Trägt ein Glas Wasser oder den ersten Favoriten ein, ohne die App zu zeigen. */
class ShortcutActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val p = appPrefs(this)
        I18n.load(p)
        val token = p.getString("shortcut_token", null)
        // Ohne den Schlüssel der App (andere Apps dürfen das Fenster aufrufen) passiert nichts
        if (token == null || intent.getStringExtra("token") != token) { finish(); return }
        val f = Nutrition.loadFavorites(p).firstOrNull()
        if (intent.getStringExtra("what") == "water") {
            val glass = Hydration.sizes.first { it.key == "glass" }
            Hydration.saveEntries(p, Hydration.loadEntries(p) + Hydration.Entry(java.time.LocalDate.now().toString(), System.currentTimeMillis(), glass.ml, glass.name))
            val app = applicationContext
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).launch { health.athletedata.app.widget.NutritionWidget.refresh(app) }
            Toast.makeText(this, t("Glas Wasser eingetragen (${glass.ml} ml)", "Glass of water logged (${glass.ml} ml)"), Toast.LENGTH_SHORT).show()
        } else if (f != null) {
            val data = androidx.work.Data.Builder().putString("fav", f.json().toString()).putInt("notif", 7301).build()
            androidx.work.WorkManager.getInstance(this).enqueue(
                androidx.work.OneTimeWorkRequestBuilder<health.athletedata.app.notify.FoodWorker>().setInputData(data)
                    .setConstraints(androidx.work.Constraints.Builder().setRequiredNetworkType(androidx.work.NetworkType.CONNECTED).build()).build())
            Toast.makeText(this, t("${f.name} wird eingetragen …", "Logging ${f.name} …"), Toast.LENGTH_SHORT).show()
        }
        finish()
    }
}
