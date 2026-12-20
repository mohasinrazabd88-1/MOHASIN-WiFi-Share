package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.SettingsRepository
import com.example.model.ConnectedDevice
import com.example.model.DeviceSource
import com.example.model.HotspotRuntimeState
import com.example.model.HotspotStatus
import com.example.model.TrafficStats
import com.example.network.LocalProxyServer
import com.example.network.ProxyClientInfo
import com.example.network.UpstreamNetworkMonitor
import com.example.network.WifiDirectGroupManager
import com.example.ui.components.FormatUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground service owning the Wi-Fi Direct group, local HTTP/HTTPS proxy server,
 * upstream network monitor, idle shutdown timer, and persistent status notification.
 */
class HotspotForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var settingsRepository: SettingsRepository
    private lateinit var upstreamMonitor: UpstreamNetworkMonitor
    private lateinit var wifiDirectManager: WifiDirectGroupManager
    private lateinit var proxyServer: LocalProxyServer

    private var wakeLock: PowerManager.WakeLock? = null
    private var upstreamJob: Job? = null
    private var idleWatchJob: Job? = null

    private var lastP2pDevices: List<ConnectedDevice> = emptyList()
    private var lastProxyClients: List<ProxyClientInfo> = emptyList()

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(this)
        upstreamMonitor = UpstreamNetworkMonitor(this)

        proxyServer = LocalProxyServer(
            upstreamNetworkProvider = { upstreamMonitor.activeUpstreamNetwork },
            bandwidthLimitBytesPerSecProvider = { settingsRepository.settings.value.bandwidth.bytesPerSecond },
            onStatsUpdate = { stats, clients ->
                lastProxyClients = clients
                val mergedDevices = mergeDevices(lastP2pDevices, clients)
                _runtimeState.update { state ->
                    state.copy(
                        trafficStats = stats,
                        connectedDevices = mergedDevices,
                    )
                }
                if (_runtimeState.value.status is HotspotStatus.Active) {
                    updateNotification(stats)
                }
            },
            onError = { message ->
                failAndStop(message, "PROXY_ERROR")
            },
        )

        wifiDirectManager = WifiDirectGroupManager(
            context = this,
            onGroupChanged = { ssid, passphrase, ownerIp, clients ->
                lastP2pDevices = clients
                proxyServer.updateDisplayHost(ownerIp)
                val merged = mergeDevices(clients, lastProxyClients)
                _runtimeState.update { current ->
                    current.copy(
                        activeNetworkName = ssid.ifBlank { current.activeNetworkName },
                        activePassword = passphrase.ifBlank { current.activePassword },
                        proxyHost = ownerIp,
                        connectedDevices = merged,
                    )
                }
                if (_runtimeState.value.status is HotspotStatus.Active) {
                    updateNotification(_runtimeState.value.trafficStats)
                }
            },
            onGroupEnded = { reason ->
                if (reason != null) {
                    failAndStop(reason, "GROUP_ENDED")
                } else {
                    stopHotspotInternal()
                }
            },
            onError = { message, code ->
                failAndStop(message, code)
            },
        )

        ensureNotificationChannel()
        upstreamMonitor.startMonitoring()
        upstreamJob = serviceScope.launch {
            upstreamMonitor.upstreamType.collect { type ->
                _runtimeState.update { it.copy(upstreamType = type) }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startHotspotInternal()
            ACTION_STOP -> stopHotspotInternal()
            ACTION_REFRESH -> wifiDirectManager.requestCurrentGroupInfo()
            ACTION_WPS -> triggerWps()
        }
        return START_NOT_STICKY
    }

    private fun startHotspotInternal() {
        val current = _runtimeState.value.status
        if (current is HotspotStatus.Active || current is HotspotStatus.Starting) return

        val settings = settingsRepository.settings.value
        _runtimeState.update {
            it.copy(
                status = HotspotStatus.Starting,
                activeNetworkName = settings.networkName,
                activePassword = settings.networkPassword,
                proxyHost = LocalProxyServer.DEFAULT_GO_IP,
                proxyPort = settings.proxyPort,
                connectedDevices = emptyList(),
                trafficStats = TrafficStats(),
                wpsStatusMessage = null,
            )
        }

        if (!promoteToForeground(buildNotification(getString(R.string.notif_title_starting), "Initializing Wi-Fi Direct…"))) {
            failAndStop(
                "Android blocked the foreground sharing service. Please grant Nearby Wi-Fi / Notification permissions and retry.",
                "FGS_DENIED",
            )
            return
        }

        acquireWakeLock()

        wifiDirectManager.createGroup(
            requestedName = settings.networkName,
            requestedPassword = settings.networkPassword,
            onSuccess = {
                // Group is up; now start the real local HTTP/HTTPS proxy server
                val proxyResult = proxyServer.start(bindAddress = "", port = settings.proxyPort)
                proxyResult.fold(
                    onSuccess = { (host, port) ->
                        _runtimeState.update {
                            it.copy(
                                status = HotspotStatus.Active,
                                proxyHost = host,
                                proxyPort = port,
                                trafficStats = TrafficStats(sessionStartedAtMillis = System.currentTimeMillis()),
                            )
                        }
                        updateNotification(_runtimeState.value.trafficStats)
                        startIdleWatchdog()
                    },
                    onFailure = { error ->
                        wifiDirectManager.removeGroup()
                        failAndStop(
                            "Wi-Fi Direct started, but the proxy server could not bind port ${settings.proxyPort}: " +
                                "${error.localizedMessage ?: "port busy"}. Try another port in Settings.",
                            "PROXY_BIND_FAILED",
                        )
                    },
                )
            },
        )
    }

    private fun stopHotspotInternal() {
        idleWatchJob?.cancel()
        idleWatchJob = null
        lastP2pDevices = emptyList()
        lastProxyClients = emptyList()

        _runtimeState.update { it.copy(status = HotspotStatus.Stopping) }
        proxyServer.stop()
        wifiDirectManager.removeGroup {
            releaseWakeLock()
            _runtimeState.update {
                HotspotRuntimeState(
                    status = HotspotStatus.Stopped,
                    upstreamType = upstreamMonitor.upstreamType.value,
                    proxyPort = settingsRepository.settings.value.proxyPort,
                )
            }
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun failAndStop(message: String, code: String?) {
        idleWatchJob?.cancel()
        idleWatchJob = null
        proxyServer.stop()
        wifiDirectManager.removeGroup()
        releaseWakeLock()
        lastP2pDevices = emptyList()
        lastProxyClients = emptyList()

        _runtimeState.update {
            it.copy(
                status = HotspotStatus.Error(message, code),
                connectedDevices = emptyList(),
                trafficStats = TrafficStats(),
            )
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun triggerWps() {
        wifiDirectManager.requestWpsDiscovery { _, message ->
            _runtimeState.update { it.copy(wpsStatusMessage = message) }
        }
    }

    private fun startIdleWatchdog() {
        idleWatchJob?.cancel()
        idleWatchJob = serviceScope.launch {
            while (isActive) {
                delay(30_000L)
                if (_runtimeState.value.status !is HotspotStatus.Active) break
                val timeoutMinutes = settingsRepository.settings.value.idleTimeout.minutes
                if (timeoutMinutes <= 0) continue
                val idleMillis = System.currentTimeMillis() - proxyServer.lastActivityMillis
                val hasActiveDevice = _runtimeState.value.connectedDevices.isNotEmpty()
                if (!hasActiveDevice && idleMillis >= timeoutMinutes * 60_000L) {
                    failAndStop(
                        "Stopped automatically after $timeoutMinutes minutes of inactivity.",
                        "IDLE_TIMEOUT",
                    )
                    break
                }
            }
        }
    }

    private fun mergeDevices(
        p2pDevices: List<ConnectedDevice>,
        proxyClients: List<ProxyClientInfo>,
    ): List<ConnectedDevice> {
        val result = mutableListOf<ConnectedDevice>()
        val usedIps = mutableSetOf<String>()

        for (p2p in p2pDevices) {
            val matchingProxy = if (p2p.ipAddress != null) {
                proxyClients.firstOrNull { it.ipAddress == p2p.ipAddress }
            } else {
                null
            }
            if (matchingProxy != null) {
                usedIps.add(matchingProxy.ipAddress)
                result.add(
                    p2p.copy(
                        source = DeviceSource.WIFI_DIRECT_AND_PROXY,
                        statusLabel = if (matchingProxy.activeSockets > 0) "Active Traffic" else "Connected",
                    )
                )
            } else {
                result.add(p2p)
            }
        }

        for (client in proxyClients) {
            if (client.ipAddress in usedIps) continue
            result.add(
                ConnectedDevice(
                    id = "proxy_${client.ipAddress}",
                    name = "Client (${client.ipAddress})",
                    ipAddress = client.ipAddress,
                    macAddress = null,
                    statusLabel = if (client.activeSockets > 0) "Active Traffic" else "Idle",
                    source = DeviceSource.PROXY_CLIENT,
                    connectedAtMillis = client.firstSeenMillis,
                )
            )
        }
        return result
    }

    private fun promoteToForeground(notification: Notification): Boolean {
        return try {
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
            true
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalStateException) {
            false
        }
    }

    private fun updateNotification(stats: TrafficStats) {
        val state = _runtimeState.value
        val settings = settingsRepository.settings.value
        val content = if (settings.showSpeedNotification) {
            val proxyText = "${state.proxyHost}:${state.proxyPort}"
            val speedText = "↓ ${FormatUtils.formatSpeed(stats.downloadBytesPerSec)} · ↑ ${FormatUtils.formatSpeed(stats.uploadBytesPerSec)}"
            val totalText = "Total ${FormatUtils.formatBytes(stats.totalBytes)}"
            "$proxyText  |  $speedText ($totalText)"
        } else {
            "Proxy ${state.proxyHost}:${state.proxyPort} · ${state.connectedDevices.size} device(s)"
        }
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(getString(R.string.notif_title_active), content))
    }

    private fun buildNotification(title: String, content: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopIntent = Intent(this, HotspotForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(content)
            .setStyle(NotificationCompat.BigTextStyle().bigText(content))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(contentPending)
            .addAction(0, getString(R.string.notif_action_stop), stopPending)
            .build()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.notif_channel_desc)
                setShowBadge(false)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "$packageName:ProxyWakeLock").apply {
            setReferenceCounted(false)
            acquire(6 * 60 * 60 * 1000L) // Safe 6-hour max cap
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (_: RuntimeException) {
        }
        wakeLock = null
    }

    override fun onDestroy() {
        idleWatchJob?.cancel()
        upstreamJob?.cancel()
        proxyServer.stop()
        wifiDirectManager.release()
        upstreamMonitor.stopMonitoring()
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "mohasin_wifi_share_channel"
        private const val NOTIFICATION_ID = 4102

        const val ACTION_START = "com.example.action.START_HOTSPOT"
        const val ACTION_STOP = "com.example.action.STOP_HOTSPOT"
        const val ACTION_REFRESH = "com.example.action.REFRESH_DEVICES"
        const val ACTION_WPS = "com.example.action.TRIGGER_WPS"

        private val _runtimeState = MutableStateFlow(HotspotRuntimeState())
        val runtimeState: StateFlow<HotspotRuntimeState> = _runtimeState.asStateFlow()

        fun clearError() {
            _runtimeState.update { state ->
                if (state.status is HotspotStatus.Error) {
                    state.copy(status = HotspotStatus.Stopped)
                } else {
                    state
                }
            }
        }

        fun clearWpsMessage() {
            _runtimeState.update { it.copy(wpsStatusMessage = null) }
        }

        fun start(context: Context) {
            val intent = Intent(context, HotspotForegroundService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, HotspotForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        fun refreshDevices(context: Context) {
            val intent = Intent(context, HotspotForegroundService::class.java).apply {
                action = ACTION_REFRESH
            }
            context.startService(intent)
        }

        fun triggerWps(context: Context) {
            val intent = Intent(context, HotspotForegroundService::class.java).apply {
                action = ACTION_WPS
            }
            context.startService(intent)
        }
    }
}
