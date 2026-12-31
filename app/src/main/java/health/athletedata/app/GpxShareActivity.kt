package health.athletedata.app

import android.app.Activity
import android.content.ClipData
import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.core.content.IntentCompat

/** Nimmt GPX- und TCX-Dateien aus anderen Apps an („Teilen“ oder „Öffnen mit“) und reicht sie an das Hauptfenster weiter. */
class GpxShareActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val files = files(intent, packageName)
        if (files.isEmpty()) { I18n.load(appPrefs(this)); Toast.makeText(this, t("Darin steckt keine Datei.", "There is no file in it."), Toast.LENGTH_LONG).show() }
        else runCatching { startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .setAction(ACTION).apply { clipData = ClipData.newRawUri("gpx", files[0]).also { c -> files.drop(1).forEach { c.addItem(ClipData.Item(it)) } } }) }
        finish()
    }
    companion object {
        const val ACTION = "health.athletedata.app.GPX"
        private const val MOST = 40
        /** Nur Dateien, die eine andere App freigibt: weder Pfade noch atmeos eigene Ablage. */
        private fun ok(u: Uri, own: String) = u.scheme == ContentResolver.SCHEME_CONTENT && u.authority?.substringAfterLast('@')?.startsWith(own) != true
        internal fun files(i: Intent, own: String): List<Uri> = runCatching { when (i.action) {
            Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(i, Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(i, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            Intent.ACTION_VIEW -> listOfNotNull(i.data)
            else -> emptyList() } }.getOrDefault(emptyList()).filter { ok(it, own) }.distinct().take(MOST)
        /** Was [GpxShareActivity] an das Hauptfenster weitergereicht hat. */
        internal fun passed(i: Intent?, own: String): List<Uri> = i?.takeIf { it.action == ACTION }?.clipData?.let { c -> (0 until c.itemCount).mapNotNull { c.getItemAt(it).uri } }.orEmpty().filter { ok(it, own) }.take(MOST)
    }
}
