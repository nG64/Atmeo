package health.athletedata.app

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** GitHub-Variante: lädt neue Versionen von GitHub und lässt sie von Android installieren (immer mit Bestätigung). */
object Flavor {
    const val GITHUB = true
    fun githubInstaller(ctx: Context): GithubInstaller = Installer(ctx.applicationContext)

    private const val MAX_BYTES = 200L * 1024 * 1024

    private class Installer(private val ctx: Context) : GithubInstaller {
        override fun download(r: GithubRelease, progress: (Int) -> Unit): File {
            val dir = File(ctx.cacheDir, "updates").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
            val out = File(dir, "atmeo-${r.version.filter { it.isLetterOrDigit() || it == '.' }}.apk")
            require(GithubRelease.trustedUrl(r.apkUrl)) { "Unerwartete Download-Adresse" }
            val c = (URL(r.apkUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000; readTimeout = 30_000; instanceFollowRedirects = true
                setRequestProperty("Accept", "application/octet-stream")
            }
            try {
                if (c.responseCode !in 200..299) error("HTTP ${c.responseCode}")
                if (c.url.protocol != "https") error("Kein HTTPS")
                val total = c.contentLengthLong.takeIf { it > 0 } ?: r.size
                if (total > MAX_BYTES) error("Datei zu groß")
                c.inputStream.use { input ->
                    out.outputStream().use { o ->
                        val buf = ByteArray(64 * 1024); var done = 0L; var last = -1
                        while (true) {
                            val n = input.read(buf); if (n < 0) break
                            o.write(buf, 0, n); done += n
                            if (done > MAX_BYTES) error("Datei zu groß")
                            val p = UpdatePolicy.percent(done, total); if (p != last) { last = p; progress(p) }
                        }
                    }
                }
            } finally { c.disconnect() }
            check(out)
            return out
        }

        /** Nur eine echte, neuere atmeo-Version mit demselben Signier-Schlüssel wird angeboten. */
        @Suppress("DEPRECATION")
        private fun check(apk: File) {
            val pm = ctx.packageManager
            val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
            val file = pm.getPackageArchiveInfo(apk.path, flags) ?: run { apk.delete(); throw UpdateRejected(notNewer = false) }
            val own = pm.getPackageInfo(ctx.packageName, flags)
            fun sigs(p: android.content.pm.PackageInfo) = (if (Build.VERSION.SDK_INT >= 28) p.signingInfo?.apkContentsSigners else p.signatures)
                ?.map { it.toCharsString() }?.toSet().orEmpty()
            val code = { p: android.content.pm.PackageInfo -> if (Build.VERSION.SDK_INT >= 28) p.longVersionCode else p.versionCode.toLong() }
            val same = file.packageName == ctx.packageName && sigs(file).isNotEmpty() && sigs(file) == sigs(own)
            if (!same) { apk.delete(); throw UpdateRejected(notNewer = false) }
            // z. B. ein Release, in dem versehentlich eine alte APK liegt
            if (code(file) <= code(own)) { apk.delete(); throw UpdateRejected(notNewer = true) }
        }

        override fun install(apk: File): Boolean {
            if (Build.VERSION.SDK_INT >= 26 && !ctx.packageManager.canRequestPackageInstalls()) {
                ctx.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return false
            }
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.share", apk)
            ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
            return true
        }
    }
}
