package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.model.BandwidthOption
import com.example.model.HotspotSettings
import com.example.model.IdleTimeoutOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.SecureRandom

/**
 * Stores and validates persistent app preferences strictly in device-local SharedPreferences.
 */
class SettingsRepository(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<HotspotSettings> = _settings.asStateFlow()

    private fun loadSettings(): HotspotSettings {
        val defaultName = DEFAULT_NAME
        val savedName = prefs.getString(KEY_NETWORK_NAME, null)
            ?.takeIf { it.isNotBlank() }
            ?: defaultName

        var savedPassword = prefs.getString(KEY_NETWORK_PASSWORD, null)
        if (savedPassword.isNullOrBlank() || savedPassword.length < HotspotSettings.MIN_PASSWORD_LENGTH) {
            savedPassword = generateSecurePassword()
            prefs.edit().putString(KEY_NETWORK_PASSWORD, savedPassword).apply()
        }

        val port = prefs.getInt(KEY_PROXY_PORT, HotspotSettings.DEFAULT_PROXY_PORT)
            .let { if (it in 1024..65535) it else HotspotSettings.DEFAULT_PROXY_PORT }

        val bandwidthName = prefs.getString(KEY_BANDWIDTH, BandwidthOption.UNLIMITED.name)
        val bandwidth = BandwidthOption.entries.firstOrNull { it.name == bandwidthName }
            ?: BandwidthOption.UNLIMITED

        val timeoutName = prefs.getString(KEY_IDLE_TIMEOUT, IdleTimeoutOption.MIN_30.name)
        val timeout = IdleTimeoutOption.entries.firstOrNull { it.name == timeoutName }
            ?: IdleTimeoutOption.MIN_30

        return HotspotSettings(
            networkName = normalizeWifiDirectName(savedName),
            networkPassword = savedPassword,
            proxyPort = port,
            bandwidth = bandwidth,
            idleTimeout = timeout,
            pipModeEnabled = prefs.getBoolean(KEY_PIP_MODE, true),
            showSpeedNotification = prefs.getBoolean(KEY_SPEED_NOTIF, true),
            keepScreenOn = prefs.getBoolean(KEY_KEEP_SCREEN_ON, false),
        )
    }

    fun updateNetworkName(rawName: String): Result<String> {
        val trimmed = rawName.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Network name cannot be empty."))
        }
        val normalized = normalizeWifiDirectName(trimmed)
        if (normalized.length > 32) {
            return Result.failure(IllegalArgumentException("Network name must be 32 characters or fewer (including DIRECT-MS- prefix)."))
        }
        prefs.edit().putString(KEY_NETWORK_NAME, normalized).apply()
        _settings.value = _settings.value.copy(networkName = normalized)
        return Result.success(normalized)
    }

    fun updateNetworkPassword(rawPassword: String): Result<String> {
        val trimmed = rawPassword.trim()
        if (trimmed.length < HotspotSettings.MIN_PASSWORD_LENGTH) {
            return Result.failure(IllegalArgumentException("Password must be at least 8 characters."))
        }
        if (trimmed.length > HotspotSettings.MAX_PASSWORD_LENGTH) {
            return Result.failure(IllegalArgumentException("Password must be 63 characters or fewer."))
        }
        prefs.edit().putString(KEY_NETWORK_PASSWORD, trimmed).apply()
        _settings.value = _settings.value.copy(networkPassword = trimmed)
        return Result.success(trimmed)
    }

    fun updateProxyPort(port: Int): Result<Int> {
        if (port !in 1024..65535) {
            return Result.failure(IllegalArgumentException("Port must be between 1024 and 65535."))
        }
        prefs.edit().putInt(KEY_PROXY_PORT, port).apply()
        _settings.value = _settings.value.copy(proxyPort = port)
        return Result.success(port)
    }

    fun updateBandwidth(option: BandwidthOption) {
        prefs.edit().putString(KEY_BANDWIDTH, option.name).apply()
        _settings.value = _settings.value.copy(bandwidth = option)
    }

    fun updateIdleTimeout(option: IdleTimeoutOption) {
        prefs.edit().putString(KEY_IDLE_TIMEOUT, option.name).apply()
        _settings.value = _settings.value.copy(idleTimeout = option)
    }

    fun updatePipMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PIP_MODE, enabled).apply()
        _settings.value = _settings.value.copy(pipModeEnabled = enabled)
    }

    fun updateSpeedNotification(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SPEED_NOTIF, enabled).apply()
        _settings.value = _settings.value.copy(showSpeedNotification = enabled)
    }

    fun updateKeepScreenOn(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_KEEP_SCREEN_ON, enabled).apply()
        _settings.value = _settings.value.copy(keepScreenOn = enabled)
    }

    fun resetDefaults() {
        val freshPassword = generateSecurePassword()
        val defaults = HotspotSettings(
            networkName = DEFAULT_NAME,
            networkPassword = freshPassword,
            proxyPort = HotspotSettings.DEFAULT_PROXY_PORT,
            bandwidth = BandwidthOption.UNLIMITED,
            idleTimeout = IdleTimeoutOption.MIN_30,
            pipModeEnabled = true,
            showSpeedNotification = true,
            keepScreenOn = false,
        )
        prefs.edit()
            .putString(KEY_NETWORK_NAME, defaults.networkName)
            .putString(KEY_NETWORK_PASSWORD, defaults.networkPassword)
            .putInt(KEY_PROXY_PORT, defaults.proxyPort)
            .putString(KEY_BANDWIDTH, defaults.bandwidth.name)
            .putString(KEY_IDLE_TIMEOUT, defaults.idleTimeout.name)
            .putBoolean(KEY_PIP_MODE, defaults.pipModeEnabled)
            .putBoolean(KEY_SPEED_NOTIF, defaults.showSpeedNotification)
            .putBoolean(KEY_KEEP_SCREEN_ON, defaults.keepScreenOn)
            .apply()
        _settings.value = defaults
    }

    companion object {
        private const val PREFS_NAME = "mohasin_wifi_share_prefs"
        private const val KEY_NETWORK_NAME = "network_name"
        private const val KEY_NETWORK_PASSWORD = "network_password"
        private const val KEY_PROXY_PORT = "proxy_port"
        private const val KEY_BANDWIDTH = "bandwidth_limit"
        private const val KEY_IDLE_TIMEOUT = "idle_timeout"
        private const val KEY_PIP_MODE = "pip_mode"
        private const val KEY_SPEED_NOTIF = "speed_notification"
        private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"

        const val DEFAULT_NAME = "DIRECT-MS-MohasinShare"

        /**
         * Android 10+ (API 29+) WifiP2pConfig.Builder.setNetworkName strictly requires
         * the SSID to begin with "DIRECT-xy-" (two ASCII alphanumeric chars + hyphen).
         */
        fun normalizeWifiDirectName(raw: String): String {
            val sanitized = raw.trim().replace(Regex("[^A-Za-z0-9_\\-]"), "")
            if (sanitized.isEmpty()) return DEFAULT_NAME
            val p2pRegex = Regex("^DIRECT-[A-Za-z0-9]{2}-.+")
            val result = if (p2pRegex.matches(sanitized)) {
                sanitized
            } else {
                val stripped = sanitized
                    .removePrefix("DIRECT-MS-")
                    .removePrefix("DIRECT-")
                    .ifEmpty { "MohasinShare" }
                "${HotspotSettings.DEFAULT_NETWORK_PREFIX}$stripped"
            }
            return result.take(32)
        }

        fun generateSecurePassword(length: Int = 12): String {
            val chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789"
            val random = SecureRandom()
            return buildString(length) {
                repeat(length) {
                    append(chars[random.nextInt(chars.length)])
                }
            }
        }
    }
}
