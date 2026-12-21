package com.example.ui.viewmodel

import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.core.FormatUtils
import com.example.core.PendingBuildCache
import com.example.core.ZipProjectManager
import com.example.core.ZipValidationResult
import com.example.data.local.BuildEntity
import com.example.data.local.BuildStatus
import com.example.data.local.ProjectEntity
import com.example.data.remote.GitHubRepo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class NewBuildUiState(
    val tokenConnected: Boolean = false,
    val repos: List<GitHubRepo> = emptyList(),
    val filteredRepos: List<GitHubRepo> = emptyList(),
    val repoSearch: String = "",
    val isLoadingRepos: Boolean = false,
    val repoError: String? = null,
    val selectedRepo: GitHubRepo? = null,
    val showCreateRepo: Boolean = false,
    val newRepoName: String = "",
    val newRepoPrivate: Boolean = true,
    val isCreatingRepo: Boolean = false,
    val zipDisplayName: String = "",
    val isExtractingZip: Boolean = false,
    val zipResult: ZipValidationResult? = null,
    val customProjectName: String = "",
    val isStartingBuild: Boolean = false,
    val preselectedProjectId: Long? = null,
    val buildDebug: Boolean = true,
    val buildRelease: Boolean = false,
    val buildAab: Boolean = false,
    val errorMessage: String? = null
)

class NewBuildViewModel(private val container: AppContainer) : ViewModel() {

    private val _uiState = MutableStateFlow(
        NewBuildUiState(
            tokenConnected = container.securePreferences.getGithubToken().isNotBlank(),
            newRepoPrivate = container.securePreferences.isDefaultRepoPrivate()
        )
    )
    val uiState: StateFlow<NewBuildUiState> = _uiState.asStateFlow()

    init {
        if (container.securePreferences.getGithubToken().isNotBlank()) {
            loadRepos()
        }
    }

    fun preselectProject(projectId: Long?) {
        if (projectId == null || projectId <= 0L) return
        viewModelScope.launch {
            val proj = container.projectRepository.getProject(projectId) ?: return@launch
            _uiState.update {
                it.copy(
                    preselectedProjectId = proj.id,
                    customProjectName = proj.name
                )
            }
            if (_uiState.value.repos.isEmpty()) {
                loadRepos(autoMatchFullName = proj.repoFullName)
            } else {
                val match = _uiState.value.repos.firstOrNull { r -> r.fullName == proj.repoFullName }
                if (match != null) {
                    _uiState.update { it.copy(selectedRepo = match) }
                }
            }
        }
    }

    fun refreshTokenState() {
        val connected = container.securePreferences.getGithubToken().isNotBlank()
        _uiState.update {
            it.copy(
                tokenConnected = connected,
                newRepoPrivate = container.securePreferences.isDefaultRepoPrivate()
            )
        }
        if (connected && _uiState.value.repos.isEmpty()) {
            loadRepos()
        }
    }

