package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.local.BuildEntity
import com.example.data.local.BuildStatus
import com.example.data.local.ProjectEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val projects: List<ProjectEntity> = emptyList(),
    val totalProjects: Int = 0,
    val successfulBuilds: Int = 0,
    val activeBuilds: Int = 0,
    val tokenConnected: Boolean = false,
    val githubUsername: String = "",
    val geminiConfigured: Boolean = false
)

class MainViewModel(private val container: AppContainer) : ViewModel() {

    val uiState: StateFlow<HomeUiState> = combine(
        container.projectRepository.allProjects,
        container.projectRepository.allBuilds,
        container.securePreferences.tokenPresent,
        container.securePreferences.githubUsername,
        container.securePreferences.geminiConfigured
    ) { projects, builds, tokenConnected, username, geminiReady ->
        val successCount = builds.count { it.status == BuildStatus.SUCCESS.name }
        val activeCount = builds.count { b ->
            b.status in ACTIVE_STATUSES
        }
        HomeUiState(
            projects = projects,
            totalProjects = projects.size,
            successfulBuilds = successCount,
            activeBuilds = activeCount,
            tokenConnected = tokenConnected,
            githubUsername = username,
            geminiConfigured = geminiReady
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState()
    )

    fun deleteProject(projectId: Long) {
        viewModelScope.launch {
            container.projectRepository.deleteProject(projectId)
            container.securePreferences.deleteProjectKeystore(projectId)
        }
    }

    suspend fun getOrCreateLatestBuild(projectId: Long): BuildEntity? {
        return container.projectRepository.getLatestBuild(projectId)
    }

    companion object {
        private val ACTIVE_STATUSES = setOf(
            BuildStatus.EXTRACTING.name,
            BuildStatus.PUSHING.name,
            BuildStatus.SETTING_SECRETS.name,
            BuildStatus.ADDING_WORKFLOW.name,
            BuildStatus.BUILDING.name,
            BuildStatus.COLLECTING_ARTIFACTS.name
        )
    }
}
