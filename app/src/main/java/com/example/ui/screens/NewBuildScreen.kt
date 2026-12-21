package com.example.ui.screens

import androidx.compose.material3.Checkbox
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.FormatUtils
import com.example.data.remote.GitHubRepo
import com.example.ui.components.MessageBanner
import com.example.ui.components.MohasinCard
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.MohasinTheme
import com.example.ui.viewmodel.NewBuildViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewBuildScreen(
    viewModel: NewBuildViewModel,
    preselectProjectId: Long?,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onBuildStarted: (projectId: Long, buildId: Long) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.refreshTokenState()
        viewModel.preselectProject(preselectProjectId)
    }

    val zipPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.onZipSelected(uri)
        }
    }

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
                        modifier = Modifier.testTag("new_build_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                title = {
                    Text(
                        text = stringResource(R.string.new_build_title),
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
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (!state.tokenConnected) {
                    MohasinCard(
                        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "প্রথমে GitHub টোকেন সংযুক্ত করুন",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "রিপোজিটরি তালিকা দেখা ও ZIP পুশ করার জন্য সেটিংসে গিয়ে আপনার GitHub Personal Access Token দিন।",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = onOpenSettings,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Key,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("সেটিংস খুলুন")
                            }
                        }
                    }
                }

                // Step 1: Select or Create GitHub Repository
                MohasinCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        StepHeaderBadge(
                            stepNumber = "১",
                            title = "রিপোজিটরি বাছাই করুন",
                            subtitle = "ZIP আপলোডের আগে একটি রিপোজিটরি সিলেক্ট বা নতুন তৈরি করুন",
                            isDone = state.selectedRepo != null
                        )

                        // Selected Repo summary chip
                        state.selectedRepo?.let { repo ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = MohasinTheme.extended.successContainer,
                                border = BorderStroke(
                                    1.dp,
                                    MohasinTheme.extended.success.copy(alpha = 0.35f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = MohasinTheme.extended.success
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "নির্বাচিত রিপোজিটরি",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MohasinTheme.extended.success
                                        )
                                        Text(
                                            text = repo.fullName,
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontFamily = JetBrainsMono
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)
                                    ) {
                                        Text(
                                            text = if (repo.isPrivate) "Private" else "Public",
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { viewModel.toggleCreateRepo(!state.showCreateRepo) },
                                enabled = state.tokenConnected,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("toggle_create_repo_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CreateNewFolder,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(if (state.showCreateRepo) "তালিকা দেখুন" else "নতুন রিপো তৈরি")
                            }
                            IconButton(
                                onClick = { viewModel.loadRepos() },
                                enabled = state.tokenConnected && !state.isLoadingRepos,
                                modifier = Modifier.testTag("refresh_repos_button")
                            ) {
                                if (state.isLoadingRepos) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = stringResource(R.string.cd_refresh)
                                    )
                                }
                            }
                        }

                        state.repoError?.let {
                            MessageBanner(text = it, isError = true)
                        }

                        if (state.showCreateRepo) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedTextField(
                                        value = state.newRepoName,
                                        onValueChange = viewModel::updateNewRepoName,
                                        label = { Text("নতুন রিপোজিটরির নাম") },
                                        placeholder = { Text("my-android-app") },
                                        singleLine = true,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("new_repo_name_input"),
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "প্রাইভেট রিপোজিটরি (সুপারিশকৃত)",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        Switch(
                                            checked = state.newRepoPrivate,
                                            onCheckedChange = viewModel::updateNewRepoPrivate
                                        )
                                    }
                                    Button(
                                        onClick = viewModel::createNewRepo,
                                        enabled = !state.isCreatingRepo,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("create_repo_confirm_button"),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        if (state.isCreatingRepo) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp,
                                                color = MaterialTheme.colorScheme.onPrimary
                                            )
                                            Spacer(Modifier.width(8.dp))
                                        }
                                        Text("রিপো তৈরি করুন")
                                    }
                                }
                            }
                        } else if (state.tokenConnected) {
                            OutlinedTextField(
                                value = state.repoSearch,
                                onValueChange = viewModel::updateRepoSearch,
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Search,
                                        contentDescription = null
                                    )
                                },
                                placeholder = { Text("রিপোজিটরি খুঁজুন…") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )

                            if (state.isLoadingRepos) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 20.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                                }
                            } else if (state.filteredRepos.isEmpty()) {
                                Text(
                                    text = "কোনো রিপোজিটরি পাওয়া যায়নি। উপরের বাটন দিয়ে নতুন তৈরি করুন।",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 8.dp)
                                )
                            } else {
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 220.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(state.filteredRepos, key = { it.id }) { repo ->
                                        RepoChoiceRow(
                                            repo = repo,
                                            selected = state.selectedRepo?.id == repo.id,
                                            onClick = { viewModel.selectRepo(repo) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Step 2: Pick & Validate Project ZIP
                MohasinCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        StepHeaderBadge(
                            stepNumber = "২",
                            title = "Android প্রজেক্ট ZIP দিন",
                            subtitle = "অ্যাপ নিজেই এক্সট্র্যাক্ট ও Gradle স্ট্রাকচার যাচাই করবে",
                            isDone = state.zipResult?.isValid == true
                        )

                        OutlinedButton(
                            onClick = {
                                zipPicker.launch(
                                    arrayOf(
                                        "application/zip",
                                        "application/x-zip-compressed",
                                        "application/octet-stream"
                                    )
                                )
                            },
                            enabled = !state.isExtractingZip,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("pick_zip_button"),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(
                                1.5.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                            )
                        ) {
                            if (state.isExtractingZip) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.2.dp
                                )
                                Spacer(Modifier.width(10.dp))
                                Text("ZIP যাচাই হচ্ছে…")
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.UploadFile,
                                    contentDescription = null
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (state.zipDisplayName.isNotBlank()) {
                                        state.zipDisplayName
                                    } else {
                                        "প্রজেক্টের ZIP সিলেক্ট করুন"
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        state.zipResult?.let { zip ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.FolderZip,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = "${zip.files.size} টি ফাইল · ${FormatUtils.formatBytes(zip.totalBytes)}",
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                    }
                                    if (zip.rootPrefixStripped.isNotBlank()) {
                                        Text(
                                            text = "রুট ফোল্ডার স্বয়ংক্রিয়ভাবে পরিষ্কার করা হয়েছে: ${zip.rootPrefixStripped}/",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    ValidationCheckItem("settings.gradle / .kts", zip.hasSettingsGradle)
                                    ValidationCheckItem("app/build.gradle / .kts", zip.hasAppBuildGradle)
                                    ValidationCheckItem(
                                        label = if (zip.hasGradleWrapper) {
                                            "gradlew উপস্থিত"
                                        } else {
                                            "gradlew নেই (Actions নিজে যোগ করবে)"
                                        },
                                        passed = true
                                    )
                                }
                            }
                        }

                        if (state.zipResult?.isValid == true) {
                            OutlinedTextField(
                                value = state.customProjectName,
                                onValueChange = viewModel::updateCustomProjectName,
                                label = { Text("প্রজেক্টের নাম") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }
                    }
                }

                state.errorMessage?.let {
                    MessageBanner(text = it, isError = true)
                }

                // Build type selection (বিল্ডের আগে বাছাই)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "কী কী বিল্ড করবেন?",
                            style = MaterialTheme.typography.titleSmall
                        )
                        BuildTypeRow(
                            title = "Debug APK",
                            subtitle = "টেস্টের জন্য, সবচেয়ে দ্রুত",
                            checked = state.buildDebug,
                            onChange = viewModel::setBuildDebug
                        )
                        BuildTypeRow(
                            title = "Release APK",
                            subtitle = "সাইন করা, সরাসরি ইনস্টলের জন্য",
                            checked = state.buildRelease,
                            onChange = viewModel::setBuildRelease
                        )
                        BuildTypeRow(
                            title = "Play Store Bundle (AAB)",
                            subtitle = "Google Play-তে আপলোডের জন্য",
                            checked = state.buildAab,
                            onChange = viewModel::setBuildAab
                        )
                    }
                }

                // Auto keystore info strip
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                ) {
                    Text(
                        text = "✓ প্রতিটি প্রজেক্টের জন্য আলাদা কীস্টোর নিজে থেকে তৈরি হয়ে GitHub Secrets-এ বসবে এবং আপনার বাছাই করা ধরনগুলো বিল্ড হবে।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                // Primary CTA
                Button(
                    onClick = { viewModel.startBuild(onBuildStarted) },
                    enabled = state.tokenConnected &&
                        state.selectedRepo != null &&
                        state.zipResult?.isValid == true &&
                        (state.buildDebug || state.buildRelease || state.buildAab) &&
                        !state.isStartingBuild,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("start_build_button"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    if (state.isStartingBuild) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.4.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("শুরু হচ্ছে…")
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.RocketLaunch,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "গিটহাবে পুশ ও বিল্ড শুরু করুন",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun StepHeaderBadge(
    stepNumber: String,
    title: String,
    subtitle: String,
    isDone: Boolean
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = if (isDone) MohasinTheme.extended.success else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(32.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (isDone) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    Text(
                        text = stepNumber,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun RepoChoiceRow(
    repo: GitHubRepo,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (repo.isPrivate) Icons.Outlined.Lock else Icons.Outlined.Public,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = repo.fullName,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${if (repo.isPrivate) "Private" else "Public"} · ${repo.defaultBranch}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "নির্বাচিত",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun ValidationCheckItem(label: String, passed: Boolean) {
    val ext = MohasinTheme.extended
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = if (passed) Icons.Rounded.CheckCircle else Icons.Rounded.Close,
            contentDescription = null,
            tint = if (passed) ext.success else MaterialTheme.colorScheme.error,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = if (passed) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error
        )
    }
}


@androidx.compose.runtime.Composable
private fun BuildTypeRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = onChange)
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