    fun loadRepos(autoMatchFullName: String? = null) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingRepos = true, repoError = null) }
            val result = container.gitHubClient.listRepos()
            result.onSuccess { repos ->
                val query = _uiState.value.repoSearch
                val matched = autoMatchFullName?.let { full ->
                    repos.firstOrNull { it.fullName.equals(full, ignoreCase = true) }
                }
                _uiState.update { current ->
                    current.copy(
                        repos = repos,
                        filteredRepos = filterList(repos, query),
                        isLoadingRepos = false,
                        selectedRepo = matched ?: current.selectedRepo
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingRepos = false,
                        repoError = err.message ?: "রিপোজিটরি তালিকা লোড করা যায়নি।"
                    )
                }
            }
        }
    }

    fun updateRepoSearch(query: String) {
        _uiState.update {
            it.copy(
                repoSearch = query,
                filteredRepos = filterList(it.repos, query)
            )
        }
    }

    fun selectRepo(repo: GitHubRepo) {
        _uiState.update {
            it.copy(
                selectedRepo = repo,
                showCreateRepo = false,
                customProjectName = it.customProjectName.ifBlank { repo.name },
                errorMessage = null
            )
        }
    }

    fun toggleCreateRepo(show: Boolean) {
        _uiState.update { it.copy(showCreateRepo = show, repoError = null) }
    }

    fun updateNewRepoName(name: String) {
        _uiState.update { it.copy(newRepoName = name) }
    }

    fun updateNewRepoPrivate(isPrivate: Boolean) {
        _uiState.update { it.copy(newRepoPrivate = isPrivate) }
    }

    fun updateCustomProjectName(name: String) {
        _uiState.update { it.copy(customProjectName = name) }
    }

    fun createNewRepo() {
        val raw = _uiState.value.newRepoName
        val safeName = FormatUtils.sanitizeRepoName(raw)
        if (raw.isBlank()) {
            _uiState.update { it.copy(repoError = "রিপোজিটরির একটি নাম লিখুন।") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isCreatingRepo = true, repoError = null) }
            val result = container.gitHubClient.createRepo(
                name = safeName,
                isPrivate = _uiState.value.newRepoPrivate,
                description = "Android project managed by Mohasin Builder"
            )
            result.onSuccess { created ->
                _uiState.update { current ->
                    val updated = listOf(created) + current.repos
                    current.copy(
                        repos = updated,
                        filteredRepos = filterList(updated, current.repoSearch),
                        selectedRepo = created,
                        showCreateRepo = false,
                        newRepoName = "",
                        customProjectName = current.customProjectName.ifBlank { created.name },
                        isCreatingRepo = false
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isCreatingRepo = false,
                        repoError = err.message ?: "রিপোজিটরি তৈরি করা যায়নি।"
                    )
                }
            }
        }
    }

    fun onZipSelected(uri: Uri) {
        val displayName = resolveDisplayName(uri).ifBlank { "project.zip" }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    zipDisplayName = displayName,
                    isExtractingZip = true,
                    zipResult = null,
                    errorMessage = null
                )
            }
            val result = ZipProjectManager.extractAndValidate(
                context = container.appContext,
                zipUri = uri,
                zipDisplayName = displayName
            )
            _uiState.update { current ->
                current.copy(
                    isExtractingZip = false,
                    zipResult = result,
                    customProjectName = current.customProjectName.ifBlank {
                        result.detectedProjectName
                    },
                    errorMessage = if (!result.isValid) result.errorMessage else null
                )
            }
        }
    }

    fun setBuildDebug(v: Boolean) = _uiState.update { it.copy(buildDebug = v) }
    fun setBuildRelease(v: Boolean) = _uiState.update { it.copy(buildRelease = v) }
    fun setBuildAab(v: Boolean) = _uiState.update { it.copy(buildAab = v) }

    fun startBuild(onReady: (projectId: Long, buildId: Long) -> Unit) {
        val state = _uiState.value
        val repo = state.selectedRepo
        val zip = state.zipResult

        if (repo == null) {
            _uiState.update { it.copy(errorMessage = "প্রথমে একটি GitHub রিপোজিটরি বাছাই করুন।") }
            return
        }
        if (zip == null || !zip.isValid) {
            _uiState.update { it.copy(errorMessage = "বৈধ Android Gradle ZIP ফাইল সিলেক্ট করুন।") }
            return
        }

        if (!state.buildDebug && !state.buildRelease && !state.buildAab) {
            _uiState.update { it.copy(errorMessage = "কমপক্ষে একটি বিল্ড ধরন (Debug / Release / AAB) বাছাই করুন।") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isStartingBuild = true, errorMessage = null) }
            val existing = container.projectRepository.getProjectByRepo(repo.fullName)
            val now = System.currentTimeMillis()
            val projectName = state.customProjectName.trim().ifBlank { zip.detectedProjectName }

            val projectId = if (existing != null) {
                container.projectRepository.updateProject(
                    existing.copy(
                        name = projectName,
                        isPrivate = repo.isPrivate,
                        defaultBranch = repo.defaultBranch,
                        lastStatus = BuildStatus.PUSHING.name,
                        updatedAt = now
                    )
                )
                existing.id
            } else {
                container.projectRepository.saveProject(
                    ProjectEntity(
                        name = projectName,
                        repoOwner = repo.owner.login,
                        repoName = repo.name,
                        repoFullName = repo.fullName,
                        isPrivate = repo.isPrivate,
                        defaultBranch = repo.defaultBranch,
                        lastStatus = BuildStatus.PUSHING.name,
                        createdAt = now,
                        updatedAt = now
                    )
                )
            }

            container.securePreferences.setBuildTypes(
                projectId,
                toTypeSet(state.buildDebug, state.buildRelease, state.buildAab)
            )

            val buildId = container.projectRepository.saveBuild(
                BuildEntity(
                    projectId = projectId,
                    status = BuildStatus.PUSHING.name,
                    stepIndex = 1,
                    stepMessage = "গিটহাব রিপোজিটরিতে ফাইল পুশ শুরু হচ্ছে…",
                    startedAt = now
                )
            )

            container.projectRepository.getProject(projectId)?.let { proj ->
                container.projectRepository.updateProject(
                    proj.copy(lastBuildId = buildId, updatedAt = now)
                )
            }

            PendingBuildCache.put(buildId, zip)
            _uiState.update { it.copy(isStartingBuild = false) }
            onReady(projectId, buildId)
        }
    }

    private fun toTypeSet(debug: Boolean, release: Boolean, aab: Boolean): Set<String> =
        buildSet<String> {
            if (debug) add("debug")
            if (release) add("release")
            if (aab) add("aab")
        }

    private fun filterList(list: List<GitHubRepo>, query: String): List<GitHubRepo> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return list
        return list.filter {
            it.fullName.lowercase().contains(q) ||
                it.description.orEmpty().lowercase().contains(q)
        }
    }

    private fun resolveDisplayName(uri: Uri): String {
        return try {
            container.appContext.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx).orEmpty() else ""
            }.orEmpty()
        } catch (_: Exception) {
            ""
        }
    }
}
