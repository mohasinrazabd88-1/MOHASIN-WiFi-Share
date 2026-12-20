package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.BandwidthOption
import com.example.model.HotspotSettings
import com.example.model.HotspotStatus
import com.example.model.IdleTimeoutOption
import com.example.ui.components.BrandTopBar
import com.example.ui.theme.MonoValueStyle
import com.example.ui.theme.StatusStartingAmber
import com.example.ui.theme.StatusStartingContainer
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    settings: HotspotSettings,
    status: HotspotStatus,
    onBack: () -> Unit,
    onSaveNetworkName: (String) -> Result<String>,
    onSavePassword: (String) -> Result<String>,
    onSaveProxyPort: (String) -> Result<Int>,
    onSelectBandwidth: (BandwidthOption) -> Unit,
    onSelectIdleTimeout: (IdleTimeoutOption) -> Unit,
    onTogglePipMode: (Boolean) -> Unit,
    onToggleSpeedNotification: (Boolean) -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onResetDefaults: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showNameDialog by remember { mutableStateOf(false) }
    var showPasswordDialog by remember { mutableStateOf(false) }
    var showPortDialog by remember { mutableStateOf(false) }
    var showBandwidthDialog by remember { mutableStateOf(false) }
    var showTimeoutDialog by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }

    val isActive = status is HotspotStatus.Active

    fun showSaved(message: String) {
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    Scaffold(
        topBar = {
            BrandTopBar(
                title = stringResource(R.string.title_settings),
                subtitle = "Saved automatically on this device",
                showBackButton = true,
                onBackClick = onBack,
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
                if (isActive) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = StatusStartingContainer,
                            border = BorderStroke(1.dp, StatusStartingAmber.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "Changes to Network Name, Password, or Port apply the next time you restart the Wi-Fi hotspot. Bandwidth cap takes effect immediately.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }
                }

                // Network Section
                item { SectionHeader("Wi-Fi Direct Network") }
                item {
                    SettingsCard {
                        SettingsActionRow(
                            icon = Icons.Filled.Wifi,
                            title = stringResource(R.string.setting_network_name),
                            value = settings.networkName,
                            valueMonospace = true,
                            onClick = { showNameDialog = true },
                            tag = "setting_network_name_row",
                        )
                        SettingsDivider()
                        SettingsActionRow(
                            icon = Icons.Filled.Key,
                            title = stringResource(R.string.setting_network_password),
                            value = "•".repeat(settings.networkPassword.length.coerceAtMost(12)) + "  (tap to change)",
                            onClick = { showPasswordDialog = true },
                            tag = "setting_network_password_row",
                        )
                        SettingsDivider()
                        SettingsActionRow(
                            icon = Icons.Filled.Router,
                            title = stringResource(R.string.setting_proxy_port),
                            value = "${settings.proxyPort}",
                            valueMonospace = true,
                            onClick = { showPortDialog = true },
                            tag = "setting_proxy_port_row",
                        )
                    }
                }

                // Performance & Behavior Section
                item { SectionHeader("Performance & Limits") }
                item {
                    SettingsCard {
                        SettingsActionRow(
                            icon = Icons.Filled.Speed,
                            title = stringResource(R.string.setting_bandwidth),
                            value = settings.bandwidth.label,
                            onClick = { showBandwidthDialog = true },
                            tag = "setting_bandwidth_row",
                        )
                        SettingsDivider()
                        SettingsActionRow(
                            icon = Icons.Filled.Timer,
                            title = stringResource(R.string.setting_idle_timeout),
                            value = settings.idleTimeout.label,
                            onClick = { showTimeoutDialog = true },
                            tag = "setting_idle_timeout_row",
                        )
                    }
                }

                // Display & Notifications Section
                item { SectionHeader("Display & Notifications") }
                item {
                    SettingsCard {
                        SettingsToggleRow(
                            icon = Icons.Filled.PictureInPictureAlt,
                            title = stringResource(R.string.setting_pip_mode),
                            subtitle = stringResource(R.string.setting_pip_mode_desc),
                            checked = settings.pipModeEnabled,
                            onCheckedChange = {
                                onTogglePipMode(it)
                                showSaved(if (it) "Picture-in-Picture enabled" else "Picture-in-Picture disabled")
                            },
                            tag = "setting_pip_switch",
                        )
                        SettingsDivider()
                        SettingsToggleRow(
                            icon = Icons.Filled.NotificationsActive,
                            title = stringResource(R.string.setting_speed_notif),
                            subtitle = stringResource(R.string.setting_speed_notif_desc),
                            checked = settings.showSpeedNotification,
                            onCheckedChange = {
                                onToggleSpeedNotification(it)
                                showSaved(if (it) "Speed notification enabled" else "Speed notification simplified")
                            },
                            tag = "setting_speed_notif_switch",
                        )
                    }
                }

                // Legal & Reset Section
                item { SectionHeader("About & Privacy") }
                item {
                    SettingsCard {
                        SettingsActionRow(
                            icon = Icons.Filled.PrivacyTip,
                            title = stringResource(R.string.setting_privacy_policy),
                            value = stringResource(R.string.setting_privacy_policy_desc),
                            onClick = onOpenPrivacyPolicy,
                            tag = "setting_privacy_policy_row",
                        )
                        SettingsDivider()
                        SettingsActionRow(
                            icon = Icons.Filled.RestartAlt,
                            title = stringResource(R.string.setting_reset_defaults),
                            value = "Restore default name, password, and proxy settings",
                            onClick = { showResetConfirm = true },
                            tag = "setting_reset_defaults_row",
                        )
                    }
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }

    if (showNameDialog) {
        TextInputDialog(
            title = stringResource(R.string.setting_network_name),
            label = "SSID (DIRECT-MS- prefix auto-applied on Android 10+)",
            initialValue = settings.networkName,
            onSave = { value ->
                onSaveNetworkName(value).onSuccess { saved ->
                    showNameDialog = false
                    showSaved("Saved network name: $saved")
                }
            },
            onDismiss = { showNameDialog = false },
        )
    }

    if (showPasswordDialog) {
        PasswordInputDialog(
            initialValue = settings.networkPassword,
            onSave = { value ->
                onSavePassword(value).onSuccess {
                    showPasswordDialog = false
                    showSaved("Password updated")
                }
            },
            onDismiss = { showPasswordDialog = false },
        )
    }

    if (showPortDialog) {
        TextInputDialog(
            title = stringResource(R.string.setting_proxy_port),
            label = "Local proxy port (1024–65535)",
            initialValue = settings.proxyPort.toString(),
            keyboardType = KeyboardType.Number,
            onSave = { value ->
                onSaveProxyPort(value).onSuccess { saved ->
                    showPortDialog = false
                    showSaved("Proxy port saved: $saved")
                }
            },
            onDismiss = { showPortDialog = false },
        )
    }

    if (showBandwidthDialog) {
        OptionPickerDialog(
            title = stringResource(R.string.setting_bandwidth),
            options = BandwidthOption.entries,
            selected = settings.bandwidth,
            labelOf = { it.label },
            onSelect = {
                onSelectBandwidth(it)
                showBandwidthDialog = false
                showSaved("Bandwidth cap: ${it.label}")
            },
            onDismiss = { showBandwidthDialog = false },
        )
    }

    if (showTimeoutDialog) {
        OptionPickerDialog(
            title = stringResource(R.string.setting_idle_timeout),
            options = IdleTimeoutOption.entries,
            selected = settings.idleTimeout,
            labelOf = { it.label },
            onSelect = {
                onSelectIdleTimeout(it)
                showTimeoutDialog = false
                showSaved("Idle timeout: ${it.label}")
            },
            onDismiss = { showTimeoutDialog = false },
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Reset all settings?") },
            text = { Text("This will restore the default network name, generate a new secure password, and reset proxy options.") },
            confirmButton = {
                Button(
                    onClick = {
                        onResetDefaults()
                        showResetConfirm = false
                        showSaved("Settings reset to defaults")
                    },
                    modifier = Modifier.testTag("confirm_reset_button"),
                ) {
                    Text("Reset")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text(stringResource(R.string.setting_cancel))
                }
            },
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.secondary,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp),
    )
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column { content() }
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
        modifier = Modifier.padding(start = 52.dp),
    )
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    value: String,
    onClick: () -> Unit,
    tag: String,
    valueMonospace: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = if (valueMonospace) {
                    MonoValueStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize)
                } else {
                    MaterialTheme.typography.bodySmall
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onSecondary,
                checkedTrackColor = MaterialTheme.colorScheme.secondary,
            ),
            modifier = Modifier.testTag(tag),
        )
    }
}

