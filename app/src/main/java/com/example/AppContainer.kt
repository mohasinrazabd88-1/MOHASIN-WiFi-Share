package com.example

import android.content.Context
import com.example.data.local.AppDatabase
import com.example.data.local.ProjectRepository
import com.example.data.local.SecurePreferences
import com.example.data.remote.GeminiFixService
import com.example.data.remote.GitHubClient

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val database: AppDatabase = AppDatabase.getInstance(appContext)
    val projectRepository: ProjectRepository = ProjectRepository(
        projectDao = database.projectDao(),
        buildDao = database.buildDao()
    )
    val securePreferences: SecurePreferences = SecurePreferences(appContext)
    val gitHubClient: GitHubClient = GitHubClient(securePreferences)
    val geminiFixService: GeminiFixService = GeminiFixService(securePreferences, gitHubClient)
}
