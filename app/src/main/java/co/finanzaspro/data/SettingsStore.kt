package co.finanzaspro.data

import android.content.Context
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Preferencias locales. El PIN nunca se guarda en texto plano: PBKDF2-HMAC-SHA256 con sal aleatoria. */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var hideAmounts by mutableStateOf(prefs.getBoolean("hide", false))
        private set
    var screenshotsBlocked by mutableStateOf(prefs.getBoolean("secure", false))
        private set
    var biometricOn by mutableStateOf(prefs.getBoolean("bio", false))
        private set
    var lockTimeoutSec by mutableStateOf(prefs.getInt("timeout", 30))
        private set
    var onboarded by mutableStateOf(prefs.getBoolean("onboarded", false))
        private set
    var pinEnabled by mutableStateOf(prefs.contains("pin_hash"))
        private set

    val pinLength: Int get() = prefs.getInt("pin_len", 4)
    val seeded: Boolean get() = prefs.getBoolean("seeded", false)

    fun markSeeded() = prefs.edit().putBoolean("seeded", true).apply()

    fun completeOnboarding() {
        onboarded = true
        prefs.edit().putBoolean("onboarded", true).apply()
    }

    fun setHide(v: Boolean) {
        hideAmounts = v
        prefs.edit().putBoolean("hide", v).apply()
    }

    fun setBlockScreenshots(v: Boolean) {
        screenshotsBlocked = v
        prefs.edit().putBoolean("secure", v).apply()
    }

    fun setBiometric(v: Boolean) {
        biometricOn = v
        prefs.edit().putBoolean("bio", v).apply()
    }

    fun setLockTimeout(sec: Int) {
        lockTimeoutSec = sec
        prefs.edit().putInt("timeout", sec).apply()
    }

    fun setPin(pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = hash(pin, salt)
        prefs.edit()
            .putString("pin_salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString("pin_hash", Base64.encodeToString(hash, Base64.NO_WRAP))
            .putInt("pin_len", pin.length)
            .apply()
        pinEnabled = true
    }

    fun verifyPin(pin: String): Boolean {
        val salt = prefs.getString("pin_salt", null) ?: return false
        val stored = prefs.getString("pin_hash", null) ?: return false
        val calc = hash(pin, Base64.decode(salt, Base64.NO_WRAP))
        return MessageDigest.isEqual(calc, Base64.decode(stored, Base64.NO_WRAP))
    }

    fun clearPin() {
        prefs.edit().remove("pin_salt").remove("pin_hash").remove("pin_len").putBoolean("bio", false).apply()
        pinEnabled = false
        biometricOn = false
    }

    private fun hash(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, 120_000, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }
}
