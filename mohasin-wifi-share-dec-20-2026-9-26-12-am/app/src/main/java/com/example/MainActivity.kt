package com.example

import android.app.PictureInPictureParams
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.model.HotspotStatus
import com.example.network.LocalProxyServer
import com.example.network.NetworkCompatibilityHelper
import com.example.ui.MainViewModel
import com.example.ui.components.PrivacyPolicyDialog
import com.example.ui.components.QrCodeDialog
import com.example.ui.components.WpsDialog
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.UpgradeScreen
import com.example.ui.theme.MohasinWiFiShareTheme

private const val ROUTE_DASHBOARD = "dashboard"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_UPGRADE = "upgrade"

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            MohasinWiFiShareTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val navController = rememberNavController()

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions(),
                ) {
                    viewModel.refreshCompatibility()
                }

                // Sync Keep Screen On window flag with user checkbox
                LaunchedEffect(uiState.settings.keepScreenOn) {
                    if (uiState.settings.keepScreenOn) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ROUTE_DASHBOARD,
                ) {
                    composable(ROUTE_DASHBOARD) {
                        DashboardScreen(
                            uiState = uiState,
                            onToggleHotspot = {
                                val missing = NetworkCompatibilityHelper.missingWifiDirectPermissions(this@MainActivity)
                                if (missing.isNotEmpty() && uiState.runtime.status !is HotspotStatus.Active) {
                                    permissionLauncher.launch(NetworkCompatibilityHelper.requiredRuntimePermissions())
                                } else {
                                    viewModel.toggleHotspot()
                                }
                            },
                            onRequestPermissions = {
                                permissionLauncher.launch(NetworkCompatibilityHelper.requiredRuntimePermissions())
                            },
                            onOpenSettings = { navController.navigate(ROUTE_SETTINGS) },
                            onOpenUpgrade = { navController.navigate(ROUTE_UPGRADE) },
                            onOpenQr = { viewModel.setQrDialogVisible(true) },
                            onOpenWps = { viewModel.setWpsDialogVisible(true) },
                            onKeepScreenOnChanged = viewModel::setKeepScreenOn,
                            onTogglePasswordVisibility = viewModel::togglePasswordVisibility,
                            onCopy = viewModel::copyToClipboard,
                            onRefreshDevices = viewModel::refreshDevices,
                            onSelectPlatform = viewModel::selectPlatform,
                            onDismissError = viewModel::dismissError,
                        )
                    }

                    composable(ROUTE_SETTINGS) {
                        SettingsScreen(
                            settings = uiState.settings,
                            status = uiState.runtime.status,
                            onBack = { navController.popBackStack() },
                            onSaveNetworkName = viewModel::saveNetworkName,
                            onSavePassword = viewModel::saveNetworkPassword,
                            onSaveProxyPort = viewModel::saveProxyPort,
                            onSelectBandwidth = viewModel::saveBandwidth,
                            onSelectIdleTimeout = viewModel::saveIdleTimeout,
                            onTogglePipMode = viewModel::savePipMode,
                            onToggleSpeedNotification = viewModel::saveSpeedNotification,
                            onOpenPrivacyPolicy = { viewModel.setPrivacyDialogVisible(true) },
                            onResetDefaults = viewModel::resetSettings,
                        )
                    }

                    composable(ROUTE_UPGRADE) {
                        UpgradeScreen(
                            billingState = uiState.billingState,
                            onBack = { navController.popBackStack() },
                            onQueryBilling = viewModel::queryBilling,
                            onPurchaseClick = viewModel::startPurchase,
                        )
                    }
                }

                // Shared modal dialogs
                if (uiState.showQrDialog) {
                    val activeSsid = uiState.runtime.activeNetworkName.ifBlank { uiState.settings.networkName }
                    val activePass = uiState.runtime.activePassword.ifBlank { uiState.settings.networkPassword }
                    val activeHost = uiState.runtime.proxyHost.ifBlank { LocalProxyServer.DEFAULT_GO_IP }
                    QrCodeDialog(
                        networkName = activeSsid,
                        password = activePass,
                        proxyHost = activeHost,
                        proxyPort = uiState.runtime.proxyPort,
                        onCopyProxy = {
                            viewModel.copyToClipboard("Proxy Address", "$activeHost:${uiState.runtime.proxyPort}")
                        },
                        onDismiss = { viewModel.setQrDialogVisible(false) },
                    )
                }

                if (uiState.showWpsDialog) {
                    WpsDialog(
                        wpsSupported = uiState.compatibility.wpsSupported,
                        androidVersionLabel = uiState.compatibility.androidVersionLabel,
                        wpsStatusMessage = uiState.runtime.wpsStatusMessage,
                        isHotspotActive = uiState.runtime.status is HotspotStatus.Active,
                        onStartWps = viewModel::triggerWps,
                        onDismiss = { viewModel.setWpsDialogVisible(false) },
                    )
                }

                if (uiState.showPrivacyDialog) {
                    PrivacyPolicyDialog(
                        onDismiss = { viewModel.setPrivacyDialogVisible(false) },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshCompatibility()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val state = viewModel.uiState.value
        val canEnterPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            state.settings.pipModeEnabled &&
            state.runtime.status is HotspotStatus.Active
        if (canEnterPip) {
            try {
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build()
                enterPictureInPictureMode(params)
            } catch (_: IllegalStateException) {
            }
        }
    }
}
