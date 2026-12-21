package com.example.data.remote

import com.example.data.local.SecurePreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class GeminiFixProposal(
    val filePath: String,
    val summaryBn: String,
    val errorCauseBn: String,
    val fixedContent: String
)

class GeminiFixService(
    private val securePrefs: SecurePreferences,
    private val gitHubClient: GitHubClient
) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun analyzeAndProposeFix(
        owner: String,
        repo: String,
        branch: String,
        buildLog: String
    ): Result<GeminiFixProposal> = withContext(Dispatchers.IO) {
        runCatching {
            val apiKey = securePrefs.getGeminiApiKey()
            if (apiKey.isBlank()) {
                throw IOException("Gemini API কী দেওয়া হয়নি। সেটিংসে গিয়ে API কী যোগ করুন।")
            }

            // 1. Grab repository file paths so Gemini picks an exact real path
            val repoPaths = gitHubClient.listRepoFiles(owner, repo, branch)
                .getOrDefault(emptyList())
                .map { it.path }
                .filterNot { path ->
                    path.startsWith("build/") || path.contains("/build/") ||
                        path.substringAfterLast('.', "").lowercase() in
                        setOf("png", "jpg", "jpeg", "webp", "jar", "ttf", "ico", "keystore", "jks")
                }
                .take(400)

            val trimmedLog = if (buildLog.length > 14_000) buildLog.takeLast(14_000) else buildLog
            val model = securePrefs.getGeminiModel()

            // 2. Ask Gemini to diagnose and identify the single most likely file to fix
            val diagnosePrompt = """
You are an expert Android Gradle build engineer helping a Bengali developer.
Analyze this GitHub Actions Gradle build failure log and the list of repository files.
Identify the SINGLE file that most likely needs to be changed to fix the build error.

Repository files:
${repoPaths.joinToString("\n")}

Build failure log (tail):
```
$trimmedLog
```

Respond ONLY with strict JSON (no markdown fences) with these exact keys:
{
  "filePath": "exact relative path from the list above",
  "errorCauseBn": "short Bengali explanation of what caused the error (1-2 sentences)"
}
""".trimIndent()

            val diagJsonText = callGemini(apiKey, model, diagnosePrompt, jsonMode = true)
            val diagObj = parseJson(diagJsonText)
            val targetPath = diagObj.optString("filePath").trim()
            val errorCause = diagObj.optString("errorCauseBn")
                .ifBlank { "বিল্ড লগে ত্রুটি পাওয়া গেছে।" }

            if (targetPath.isBlank()) {
                throw IOException("Gemini সমস্যাওয়ালা ফাইলটি শনাক্ত করতে পারেনি।")
            }

            // নিরাপত্তা: ওয়ার্কফ্লো ও কীস্টোর ফাইল Gemini বদলাতে পারবে না
            if (targetPath.startsWith(".github/") ||
                targetPath.endsWith(".jks") ||
                targetPath.endsWith(".keystore")
            ) {
                throw IOException("এই ফাইলটি ($targetPath) স্বয়ংক্রিয়ভাবে বদলানো নিরাপদ নয়।")
            }

            // 3. Fetch the exact current content of that file from GitHub
            val originalContent = gitHubClient.getFileContent(owner, repo, targetPath, branch)
                .getOrElse {
                    throw IOException("ফাইল পড়া যায়নি ($targetPath): ${it.message}")
                }.first

            // 4. Ask Gemini to produce the complete fixed file content
            val fixPrompt = """
You are an expert Android Gradle & Kotlin build engineer.
Fix the build error in the file below based on the GitHub Actions failure log.

Error cause: $errorCause
File path: $targetPath

Current file content:
```
$originalContent
```

Build failure log (tail):
```
$trimmedLog
```

Respond ONLY with strict JSON (no markdown fences) with these exact keys:
{
  "summaryBn": "short Bengali summary of the exact fix applied (1-2 sentences)",
  "fixedContent": "the COMPLETE corrected file content (ready to replace the file verbatim)"
}
""".trimIndent()

            val fixJsonText = callGemini(apiKey, model, fixPrompt, jsonMode = true)
            val fixObj = parseJson(fixJsonText)
            val fixedContent = fixObj.optString("fixedContent")
            val summaryBn = fixObj.optString("summaryBn")
                .ifBlank { "$targetPath ফাইলটি ঠিক করা হয়েছে।" }

            if (fixedContent.isBlank()) {
                throw IOException("Gemini ঠিক করা কোড তৈরি করতে পারেনি।")
            }

            GeminiFixProposal(
                filePath = targetPath,
                summaryBn = summaryBn,
                errorCauseBn = errorCause,
                fixedContent = fixedContent
            )
        }
    }

    private fun callGemini(
        apiKey: String,
        model: String,
        prompt: String,
        jsonMode: Boolean
    ): String {
        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"
        val payload = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", prompt))
                    )
                )
            )
            if (jsonMode) {
                put(
                    "generationConfig",
                    JSONObject().apply {
                        put("responseMimeType", "application/json")
                        put("temperature", 0.2)
                    }
                )
            }
        }

        val req = Request.Builder()
            .url(endpoint)
            .header("x-goog-api-key", apiKey)
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val apiMsg = runCatching {
                    JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
                }.getOrDefault("").take(160)
                val hint = when (resp.code) {
                    401, 403 -> "Gemini API কী সঠিক নয় বা অনুমতি নেই।"
                    404 -> "Gemini মডেলের নাম ভুল ($model)। সেটিংসে মডেল বদলান।"
                    400 -> "Gemini অনুরোধ গ্রহণ করেনি: $apiMsg"
                    429 -> "Gemini API রেট লিমিট হয়েছে। কিছুক্ষণ পরে চেষ্টা করুন।"
                    else -> "Gemini API ত্রুটি (HTTP ${resp.code})"
                }
                throw IOException(hint)
            }
            val root = JSONObject(body)
            val candidates = root.optJSONArray("candidates")
                ?: throw IOException("Gemini থেকে কোনো উত্তর আসেনি।")
            val first = candidates.optJSONObject(0)
                ?: throw IOException("Gemini থেকে খালি উত্তর এসেছে।")
            if (first.optString("finishReason") == "MAX_TOKENS") {
                throw IOException("ফাইলটি অনেক বড় হওয়ায় Gemini পুরো কোড দিতে পারেনি।")
            }
            val parts = first.optJSONObject("content")?.optJSONArray("parts")
                ?: throw IOException("Gemini রেসপন্স পড়তে ব্যর্থ।")
            return parts.optJSONObject(0)?.optString("text").orEmpty()
        }
    }

    private fun parseJson(raw: String): JSONObject = try {
        JSONObject(stripCodeFences(raw))
    } catch (e: JSONException) {
        throw IOException("Gemini-র উত্তর পড়া যায়নি। আবার চেষ্টা করুন।")
    }

    private fun stripCodeFences(raw: String): String {
        var text = raw.trim()
        if (text.startsWith("```json")) text = text.removePrefix("```json")
        else if (text.startsWith("```")) text = text.removePrefix("```")
        if (text.endsWith("```")) text = text.removeSuffix("```")
        return text.trim()
    }
}
