package com.example.network

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pGroup
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
import com.example.data.SettingsRepository
import com.example.model.ConnectedDevice
import com.example.model.DeviceSource

/**
 * Manages a real Android Wi-Fi Direct (P2P) autonomous group without ever toggling
 * the built-in Mobile Hotspot / system tethering switch.
 */
class WifiDirectGroupManager(
    private val context: Context,
    private val onGroupChanged: (
        networkName: String,
        passphrase: String,
        groupOwnerIp: String,
        clients: List<ConnectedDevice>,
    ) -> Unit,
    private val onGroupEnded: (reason: String?) -> Unit,
    private val onError: (String, String?) -> Unit,
) {
    private val appContext = context.applicationContext
    private val manager: WifiP2pManager? =
        appContext.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
    private var channel: WifiP2pManager.Channel? = null
    private var receiverRegistered = false
    private var lastKnownGroupActive = false

    private val p2pReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION -> {
                    val state = intent.getIntExtra(
                        WifiP2pManager.EXTRA_WIFI_STATE,
                        WifiP2pManager.WIFI_P2P_STATE_DISABLED,
                    )
                    if (state != WifiP2pManager.WIFI_P2P_STATE_ENABLED && lastKnownGroupActive) {
                        lastKnownGroupActive = false
                        onGroupEnded("Wi-Fi was turned off. Local hotspot stopped.")
                    }
                }

                WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION,
                WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> {
                    requestCurrentGroupInfo()
                }
            }
        }
    }

    fun initialize(): Boolean {
        if (manager == null) return false
        if (channel == null) {
            channel = manager.initialize(appContext, Looper.getMainLooper()) {
                onError("Wi-Fi Direct channel disconnected. Please restart sharing.", "CHANNEL_LOST")
            }
        }
        registerReceiverIfNeeded()
        return channel != null
    }

    private fun registerReceiverIfNeeded() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION)
        }
        ContextCompat.registerReceiver(
            appContext,
            p2pReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        receiverRegistered = true
    }

    /**
     * Attempts to create a Wi-Fi Direct autonomous group.
     * On Android 10+ (API 29+), uses WifiP2pConfig.Builder with user-configured SSID & passphrase.
     * On Android 7–9 (API 24–28), uses the legacy createGroup() API (system assigns SSID/passphrase).
     */
    @SuppressLint("MissingPermission")
    fun createGroup(
        requestedName: String,
        requestedPassword: String,
        onSuccess: () -> Unit,
    ) {
        val compat = NetworkCompatibilityHelper.buildReport(appContext)
        if (!compat.wifiDirectSupported || manager == null) {
            onError(
                "This device does not advertise Wi-Fi Direct (P2P) hardware support.",
                "P2P_UNSUPPORTED",
            )
            return
        }
        if (!compat.wifiEnabled) {
            onError(
                "Turn on Wi-Fi first so the device can create a local Wi-Fi Direct network.",
                "WIFI_DISABLED",
            )
            return
        }
        if (compat.missingPermissions.isNotEmpty()) {
            val needed = compat.missingPermissions.joinToString(", ") {
                NetworkCompatibilityHelper.friendlyPermissionName(it)
            }
            onError("Missing required permission: $needed.", "PERMISSION_DENIED")
            return
        }
        if (!initialize() || channel == null) {
            onError("Could not initialize the Wi-Fi Direct subsystem.", "INIT_FAILED")
            return
        }

        val ch = channel ?: return
        val listener = object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                lastKnownGroupActive = true
                onSuccess()
                requestCurrentGroupInfo()
            }

            override fun onFailure(reason: Int) {
                lastKnownGroupActive = false
                onError(mapFailureReason(reason), "P2P_$reason")
            }
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val safeName = SettingsRepository.normalizeWifiDirectName(requestedName)
                val config = WifiP2pConfig.Builder()
                    .setNetworkName(safeName)
                    .setPassphrase(requestedPassword)
                    .setGroupOperatingBand(WifiP2pConfig.GROUP_OWNER_BAND_AUTO)
                    .build()
                manager.createGroup(ch, config, listener)
            } else {
                manager.createGroup(ch, listener)
            }
        } catch (e: SecurityException) {
            onError("Permission denied while starting Wi-Fi Direct: ${e.localizedMessage}", "SECURITY_EX")
        } catch (e: IllegalArgumentException) {
            onError("Invalid network name or password: ${e.localizedMessage}", "INVALID_CONFIG")
        } catch (e: RuntimeException) {
            onError("Failed to create Wi-Fi Direct group: ${e.localizedMessage}", "RUNTIME_EX")
        }
    }

    @SuppressLint("MissingPermission")
    fun requestCurrentGroupInfo() {
        val mgr = manager ?: return
        val ch = channel ?: return
        if (NetworkCompatibilityHelper.missingWifiDirectPermissions(appContext).isNotEmpty()) return

        try {
            mgr.requestGroupInfo(ch) { group: WifiP2pGroup? ->
                if (group == null) {
                    if (lastKnownGroupActive) {
                        lastKnownGroupActive = false
                        onGroupEnded(null)
                    }
                    return@requestGroupInfo
                }
                lastKnownGroupActive = true
                val devices = group.clientList.orEmpty().map { device ->
                    ConnectedDevice(
                        id = device.deviceAddress ?: device.deviceName ?: "peer",
                        name = device.deviceName?.takeIf { it.isNotBlank() } ?: "Wi-Fi Direct Device",
                        ipAddress = null,
                        macAddress = device.deviceAddress,
                        statusLabel = mapDeviceStatus(device.status),
                        source = DeviceSource.WIFI_DIRECT,
                        connectedAtMillis = System.currentTimeMillis(),
                    )
                }
                val ssid = group.networkName.orEmpty()
                val passphrase = group.passphrase.orEmpty()
                resolveGroupOwnerIp(mgr, ch) { ownerIp ->
                    onGroupChanged(ssid, passphrase, ownerIp, devices)
                }
            }
        } catch (_: SecurityException) {
        } catch (_: RuntimeException) {
        }
    }

    private fun resolveGroupOwnerIp(
        mgr: WifiP2pManager,
        ch: WifiP2pManager.Channel,
        onResolved: (String) -> Unit,
    ) {
        try {
            mgr.requestConnectionInfo(ch) { info ->
                val addr = info?.groupOwnerAddress?.hostAddress
                onResolved(if (!addr.isNullOrBlank()) addr else LocalProxyServer.DEFAULT_GO_IP)
            }
        } catch (_: SecurityException) {
            onResolved(LocalProxyServer.DEFAULT_GO_IP)
        } catch (_: RuntimeException) {
            onResolved(LocalProxyServer.DEFAULT_GO_IP)
        }
    }

    /**
     * Triggers legacy WPS Push Button discovery only on Android versions where WPS is supported.
     */
    @SuppressLint("MissingPermission")
    fun requestWpsDiscovery(onResult: (Boolean, String) -> Unit) {
        if (!NetworkCompatibilityHelper.isWpsSupported()) {
            onResult(
                false,
                "WPS is deprecated on Android 10 and newer. Share the QR code or WPA2 password instead.",
            )
            return
        }
        val mgr = manager
        val ch = channel
        if (mgr == null || ch == null) {
            onResult(false, "Start the Wi-Fi Direct hotspot before triggering WPS.")
            return
        }
        try {
            mgr.discoverPeers(ch, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    onResult(true, "WPS peer discovery started.")
                }

                override fun onFailure(reason: Int) {
                    onResult(false, "WPS discovery failed: ${mapFailureReason(reason)}")
                }
            })
        } catch (e: SecurityException) {
            onResult(false, "Permission denied for WPS discovery.")
        }
    }

    fun removeGroup(onComplete: () -> Unit = {}) {
        val mgr = manager
        val ch = channel
        lastKnownGroupActive = false
        if (mgr == null || ch == null) {
            onComplete()
            return
        }
        try {
            mgr.removeGroup(ch, object : WifiP2pManager.ActionListener {
                override fun onSuccess() = onComplete()
                override fun onFailure(reason: Int) = onComplete()
            })
        } catch (_: SecurityException) {
            onComplete()
        } catch (_: RuntimeException) {
            onComplete()
        }
    }

    fun release() {
        if (receiverRegistered) {
            try {
                appContext.unregisterReceiver(p2pReceiver)
            } catch (_: IllegalArgumentException) {
            } finally {
                receiverRegistered = false
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            channel?.close()
        }
        channel = null
    }

    private fun mapDeviceStatus(status: Int): String = when (status) {
        WifiP2pDevice.CONNECTED -> "Connected"
        WifiP2pDevice.INVITED -> "Connecting"
        WifiP2pDevice.AVAILABLE -> "Available"
        WifiP2pDevice.FAILED -> "Failed"
        else -> "Unavailable"
    }

    private fun mapFailureReason(reason: Int): String = when (reason) {
        WifiP2pManager.P2P_UNSUPPORTED ->
            "Wi-Fi Direct (P2P) is not supported by this device or emulator hardware."
        WifiP2pManager.BUSY ->
            "Wi-Fi Direct framework is busy. Wait a moment or turn Wi-Fi off and back on."
        WifiP2pManager.NO_SERVICE_REQUESTS ->
            "No service requests were registered with Wi-Fi Direct."
        else ->
            "Wi-Fi Direct failed to start (error code $reason). Ensure Wi-Fi and location/nearby permissions are enabled."
    }
}
