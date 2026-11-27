package com.plextech.tvplayer.util

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest

/**
 * Manages the optional 4-digit Parental Control PIN stored securely as a SHA-256 hash
 * in SharedPreferences. Disabled by default until the user configures a PIN.
 */
class ParentalControlManager(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _isPinEnabled = MutableStateFlow(isPinSet())
    val isPinEnabled: StateFlow<Boolean> = _isPinEnabled.asStateFlow()

    fun isPinSet(): Boolean = !prefs.getString(KEY_PIN_HASH, null).isNullOrBlank()

    fun setPin(pin: String): Boolean {
        if (!isValidPinFormat(pin)) return false
        prefs.edit().putString(KEY_PIN_HASH, hashPin(pin)).apply()
        _isPinEnabled.value = true
        return true
    }

    fun verifyPin(pin: String): Boolean {
        val storedHash = prefs.getString(KEY_PIN_HASH, null) ?: return false
        if (!isValidPinFormat(pin)) return false
        return storedHash == hashPin(pin)
    }

    fun clearPin(currentPin: String): Boolean {
        if (!verifyPin(currentPin)) return false
        prefs.edit().remove(KEY_PIN_HASH).apply()
        _isPinEnabled.value = false
        return true
    }

    private fun isValidPinFormat(pin: String): Boolean =
        pin.length == PIN_LENGTH && pin.all { it.isDigit() }

    private fun hashPin(pin: String): String {
        val bytes = MessageDigest.getInstance("SHA-256")
            .digest("$PIN_SALT|$pin".toByteArray(Charsets.UTF_8))
        return bytes.joinToString(separator = "") { "%02x".format(it) }
    }

    companion object {
        const val PIN_LENGTH = 4
        private const val PREFS_NAME = "plexo_parental_control"
        private const val KEY_PIN_HASH = "pin_hash"
        private const val PIN_SALT = "plexo_tv_parental_v1"
    }
}
