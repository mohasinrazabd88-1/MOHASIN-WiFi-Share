package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DevicesOther
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ConnectedDevice
import com.example.model.HotspotStatus
import com.example.model.InstructionPlatform
import com.example.model.UpstreamNetworkType
import com.example.network.LocalProxyServer
import com.example.network.NetworkCompatibilityHelper
import com.example.ui.MainUiState
import com.example.ui.components.BrandTopBar
import com.example.ui.components.ConnectionInstructionsCard
import com.example.ui.components.FormatUtils
import com.example.ui.theme.MonoValueStyle
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.StatusActiveContainer
import com.example.ui.theme.StatusActiveGreen
import com.example.ui.theme.StatusErrorContainer
import com.example.ui.theme.StatusErrorRed
import com.example.ui.theme.StatusIdleContainer
import com.example.ui.theme.StatusIdleGray
import com.example.ui.theme.StatusStartingAmber
import com.example.ui.theme.StatusStartingContainer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun DashboardScreen(
    uiState: MainUiState,
    onToggleHotspot: () -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenUpgrade: () -> Unit,
    onOpenQr: () -> Unit,
    onOpenWps: () -> Unit,
    onKeepScreenOnChanged: (Boolean) -> Unit,
    onTogglePasswordVisibility: () -> Unit,
    onCopy: (String, String) -> Unit,
    onRefreshDevices: () -> Unit,
    onSelectPlatform: (InstructionPlatform) -> Unit,
    onDismissError: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val isActive = uiState.runtime.status is HotspotStatus.Active
    val isStarting = uiState.runtime.status is HotspotStatus.Starting
    val isStopping = uiState.runtime.status is HotspotStatus.Stopping
    val displaySsid = uiState.runtime.activeNetworkName.ifBlank { uiState.settings.networkName }
    val displayPassword = uiState.runtime.activePassword.ifBlank { uiState.settings.networkPassword }
    val displayHost = uiState.runtime.proxyHost.ifBlank { LocalProxyServer.DEFAULT_GO_IP }
    val displayPort = uiState.runtime.proxyPort

    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(isActive) {
        while (isActive) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }

    fun copyWithToast(label: String, value: String) {
        onCopy(label, value)
        scope.launch {
            snackbarHostState.showSnackbar("$label copied")
        }
    }

    Scaffold(
        topBar = {
            BrandTopBar(
                title = stringResource(R.string.title_dashboard),
                subtitle = when (uiState.runtime.status) {
                    is HotspotStatus.Active -> "Active · $displayHost:$displayPort"
                    is HotspotStatus.Starting -> stringResource(R.string.status_starting)
                    is HotspotStatus.Stopping -> stringResource(R.string.status_stopping)
                    is HotspotStatus.Error -> stringResource(R.string.status_error)
                    is HotspotStatus.Stopped -> "Local Wi-Fi Direct & Proxy"
                },
                actions = {
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("dashboard_settings_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = stringResource(R.string.cd_settings),
                            tint = Color.White,
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Error / diagnostic banner (real errors only)
                val errorMessage = (uiState.runtime.status as? HotspotStatus.Error)?.message
                    ?: uiState.statusBannerMessage
                item {
                    AnimatedVisibility(visible = !errorMessage.isNullOrBlank()) {
                        ErrorDiagnosticCard(
                            message = errorMessage.orEmpty(),
                            showGrantButton = uiState.compatibility.missingPermissions.isNotEmpty(),
                            onGrantPermissions = onRequestPermissions,
                            onDismiss = onDismissError,
                        )
                    }
                }

                // 1. Live Hotspot Status & Start / Stop Hero Card
                item {
                    HotspotHeroCard(
                        status = uiState.runtime.status,
                        upstreamType = uiState.runtime.upstreamType,
                        trafficStats = uiState.runtime.trafficStats,
                        nowMillis = nowMillis,
                        bandwidthLabel = uiState.settings.bandwidth.label,
                        onToggle = onToggleHotspot,
                        isBusy = isStarting || isStopping,
                    )
                }

                // Compatibility strip when permissions or Wi-Fi radio need attention
                if (!uiState.compatibility.canStart && uiState.runtime.status is HotspotStatus.Stopped) {
                    item {
                        CompatibilityNoticeCard(
                            wifiDirectSupported = uiState.compatibility.wifiDirectSupported,
                            wifiEnabled = uiState.compatibility.wifiEnabled,
                            missingPermissions = uiState.compatibility.missingPermissions.map {
                                NetworkCompatibilityHelper.friendlyPermissionName(it)
                            },
                            androidVersionLabel = uiState.compatibility.androidVersionLabel,
                            onGrantPermissions = onRequestPermissions,
                        )
                    }
                }

                // 2. Network Credentials Card (Network Name, Password, Proxy IP & Port)
                item {
                    NetworkCredentialsCard(
                        networkName = displaySsid,
                        password = displayPassword,
                        proxyHost = displayHost,
                        proxyPort = displayPort,
                        showPassword = uiState.showPassword,
                        isActive = isActive,
                        onTogglePasswordVisibility = onTogglePasswordVisibility,
                        onCopySsid = { copyWithToast("Network Name", displaySsid) },
                        onCopyPassword = { copyWithToast("Password", displayPassword) },
                        onCopyProxy = { copyWithToast("Proxy Address", "$displayHost:$displayPort") },
                    )
                }

                // 3. Quick Controls: QR Code, WPS Push, Keep Screen On
                item {
                    QuickControlsRow(
                        wpsSupported = uiState.compatibility.wpsSupported,
                        onOpenQr = onOpenQr,
                        onOpenWps = onOpenWps,
                    )
                }

                item {
                    KeepScreenOnCard(
                        checked = uiState.settings.keepScreenOn,
                        onCheckedChange = onKeepScreenOnChanged,
                    )
                }

                // 4. Connected Devices Section (Real clients only)
                item {
                    ConnectedDevicesCard(
                        devices = uiState.runtime.connectedDevices,
                        isActive = isActive,
                        onRefresh = onRefreshDevices,
                    )
                }

                // 5. Connection Instructions Section
                item {
                    ConnectionInstructionsCard(
                        selectedPlatform = uiState.selectedPlatform,
                        networkName = displaySsid,
                        proxyHost = displayHost,
                        proxyPort = displayPort,
                        onSelectPlatform = onSelectPlatform,
                        onCopyProxy = { copyWithToast("Proxy Address", it) },
                    )
                }

                // 6. Upgrade to Full Version Banner Card
                item {
                    UpgradePromoCard(onClick = onOpenUpgrade)
                }

                item { Spacer(modifier = Modifier.height(12.dp)) }
            }
        }
    }
}

@Composable
private fun HotspotHeroCard(
    status: HotspotStatus,
    upstreamType: UpstreamNetworkType,
    trafficStats: com.example.model.TrafficStats,
    nowMillis: Long,
    bandwidthLabel: String,
    isBusy: Boolean,
    onToggle: () -> Unit,
) {
    val isActive = status is HotspotStatus.Active
    val badgeBg by animateColorAsState(
        targetValue = when (status) {
            is HotspotStatus.Active -> StatusActiveContainer
            is HotspotStatus.Starting, is HotspotStatus.Stopping -> StatusStartingContainer
            is HotspotStatus.Error -> StatusErrorContainer
            is HotspotStatus.Stopped -> StatusIdleContainer
        },
        label = "status_bg",
    )
    val badgeFg by animateColorAsState(
        targetValue = when (status) {
            is HotspotStatus.Active -> StatusActiveGreen
            is HotspotStatus.Starting, is HotspotStatus.Stopping -> StatusStartingAmber
            is HotspotStatus.Error -> StatusErrorRed
            is HotspotStatus.Stopped -> StatusIdleGray
        },
        label = "status_fg",
    )
    val statusText = when (status) {
        is HotspotStatus.Active -> stringResource(R.string.status_active)
        is HotspotStatus.Starting -> stringResource(R.string.status_starting)
        is HotspotStatus.Stopping -> stringResource(R.string.status_stopping)
        is HotspotStatus.Error -> stringResource(R.string.status_error)
        is HotspotStatus.Stopped -> stringResource(R.string.status_stopped)
    }

    val pulseTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isActive) 1.35f else 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulse_scale",
    )

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = if (isActive) StatusActiveGreen.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = badgeBg,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .scale(if (isActive) pulseScale else 1f)
                                .clip(CircleShape)
                                .background(badgeFg),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelLarge,
                            color = badgeFg,
                            modifier = Modifier.testTag("hotspot_status_label"),
                        )
                    }
                }

                // Live upstream source pill
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = when (upstreamType) {
                                UpstreamNetworkType.MOBILE_DATA -> Icons.Filled.SignalCellularAlt
                                UpstreamNetworkType.WIFI -> Icons.Filled.Wifi
                                UpstreamNetworkType.OFFLINE -> Icons.Filled.WifiOff
                                else -> Icons.Filled.CellTower
                            },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = upstreamType.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Primary Start / Stop Wi-Fi Hotspot button
            Button(
                onClick = onToggle,
                enabled = !isBusy,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isActive) StatusErrorRed else NavyPrimary,
                    contentColor = Color.White,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("toggle_hotspot_button"),
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = Color.White,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (status is HotspotStatus.Starting) {
                            stringResource(R.string.status_starting)
                        } else {
                            stringResource(R.string.status_stopping)
                        },
                        style = MaterialTheme.typography.titleMedium,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.PowerSettingsNew,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (isActive) {
                            stringResource(R.string.action_stop_hotspot)
                        } else {
                            stringResource(R.string.action_start_hotspot)
                        },
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }

            // Real live telemetry row while proxy is active
            AnimatedVisibility(visible = isActive) {
                Column {
                    Spacer(modifier = Modifier.height(14.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            TelemetryMetric(
                                label = "Download",
                                value = FormatUtils.formatSpeed(trafficStats.downloadBytesPerSec),
                            )
                            TelemetryMetric(
                                label = "Upload",
                                value = FormatUtils.formatSpeed(trafficStats.uploadBytesPerSec),
                            )
                            TelemetryMetric(
                                label = "Total",
                                value = FormatUtils.formatBytes(trafficStats.totalBytes),
                            )
                            TelemetryMetric(
                                label = "Uptime",
                                value = FormatUtils.formatDuration(trafficStats.sessionStartedAtMillis, nowMillis),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Bandwidth cap: $bandwidthLabel · Active proxy sockets: ${trafficStats.activeConnections}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun TelemetryMetric(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MonoValueStyle.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ErrorDiagnosticCard(
    message: String,
    showGrantButton: Boolean,
    onGrantPermissions: () -> Unit,
    onDismiss: () -> Unit,
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = StatusErrorContainer),
        border = BorderStroke(1.dp, StatusErrorRed.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    imageVector = Icons.Filled.ErrorOutline,
                    contentDescription = null,
                    tint = StatusErrorRed,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = StatusErrorRed,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                if (showGrantButton) {
                    TextButton(onClick = onGrantPermissions) {
                        Text(stringResource(R.string.permission_grant_button))
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("dismiss_error_button"),
                ) {
                    Text(stringResource(R.string.error_dismiss))
                }
            }
        }
    }
}

@Composable
private fun CompatibilityNoticeCard(
    wifiDirectSupported: Boolean,
    wifiEnabled: Boolean,
    missingPermissions: List<String>,
    androidVersionLabel: String,
    onGrantPermissions: () -> Unit,
) {
    val notes = buildList {
        if (!wifiDirectSupported) add("Wi-Fi Direct hardware feature not reported")
        if (!wifiEnabled) add("Turn on Wi-Fi radio before starting")
        if (missingPermissions.isNotEmpty()) add("Needs: ${missingPermissions.joinToString(", ")}")
    }
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = StatusStartingContainer),
        border = BorderStroke(1.dp, StatusStartingAmber.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Pre-flight check · $androidVersionLabel",
                    style = MaterialTheme.typography.labelLarge,
                    color = StatusStartingAmber,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = notes.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            if (missingPermissions.isNotEmpty()) {
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                    onClick = onGrantPermissions,
                    modifier = Modifier.testTag("compat_grant_permissions_button"),
                ) {
                    Text("Allow")
                }
            }
        }
    }
}

@Composable
private fun NetworkCredentialsCard(
    networkName: String,
    password: String,
    proxyHost: String,
    proxyPort: Int,
    showPassword: Boolean,
    isActive: Boolean,
    onTogglePasswordVisibility: () -> Unit,
    onCopySsid: () -> Unit,
    onCopyPassword: () -> Unit,
    onCopyProxy: () -> Unit,
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            CredentialRow(
                icon = Icons.Filled.Wifi,
                label = stringResource(R.string.label_network_name),
                value = networkName,
                onCopy = onCopySsid,
                copyCd = stringResource(R.string.cd_copy_ssid),
                copyTag = "copy_ssid_button",
            )
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
                modifier = Modifier.padding(vertical = 8.dp),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Filled.Key,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.label_network_password),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = if (showPassword) password else "•".repeat(password.length.coerceAtMost(14)),
                        style = MonoValueStyle,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = onTogglePasswordVisibility,
                    modifier = Modifier.testTag("toggle_password_visibility_button"),
                ) {
                    Icon(
                        imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = stringResource(R.string.cd_toggle_password),
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(
                    onClick = onCopyPassword,
                    modifier = Modifier.testTag("copy_password_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = stringResource(R.string.cd_copy_password),
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
                modifier = Modifier.padding(vertical = 8.dp),
            )
            CredentialRow(
                icon = Icons.Filled.Router,
                label = if (isActive) {
                    "Live Proxy Server (IP : Port)"
                } else {
                    "Proxy Server (configured port)"
                },
                value = "$proxyHost:$proxyPort",
                onCopy = onCopyProxy,
                copyCd = stringResource(R.string.cd_copy_proxy),
                copyTag = "copy_proxy_button",
                valueColor = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun CredentialRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    onCopy: () -> Unit,
    copyCd: String,
    copyTag: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MonoValueStyle,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(
            onClick = onCopy,
            modifier = Modifier.testTag(copyTag),
        ) {
            Icon(
                imageVector = Icons.Filled.ContentCopy,
                contentDescription = copyCd,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun QuickControlsRow(
    wpsSupported: Boolean,
    onOpenQr: () -> Unit,
    onOpenWps: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        QuickActionCard(
            icon = Icons.Filled.QrCode2,
            title = stringResource(R.string.label_qr_code),
            subtitle = "Scan to join",
            onClick = onOpenQr,
            tag = "qr_code_button",
            modifier = Modifier.weight(1f),
        )
        QuickActionCard(
            icon = Icons.Filled.Router,
            title = stringResource(R.string.label_wps),
            subtitle = if (wpsSupported) "Legacy PBC" else "Info / Android 10+",
            onClick = onOpenWps,
            tag = "wps_button",
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun QuickActionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .testTag(tag),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.size(42.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun KeepScreenOnCard(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable { onCheckedChange(!checked) }
            .testTag("keep_screen_on_row"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = CheckboxDefaults.colors(
                    checkedColor = MaterialTheme.colorScheme.secondary,
                ),
                modifier = Modifier.testTag("keep_screen_on_checkbox"),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.label_keep_screen_on),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.label_keep_screen_on_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ConnectedDevicesCard(
    devices: List<ConnectedDevice>,
    isActive: Boolean,
    onRefresh: () -> Unit,
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Filled.DevicesOther,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.label_connected_devices),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (devices.isNotEmpty()) StatusActiveContainer else MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Text(
                        text = "${devices.size}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (devices.isNotEmpty()) StatusActiveGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(horizontal = 9.dp, vertical = 3.dp)
                            .testTag("connected_device_count"),
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.testTag("refresh_devices_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = stringResource(R.string.cd_refresh_devices),
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (devices.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DevicesOther,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier.size(28.dp),
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (isActive) {
                                stringResource(R.string.empty_devices_title)
                            } else {
                                "Start hotspot to monitor real client connections"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.empty_devices_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    devices.forEach { device ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(StatusActiveGreen),
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = device.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    val detail = buildString {
                                        if (!device.ipAddress.isNullOrBlank()) append("IP: ${device.ipAddress}")
                                        if (!device.macAddress.isNullOrBlank()) {
                                            if (isNotEmpty()) append(" · ")
                                            append(device.macAddress)
                                        }
                                        if (isEmpty()) append("Joined via Wi-Fi Direct")
                                    }
                                    Text(
                                        text = detail,
                                        style = MonoValueStyle.copy(
                                            fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                            fontWeight = FontWeight.Normal,
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = StatusActiveContainer,
                                ) {
                                    Text(
                                        text = device.statusLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StatusActiveGreen,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UpgradePromoCard(onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .testTag("upgrade_banner_button"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = NavyPrimary),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color.White.copy(alpha = 0.14f),
                modifier = Modifier.size(44.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.WorkspacePremium,
                        contentDescription = null,
                        tint = com.example.ui.theme.ProGoldTint,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.label_upgrade_full),
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                )
                Text(
                    text = stringResource(R.string.label_upgrade_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.8f),
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = stringResource(R.string.cd_upgrade),
                tint = Color.White,
            )
        }
    }
}
