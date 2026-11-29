package health.athletedata.app

import android.content.Context
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/** Optionale App-Sperre mit Fingerabdruck, Gesicht oder Gerätesperre (ab Android 9). */
object AppLock {
    /** Nach so langer Zeit im Hintergrund wird wieder gesperrt. */
    const val TIMEOUT_MS = 60_000L
    private const val AUTH = BIOMETRIC_WEAK or DEVICE_CREDENTIAL

    fun available(ctx: Context) = Build.VERSION.SDK_INT >= 28 &&
        BiometricManager.from(ctx).canAuthenticate(AUTH) == BiometricManager.BIOMETRIC_SUCCESS

    fun enabled(ctx: Context) = appPrefs(ctx).getBoolean("app_lock", false) && available(ctx)
    fun set(ctx: Context, on: Boolean) = appPrefs(ctx).edit().putBoolean("app_lock", on).apply()

    fun prompt(activity: FragmentActivity, onUnlocked: () -> Unit) {
        val p = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onUnlocked()
        })
        p.authenticate(BiometricPrompt.PromptInfo.Builder()
            .setTitle(t("atmeo entsperren", "Unlock atmeo"))
            .setSubtitle(t("Deine Gesundheitsdaten sind geschützt", "Your health data is protected"))
            .setAllowedAuthenticators(AUTH).build())
    }
}
