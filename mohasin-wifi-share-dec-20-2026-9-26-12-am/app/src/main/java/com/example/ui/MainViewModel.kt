package com.example.ui

import android.app.Activity
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.SettingsRepository
import com.example.model.BandwidthOption
import com.example.model.CompatibilityReport
import com.example.model.HotspotRuntimeState
import com.example.model.HotspotSettings
import com.example.model.HotspotStatus
import com.example.model.IdleTimeoutOption
import com.example.model.InstructionPlatform
import com.example.network.BillingManager
import com.example.network.BillingUiState
import com.example.network.NetworkCompatibilityHelper
import com.example.network.UpstreamNetworkMonitor
import com.example.service.HotspotForegroundService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted

data class MainUiState(
    val settings: HotspotSettings,
    val runtime: HotspotRuntimeState,
    val compatibility: CompatibilityReport,
    val selectedPlatform: InstructionPlatform = InstructionPlatform.ANDROID,
    val showPassword: Boolean = false,
    val showQrDialog: Boolean = false,
    val showWpsDialog: Boolean = false,
    val showPrivacyDialog: Boolean = false,
    val statusBannerMessage: String? = null,
    val billingState: BillingUiState = BillingUiState.Idle,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    val settingsRepository = SettingsRepository(appContext)
    private val upstreamMonitor = UpstreamNetworkMonitor(appContext)
    private val billingManager = BillingManager(appContext)

    private val _compatibility = MutableStateFlow(NetworkCompatibilityHelper.buildReport(appContext))
    private val _selectedPlatform = MutableStateFlow(InstructionPlatform.ANDROID)
    private val _showPassword = MutableStateFlow(false)
    private val _showQrDialog = MutableStateFlow(false)
    private val _showWpsDialog = MutableStateFlow(false)
    private val _showPrivacyDialog = MutableStateFlow(false)
    private val _statusBannerMessage = MutableStateFlow<String?>(null)

    private val dialogState = combine(
        _selectedPlatform,
        _showPassword,
        _showQrDialog,
        _showWpsDialog,
        _showPrivacyDialog,
    ) { platform, showPass, showQr, showWps, showPrivacy ->
        DialogFlags(platform, showPass, showQr, showWps, showPrivacy)
    }

    val uiState: StateFlow<MainUiState> = combine(
        settingsRepository.settings,
        HotspotForegroundService.runtimeState,
        upstreamMonitor.upstreamType,
        _compatibility,
        dialogState,
    ) { settings, runtime, liveUpstream, compat, flags ->
        val effectiveRuntime = if (runtime.status is HotspotStatus.Stopped || runtime.status is HotspotStatus.Error) {
            runtime.copy(
                upstreamType = liveUpstream,
                proxyPort = settings.proxyPort,
            )
        } else {
            runtime.copy(upstreamType = liveUpstream)
        }
        MainUiState(
            settings = settings,
            runtime = effectiveRuntime,
            compatibility = compat,
            selectedPlatform = flags.platform,
            showPassword = flags.showPassword,
            showQrDialog = flags.showQr,
            showWpsDialog = flags.showWps,
            showPrivacyDialog = flags.showPrivacy,
            statusBannerMessage = _statusBannerMessage.value,
            billingState = billingManager.uiState.value,
        )
    }.combine(_statusBannerMessage) { state, msg ->
        state.copy(statusBannerMessage = msg)
    }.combine(billingManager.uiState) { state, billing ->
        state.copy(billingState = billing)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MainUiState(
            settings = settingsRepository.settings.value,
            runtime = HotspotForegroundService.runtimeState.value.copy(
                upstreamType = upstreamMonitor.upstreamType.value,
                proxyPort = settingsRepository.settings.value.proxyPort,
            ),
            compatibility = _compatibility.value,
        ),
    )

    private data class DialogFlags(
        val platform: InstructionPlatform,
        val showPassword: Boolean,
        val showQr: Boolean,
        val showWps: Boolean,
        val showPrivacy: Boolean,
    )

    init {
        upstreamMonitor.startMonitoring()
    }

    fun refreshCompatibility() {
        upstreamMonitor.refreshState()
        _compatibility.value = NetworkCompatibilityHelper.buildReport(appContext)
    }

    fun toggleHotspot() {
        refreshCompatibility()
        val currentStatus = HotspotForegroundService.runtimeState.value.status
        if (currentStatus is HotspotStatus.Active || currentStatus is HotspotStatus.Starting) {
            HotspotForegroundService.stop(appContext)
            return
        }
        val report = _compatibility.value
        if (!report.wifiDirectSupported) {
            _statusBannerMessage.value =
                "This device does not support Wi-Fi Direct (P2P) hardware."
            return
        }
        if (!report.wifiEnabled) {
            _statusBannerMessage.value =
                "Please turn on Wi-Fi in system settings before starting the local network."
            return
        }
        if (report.missingPermissions.isNotEmpty()) {
            val names = report.missingPermissions.joinToString(", ") {
                NetworkCompatibilityHelper.friendlyPermissionName(it)
            }
            _statusBannerMessage.value = "Grant $names permission to create the Wi-Fi Direct group."
            return
        }
        _statusBannerMessage.value = null
        HotspotForegroundService.start(appContext)
    }

    fun refreshDevices() {
        if (HotspotForegroundService.runtimeState.value.status is HotspotStatus.Active) {
            HotspotForegroundService.refreshDevices(appContext)
        } else {
            refreshCompatibility()
        }
    }

    fun dismissError() {
        _statusBannerMessage.value = null
        HotspotForegroundService.clearError()
    }

    fun selectPlatform(platform: InstructionPlatform) {
        _selectedPlatform.value = platform
    }

    fun togglePasswordVisibility() {
        _showPassword.value = !_showPassword.value
    }

    fun setQrDialogVisible(visible: Boolean) {
        _showQrDialog.value = visible
    }

    fun setWpsDialogVisible(visible: Boolean) {
        _showWpsDialog.value = visible
        if (!visible) HotspotForegroundService.clearWpsMessage()
    }

    fun triggerWps() {
        HotspotForegroundService.triggerWps(appContext)
    }

    fun setPrivacyDialogVisible(visible: Boolean) {
        _showPrivacyDialog.value = visible
    }

    fun setKeepScreenOn(enabled: Boolean) {
        settingsRepository.updateKeepScreenOn(enabled)
    }

    fun saveNetworkName(name: String): Result<String> = settingsRepository.updateNetworkName(name)
    fun saveNetworkPassword(password: String): Result<String> = settingsRepository.updateNetworkPassword(password)
    fun saveProxyPort(portText: String): Result<Int> {
        val parsed = portText.trim().toIntOrNull()
            ?: return Result.failure(IllegalArgumentException("Enter a valid port number (1024–65535)."))
        return settingsRepository.updateProxyPort(parsed)
    }
    fun saveBandwidth(option: BandwidthOption) = settingsRepository.updateBandwidth(option)
    fun saveIdleTimeout(option: IdleTimeoutOption) = settingsRepository.updateIdleTimeout(option)
    fun savePipMode(enabled: Boolean) = settingsRepository.updatePipMode(enabled)
    fun saveSpeedNotification(enabled: Boolean) = settingsRepository.updateSpeedNotification(enabled)
    fun resetSettings() = settingsRepository.resetDefaults()

    fun copyToClipboard(label: String, text: String) {
        val cm = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    fun queryBilling() {
        billingManager.connectAndQuery()
    }

    fun startPurchase(activity: Activity) {
        billingManager.launchPurchaseFlow(activity)
    }

    override fun onCleared() {
        upstreamMonitor.stopMonitoring()
        billingManager.release()
        super.onCleared()
    }
}
