package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.components.MessageBanner
import com.example.ui.components.MohasinCard
import com.example.ui.components.MohasinLogoBadge
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.MohasinTheme
import com.example.ui.viewmodel.SettingsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    onOpenKeystoreGenerator: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showGithubToken by remember { mutableStateOf(false) }
    var showGeminiKey by remember { mutableStateOf(false) }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                title = {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.titleLarge
                    )
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // GitHub Token card
                MohasinCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Code,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "GitHub Personal Access Token",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "রিপোজিটরি তৈরি, ফাইল পুশ ও Actions বিল্ডের জন্য একবার দিন।",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        OutlinedTextField(
                            value = state.githubTokenInput,
                            onValueChange = viewModel::updateGithubTokenInput,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("github_token_input"),
                            label = { Text("ghp_... অথবা github_pat_...") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = JetBrainsMono
                            ),
                            visualTransformation = if (showGithubToken) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            trailingIcon = {
                                IconButton(onClick = { showGithubToken = !showGithubToken }) {
                                    Icon(
                                        imageVector = if (showGithubToken) {
                                            Icons.Outlined.VisibilityOff
                                        } else {
                                            Icons.Outlined.Visibility
                                        },
                                        contentDescription = stringResource(R.string.cd_visibility_toggle)
                                    )
                                }
                            },
                            shape = RoundedCornerShape(14.dp)
                        )

                        Text(
                            text = "প্রয়োজনীয় পারমিশন: repo (পূর্ণ), workflow। ফোনে এনক্রিপ্টেড অবস্থায় সংরক্ষিত থাকে।",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (state.tokenError != null) {
                            MessageBanner(text = state.tokenError.orEmpty(), isError = true)
                        } else if (state.tokenStatusMessage != null) {
                            MessageBanner(text = state.tokenStatusMessage.orEmpty(), isError = false)
                        } else if (state.hasSavedToken && state.verifiedUsername.isNotBlank()) {
                            MessageBanner(
                                text = "সংযুক্ত অ্যাকাউন্ট: @${state.verifiedUsername}",
                                isError = false
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = viewModel::saveAndVerifyGithubToken,
                                enabled = !state.isVerifyingToken,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("save_github_token_button"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                if (state.isVerifyingToken) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(Modifier.width(8.dp))
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.VerifiedUser,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                }
                                Text("সেভ ও যাচাই")
                            }
                            if (state.hasSavedToken) {
                                OutlinedButton(
                                    onClick = viewModel::clearGithubToken,
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Text("মুছুন")
                                }
                            }
                        }
                    }
                }

                // Gemini API Key card
                MohasinCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Gemini API কী (ঐচ্ছিক)",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "বিল্ড ফেল হলে লগ পড়ে স্বয়ংক্রিয় সমাধান দিতে ব্যবহৃত হয়।",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        OutlinedTextField(
                            value = state.geminiKeyInput,
                            onValueChange = viewModel::updateGeminiKeyInput,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("gemini_key_input"),
                            label = { Text("Gemini API Key") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = JetBrainsMono
                            ),
                            visualTransformation = if (showGeminiKey) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            trailingIcon = {
                                IconButton(onClick = { showGeminiKey = !showGeminiKey }) {
                                    Icon(
                                        imageVector = if (showGeminiKey) {
                                            Icons.Outlined.VisibilityOff
                                        } else {
                                            Icons.Outlined.Visibility
                                        },
                                        contentDescription = stringResource(R.string.cd_visibility_toggle)
                                    )
                                }
                            },
                            shape = RoundedCornerShape(14.dp)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("gemini-2.5-flash", "gemini-2.5-pro").forEach { model ->
                                FilterChip(
                                    selected = state.geminiModel == model,
                                    onClick = { viewModel.updateGeminiModel(model) },
                                    label = {
                                        Text(
                                            text = if (model.contains("pro")) "2.5 Pro" else "2.5 Flash",
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                )
                            }
                        }

                        state.geminiStatusMessage?.let { msg ->
                            MessageBanner(
                                text = msg,
                                isError = !state.hasSavedGeminiKey && msg.contains("খালি")
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = viewModel::saveGeminiKey,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("save_gemini_key_button"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("কী সেভ করুন")
                            }
                            if (state.hasSavedGeminiKey) {
                                OutlinedButton(
                                    onClick = viewModel::clearGeminiKey,
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Text("মুছুন")
                                }
                            }
                        }
                    }
                }

                // Default repo visibility
                MohasinCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text(
                                    text = "নতুন রিপোজিটরি প্রাইভেট রাখুন",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "নিরাপত্তার জন্য প্রাইভেট রাখা সুপারিশ করা হয়।",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = state.defaultRepoPrivate,
                            onCheckedChange = viewModel::updateDefaultRepoPrivate,
                            modifier = Modifier.testTag("default_private_switch")
                        )
                    }
                }

                // Keystore generator shortcut
                MohasinCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Key,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "কীস্টোর জেনারেটর",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "GitHub Secrets ও অ্যাপ সাইন করার জন্য নতুন keystore.jks ও Base64 তৈরি করুন।",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = onOpenKeystoreGenerator,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_open_keystore_gen_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Key,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("কীস্টোর তৈরি করুন")
                        }
                    }
                }

                // Local storage / security note
                MohasinCard {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Security,
                            contentDescription = null,
                            tint = MohasinTheme.extended.success
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "১০০% লোকাল ও এনক্রিপ্টেড",
                                style = MaterialTheme.typography.titleSmall,
                                color = MohasinTheme.extended.success
                            )
                            Text(
                                text = "কোনো Firebase বা তৃতীয় পক্ষের সার্ভার নেই। আপনার GitHub টোকেন, Gemini API কী এবং প্রতিটি প্রজেক্টের কীস্টোর কেবল আপনার ফোনে EncryptedSharedPreferences ও Room ডাটাবেসে সেভ থাকে।",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // About Mohasin Developer
                MohasinCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        MohasinLogoBadge(size = 48.dp)
                        Column {
                            Text(
                                text = "MOHASIN BUILDER",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "MOHASIN DEVELOPER · সংস্করণ 1.0",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
