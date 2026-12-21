package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import androidx.core.content.edit
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class StoredKeystore(
    val keystoreBytes: ByteArray,
    val storePassword: String,
    val keyAlias: String,
    val keyPassword: String
)

class SecurePreferences(context: Context) {

    private val prefs: SharedPreferences = createEncryptedPrefs(context.applicationContext)

    private val _tokenPresent = MutableStateFlow(getGithubToken().isNotBlank())
    val tokenPresent: StateFlow<Boolean> = _tokenPresent.asStateFlow()

    private val _githubUsername = MutableStateFlow(prefs.getString(KEY_GITHUB_USER, "").orEmpty())
    val githubUsername: StateFlow<String> = _githubUsername.asStateFlow()

    private val _geminiConfigured = MutableStateFlow(getGeminiApiKey().isNotBlank())
    val geminiConfigured: StateFlow<Boolean> = _geminiConfigured.asStateFlow()

    private fun createEncryptedPrefs(context: Context): SharedPreferences {
        return try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                FILE_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (_: Exception) {
            // Fallback on unusual emulator environments without hardware keystore support
            context.getSharedPreferences(FILE_NAME_FALLBACK, Context.MODE_PRIVATE)
        }
    }

    fun getGithubToken(): String = prefs.getString(KEY_GITHUB_TOKEN, "").orEmpty().trim()

    fun setGithubToken(token: String) {
        val cleaned = token.trim()
        prefs.edit { putString(KEY_GITHUB_TOKEN, cleaned) }
        _tokenPresent.value = cleaned.isNotBlank()
    }

    fun clearGithubToken() {
        prefs.edit {
            remove(KEY_GITHUB_TOKEN)
            remove(KEY_GITHUB_USER)
            remove(KEY_GITHUB_AVATAR)
        }
        _tokenPresent.value = false
        _githubUsername.value = ""
    }

    fun getGithubUser(): String = prefs.getString(KEY_GITHUB_USER, "").orEmpty()

    fun setGithubUser(username: String, avatarUrl: String) {
        prefs.edit {
            putString(KEY_GITHUB_USER, username)
            putString(KEY_GITHUB_AVATAR, avatarUrl)
        }
        _githubUsername.value = username
    }

    fun getGeminiApiKey(): String = prefs.getString(KEY_GEMINI_API_KEY, "").orEmpty().trim()

    fun setGeminiApiKey(apiKey: String) {
        val cleaned = apiKey.trim()
        prefs.edit { putString(KEY_GEMINI_API_KEY, cleaned) }
        _geminiConfigured.value = cleaned.isNotBlank()
    }

    fun clearGeminiApiKey() {
        prefs.edit { remove(KEY_GEMINI_API_KEY) }
        _geminiConfigured.value = false
    }

    fun getGeminiModel(): String =
        prefs.getString(KEY_GEMINI_MODEL, DEFAULT_GEMINI_MODEL).orEmpty()
            .ifBlank { DEFAULT_GEMINI_MODEL }

    fun setGeminiModel(model: String) {
        prefs.edit { putString(KEY_GEMINI_MODEL, model) }
    }

    /** প্রতিটি প্রজেক্টের জন্য বাছাই করা বিল্ড ধরন: debug, release, aab */
    fun getBuildTypes(projectId: Long): Set<String> =
        prefs.getStringSet("build_types_$projectId", null)?.toSet() ?: setOf("debug")

    fun setBuildTypes(projectId: Long, types: Set<String>) {
        prefs.edit { putStringSet("build_types_$projectId", types) }
    }

    fun isDefaultRepoPrivate(): Boolean = prefs.getBoolean(KEY_DEFAULT_PRIVATE, true)

    fun setDefaultRepoPrivate(isPrivate: Boolean) {
        prefs.edit { putBoolean(KEY_DEFAULT_PRIVATE, isPrivate) }
    }

    fun saveProjectKeystore(projectId: Long, keystore: StoredKeystore) {
        val b64 = Base64.encodeToString(keystore.keystoreBytes, Base64.NO_WRAP)
        prefs.edit {
            putString(ksKey(projectId, "data"), b64)
            putString(ksKey(projectId, "store_pw"), keystore.storePassword)
            putString(ksKey(projectId, "alias"), keystore.keyAlias)
            putString(ksKey(projectId, "key_pw"), keystore.keyPassword)
        }
    }

    fun getProjectKeystore(projectId: Long): StoredKeystore? {
        val b64 = prefs.getString(ksKey(projectId, "data"), null) ?: return null
        val storePw = prefs.getString(ksKey(projectId, "store_pw"), null) ?: return null
        val alias = prefs.getString(ksKey(projectId, "alias"), null) ?: return null
        val keyPw = prefs.getString(ksKey(projectId, "key_pw"), null) ?: return null
        return try {
            StoredKeystore(
                keystoreBytes = Base64.decode(b64, Base64.NO_WRAP),
                storePassword = storePw,
                keyAlias = alias,
                keyPassword = keyPw
            )
        } catch (_: Exception) {
            null
        }
    }

    fun deleteProjectKeystore(projectId: Long) {
        prefs.edit {
            remove(ksKey(projectId, "data"))
            remove(ksKey(projectId, "store_pw"))
            remove(ksKey(projectId, "alias"))
            remove(ksKey(projectId, "key_pw"))
        }
    }

    private fun ksKey(projectId: Long, field: String): String = "ks_${projectId}_$field"

    companion object {
        private const val FILE_NAME = "mohasin_secure_prefs"
        private const val FILE_NAME_FALLBACK = "mohasin_secure_prefs_fallback"
        private const val KEY_GITHUB_TOKEN = "github_token"
        private const val KEY_GITHUB_USER = "github_user"
        private const val KEY_GITHUB_AVATAR = "github_avatar"
        private const val KEY_GEMINI_API_KEY = "gemini_api_key"
        private const val KEY_GEMINI_MODEL = "gemini_model"
        private const val KEY_DEFAULT_PRIVATE = "default_repo_private"
        const val DEFAULT_GEMINI_MODEL = "gemini-2.5-flash"
    }
}
