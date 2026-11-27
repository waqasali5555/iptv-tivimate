package com.plextech.tvplayer.util

import android.annotation.SuppressLint
import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.provider.Settings
import com.plextech.tvplayer.config.BrandConfig
import java.security.MessageDigest
import java.util.Locale

data class DeviceIdentity(
    val macAddress: String,
    val deviceKey: String,
    val isTvDevice: Boolean,
    val deviceLabel: String
)

/**
 * Generates and persists a deterministic hardware-seeded virtual MAC address
 * (in XX:XX:XX:XX:XX:XX format) and a 6-digit Device Key across app restarts.
 */
class DeviceIdentityManager(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getDeviceIdentity(): DeviceIdentity {
        val savedMac = prefs.getString(KEY_MAC_ADDRESS, null)
        val savedKey = prefs.getString(KEY_DEVICE_KEY, null)

        val mac: String
        val key: String
        if (!savedMac.isNullOrBlank() && !savedKey.isNullOrBlank()) {
            mac = savedMac
            key = savedKey
        } else {
            val digest = computeHardwareDigest()
            mac = buildMacAddress(digest)
            key = buildSixDigitKey(digest)
            prefs.edit()
                .putString(KEY_MAC_ADDRESS, mac)
                .putString(KEY_DEVICE_KEY, key)
                .apply()
        }

        val isTv = isTelevisionDevice()
        val label = buildDeviceLabel(isTv)
        return DeviceIdentity(
            macAddress = mac,
            deviceKey = key,
            isTvDevice = isTv,
            deviceLabel = label
        )
    }

    /**
     * Returns a clean multi-line display string suitable for TV and Mobile activation panels.
     */
    fun formatDeviceInfoForDisplay(): String {
        val identity = getDeviceIdentity()
        return buildString {
            appendLine("MAC Address: ${identity.macAddress}")
            appendLine("Device Key:  ${identity.deviceKey}")
            append("Platform:    ${identity.deviceLabel}")
        }
    }

    @SuppressLint("HardwareIds")
    private fun computeHardwareDigest(): ByteArray {
        val androidId = runCatching {
            Settings.Secure.getString(appContext.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull().orEmpty()

        val seed = listOf(
            BrandConfig.PACKAGE_NAME,
            androidId,
            Build.MANUFACTURER,
            Build.MODEL,
            Build.DEVICE,
            Build.BOARD,
            Build.HARDWARE
        ).joinToString(separator = "|")

        return MessageDigest.getInstance("SHA-256").digest(seed.toByteArray(Charsets.UTF_8))
    }

    private fun buildMacAddress(digest: ByteArray): String {
        val prefixBytes = BrandConfig.MAC_PREFIX
            .split(":")
            .mapNotNull { it.trim().toIntOrNull(16)?.and(0xFF) }

        val b0 = prefixBytes.getOrElse(0) { 0x00 }
        val b1 = prefixBytes.getOrElse(1) { 0x1A }
        val b2 = prefixBytes.getOrElse(2) { 0x79 }
        val b3 = digest[0].toInt() and 0xFF
        val b4 = digest[1].toInt() and 0xFF
        val b5 = digest[2].toInt() and 0xFF

        return String.format(
            Locale.US,
            "%02X:%02X:%02X:%02X:%02X:%02X",
            b0, b1, b2, b3, b4, b5
        )
    }

    private fun buildSixDigitKey(digest: ByteArray): String {
        val unsignedInt = ((digest[3].toInt() and 0x7F) shl 24) or
            ((digest[4].toInt() and 0xFF) shl 16) or
            ((digest[5].toInt() and 0xFF) shl 8) or
            (digest[6].toInt() and 0xFF)
        val sixDigits = unsignedInt % 1_000_000
        return String.format(Locale.US, "%06d", sixDigits)
    }

    private fun isTelevisionDevice(): Boolean {
        val uiModeManager = appContext.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        val isTvMode = uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
        val hasLeanback = appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
        return isTvMode || hasLeanback
    }

    private fun buildDeviceLabel(isTv: Boolean): String {
        val model = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
        val formFactor = if (isTv) "Android TV / Firestick" else "Android Mobile / Tablet"
        return "$formFactor ($model)"
    }

    companion object {
        private const val PREFS_NAME = "plexo_device_identity"
        private const val KEY_MAC_ADDRESS = "mac_address"
        private const val KEY_DEVICE_KEY = "device_key"
    }
}
