package id.jejakamanah.core.security

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * M04 Kunci aplikasi (NFR-SEC-08): setelah tidak dipakai lebih dari 5 menit, buka lagi dengan
 * sidik jari/wajah atau PIN/pola layar HP. Bila HP tidak punya kunci layar, aplikasi tidak dikunci.
 */
@Singleton
class AppLock @Inject constructor(@ApplicationContext private val ctx: Context) {
    private val prefs = ctx.getSharedPreferences("app_lock", Context.MODE_PRIVATE)
    private val _locked = MutableStateFlow(false)
    val locked = _locked.asStateFlow()

    private val authenticators = BIOMETRIC_WEAK or DEVICE_CREDENTIAL

    fun available() = BiometricManager.from(ctx).canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS

    fun onBackground() = prefs.edit().putLong(KEY, System.currentTimeMillis()).apply()

    fun onForeground(signedIn: Boolean) {
        val last = prefs.getLong(KEY, 0L)
        if (signedIn && last > 0 && System.currentTimeMillis() - last > TIMEOUT_MS && available()) _locked.value = true
        prefs.edit().putLong(KEY, 0L).apply()
    }

    fun unlock(activity: FragmentActivity) {
        if (!available()) { _locked.value = false; return }
        val prompt = BiometricPrompt(
            activity, ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { _locked.value = false }
            },
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Buka Jejak Amanah")
                .setSubtitle("Pakai sidik jari, wajah, atau kunci layar HP")
                .setAllowedAuthenticators(authenticators)
                .build(),
        )
    }

    private companion object {
        const val KEY = "background_at"
        const val TIMEOUT_MS = 5 * 60 * 1000L
    }
}
