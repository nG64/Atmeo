package health.athletedata.app

import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Garmin-Export auf echtem Android: der Reihe nach und, falls das scheitert, über das Inhaltsverzeichnis des Archivs. */
@RunWith(AndroidJUnit4::class)
class TracksDeviceTest {
    @Test fun bothWaysReadTheExport() {
        val i = InstrumentationRegistry.getInstrumentation(); val home = File(i.targetContext.cacheDir, "tracks_test").apply { deleteRecursively(); mkdirs() }; val zip = File(home, "e.zip")
        i.context.assets.open("garmin_export.zip").use { s -> zip.outputStream().use { s.copyTo(it) } }
        try {
            Tracks.load(File(home, "a")); val r = Tracks.import(zip.inputStream()); assertEquals(2, r.found); assertFalse(r.broken)
            Tracks.load(File(home, "b")); val bad = object : java.io.InputStream() { override fun read(): Int = throw java.io.IOException("x") }
            val w = Tracks.import(bad, whole = { Tracks.zip(ParcelFileDescriptor.open(zip, ParcelFileDescriptor.MODE_READ_ONLY)) }); assertEquals(2, w.added); assertFalse(w.broken)
            assertNotNull(Tracks.open(Tracks.entries.value.first())?.pos?.first())
        } finally { home.deleteRecursively(); Tracks.load(i.targetContext) }
    }
}
