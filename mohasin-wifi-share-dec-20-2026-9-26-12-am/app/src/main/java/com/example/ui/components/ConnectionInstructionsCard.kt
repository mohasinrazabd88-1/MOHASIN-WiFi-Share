package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.LaptopMac
import androidx.compose.material.icons.filled.LaptopWindows
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.InstructionPlatform
import com.example.ui.theme.MonoValueStyle

/**
 * Tabbed Connection Instructions card showing live SSID, proxy IP, and port for each platform.
 */
@Composable
fun ConnectionInstructionsCard(
    selectedPlatform: InstructionPlatform,
    networkName: String,
    proxyHost: String,
    proxyPort: Int,
    onSelectPlatform: (InstructionPlatform) -> Unit,
    onCopyProxy: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val displayHost = proxyHost.ifBlank { "192.168.49.1" }
    val proxySummary = "$displayHost:$proxyPort"

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Devices,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.label_connection_instructions),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                InstructionPlatform.entries.forEach { platform ->
                    val selected = platform == selectedPlatform
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectPlatform(platform) },
                        label = {
                            Text(
                                text = platform.label,
                                maxLines = 1,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = platformIcon(platform),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier.testTag("instruction_tab_${platform.name.lowercase()}"),
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Manual Proxy Endpoint",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "Host $displayHost  ·  Port $proxyPort",
                            style = MonoValueStyle,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    IconButton(
                        onClick = { onCopyProxy(proxySummary) },
                        modifier = Modifier.testTag("instructions_copy_proxy_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = stringResource(R.string.cd_copy_proxy),
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            AnimatedContent(
                targetState = selectedPlatform,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "instruction_steps",
            ) { platform ->
                val steps = buildSteps(platform, networkName, displayHost, proxyPort)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    steps.forEachIndexed { index, step ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.size(26.dp),
                            ) {
                                androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "${index + 1}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = step,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (index < steps.lastIndex) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                modifier = Modifier.padding(start = 38.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun platformIcon(platform: InstructionPlatform): ImageVector = when (platform) {
    InstructionPlatform.ANDROID -> Icons.Filled.PhoneAndroid
    InstructionPlatform.WINDOWS -> Icons.Filled.LaptopWindows
    InstructionPlatform.MAC -> Icons.Filled.LaptopMac
    InstructionPlatform.OTHER -> Icons.Filled.Devices
}

private fun buildSteps(
    platform: InstructionPlatform,
    networkName: String,
    host: String,
    port: Int,
): List<String> = when (platform) {
    InstructionPlatform.ANDROID -> listOf(
        "Open Wi-Fi settings on the second phone and connect to \"$networkName\" using the password (or scan the QR code).",
        "Tap the gear icon next to \"$networkName\", choose Edit / Modify network, and expand Advanced options.",
        "Set Proxy to Manual, enter Hostname \"$host\" and Port \"$port\", then tap Save.",
    )
    InstructionPlatform.WINDOWS -> listOf(
        "Connect your Windows PC to the Wi-Fi network \"$networkName\" using the password above.",
        "Open Settings → Network & internet → Proxy, then turn on \"Use a proxy server\" under Manual proxy setup.",
        "Enter Address \"$host\" and Port \"$port\", click Save, and start browsing.",
    )
    InstructionPlatform.MAC -> listOf(
        "Connect your Mac to the Wi-Fi network \"$networkName\" from the menu bar.",
        "Go to System Settings → Network → Wi-Fi → Details… → Proxies.",
        "Enable both Web Proxy (HTTP) and Secure Web Proxy (HTTPS), enter Server \"$host\" and Port \"$port\", then click OK.",
    )
    InstructionPlatform.OTHER -> listOf(
        "Join \"$networkName\" with the WPA2 password from this screen (iOS, Linux, smart TVs, or consoles).",
        "Open the device's Wi-Fi network configuration and switch HTTP Proxy from Off to Manual.",
        "Enter Server \"$host\" and Port \"$port\". Authentication is not required on this local proxy.",
    )
}
