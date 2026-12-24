package health.athletedata.app.ui

import android.os.Build
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentDialog
import androidx.activity.addCallback
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionContext
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCompositionContext
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.dialog
import androidx.compose.ui.semantics.semantics
import androidx.core.view.WindowCompat
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.findViewTreeViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.findViewTreeSavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import health.athletedata.app.R

/**
 * Fenster über den ganzen Bildschirm, auch unter Status- und Gestenleiste, so wie die App selbst. Der Dialog von Compose taugt dafür nicht:
 * Er misst seinen Inhalt mit der vollen Bildschirmhöhe, auch wenn das Fenster erst unter der Statusleiste beginnt. Dann fehlt unten ein
 * Streifen, zum Beispiel die Leiste mit „Speichern“ und „Teilen“. Abstände zu den Leisten setzt der Inhalt selbst (safeDrawingPadding).
 */
@Composable
fun FullWindow(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val owner = LocalView.current; val parent = rememberCompositionContext()
    val shown by rememberUpdatedState(content); val back by rememberUpdatedState(onDismiss)
    val window = remember(owner) { FullWindowDialog(owner, parent, { back() }) { Box(Modifier.fillMaxSize().semantics { dialog() }, propagateMinConstraints = true) { shown() } } }
    val light = ThemeState.light
    SideEffect { window.lightBars(light) }
    DisposableEffect(window) { window.show(); onDispose { window.dismiss(); window.compose.disposeComposition() } }
}

private class FullWindowDialog(owner: View, parent: CompositionContext, onBack: () -> Unit, content: @Composable () -> Unit) : ComponentDialog(owner.context, R.style.Theme_Athletedata_Full) {
    val compose = ComposeView(context).apply { id = R.id.full_window; setParentCompositionContext(parent); setContent(content) }

    init {
        window?.let { w ->
            WindowCompat.setDecorFitsSystemWindows(w, false)
            // Vor Android 11 kommt die Tastatur nur so als Abstand beim Inhalt an
            @Suppress("DEPRECATION") w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            if (Build.VERSION.SDK_INT >= 28) w.attributes = w.attributes.apply {
                layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= 30) WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS else WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
            // Mit App-Sperre bleibt auch dieses Fenster aus Screenshots und der App-Übersicht heraus
            val secure = (owner.rootView.layoutParams as? WindowManager.LayoutParams)?.let { it.flags and WindowManager.LayoutParams.FLAG_SECURE != 0 } == true
            if (secure) w.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        setContentView(compose)
        compose.setViewTreeLifecycleOwner(owner.findViewTreeLifecycleOwner())
        compose.setViewTreeViewModelStoreOwner(owner.findViewTreeViewModelStoreOwner())
        compose.setViewTreeSavedStateRegistryOwner(owner.findViewTreeSavedStateRegistryOwner())
        onBackPressedDispatcher.addCallback(this) { onBack() }
    }

    fun lightBars(on: Boolean) = window?.let { w -> WindowCompat.getInsetsController(w, w.decorView).apply { isAppearanceLightStatusBars = on; isAppearanceLightNavigationBars = on } }

    /** Schließen entscheidet allein der Aufrufer über [onBack]. */
    override fun cancel() {}
}
