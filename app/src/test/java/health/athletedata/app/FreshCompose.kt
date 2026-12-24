package health.athletedata.app

import kotlinx.coroutines.CoroutineDispatcher
import org.junit.rules.ExternalResource
import kotlin.coroutines.ContinuationInterceptor
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

/**
 * Robolectric leert zwischen zwei Tests die Warteschlange des Hauptthreads. Lag dort noch ein Auftrag von Compose, hält Compose
 * ihn weiter für angemeldet und verteilt keine Änderungen mehr: waitForIdle() im nächsten Test läuft dann endlos.
 * Diese Regel setzt den Merker vor jedem Test zurück und schiebt die liegengebliebenen Aufträge neu an.
 */
class FreshCompose : ExternalResource() {
    public override fun before() {
        val type = Class.forName("androidx.compose.ui.platform.AndroidUiDispatcher")
        val main = (type.getDeclaredField("Main\$delegate").apply { isAccessible = true }.get(null) as Lazy<*>).value as CoroutineContext
        val dispatcher = main[ContinuationInterceptor]
        if (!type.isInstance(dispatcher)) return
        listOf("scheduledTrampolineDispatch", "scheduledFrameDispatch").forEach { type.getDeclaredField(it).apply { isAccessible = true }.setBoolean(dispatcher, false) }
        (dispatcher as CoroutineDispatcher).dispatch(EmptyCoroutineContext, Runnable {})
    }
}
