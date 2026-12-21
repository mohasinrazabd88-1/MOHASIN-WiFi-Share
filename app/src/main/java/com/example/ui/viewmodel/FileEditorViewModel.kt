package com.example.ui.viewmodel

import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.core.PendingBuildCache
import com.example.data.local.BuildEntity
import com.example.data.local.BuildStatus
import com.example.data.local.ProjectEntity
import com.example.data.remote.GitTreeEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FileEditorUiState(
    val project: ProjectEntity? = null,
    val allFiles: List<GitTreeEntry> = emptyList(),
    val filteredFiles: List<GitTreeEntry> = emptyList(),
    val searchQuery: String = "",
    val isLoadingFiles: Boolean = false,
    val selectedPath: String = "",
    val fileContent: String = "",
    val isLoadingContent: Boolean = false,
    val replacedFileName: String? = null,
    val replacedFileBytes: ByteArray? = null,
    val commitMessage: String = "",
    val rebuildAfterCommit: Boolean = true,
    val isCommitting: Boolean = false,
    val errorMessage: String? = null,
    val successMessage: String? = null
)

class FileEditorViewModel(
    private val container: AppContainer,
    private val projectId: Long
) : ViewModel() {

    private val _uiState = MutableStateFlow(FileEditorUiState())
    val uiState: StateFlow<FileEditorUiState> = _uiState.asStateFlow()

    init {
        loadProjectAndFiles()
    }

    private fun loadProjectAndFiles() {
        viewModelScope.launch {
            val proj = container.projectRepository.getProject(projectId)
            if (proj == null) {
                _uiState.update { it.copy(errorMessage = "প্রজেক্ট পাওয়া যায়নি।") }
                return@launch
            }
            _uiState.update { it.copy(project = proj, isLoadingFiles = true, errorMessage = null) }
            val result = container.gitHubClient.listRepoFiles(
                owner = proj.repoOwner,
                repo = proj.repoName,
                branch = proj.defaultBranch
            )
            result.onSuccess { files ->
                _uiState.update {
                    it.copy(
                        allFiles = files,
                        filteredFiles = filter(files, it.searchQuery),
                        isLoadingFiles = false
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingFiles = false,
                        errorMessage = err.message ?: "ফাইল তালিকা লোড করা যায়নি।"
                    )
                }
            }
        }
    }

    fun updateSearch(query: String) {
        _uiState.update {
            it.copy(
                searchQuery = query,
                filteredFiles = filter(it.allFiles, query)
            )
        }
    }

    fun selectFile(path: String) {
        val proj = _uiState.value.project ?: return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    selectedPath = path,
                    isLoadingContent = true,
                    replacedFileBytes = null,
                    replacedFileName = null,
                    commitMessage = "Update $path",
                    errorMessage = null,
                    successMessage = null
                )
            }
            val result = container.gitHubClient.getFileContent(
                owner = proj.repoOwner,
                repo = proj.repoName,
                path = path,
                branch = proj.defaultBranch
            )
            result.onSuccess { (text, _) ->
                _uiState.update {
                    it.copy(
                        fileContent = text,
                        isLoadingContent = false
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingContent = false,
                        errorMessage = err.message ?: "ফাইল পড়া যায়নি।"
                    )
                }
            }
        }
    }

    fun updateContent(newText: String) {
        _uiState.update { it.copy(fileContent = newText) }
    }

    fun updateSelectedPath(path: String) {
        _uiState.update {
            it.copy(
                selectedPath = path,
                commitMessage = if (path.isNotBlank()) "Update $path" else ""
            )
        }
    }

    fun updateCommitMessage(msg: String) {
        _uiState.update { it.copy(commitMessage = msg) }
    }

    fun updateRebuildToggle(enabled: Boolean) {
        _uiState.update { it.copy(rebuildAfterCommit = enabled) }
    }

    fun clearSelectedFile() {
        _uiState.update {
            it.copy(
                selectedPath = "",
                fileContent = "",
                replacedFileBytes = null,
                replacedFileName = null,
                errorMessage = null,
                successMessage = null
            )
        }
    }

    fun onReplacementFilePicked(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val name = resolveName(uri)
                val bytes = container.appContext.contentResolver.openInputStream(uri)?.use {
                    it.readBytes()
                } ?: throw IllegalStateException("ফাইল পড়া যায়নি")
                Pair(name, bytes)
            }.onSuccess { (name, bytes) ->
                val isText = bytes.size < 250_000 && bytes.none { it == 0.toByte() }
                _uiState.update {
                    it.copy(
                        replacedFileName = name,
                        replacedFileBytes = bytes,
                        fileContent = if (isText) String(bytes, Charsets.UTF_8) else it.fileContent,
                        errorMessage = null
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message ?: "ফাইল লোড ব্যর্থ।") }
            }
        }
    }

    fun commitFile(onRebuildStarted: (Long) -> Unit) {
        val state = _uiState.value
        val proj = state.project ?: return
        val path = state.selectedPath.trim().trimStart('/')
        if (path.isBlank()) {
            _uiState.update { it.copy(errorMessage = "একটি ফাইলের পাথ সিলেক্ট বা লিখুন।") }
            return
        }
        val bytes = state.replacedFileBytes ?: state.fileContent.toByteArray(Charsets.UTF_8)
        val message = state.commitMessage.trim().ifBlank { "Update $path via Mohasin Builder" }

        viewModelScope.launch {
            _uiState.update { it.copy(isCommitting = true, errorMessage = null, successMessage = null) }
            val result = container.gitHubClient.commitSingleFile(
                owner = proj.repoOwner,
                repo = proj.repoName,
                branch = proj.defaultBranch,
                path = path,
                contentBytes = bytes,
                commitMessage = message
            )
            result.onSuccess { newSha ->
                val now = System.currentTimeMillis()
                container.projectRepository.updateProject(
                    proj.copy(lastCommitSha = newSha, updatedAt = now)
                )
                if (state.rebuildAfterCommit) {
                    val newBuildId = container.projectRepository.saveBuild(
                        BuildEntity(
                            projectId = proj.id,
                            commitSha = newSha,
                            status = BuildStatus.BUILDING.name,
                            stepIndex = 4,
                            stepMessage = "ফাইল আপডেটের পর বিল্ড শুরু হচ্ছে…",
                            startedAt = now
                        )
                    )
                    container.projectRepository.updateProject(
                        proj.copy(
                            lastCommitSha = newSha,
                            lastStatus = BuildStatus.BUILDING.name,
                            lastBuildId = newBuildId,
                            updatedAt = now
                        )
                    )
                    PendingBuildCache.markNeedsDispatch(newBuildId)
                    _uiState.update {
                        it.copy(
                            isCommitting = false,
                            successMessage = "ফাইল কমিট ও বিল্ড শুরু হয়েছে!"
                        )
                    }
                    onRebuildStarted(newBuildId)
                } else {
                    _uiState.update {
                        it.copy(
                            isCommitting = false,
                            successMessage = "$path সফলভাবে কমিট হয়েছে!"
                        )
                    }
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isCommitting = false,
                        errorMessage = err.message ?: "কমিট ব্যর্থ হয়েছে।"
                    )
                }
            }
        }
    }

    private fun filter(list: List<GitTreeEntry>, query: String): List<GitTreeEntry> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return list
        return list.filter { it.path.lowercase().contains(q) }
    }

    private fun resolveName(uri: Uri): String {
        return try {
            container.appContext.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && c.moveToFirst()) c.getString(idx).orEmpty() else "replacement"
            } ?: "replacement"
        } catch (_: Exception) {
            "replacement"
        }
    }
}