@Composable
private fun TextInputDialog(
    title: String,
    label: String,
    initialValue: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    onSave: (String) -> Result<*>,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(initialValue) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        error = null
                    },
                    label = { Text(label) },
                    singleLine = true,
                    isError = error != null,
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_dialog_input"),
                )
                if (error != null) {
                    Text(
                        text = error.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val result = onSave(text)
                    error = result.exceptionOrNull()?.message
                },
                modifier = Modifier.testTag("settings_dialog_save_button"),
            ) {
                Text(stringResource(R.string.setting_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.setting_cancel))
            }
        },
    )
}

@Composable
private fun PasswordInputDialog(
    initialValue: String,
    onSave: (String) -> Result<String>,
    onDismiss: () -> Unit,
) {
    var password by remember { mutableStateOf(initialValue) }
    var visible by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.setting_network_password)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        error = null
                    },
                    label = { Text("WPA2 passphrase (8–63 characters)") },
                    singleLine = true,
                    isError = error != null,
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { visible = !visible }) {
                            Icon(
                                imageVector = if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = stringResource(R.string.cd_toggle_password),
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_password_input"),
                )
                Text(
                    text = "${password.length}/63 characters",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (error != null) {
                    Text(
                        text = error.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val result = onSave(password)
                    error = result.exceptionOrNull()?.message
                },
                modifier = Modifier.testTag("settings_password_save_button"),
            ) {
                Text(stringResource(R.string.setting_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.setting_cancel))
            }
        },
    )
}

@Composable
private fun <T> OptionPickerDialog(
    title: String,
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { option ->
                    val isSelected = option == selected
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelect(option) }
                            .padding(horizontal = 8.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = if (isSelected) Icons.Filled.RadioButtonChecked else Icons.Filled.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (isSelected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = labelOf(option),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        },
        confirmButton = {
            OutlinedButton(onClick = onDismiss) {
                Text(stringResource(R.string.close))
            }
        },
    )
}
