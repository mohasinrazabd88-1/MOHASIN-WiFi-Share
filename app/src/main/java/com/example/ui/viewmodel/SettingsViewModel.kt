package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val githubTokenInput: String = "",
    val hasSavedToken: Boolean = false,
    val verifiedUsername: String = "",
    val isVerifyingToken: Boolean = false,
    val tokenStatusMessage: String? = null,
    val tokenError: String? = null,
    val geminiKeyInput: String = "",
    val hasSavedGeminiKey: Boolean = false,
    val geminiModel: String = "gemini-2.5-flash",
    val geminiStatusMessage: String? = null,
    val defaultRepoPrivate: Boolean = true
)

class SettingsViewModel(private val container: AppContainer) : ViewModel() {

    private val prefs = container.securePreferences

    private val _uiState = MutableStateFlow(
        SettingsUiState(
            githubTokenInput = prefs.getGithubToken(),
            hasSavedToken = prefs.getGithubToken().isNotBlank(),
            verifiedUsername = prefs.getGithubUser(),
            geminiKeyInput = prefs.getGeminiApiKey(),
            hasSavedGeminiKey = prefs.getGeminiApiKey().isNotBlank(),
            geminiModel = prefs.getGeminiModel(),
            defaultRepoPrivate = prefs.isDefaultRepoPrivate()
        )
    )
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    fun updateGithubTokenInput(token: String) {
        _uiState.update { it.copy(githubTokenInput = token, tokenError = null, tokenStatusMessage = null) }
    }

    fun saveAndVerifyGithubToken() {
        val token = _uiState.value.githubTokenInput.trim()
        if (token.isBlank()) {
            _uiState.update { it.copy(tokenError = "একটি বৈধ GitHub টোকেন দিন।") }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(isVerifyingToken = true, tokenError = null, tokenStatusMessage = null)
            }
            prefs.setGithubToken(token)
            val result = container.gitHubClient.verifyToken()
            result.onSuccess { user ->
                prefs.setGithubUser(user.login, user.avatarUrl.orEmpty())
                _uiState.update {
                    it.copy(
                        isVerifyingToken = false,
                        hasSavedToken = true,
                        verifiedUsername = user.login,
                        tokenStatusMessage = "সংযুক্ত হয়েছে: @${user.login}"
                    )
                }
            }.onFailure { err ->
                prefs.clearGithubToken()
                _uiState.update {
                    it.copy(
                        isVerifyingToken = false,
                        hasSavedToken = false,
                        verifiedUsername = "",
                        tokenError = err.message ?: "টোকেন যাচাই করা যায়নি।"
                    )
                }
            }
        }
    }

    fun clearGithubToken() {
        prefs.clearGithubToken()
        _uiState.update {
            it.copy(
                githubTokenInput = "",
                hasSavedToken = false,
                verifiedUsername = "",
                tokenError = null,
                tokenStatusMessage = "GitHub টোকেন মুছে ফেলা হয়েছে।"
            )
        }
    }

    fun updateGeminiKeyInput(key: String) {
        _uiState.update { it.copy(geminiKeyInput = key, geminiStatusMessage = null) }
    }

    fun saveGeminiKey() {
        val key = _uiState.value.geminiKeyInput.trim()
        if (key.isBlank()) {
            _uiState.update { it.copy(geminiStatusMessage = "Gemini API কী খালি রাখা যাবে না।") }
            return
        }
        prefs.setGeminiApiKey(key)
        prefs.setGeminiModel(_uiState.value.geminiModel)
        _uiState.update {
            it.copy(
                hasSavedGeminiKey = true,
                geminiStatusMessage = "Gemini API কী এনক্রিপ্ট করে সেভ হয়েছে।"
            )
        }
    }

    fun clearGeminiKey() {
        prefs.clearGeminiApiKey()
        _uiState.update {
            it.copy(
                geminiKeyInput = "",
                hasSavedGeminiKey = false,
                geminiStatusMessage = "Gemini API কী মুছে ফেলা হয়েছে।"
            )
        }
    }

    fun updateGeminiModel(model: String) {
        prefs.setGeminiModel(model)
        _uiState.update { it.copy(geminiModel = model) }
    }

    fun updateDefaultRepoPrivate(isPrivate: Boolean) {
        prefs.setDefaultRepoPrivate(isPrivate)
        _uiState.update { it.copy(defaultRepoPrivate = isPrivate) }
    }
}
