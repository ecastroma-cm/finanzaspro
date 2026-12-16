package co.finanzaspro

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import co.finanzaspro.ui.AppRoot
import co.finanzaspro.ui.FinTheme
import co.finanzaspro.ui.LocalHideAmounts
import co.finanzaspro.ui.LockScreen
import co.finanzaspro.ui.WelcomeScreen

/** FragmentActivity (en vez de ComponentActivity) porque BiometricPrompt lo requiere. */
class MainActivity : FragmentActivity() {
    private val vm: AppViewModel by viewModels()
    private var locked by mutableStateOf(false)
    private var backgroundAt = 0L

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settings = vm.settings
        locked = settings.pinEnabled

        setContent {
            FinTheme {
                CompositionLocalProvider(LocalHideAmounts provides settings.hideAmounts) {
                    LaunchedEffect(settings.screenshotsBlocked) {
                        if (settings.screenshotsBlocked) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        when {
                            !settings.onboarded -> WelcomeScreen {
                                settings.completeOnboarding()
                                askNotifications()
                            }
                            locked && settings.pinEnabled -> LockScreen(
                                settings = settings,
                                biometricAvailable = biometricAvailable(),
                                onBiometric = { showBiometric() },
                                onUnlock = { locked = false },
                            )
                            else -> AppRoot(vm, biometricAvailable())
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        vm.refreshToday()
        val s = vm.settings
        if (s.pinEnabled && backgroundAt > 0 &&
            SystemClock.elapsedRealtime() - backgroundAt >= s.lockTimeoutSec * 1000L
        ) locked = true
    }

    override fun onStop() {
        super.onStop()
        backgroundAt = SystemClock.elapsedRealtime()
    }

    private fun askNotifications() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun biometricAvailable(): Boolean =
        BiometricManager.from(this).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS

    private fun showBiometric() {
        val prompt = BiometricPrompt(
            this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    locked = false
                }
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Desbloquear FinanzasPro")
            .setNegativeButtonText("Usar PIN")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
            .build()
        prompt.authenticate(info)
    }
}
