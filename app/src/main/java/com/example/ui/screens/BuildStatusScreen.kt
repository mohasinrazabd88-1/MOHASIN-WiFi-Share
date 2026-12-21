package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import android.content.ClipData
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.FormatUtils
import com.example.data.local.BuildStatus
import com.example.ui.components.BuildStepRow
import com.example.ui.components.MessageBanner
import com.example.ui.components.MohasinCard
import com.example.ui.components.StatusPill
import com.example.ui.components.StepVisualState
import com.example.ui.components.rememberReducedMotion
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.MohasinTheme
import com.example.ui.theme.TerminalBackground
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalErrorText
import com.example.ui.theme.TerminalText
import com.example.ui.viewmodel.BuildStatusViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BuildStatusScreen(
    viewModel: BuildStatusViewModel,
    onBack: () -> Unit,
    onOpenResult: (projectId: Long, buildId: Long) -> Unit,
    onOpenFileEditor: (projectId: Long) -> Unit,
    onRepushZip: (projectId: Long) -> Unit,
    onOpenSettings: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val reducedMotion = rememberReducedMotion()
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()

    val build = state.build
    val project = state.project
    val status = runCatching { BuildStatus.valueOf(build?.status ?: BuildStatus.IDLE.name) }
        .getOrDefault(BuildStatus.IDLE)
    val isFailed = status == BuildStatus.FAILED
    val isSuccess = status == BuildStatus.SUCCESS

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
                        modifier = Modifier.testTag("build_status_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                title = {
                    Text(
                        text = stringResource(R.string.build_status_title),
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                actions = {
                    IconButton(
                        onClick = viewModel::refreshStatus,
                        modifier = Modifier.testTag("build_status_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.cd_refresh)
                        )
                    }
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
                // Project Header Card
                MohasinCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = project?.name ?: "প্রজেক্ট লোড হচ্ছে…",
                                    style = MaterialTheme.typography.titleLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = project?.repoFullName.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = JetBrainsMono
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            StatusPill(statusName = status.name)
                        }

                        if (build != null && build.stepMessage.isNotBlank()) {
                            Text(
                                text = build.stepMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isFailed) {
                                    MaterialTheme.colorScheme.error
                                } else if (isSuccess) {
                                    MohasinTheme.extended.success
                                } else {
                                    MaterialTheme.colorScheme.primary
                                }
                            )
                        }

                        if (build != null && (!build.commitSha.isNullOrBlank() || build.runId != null)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                build.commitSha?.take(7)?.let { shortSha ->
                                    Text(
                                        text = "কমিট: $shortSha",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMono
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                build.runId?.let { rid ->
                                    Text(
                                        text = "রান: #$rid",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMono
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                state.errorMessage?.let { MessageBanner(text = it, isError = true) }
                state.infoMessage?.let { MessageBanner(text = it, isError = false) }

                // Step-by-step live build card
                MohasinCard {
                    Column {
                        Text(
                            text = "বিল্ডের ধাপসমূহ",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                        val stepIndex = build?.stepIndex ?: 0

                        fun stepState(idx: Int): StepVisualState = when {
                            isSuccess -> StepVisualState.DONE
                            isFailed && idx == stepIndex -> StepVisualState.FAILED
                            isFailed && idx < stepIndex -> StepVisualState.DONE
                            isFailed -> StepVisualState.PENDING
                            idx < stepIndex -> StepVisualState.DONE
                            idx == stepIndex && status != BuildStatus.IDLE -> StepVisualState.RUNNING
                            else -> StepVisualState.PENDING
                        }

                        BuildStepRow(
                            title = "ZIP এক্সট্র্যাক্ট ও যাচাই",
                            subtitle = "settings.gradle ও app/build.gradle নিশ্চিত",
                            state = if (stepIndex >= 1) StepVisualState.DONE else stepState(0),
                            reducedMotion = reducedMotion
                        )
                        BuildStepRow(
                            title = "গিটহাবে ফাইল পুশ",
                            subtitle = if (status == BuildStatus.PUSHING && state.pushTotal > 0) {
                                "${state.pushDone}/${state.pushTotal} · ${state.pushCurrentFile}"
                            } else {
                                "রিপোজিটরিতে সোর্স কোড কমিট"
                            },
                            state = stepState(1),
                            reducedMotion = reducedMotion
                        )
                        if (status == BuildStatus.PUSHING && state.pushTotal > 0) {
                            LinearProgressIndicator(
                                progress = {
                                    (state.pushDone.toFloat() / state.pushTotal.toFloat()).coerceIn(0f, 1f)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 44.dp, bottom = 6.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                        }
                        BuildStepRow(
                            title = "কীস্টোর তৈরি ও GitHub Secrets",
                            subtitle = "স্বতন্ত্র RSA কীস্টোর এনক্রিপ্ট করে সংরক্ষণ",
                            state = stepState(2),
                            reducedMotion = reducedMotion
                        )
                        BuildStepRow(
                            title = "GitHub Actions ওয়ার্কফ্লো যোগ",
                            subtitle = ".github/workflows/mohasin-build.yml",
                            state = stepState(3),
                            reducedMotion = reducedMotion
                        )
                        BuildStepRow(
                            title = "বিল্ড রান ও লাইভ মনিটর",
                            subtitle = "Debug APK, Release APK ও AAB কম্পাইল",
                            state = stepState(4),
                            reducedMotion = reducedMotion
                        )
                        BuildStepRow(
                            title = "আউটপুট সংগ্রহ",
                            subtitle = "ডাউনলোডের জন্য আর্টিফ্যাক্ট প্রস্তুত",
                            state = stepState(5),
                            reducedMotion = reducedMotion
                        )
                    }
                }

                // Live GitHub Actions job steps when available
                val jobSteps = state.jobs.flatMap { it.steps }
                if (jobSteps.isNotEmpty() && !isFailed) {
                    MohasinCard {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "GitHub Actions লাইভ ধাপ",
                                style = MaterialTheme.typography.titleSmall
                            )
                            jobSteps.forEach { step ->
                                val st = when {
                                    step.status == "completed" && step.conclusion == "success" ->
                                        StepVisualState.DONE
                                    step.status == "completed" && step.conclusion == "failure" ->
                                        StepVisualState.FAILED
                                    step.status == "in_progress" -> StepVisualState.RUNNING
                                    else -> StepVisualState.PENDING
                                }
                                BuildStepRow(
                                    title = step.name,
                                    subtitle = "",
                                    state = st,
                                    reducedMotion = reducedMotion
                                )
                            }
                        }
                    }
                }

                // Success CTA to Result & Downloads
                if (isSuccess && project != null && build != null) {
                    Button(
                        onClick = { onOpenResult(project.id, build.id) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .testTag("open_downloads_button"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MohasinTheme.extended.success,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "APK, AAB ও কীস্টোর ডাউনলোড করুন",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Start Workflow CTA when build is IDLE
                if (status == BuildStatus.IDLE && project != null) {
                    Button(
                        onClick = viewModel::retryBuild,
                        enabled = !state.isPipelineRunning,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("start_workflow_button"),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Replay,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "ওয়ার্কফ্লো শুরু করুন",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Failure Log Box + Exact 3 Buttons specified in the plan (+ Re-push ZIP)
                if (isFailed) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = TerminalBackground,
                        border = BorderStroke(1.dp, TerminalBorder)
                    ) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(TerminalBorder.copy(alpha = 0.4f))
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "বিল্ড লগ (ত্রুটি)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TerminalErrorText
                                )
                                IconButton(
                                    onClick = {
                                        val logToCopy = build?.logText.orEmpty()
                                        scope.launch {
                                            clipboard.setClipEntry(
                                                ClipEntry(ClipData.newPlainText("build_log", logToCopy))
                                            )
                                        }
                                    },
                                    modifier = Modifier.testTag("copy_log_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ContentCopy,
                                        contentDescription = stringResource(R.string.cd_copy),
                                        tint = TerminalText,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 140.dp, max = 280.dp)
                                    .verticalScroll(rememberScrollState())
                                    .horizontalScroll(rememberScrollState())
                                    .padding(12.dp)
                            ) {
                                Text(
                                    text = build?.logText.orEmpty().ifBlank { "লগ পাওয়া যায়নি।" },
                                    fontFamily = JetBrainsMono,
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp,
                                    color = TerminalText
                                )
                            }
                        }
                    }

                    // Three recovery buttons exactly matching the plan
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = viewModel::retryBuild,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("retry_build_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Replay,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text("আবার বিল্ড", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { project?.let { onOpenFileEditor(it.id) } },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("replace_file_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.EditNote,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text("ফাইল বদলান", maxLines = 1)
                        }
                    }

                    Button(
                        onClick = {
                            if (state.geminiConfigured) {
                                viewModel.analyzeWithGemini()
                            } else {
                                onOpenSettings()
                            }
                        },
                        enabled = !state.isAnalyzingWithGemini,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("gemini_fix_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    ) {
                        if (state.isAnalyzingWithGemini) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.2.dp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Gemini লগ বিশ্লেষণ করছে…")
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (state.geminiConfigured) {
                                    "Gemini দিয়ে ঠিক করুন"
                                } else {
                                    "Gemini API কী যোগ করুন (সেটিংস)"
                                },
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = { project?.let { onRepushZip(it.id) } },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("repush_zip_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FolderZip,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("আবার ZIP পুশ করুন")
                    }
                }

                // Local Build History
                if (state.buildHistory.size > 1) {
                    MohasinCard {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "বিল্ড হিস্টরি",
                                style = MaterialTheme.typography.titleMedium
                            )
                            state.buildHistory.forEachIndexed { idx, historyItem ->
                                if (idx > 0) {
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outlineVariant
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (historyItem.status == BuildStatus.SUCCESS.name && project != null) {
                                                onOpenResult(project.id, historyItem.id)
                                            } else {
                                                viewModel.selectHistoryBuild(historyItem.id)
                                            }
                                        }
                                        .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (historyItem.runId != null) {
                                                "বিল্ড #${historyItem.runId}"
                                            } else {
                                                "বিল্ড #${historyItem.id}"
                                            },
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        Text(
                                            text = FormatUtils.formatRelativeTime(historyItem.startedAt),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    StatusPill(statusName = historyItem.status)
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // Gemini Proposed Fix Approval Dialog
    state.geminiProposal?.let { proposal ->
        AlertDialog(
            onDismissRequest = viewModel::dismissGeminiProposal,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text("Gemini সমাধান প্রস্তুত")
                }
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "ফাইল: ${proposal.filePath}",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMono
                        ),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "কারণ: ${proposal.errorCauseBn}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "সমাধান: ${proposal.summaryBn}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = TerminalBackground,
                        border = BorderStroke(1.dp, TerminalBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .horizontalScroll(rememberScrollState())
                                .padding(10.dp)
                        ) {
                            Text(
                                text = proposal.fixedContent.take(3500),
                                fontFamily = JetBrainsMono,
                                fontSize = 10.5.sp,
                                lineHeight = 15.sp,
                                color = TerminalText
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = viewModel::approveAndApplyGeminiFix,
                    enabled = !state.isApplyingGeminiFix,
                    modifier = Modifier.testTag("approve_gemini_fix_button")
                ) {
                    if (state.isApplyingGeminiFix) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(6.dp))
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text("Approve ও বিল্ড")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissGeminiProposal) {
                    Text("বাতিল")
                }
            }
        )
    }
}
