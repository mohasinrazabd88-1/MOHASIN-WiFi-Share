package com.example.ui.screens

import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Shortcut
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.network.BillingManager
import com.example.network.BillingUiState
import com.example.ui.components.BrandTopBar
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.StatusActiveContainer
import com.example.ui.theme.StatusActiveGreen
import com.example.ui.theme.StatusStartingAmber
import com.example.ui.theme.StatusStartingContainer

private data class ProFeatureItem(
    val icon: ImageVector,
    val title: String,
    val description: String,
)

private val proFeatures = listOf(
    ProFeatureItem(
        icon = Icons.Filled.Block,
        title = "Remove Ads",
        description = "Clean, distraction-free dashboard with zero banners or interstitials.",
    ),
    ProFeatureItem(
        icon = Icons.Filled.WorkspacePremium,
        title = "Pro Features",
        description = "Priority proxy worker tuning and full customization for advanced sharing.",
    ),
    ProFeatureItem(
        icon = Icons.Filled.BarChart,
        title = "Usage Statistics",
        description = "Detailed per-session data breakdowns and historical transfer totals.",
    ),
    ProFeatureItem(
        icon = Icons.Filled.Shortcut,
        title = "Start / Stop Shortcuts",
        description = "Quick launcher and notification shortcuts to toggle sharing in one tap.",
    ),
    ProFeatureItem(
        icon = Icons.Filled.Timer,
        title = "Session Tethering Limit",
        description = "Set custom time or data caps to protect your mobile data allowance.",
    ),
)

@Composable
fun UpgradeScreen(
    billingState: BillingUiState,
    onBack: () -> Unit,
    onQueryBilling: () -> Unit,
    onPurchaseClick: (Activity) -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity

    LaunchedEffect(Unit) {
        if (billingState is BillingUiState.Idle) {
            onQueryBilling()
        }
    }

    Scaffold(
        topBar = {
            BrandTopBar(
                title = stringResource(R.string.title_upgrade),
                subtitle = "Google Play Billing · One-Time Purchase",
                showBackButton = true,
                onBackClick = onBack,
            )
        },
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
                // Visual Hero Banner with generated artwork
                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(176.dp)
                                .clip(MaterialTheme.shapes.large),
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_upgrade_banner_1797733537436),
                                contentDescription = "Mohasin WiFi Share Pro banner illustration",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = NavyPrimary,
                                ) {
                                    Text(
                                        text = stringResource(R.string.upgrade_badge),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = stringResource(R.string.upgrade_headline),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = NavyPrimary,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.upgrade_subhead),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                                    modifier = Modifier.widthIn(max = 220.dp),
                                )
                            }
                        }
                    }
                }

                // Feature list card
                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "Included in Full Version",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            proFeatures.forEachIndexed { index, feature ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        modifier = Modifier.size(38.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = feature.icon,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = feature.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = feature.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                if (index < proFeatures.lastIndex) {
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                                        modifier = Modifier.padding(start = 50.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // Real Google Play Billing status & Buy button
                item {
                    BillingActionCard(
                        billingState = billingState,
                        onBuyClick = {
                            if (activity != null) onPurchaseClick(activity) else onQueryBilling()
                        },
                        onCheckClick = onQueryBilling,
                    )
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
private fun BillingActionCard(
    billingState: BillingUiState,
    onBuyClick: () -> Unit,
    onCheckClick: () -> Unit,
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (billingState) {
                is BillingUiState.Purchased -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = StatusActiveContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = StatusActiveGreen,
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Full Version Active${billingState.orderId?.let { " · Order $it" } ?: ""}",
                                style = MaterialTheme.typography.titleSmall,
                                color = StatusActiveGreen,
                            )
                        }
                    }
                }

                is BillingUiState.Unavailable -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = StatusStartingContainer,
                        border = BorderStroke(1.dp, StatusStartingAmber.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = null,
                                tint = StatusStartingAmber,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = billingState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                is BillingUiState.Ready -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "One-time payment",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = billingState.formattedPrice,
                            style = MaterialTheme.typography.headlineMedium,
                            color = NavyPrimary,
                        )
                    }
                }

                is BillingUiState.Connecting, is BillingUiState.Idle -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Checking Google Play Billing status…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (billingState !is BillingUiState.Purchased) {
                Button(
                    onClick = onBuyClick,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NavyPrimary,
                        contentColor = Color.White,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("upgrade_buy_button"),
                ) {
                    Text(
                        text = when (billingState) {
                            is BillingUiState.Ready -> "Buy Full Version · ${billingState.formattedPrice}"
                            else -> stringResource(R.string.upgrade_buy_button)
                        },
                        style = MaterialTheme.typography.titleMedium,
                    )
                }

                OutlinedButton(
                    onClick = onCheckClick,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("upgrade_restore_button"),
                ) {
                    Text(stringResource(R.string.upgrade_restore_button))
                }

                Text(
                    text = "Product ID: ${BillingManager.PRO_PRODUCT_ID}. Purchases are processed strictly through Google Play Billing when configured in Play Console.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
