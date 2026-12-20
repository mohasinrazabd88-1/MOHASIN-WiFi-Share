package com.example.network

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.model.CompatibilityReport

/**
 * Inspects Android version, Wi-Fi Direct hardware capability, Wi-Fi radio state,
 * and runtime permissions before attempting to start the local network.
 */
object NetworkCompatibilityHelper {

    /**
     * Returns the runtime permissions needed strictly for Wi-Fi Direct and foreground notifications
     * on the current Android API level.
     */
    fun requiredRuntimePermissions(): Array<String> = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.NEARBY_WIFI_DEVICES)
            add(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }.toTypedArray()

    fun missingPermissions(context: Context): List<String> =
        requiredRuntimePermissions().filter { permission ->
            ContextCompat.checkSelfPermission(context, permission) !=
                PackageManager.PERMISSION_GRANTED
        }

    /**
     * Core Wi-Fi Direct permissions that block group creation if denied.
     * Notification permission is helpful but shouldn't hard-block starting if denied.
     */
    fun missingWifiDirectPermissions(context: Context): List<String> {
        val core = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            listOf(Manifest.permission.NEARBY_WIFI_DEVICES)
        } else {
            listOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        return core.filter { permission ->
            ContextCompat.checkSelfPermission(context, permission) !=
                PackageManager.PERMISSION_GRANTED
        }
    }

    fun isWifiDirectSupported(context: Context): Boolean =
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT)

    fun isWifiEnabled(context: Context): Boolean {
        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        return wifiManager?.isWifiEnabled == true
    }

    /**
     * WPS Push Button (WpsInfo.PBC) was deprecated in Android 9 (API 28) and removed from
     * standard Wi-Fi Direct workflows starting in Android 10 (API 29).
     */
    fun isWpsSupported(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q

    fun buildReport(context: Context): CompatibilityReport {
        val wifiDirect = isWifiDirectSupported(context)
        val wifiOn = isWifiEnabled(context)
        val customConfig = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        val missing = missingWifiDirectPermissions(context)
        val versionLabel = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"

        return CompatibilityReport(
            wifiDirectSupported = wifiDirect,
            wifiEnabled = wifiOn,
            customGroupConfigSupported = customConfig,
            wpsSupported = isWpsSupported(),
            missingPermissions = missing,
            androidVersionLabel = versionLabel,
        )
    }

    fun friendlyPermissionName(permission: String): String = when (permission) {
        Manifest.permission.NEARBY_WIFI_DEVICES -> "Nearby Wi-Fi Devices"
        Manifest.permission.ACCESS_FINE_LOCATION -> "Location (for Wi-Fi Direct)"
        Manifest.permission.POST_NOTIFICATIONS -> "Notifications"
        else -> permission.substringAfterLast('.')
    }
}
