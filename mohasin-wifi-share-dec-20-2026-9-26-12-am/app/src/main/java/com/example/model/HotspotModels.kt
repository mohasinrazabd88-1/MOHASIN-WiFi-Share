package com.example.model

/**
 * Live operational state of the Wi-Fi Direct group and local HTTP/HTTPS proxy.
 */
sealed interface HotspotStatus {
    data object Stopped : HotspotStatus
    data object Starting : HotspotStatus
    data object Active : HotspotStatus
    data object Stopping : HotspotStatus
    data class Error(val message: String, val code: String? = null) : HotspotStatus
}

/**
 * Real upstream internet transport reported by ConnectivityManager.
 */
enum class UpstreamNetworkType(val label: String) {
    MOBILE_DATA("Mobile Data"),
    WIFI("Wi-Fi"),
    ETHERNET("Ethernet"),
    VPN("VPN"),
    OFFLINE("No Internet"),
}

/**
 * Represents a real connected client discovered via WifiP2pGroup or active proxy sockets.
 */
data class ConnectedDevice(
    val id: String,
    val name: String,
    val ipAddress: String?,
    val macAddress: String?,
    val statusLabel: String,
    val source: DeviceSource,
    val connectedAtMillis: Long,
)

enum class DeviceSource {
    WIFI_DIRECT_AND_PROXY,
    WIFI_DIRECT,
    PROXY_CLIENT,
}

/**
 * Live byte counters and calculated throughput from the local proxy server.
 */
data class TrafficStats(
    val bytesReceived: Long = 0L,
    val bytesSent: Long = 0L,
    val downloadBytesPerSec: Long = 0L,
    val uploadBytesPerSec: Long = 0L,
    val activeConnections: Int = 0,
    val sessionStartedAtMillis: Long? = null,
) {
    val totalBytes: Long get() = bytesReceived + bytesSent
}

/**
 * Bandwidth throttling options enforced inside LocalProxyServer.
 */
enum class BandwidthOption(val label: String, val bytesPerSecond: Long) {
    UNLIMITED("Unlimited", 0L),
    KB_512("512 KB/s", 512L * 1024L),
    MB_1("1 MB/s", 1L * 1024L * 1024L),
    MB_2("2 MB/s", 2L * 1024L * 1024L),
    MB_5("5 MB/s", 5L * 1024L * 1024L),
    MB_10("10 MB/s", 10L * 1024L * 1024L),
}

/**
 * Automatic idle shutdown options when no device or proxy activity is present.
 */
enum class IdleTimeoutOption(val label: String, val minutes: Int) {
    NEVER("Never", 0),
    MIN_5("5 minutes", 5),
    MIN_15("15 minutes", 15),
    MIN_30("30 minutes", 30),
    MIN_60("60 minutes", 60),
}

/**
 * Persisted user preferences stored locally in SharedPreferences.
 */
data class HotspotSettings(
    val networkName: String,
    val networkPassword: String,
    val proxyPort: Int = DEFAULT_PROXY_PORT,
    val bandwidth: BandwidthOption = BandwidthOption.UNLIMITED,
    val idleTimeout: IdleTimeoutOption = IdleTimeoutOption.MIN_30,
    val pipModeEnabled: Boolean = true,
    val showSpeedNotification: Boolean = true,
    val keepScreenOn: Boolean = false,
) {
    companion object {
        const val DEFAULT_NETWORK_PREFIX = "DIRECT-MS-"
        const val DEFAULT_PROXY_PORT = 8282
        const val MIN_PASSWORD_LENGTH = 8
        const val MAX_PASSWORD_LENGTH = 63
    }
}

/**
 * Hardware, OS version, and runtime permission snapshot for pre-flight checks.
 */
data class CompatibilityReport(
    val wifiDirectSupported: Boolean,
    val wifiEnabled: Boolean,
    val customGroupConfigSupported: Boolean,
    val wpsSupported: Boolean,
    val missingPermissions: List<String>,
    val androidVersionLabel: String,
) {
    val canStart: Boolean
        get() = wifiDirectSupported && wifiEnabled && missingPermissions.isEmpty()
}

/**
 * Instruction tab platforms.
 */
enum class InstructionPlatform(val label: String) {
    ANDROID("Android"),
    WINDOWS("Windows"),
    MAC("Mac"),
    OTHER("Other"),
}

/**
 * Combined real-time state emitted by HotspotForegroundService.
 */
data class HotspotRuntimeState(
    val status: HotspotStatus = HotspotStatus.Stopped,
    val activeNetworkName: String = "",
    val activePassword: String = "",
    val proxyHost: String = "",
    val proxyPort: Int = HotspotSettings.DEFAULT_PROXY_PORT,
    val upstreamType: UpstreamNetworkType = UpstreamNetworkType.OFFLINE,
    val connectedDevices: List<ConnectedDevice> = emptyList(),
    val trafficStats: TrafficStats = TrafficStats(),
    val wpsStatusMessage: String? = null,
)
