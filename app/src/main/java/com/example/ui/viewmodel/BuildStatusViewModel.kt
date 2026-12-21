package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.core.KeystoreGenerator
import com.example.core.PendingBuildCache
import com.example.core.WorkflowTemplates
import com.example.data.local.BuildEntity
import com.example.data.local.BuildStatus
import com.example.data.local.ProjectEntity
import com.example.data.local.StoredKeystore
import com.example.data.remote.GeminiFixProposal
import com.example.data.remote.WorkflowJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BuildStatusUiState(
    val project: ProjectEntity? = null,
    val build: BuildEntity? = null,
    val buildHistory: List<BuildEntity> = emptyList(),
    val jobs: List<WorkflowJob> = emptyList(),
    val isPipelineRunning: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null,
    val pushCurrentFile: String = "",
    val pushDone: Int = 0,
    val pushTotal: Int = 0,
    val isAnalyzingWithGemini: Boolean = false,
    val geminiProposal: GeminiFixProposal? = null,
    val isApplyingGeminiFix: Boolean = false,
    val downloadInProgressKey: String? = null,
    val keystoreInfo: StoredKeystore? = null,
    val geminiConfigured: Boolean = false
)

class BuildStatusViewModel(
    private val container: AppContainer,
    private val projectId: Long,
    private val initialBuildId: Long
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        BuildStatusUiState(
            geminiConfigured = container.securePreferences.getGeminiApiKey().isNotBlank(),
            keystoreInfo = container.securePreferences.getProjectKeystore(projectId)
        )
    )
    val uiState: StateFlow<BuildStatusUiState> = _uiState.asStateFlow()

    private var activeBuildId: Long = initialBuildId
    private var monitorJob: Job? = null
    private var pipelineStartedForId: Long = -1L

    init {
        observeData()
    }

    private fun observeData() {
        viewModelScope.launch {
            container.projectRepository.observeProject(projectId).collect { project ->
                _uiState.update {
                    it.copy(
                        project = project,
                        keystoreInfo = container.securePreferences.getProjectKeystore(projectId),
                        geminiConfigured = container.securePreferences.getGeminiApiKey().isNotBlank()
                    )
                }
            }
        }
        viewModelScope.launch {
            container.projectRepository.observeBuildsForProject(projectId).collect { builds ->
                _uiState.update { it.copy(buildHistory = builds) }
                val target = if (activeBuildId > 0L) {
                    builds.firstOrNull { it.id == activeBuildId } ?: builds.firstOrNull()
                } else {
                    builds.firstOrNull()
                }
                if (target != null) {
                    activeBuildId = target.id
                    _uiState.update { it.copy(build = target) }
                    maybeStartOrResume(target)
                }
            }
        }
    }

    private fun maybeStartOrResume(build: BuildEntity) {
        if (pipelineStartedForId == build.id) return
        val pendingZip = PendingBuildCache.consume(build.id)
        if (pendingZip != null) {
            pipelineStartedForId = build.id
            monitorJob?.cancel()
            monitorJob = viewModelScope.launch {
                runFullPipeline(build.id, pendingZip)
            }
            return
        }

        if (PendingBuildCache.consumeNeedsDispatch(build.id)) {
            pipelineStartedForId = build.id
            monitorJob?.cancel()
            monitorJob = viewModelScope.launch {
                val project = container.projectRepository.getProject(projectId) ?: return@launch
                dispatchAndPollExistingBuild(project, build.id)
            }
            return
        }

        // If build is actively running on GitHub Actions, resume live polling
        val resumable = build.status == BuildStatus.BUILDING.name ||
            build.status == BuildStatus.COLLECTING_ARTIFACTS.name
        if (resumable && build.runId != null) {
            pipelineStartedForId = build.id
            monitorJob?.cancel()
            monitorJob = viewModelScope.launch {
                val project = container.projectRepository.getProject(projectId) ?: return@launch
                pollRunUntilDone(project, build.id, build.runId)
            }
            return
        }

        // অ্যাপ বন্ধ/কিল হওয়ায় মাঝপথে আটকে থাকা বিল্ড: চিরকাল "বিল্ড হচ্ছে" না দেখিয়ে ফেল দেখাবে
        val interruptedStatuses = setOf(
            BuildStatus.EXTRACTING.name,
            BuildStatus.PUSHING.name,
            BuildStatus.SETTING_SECRETS.name,
            BuildStatus.ADDING_WORKFLOW.name,
            BuildStatus.BUILDING.name
        )
        val ageMs = System.currentTimeMillis() - build.startedAt
        if (build.status in interruptedStatuses && ageMs > 120_000L) {
            pipelineStartedForId = build.id
            viewModelScope.launch {
                failBuild(
                    build.id,
                    "অ্যাপ বন্ধ হয়ে যাওয়ায় বিল্ড মাঝপথে থেমে গেছে। 'আবার বিল্ড' চাপুন অথবা ZIP আবার পুশ করুন।"
                )
            }
        }
    }

    private suspend fun dispatchAndPollExistingBuild(project: ProjectEntity, buildId: Long) {
        _uiState.update { it.copy(isPipelineRunning = true, errorMessage = null, infoMessage = null) }
        try {
            // পুরোনো রিপোতেও নতুন ওয়ার্কফ্লো (বিল্ড অপশনসহ) নিশ্চিত করা
            container.gitHubClient.putWorkflowFile(project.repoOwner, project.repoName, project.defaultBranch).getOrThrow()
            delay(2_500L)
            val prevIds = container.gitHubClient
                .listWorkflowRuns(project.repoOwner, project.repoName)
                .getOrDefault(emptyList())
                .map { it.id }
                .toSet()

            container.gitHubClient.dispatchBuildWorkflow(
                owner = project.repoOwner,
                repo = project.repoName,
                branch = project.defaultBranch,
                inputs = buildInputs()
            ).getOrThrow()

            val runId = waitForNewRunId(project, prevIds)
            if (runId == null) {
                failBuild(buildId, "নতুন বিল্ড রান খুঁজে পাওয়া যায়নি।")
                return
            }
            updateBuildRecord(buildId) {
                it.copy(
                    runId = runId,
                    stepMessage = "বিল্ড চলছে… (#$runId)"
                )
            }
            container.projectRepository.getProject(projectId)?.let { latest ->
                container.projectRepository.updateProject(
                    latest.copy(lastRunId = runId, updatedAt = System.currentTimeMillis())
                )
            }
            pollRunUntilDone(project, buildId, runId)
        } catch (e: Exception) {
            failBuild(buildId, e.message ?: "বিল্ড শুরু করতে ব্যর্থ।")
        } finally {
            _uiState.update { it.copy(isPipelineRunning = false) }
        }
    }

    fun enqueueRebuild(onReady: (Long) -> Unit) {
        val project = _uiState.value.project ?: return
        val currentBuild = _uiState.value.build
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val newBuildId = container.projectRepository.saveBuild(
                BuildEntity(
                    projectId = project.id,
                    commitSha = currentBuild?.commitSha ?: project.lastCommitSha,
                    status = BuildStatus.BUILDING.name,
                    stepIndex = 4,
                    stepMessage = "পুনরায় বিল্ড শুরু হচ্ছে…",
                    startedAt = now
                )
            )
            container.projectRepository.updateProject(
                project.copy(
                    lastStatus = BuildStatus.BUILDING.name,
                    lastBuildId = newBuildId,
                    updatedAt = now
                )
            )
            PendingBuildCache.markNeedsDispatch(newBuildId)
            onReady(newBuildId)
        }
    }

    private suspend fun runFullPipeline(
        buildId: Long,
        zip: com.example.core.ZipValidationResult
    ) {
        _uiState.update { it.copy(isPipelineRunning = true, errorMessage = null, infoMessage = null) }
        val project = container.projectRepository.getProject(projectId)
        if (project == null) {
            _uiState.update { it.copy(isPipelineRunning = false, errorMessage = "প্রজেক্ট পাওয়া যায়নি।") }
            return
        }

        try {
            // Step 2: Push all extracted files to GitHub atomically
            updateStatus(buildId, BuildStatus.PUSHING, 1, "গিটহাবে ফাইল পুশ করা হচ্ছে…")
            val commitSha = container.gitHubClient.pushProjectFiles(
                owner = project.repoOwner,
                repo = project.repoName,
                branch = project.defaultBranch,
                files = zip.files,
                commitMessage = "Upload Android project via Mohasin Builder (${zip.files.size} files)"
            ) { pushed, total, currentFile ->
                _uiState.update {
                    it.copy(
                        pushDone = pushed,
                        pushTotal = total,
                        pushCurrentFile = currentFile
                    )
                }
            }.getOrThrow()

            updateBuildRecord(buildId) { it.copy(commitSha = commitSha) }
            container.projectRepository.updateProject(
                project.copy(lastCommitSha = commitSha, updatedAt = System.currentTimeMillis())
            )

            // Step 3: Auto-generate unique Keystore (once per project) & push GitHub Secrets
            updateStatus(
                buildId,
                BuildStatus.SETTING_SECRETS,
                2,
                "কীস্টোর তৈরি ও GitHub Secrets সেট হচ্ছে…"
            )
            var keystore = container.securePreferences.getProjectKeystore(projectId)
            if (keystore == null) {
                keystore = KeystoreGenerator.generate(
                    appLabel = project.name,
                    alias = project.keystoreAlias.ifBlank { "mohasin_release" }
                )
                container.securePreferences.saveProjectKeystore(projectId, keystore)
                _uiState.update { it.copy(keystoreInfo = keystore) }
            }
            container.gitHubClient.uploadKeystoreSecrets(
                owner = project.repoOwner,
                repo = project.repoName,
                keystore = keystore
            ).getOrThrow()

            container.projectRepository.getProject(projectId)?.let { latest ->
                container.projectRepository.updateProject(
                    latest.copy(
                        keystoreGenerated = true,
                        keystoreAlias = keystore.keyAlias,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }

            // Step 4: Add GitHub Actions workflow file
            updateStatus(
                buildId,
                BuildStatus.ADDING_WORKFLOW,
                3,
                "GitHub Actions ওয়ার্কফ্লো যোগ করা হচ্ছে…"
            )
            container.gitHubClient.putWorkflowFile(
                owner = project.repoOwner,
                repo = project.repoName,
                branch = project.defaultBranch
            ).getOrThrow()

            // Brief delay so GitHub indexes the workflow before dispatch
            delay(2_500L)

            // Step 5: Dispatch workflow & monitor live status
            updateStatus(buildId, BuildStatus.BUILDING, 4, "বিল্ড শুরু করা হচ্ছে…")
            val previousRunIds = container.gitHubClient
                .listWorkflowRuns(project.repoOwner, project.repoName)
                .getOrDefault(emptyList())
                .map { it.id }
                .toSet()

            container.gitHubClient.dispatchBuildWorkflow(
                owner = project.repoOwner,
                repo = project.repoName,
                branch = project.defaultBranch,
                inputs = buildInputs()
            ).getOrThrow()

            val newRunId = waitForNewRunId(project, previousRunIds)
            if (newRunId == null) {
                failBuild(
                    buildId,
                    "GitHub Actions বিল্ড রান শুরু হয়নি। রিপোজিটরিতে Actions চালু আছে কিনা দেখুন।"
                )
                return
            }

            updateBuildRecord(buildId) {
                it.copy(
                    runId = newRunId,
                    stepMessage = "বিল্ড চলছে… (#$newRunId)"
                )
            }
            container.projectRepository.getProject(projectId)?.let { latest ->
                container.projectRepository.updateProject(
                    latest.copy(lastRunId = newRunId, updatedAt = System.currentTimeMillis())
                )
            }

            pollRunUntilDone(project, buildId, newRunId)
        } catch (e: Exception) {
            failBuild(buildId, e.message ?: "অজানা ত্রুটির কারণে বিল্ড ব্যর্থ হয়েছে।")
        } finally {
            _uiState.update { it.copy(isPipelineRunning = false) }
        }
    }

    private fun buildInputs(): Map<String, String> {
        val types = container.securePreferences.getBuildTypes(projectId)
        return mapOf(
            "build_debug" to (if ("debug" in types) "true" else "false"),
            "build_release" to (if ("release" in types) "true" else "false"),
            "build_aab" to (if ("aab" in types) "true" else "false")
        )
    }

    private suspend fun waitForNewRunId(
        project: ProjectEntity,
        previousIds: Set<Long>
    ): Long? {
        repeat(20) {
            delay(3_000L)
            val runs = container.gitHubClient
                .listWorkflowRuns(project.repoOwner, project.repoName)
                .getOrDefault(emptyList())
            // শুধু আমাদের workflow_dispatch রান ধরবে (প্রজেক্টের নিজের push workflow নয়)
            val found = runs.firstOrNull { run ->
                run.id !in previousIds &&
                    (run.event == null || run.event == "workflow_dispatch") &&
                    (run.path?.endsWith(WorkflowTemplates.WORKFLOW_FILE_NAME) ?: true)
            }
            if (found != null) return found.id
        }
        return null
    }

    private suspend fun pollRunUntilDone(
        project: ProjectEntity,
        buildId: Long,
        runId: Long
    ) {
        _uiState.update { it.copy(isPipelineRunning = true) }
        val startedAt = System.currentTimeMillis()
        var consecutiveErrors = 0
        try {
            while (true) {
                val elapsedMin = (System.currentTimeMillis() - startedAt) / 60_000L
                if (elapsedMin >= 60L) {
                    failBuild(
                        buildId = buildId,
                        message = "৬০ মিনিটেও বিল্ডের ফলাফল পাওয়া যায়নি। GitHub-এর Actions পেজ দেখুন।",
                        htmlUrl = _uiState.value.build?.htmlUrl.orEmpty()
                    )
                    break
                }

                val runResult = container.gitHubClient
                    .getWorkflowRun(project.repoOwner, project.repoName, runId)
                val run = runResult.getOrNull()

                if (run == null) {
                    // আগে এখানে ত্রুটি চুপচাপ উপেক্ষা হতো, তাই স্ক্রিন আটকে থাকত
                    consecutiveErrors++
                    val reason = runResult.exceptionOrNull()?.message ?: "অজানা ত্রুটি"
                    val firstLine = reason.lineSequence().first()
                    updateBuildRecord(buildId) {
                        it.copy(stepMessage = "স্ট্যাটাস আনা যাচ্ছে না (চেষ্টা $consecutiveErrors): $firstLine")
                    }
                    _uiState.update {
                        it.copy(errorMessage = "GitHub থেকে বিল্ড স্ট্যাটাস আনা যাচ্ছে না: $reason")
                    }
                    delay(6_000L)
                    continue
                }
                if (consecutiveErrors > 0) {
                    consecutiveErrors = 0
                    _uiState.update { it.copy(errorMessage = null) }
                }

                val jobs = container.gitHubClient
                    .listWorkflowJobs(project.repoOwner, project.repoName, runId)
                    .getOrDefault(emptyList())
                _uiState.update { it.copy(jobs = jobs) }

                val activeStepName = jobs.flatMap { it.steps }
                    .firstOrNull { it.status == "in_progress" }
                    ?.name

                val msg = when (run.status) {
                    "queued" -> "কিউতে অপেক্ষা করছে… ($elapsedMin মিনিট)"
                    "in_progress" ->
                        (activeStepName?.let { "চলছে: $it" } ?: "বিল্ড চলছে…") + " ($elapsedMin মিনিট)"
                    else -> "বিল্ড শেষ হয়েছে"
                }

                updateBuildRecord(buildId) {
                    it.copy(
                        status = BuildStatus.BUILDING.name,
                        stepIndex = 4,
                        stepMessage = msg,
                        htmlUrl = run.htmlUrl
                    )
                }

                if (run.status == "completed") {
                    if (run.conclusion == "success") {
                        collectArtifactsAndFinish(project, buildId, runId, run.htmlUrl)
                    } else {
                        val logs = container.gitHubClient
                            .fetchRunFailureLogs(project.repoOwner, project.repoName, runId)
                            .getOrDefault("লগ লোড করা যায়নি।")
                        failBuild(
                            buildId = buildId,
                            message = "বিল্ড ফেল হয়েছে (${run.conclusion ?: "failure"})।",
                            logText = logs,
                            htmlUrl = run.htmlUrl
                        )
                    }
                    break
                }
                delay(6_000L)
            }
        } finally {
            _uiState.update { it.copy(isPipelineRunning = false) }
        }
    }

    private suspend fun collectArtifactsAndFinish(
        project: ProjectEntity,
        buildId: Long,
        runId: Long,
        htmlUrl: String
    ) {
        updateStatus(buildId, BuildStatus.COLLECTING_ARTIFACTS, 5, "APK ও AAB সংগ্রহ করা হচ্ছে…")
        val artifacts = container.gitHubClient
            .listArtifacts(project.repoOwner, project.repoName, runId)
            .getOrDefault(emptyList())

        val debugArt = artifacts.firstOrNull { it.name == WorkflowTemplates.ARTIFACT_DEBUG_APK }
        val releaseArt = artifacts.firstOrNull { it.name == WorkflowTemplates.ARTIFACT_RELEASE_APK }
        val aabArt = artifacts.firstOrNull { it.name == WorkflowTemplates.ARTIFACT_RELEASE_AAB }

        val now = System.currentTimeMillis()
        updateBuildRecord(buildId) {
            it.copy(
                status = BuildStatus.SUCCESS.name,
                stepIndex = 6,
                stepMessage = "সকল ফাইল ডাউনলোডের জন্য প্রস্তুত!",
                finishedAt = now,
                htmlUrl = htmlUrl,
                debugApkArtifactId = debugArt?.id,
                debugApkSize = debugArt?.sizeInBytes ?: 0L,
                releaseApkArtifactId = releaseArt?.id,
                releaseApkSize = releaseArt?.sizeInBytes ?: 0L,
                releaseAabArtifactId = aabArt?.id,
                releaseAabSize = aabArt?.sizeInBytes ?: 0L
            )
        }
        container.projectRepository.getProject(projectId)?.let { latest ->
            container.projectRepository.updateProject(
                latest.copy(
                    lastStatus = BuildStatus.SUCCESS.name,
                    lastBuildId = buildId,
                    lastRunId = runId,
                    updatedAt = now
                )
            )
        }
    }

    fun retryBuild() {
        val project = _uiState.value.project ?: return
        val currentBuild = _uiState.value.build
        monitorJob?.cancel()
        monitorJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isPipelineRunning = true,
                    errorMessage = null,
                    infoMessage = "নতুন করে বিল্ড শুরু হচ্ছে…",
                    geminiProposal = null
                )
            }
            try {
                val now = System.currentTimeMillis()
                val newBuildId = container.projectRepository.saveBuild(
                    BuildEntity(
                        projectId = project.id,
                        commitSha = currentBuild?.commitSha ?: project.lastCommitSha,
                        status = BuildStatus.BUILDING.name,
                        stepIndex = 4,
                        stepMessage = "পুনরায় বিল্ড শুরু হচ্ছে…",
                        startedAt = now
                    )
                )
                activeBuildId = newBuildId
                pipelineStartedForId = newBuildId
                container.projectRepository.updateProject(
                    project.copy(
                        lastStatus = BuildStatus.BUILDING.name,
                        lastBuildId = newBuildId,
                        updatedAt = now
                    )
                )

                // পুরোনো রিপোতেও নতুন ওয়ার্কফ্লো (বিল্ড অপশনসহ) নিশ্চিত করা

                container.gitHubClient.putWorkflowFile(project.repoOwner, project.repoName, project.defaultBranch).getOrThrow()

                delay(2_500L)

                val prevIds = container.gitHubClient
                    .listWorkflowRuns(project.repoOwner, project.repoName)
                    .getOrDefault(emptyList())
                    .map { it.id }
                    .toSet()

                container.gitHubClient.dispatchBuildWorkflow(
                    owner = project.repoOwner,
                    repo = project.repoName,
                    branch = project.defaultBranch,
                inputs = buildInputs()
                ).getOrThrow()

                val runId = waitForNewRunId(project, prevIds)
                if (runId == null) {
                    failBuild(newBuildId, "নতুন বিল্ড রান খুঁজে পাওয়া যায়নি।")
                    return@launch
                }
                updateBuildRecord(newBuildId) { it.copy(runId = runId) }
                container.projectRepository.getProject(projectId)?.let { latest ->
                    container.projectRepository.updateProject(
                        latest.copy(lastRunId = runId, updatedAt = System.currentTimeMillis())
                    )
                }
                pollRunUntilDone(project, newBuildId, runId)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isPipelineRunning = false,
                        errorMessage = e.message ?: "আবার বিল্ড শুরু করতে ব্যর্থ।"
                    )
                }
            }
        }
    }

    fun refreshStatus() {
        val project = _uiState.value.project ?: return
        val build = _uiState.value.build ?: return
        val runId = build.runId ?: project.lastRunId ?: return
        if (_uiState.value.isPipelineRunning) return
        monitorJob?.cancel()
        monitorJob = viewModelScope.launch {
            pollRunUntilDone(project, build.id, runId)
        }
    }

    fun analyzeWithGemini() {
        val project = _uiState.value.project ?: return
        val logs = _uiState.value.build?.logText.orEmpty()
        if (logs.isBlank()) {
            _uiState.update { it.copy(errorMessage = "বিশ্লেষণের জন্য কোনো বিল্ড লগ পাওয়া যায়নি।") }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isAnalyzingWithGemini = true,
                    errorMessage = null,
                    geminiProposal = null
                )
            }
            val result = container.geminiFixService.analyzeAndProposeFix(
                owner = project.repoOwner,
                repo = project.repoName,
                branch = project.defaultBranch,
                buildLog = logs
            )
            result.onSuccess { proposal ->
                _uiState.update {
                    it.copy(
                        isAnalyzingWithGemini = false,
                        geminiProposal = proposal
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isAnalyzingWithGemini = false,
                        errorMessage = err.message ?: "Gemini বিশ্লেষণ ব্যর্থ হয়েছে।"
                    )
                }
            }
        }
    }

    fun dismissGeminiProposal() {
        _uiState.update { it.copy(geminiProposal = null) }
    }

    fun approveAndApplyGeminiFix() {
        val project = _uiState.value.project ?: return
        val proposal = _uiState.value.geminiProposal ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isApplyingGeminiFix = true, errorMessage = null) }
            val commitRes = container.gitHubClient.commitSingleFile(
                owner = project.repoOwner,
                repo = project.repoName,
                branch = project.defaultBranch,
                path = proposal.filePath,
                contentBytes = proposal.fixedContent.toByteArray(Charsets.UTF_8),
                commitMessage = "Gemini fix: ${proposal.filePath}"
            )
            commitRes.onSuccess { newSha ->
                _uiState.update {
                    it.copy(
                        isApplyingGeminiFix = false,
                        geminiProposal = null,
                        infoMessage = "${proposal.filePath} কমিট হয়েছে! আবার বিল্ড শুরু হচ্ছে…"
                    )
                }
                container.projectRepository.getProject(projectId)?.let { latest ->
                    container.projectRepository.updateProject(
                        latest.copy(lastCommitSha = newSha, updatedAt = System.currentTimeMillis())
                    )
                }
                retryBuild()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isApplyingGeminiFix = false,
                        errorMessage = err.message ?: "ফাইল কমিট করা যায়নি।"
                    )
                }
            }
        }
    }

    fun downloadArtifact(
        artifactKey: String,
        artifactId: Long,
        targetUri: Uri,
        expectedExtension: String
    ) {
        val project = _uiState.value.project ?: return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    downloadInProgressKey = artifactKey,
                    errorMessage = null,
                    infoMessage = null
                )
            }
            val result = container.gitHubClient.downloadArtifactToUri(
                context = container.appContext,
                owner = project.repoOwner,
                repo = project.repoName,
                artifactId = artifactId,
                targetUri = targetUri,
                expectedExtension = expectedExtension
            )
            result.onSuccess {
                _uiState.update {
                    it.copy(
                        downloadInProgressKey = null,
                        infoMessage = "সফলভাবে সেভ হয়েছে!"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        downloadInProgressKey = null,
                        errorMessage = err.message ?: "ডাউনলোড ব্যর্থ হয়েছে।"
                    )
                }
            }
        }
    }

    fun saveKeystoreToUri(targetUri: Uri) {
        val ks = _uiState.value.keystoreInfo
        if (ks == null) {
            _uiState.update { it.copy(errorMessage = "কীস্টোর পাওয়া যায়নি।") }
            return
        }
        viewModelScope.launch {
            runCatching {
                container.appContext.contentResolver.openOutputStream(targetUri)?.use { out ->
                    out.write(ks.keystoreBytes)
                } ?: throw IllegalStateException("ফাইল লেখা যায়নি")
            }.onSuccess {
                _uiState.update { it.copy(infoMessage = "keystore.jks সফলভাবে সেভ হয়েছে!") }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message ?: "কীস্টোর সেভ ব্যর্থ হয়েছে।") }
            }
        }
    }

    fun selectHistoryBuild(buildId: Long) {
        activeBuildId = buildId
        val found = _uiState.value.buildHistory.firstOrNull { it.id == buildId }
        if (found != null) {
            _uiState.update { it.copy(build = found, geminiProposal = null) }
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, infoMessage = null) }
    }

    private suspend fun updateStatus(
        buildId: Long,
        status: BuildStatus,
        stepIndex: Int,
        message: String
    ) {
        updateBuildRecord(buildId) {
            it.copy(
                status = status.name,
                stepIndex = stepIndex,
                stepMessage = message
            )
        }
        container.projectRepository.getProject(projectId)?.let { latest ->
            container.projectRepository.updateProject(
                latest.copy(
                    lastStatus = status.name,
                    lastBuildId = buildId,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    private suspend fun failBuild(
        buildId: Long,
        message: String,
        logText: String? = null,
        htmlUrl: String = ""
    ) {
        val now = System.currentTimeMillis()
        updateBuildRecord(buildId) {
            it.copy(
                status = BuildStatus.FAILED.name,
                stepMessage = message,
                finishedAt = now,
                logText = logText ?: it.logText.ifBlank { message },
                htmlUrl = htmlUrl.ifBlank { it.htmlUrl }
            )
        }
        container.projectRepository.getProject(projectId)?.let { latest ->
            container.projectRepository.updateProject(
                latest.copy(
                    lastStatus = BuildStatus.FAILED.name,
                    lastBuildId = buildId,
                    updatedAt = now
                )
            )
        }
        _uiState.update { it.copy(errorMessage = message) }
    }

    private suspend fun updateBuildRecord(
        buildId: Long,
        transform: (BuildEntity) -> BuildEntity
    ) {
        val current = container.projectRepository.getBuild(buildId) ?: return
        val updated = transform(current)
        container.projectRepository.updateBuild(updated)
    }

    override fun onCleared() {
        monitorJob?.cancel()
        super.onCleared()
    }
}
