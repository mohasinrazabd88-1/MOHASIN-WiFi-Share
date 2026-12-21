package com.example.data.remote

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.example.core.ExtractedProjectFile
import com.example.core.SodiumSealedBox
import com.example.core.WorkflowTemplates
import com.example.data.local.SecurePreferences
import com.example.data.local.StoredKeystore
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

class GitHubClient(private val securePrefs: SecurePreferences) {

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val okHttp: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(90, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val token = securePrefs.getGithubToken()
            val reqBuilder = chain.request().newBuilder()
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", "MohasinBuilder-Android/1.0")
            if (token.isNotBlank()) {
                reqBuilder.header("Authorization", "Bearer $token")
            }
            chain.proceed(reqBuilder.build())
        }
        .build()

    // Separate client without Authorization header for pre-signed S3/Azure redirect URLs
    private val downloadClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val api: GitHubApiService = Retrofit.Builder()
        .baseUrl("https://api.github.com/")
        .client(okHttp)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(GitHubApiService::class.java)

    suspend fun verifyToken(): Result<GitHubUser> = withContext(Dispatchers.IO) {
        callSafely { api.getCurrentUser() }
    }

    suspend fun listRepos(): Result<List<GitHubRepo>> = withContext(Dispatchers.IO) {
        callSafely { api.listRepos() }
    }

    suspend fun createRepo(name: String, isPrivate: Boolean, description: String): Result<GitHubRepo> =
        withContext(Dispatchers.IO) {
            callSafely {
                api.createRepo(
                    CreateRepoRequest(
                        name = name,
                        description = description,
                        isPrivate = isPrivate,
                        autoInit = false
                    )
                )
            }
        }

    /**
     * Pushes all extracted project files atomically via Git Data API.
     * Automatically initializes empty repositories with a first commit before pushing.
     */
    suspend fun pushProjectFiles(
        owner: String,
        repo: String,
        branch: String,
        files: List<ExtractedProjectFile>,
        commitMessage: String,
        onProgress: (pushed: Int, total: Int, currentFile: String) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val headSha = ensureBranchExists(owner, repo, branch)

            // Upload blobs sequentially to stay friendly to GitHub secondary rate limits
            val treeEntries = mutableListOf<GitTreeEntryInput>()
            val total = files.size
            files.forEachIndexed { idx, projectFile ->
                onProgress(idx + 1, total, projectFile.relativePath)
                val bytes = projectFile.file.readBytes()
                val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
                val blobRes = unwrap(
                    api.createBlob(
                        owner,
                        repo,
                        CreateBlobRequest(content = encoded, encoding = "base64")
                    )
                )
                val mode = if (projectFile.relativePath == "gradlew" ||
                    projectFile.relativePath.endsWith(".sh")
                ) {
                    "100755"
                } else {
                    "100644"
                }
                treeEntries.add(
                    GitTreeEntryInput(
                        path = projectFile.relativePath,
                        mode = mode,
                        type = "blob",
                        sha = blobRes.sha
                    )
                )
            }

            // Do NOT pass base_tree so stale files from old ZIPs are cleanly replaced
            val treeRes = unwrap(
                api.createTree(
                    owner,
                    repo,
                    CreateTreeRequest(baseTree = null, tree = treeEntries)
                )
            )
            val commitRes = unwrap(
                api.createCommit(
                    owner,
                    repo,
                    CreateCommitRequest(
                        message = commitMessage,
                        tree = treeRes.sha,
                        parents = listOf(headSha)
                    )
                )
            )
            unwrap(
                api.updateRef(
                    owner,
                    repo,
                    branch,
                    UpdateRefRequest(sha = commitRes.sha, force = true)
                )
            )
            commitRes.sha
        }
    }

    private suspend fun ensureBranchExists(owner: String, repo: String, branch: String): String {
        val refResponse = api.getRef(owner, repo, branch)
        if (refResponse.isSuccessful) {
            return refResponse.body()?.refObject?.sha
                ?: throw IOException("ব্রাঞ্চ SHA পাওয়া যায়নি")
        }
        if (refResponse.code() == 404 || refResponse.code() == 409) {
            // Empty repo: bootstrap with README.md via Contents API
            val readme = "# $repo\n\nManaged by Mohasin Builder.\n"
            val initB64 = Base64.encodeToString(readme.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            val initRes = unwrap(
                api.putContent(
                    owner = owner,
                    repo = repo,
                    path = "README.md",
                    request = PutContentRequest(
                        message = "Initial commit by Mohasin Builder",
                        content = initB64,
                        branch = branch
                    )
                )
            )
            return initRes.commit?.sha
                ?: unwrap(api.getRef(owner, repo, branch)).refObject.sha
        }
        throw buildApiException(refResponse.code(), refResponse.errorBody()?.string())
    }

    suspend fun uploadKeystoreSecrets(
        owner: String,
        repo: String,
        keystore: StoredKeystore
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val publicKeyRes = unwrap(api.getActionsPublicKey(owner, repo))
            val recipientKey = Base64.decode(publicKeyRes.key, Base64.DEFAULT)

            val keystoreB64 = Base64.encodeToString(keystore.keystoreBytes, Base64.NO_WRAP)
            val secrets = mapOf(
                "KEYSTORE_BASE64" to keystoreB64,
                "KEYSTORE_PASSWORD" to keystore.storePassword,
                "KEY_ALIAS" to keystore.keyAlias,
                "KEY_PASSWORD" to keystore.keyPassword
            )

            for ((name, value) in secrets) {
                val sealed = SodiumSealedBox.seal(value.toByteArray(Charsets.UTF_8), recipientKey)
                val encryptedB64 = Base64.encodeToString(sealed, Base64.NO_WRAP)
                val res = api.putActionsSecret(
                    owner = owner,
                    repo = repo,
                    secretName = name,
                    request = PutSecretRequest(
                        encryptedValue = encryptedB64,
                        keyId = publicKeyRes.keyId
                    )
                )
                if (!res.isSuccessful) {
                    throw buildApiException(res.code(), res.errorBody()?.string())
                }
            }
        }
    }

    suspend fun putWorkflowFile(
        owner: String,
        repo: String,
        branch: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val yaml = WorkflowTemplates.generateBuildWorkflow()
            val encoded = Base64.encodeToString(yaml.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            val encodedPath = encodeRepoPath(WorkflowTemplates.WORKFLOW_PATH)
            val existingSha = api.getContent(owner, repo, encodedPath, branch)
                .takeIf { it.isSuccessful }
                ?.body()?.sha

            val res = unwrap(
                api.putContent(
                    owner = owner,
                    repo = repo,
                    path = encodedPath,
                    request = PutContentRequest(
                        message = "Add Mohasin Builder GitHub Actions workflow",
                        content = encoded,
                        branch = branch,
                        sha = existingSha
                    )
                )
            )
            res.commit?.sha.orEmpty()
        }
    }

    suspend fun dispatchBuildWorkflow(
        owner: String,
        repo: String,
        branch: String,
        inputs: Map<String, String> = emptyMap()
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            var lastError: IOException? = null
            repeat(6) { attempt ->
                val res = api.dispatchWorkflow(
                    owner = owner,
                    repo = repo,
                    workflowId = WorkflowTemplates.WORKFLOW_FILE_NAME,
                    request = WorkflowDispatchRequest(ref = branch, inputs = inputs)
                )
                if (res.isSuccessful) {
                    return@runCatching
                }
                val code = res.code()
                val errBody = res.errorBody()?.string()
                val apiError = buildApiException(code, errBody)
                lastError = apiError
                if (code == 404 && attempt < 5) {
                    kotlinx.coroutines.delay(3_000L)
                } else {
                    throw apiError
                }
            }
            throw lastError ?: IOException("GitHub Actions ওয়ার্কফ্লো শুরু করা যায়নি।")
        }
    }

    suspend fun listWorkflowRuns(owner: String, repo: String): Result<List<WorkflowRun>> =
        withContext(Dispatchers.IO) {
            callSafely { api.listWorkflowRuns(owner, repo, perPage = 10) }
                .map { it.workflowRuns }
        }

    suspend fun getWorkflowRun(owner: String, repo: String, runId: Long): Result<WorkflowRun> =
        withContext(Dispatchers.IO) {
            callSafely { api.getWorkflowRun(owner, repo, runId) }
        }

    suspend fun listWorkflowJobs(owner: String, repo: String, runId: Long): Result<List<WorkflowJob>> =
        withContext(Dispatchers.IO) {
            callSafely { api.listWorkflowJobs(owner, repo, runId) }
                .map { it.jobs }
        }

    suspend fun rerunWorkflow(owner: String, repo: String, runId: Long): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val res = api.rerunWorkflow(owner, repo, runId)
                if (!res.isSuccessful) {
                    throw buildApiException(res.code(), res.errorBody()?.string())
                }
            }
        }

    suspend fun fetchRunFailureLogs(owner: String, repo: String, runId: Long): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val jobs = unwrap(api.listWorkflowJobs(owner, repo, runId)).jobs
                val failedJob = jobs.firstOrNull { it.conclusion == "failure" }
                    ?: jobs.lastOrNull()
                    ?: return@runCatching "কোনো বিল্ড জব লগ পাওয়া যায়নি।"

                val logUrl = "https://api.github.com/repos/$owner/$repo/actions/jobs/${failedJob.id}/logs"
                val noRedirectClient = okHttp.newBuilder()
                    .followRedirects(false)
                    .followSslRedirects(false)
                    .build()
                val directOrRedirect = noRedirectClient.newCall(
                    Request.Builder().url(logUrl).build()
                ).execute().use { resp ->
                    when {
                        resp.code in 301..308 -> resp.header("Location")
                            ?: return@runCatching "লগ ডাউনলোড লিংক পাওয়া যায়নি।"
                        resp.isSuccessful -> {
                            val inline = resp.body?.string().orEmpty()
                            return@runCatching formatLogTail(inline)
                        }
                        else -> return@runCatching "লগ আনতে ব্যর্থ (HTTP ${resp.code})।"
                    }
                }
                downloadClient.newCall(
                    Request.Builder().url(directOrRedirect).build()
                ).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return@runCatching "লগ আনতে ব্যর্থ (HTTP ${resp.code})।"
                    }
                    formatLogTail(resp.body?.string().orEmpty())
                }
            }
        }

    private fun formatLogTail(raw: String): String = when {
        raw.isBlank() -> "লগ খালি রয়েছে।"
        raw.length > 24_000 -> "...(আগের অংশ সংক্ষিপ্ত করা হয়েছে)...\n" + raw.takeLast(24_000)
        else -> raw
    }

    suspend fun listArtifacts(owner: String, repo: String, runId: Long): Result<List<GitHubArtifact>> =
        withContext(Dispatchers.IO) {
            callSafely { api.listArtifacts(owner, repo, runId) }
                .map { it.artifacts.filter { a -> !a.expired } }
        }

    /**
     * Downloads a GitHub Actions artifact ZIP, extracts the inner APK/AAB file on the fly,
     * and streams it directly to the user's chosen SAF document Uri.
     */
    suspend fun downloadArtifactToUri(
        context: Context,
        owner: String,
        repo: String,
        artifactId: Long,
        targetUri: Uri,
        expectedExtension: String
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val token = securePrefs.getGithubToken()
            val url = "https://api.github.com/repos/$owner/$repo/actions/artifacts/$artifactId/zip"

            val noRedirectClient = okHttp.newBuilder()
                .followRedirects(false)
                .followSslRedirects(false)
                .build()

            val initialReq = Request.Builder().url(url).build()
            val downloadUrl = noRedirectClient.newCall(initialReq).execute().use { resp ->
                if (resp.code in 301..308) {
                    resp.header("Location")
                        ?: throw IOException("ডাউনলোড লিংক পাওয়া যায়নি")
                } else if (resp.isSuccessful) {
                    url
                } else {
                    throw buildApiException(resp.code, resp.body?.string())
                }
            }

            val finalReqBuilder = Request.Builder().url(downloadUrl)
            if (downloadUrl == url && token.isNotBlank()) {
                finalReqBuilder.header("Authorization", "Bearer $token")
            }

            downloadClient.newCall(finalReqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw buildApiException(resp.code, "Artifact download failed")
                }
                val bodyStream = resp.body?.byteStream()
                    ?: throw IOException("খালি ডাউনলোড রেসপন্স")
                val outStream = context.contentResolver.openOutputStream(targetUri)
                    ?: throw IOException("ফাইল সেভ করা যায়নি")

                var bytesWritten = 0L
                ZipInputStream(bodyStream.buffered()).use { zis ->
                    var matched = false
                    while (true) {
                        val entry = zis.nextEntry ?: break
                        if (!entry.isDirectory &&
                            entry.name.lowercase().endsWith(expectedExtension.lowercase())
                        ) {
                            outStream.use { fos ->
                                val buf = ByteArray(16 * 1024)
                                while (true) {
                                    val r = zis.read(buf)
                                    if (r <= 0) break
                                    fos.write(buf, 0, r)
                                    bytesWritten += r
                                }
                            }
                            matched = true
                            break
                        }
                        zis.closeEntry()
                    }
                    if (!matched) {
                        outStream.close()
                        throw IOException("আর্টিফ্যাক্টে $expectedExtension ফাইল পাওয়া যায়নি।")
                    }
                }
                bytesWritten
            }
        }
    }

    suspend fun listRepoFiles(
        owner: String,
        repo: String,
        branch: String
    ): Result<List<GitTreeEntry>> = withContext(Dispatchers.IO) {
        callSafely { api.getTree(owner, repo, branch, recursive = 1) }
            .map { res -> res.tree.filter { it.type == "blob" }.sortedBy { it.path } }
    }

    suspend fun getFileContent(
        owner: String,
        repo: String,
        path: String,
        branch: String
    ): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val encodedPath = encodeRepoPath(path)
            val file = unwrap(api.getContent(owner, repo, encodedPath, branch))
            val rawB64 = file.content.orEmpty().replace("\n", "").replace("\r", "")
            val text = if (rawB64.isNotBlank()) {
                String(Base64.decode(rawB64, Base64.DEFAULT), Charsets.UTF_8)
            } else {
                ""
            }
            val sha = file.sha.orEmpty()
            Pair(text, sha)
        }
    }

    suspend fun commitSingleFile(
        owner: String,
        repo: String,
        branch: String,
        path: String,
        contentBytes: ByteArray,
        commitMessage: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val encodedPath = encodeRepoPath(path)
            val existingSha = api.getContent(owner, repo, encodedPath, branch)
                .takeIf { it.isSuccessful }
                ?.body()?.sha
            val encoded = Base64.encodeToString(contentBytes, Base64.NO_WRAP)
            val res = unwrap(
                api.putContent(
                    owner = owner,
                    repo = repo,
                    path = encodedPath,
                    request = PutContentRequest(
                        message = commitMessage,
                        content = encoded,
                        branch = branch,
                        sha = existingSha
                    )
                )
            )
            res.commit?.sha.orEmpty()
        }
    }

    private fun encodeRepoPath(path: String): String =
        path.trimStart('/').split('/').joinToString("/") { segment ->
            java.net.URLEncoder.encode(segment, Charsets.UTF_8.name()).replace("+", "%20")
        }

    private suspend fun <T> callSafely(block: suspend () -> Response<T>): Result<T> =
        runCatching { unwrap(block()) }

    private fun <T> unwrap(response: Response<T>): T {
        if (response.isSuccessful) {
            return response.body() ?: throw IOException("GitHub থেকে খালি উত্তর এসেছে।")
        }
        throw buildApiException(response.code(), response.errorBody()?.string())
    }

    private fun buildApiException(code: Int, rawError: String?): IOException {
        val hint = when (code) {
            401 -> "GitHub টোকেন সঠিক নয় বা মেয়াদ শেষ হয়েছে। সেটিংসে গিয়ে নতুন টোকেন দিন।"
            403 -> "অনুমতি নেই (repo ও workflow পারমিশন চেক করুন) অথবা API রেট লিমিট হয়েছে।"
            404 -> "রিপোজিটরি বা ফাইলটি পাওয়া যায়নি।"
            422 -> "রিকোয়েস্টটি বৈধ নয় (নাম বা ফাইল চেক করুন)।"
            else -> "GitHub API ত্রুটি (HTTP $code)"
        }
        val detail = rawError?.take(180)?.takeIf { it.isNotBlank() }?.let { "\n$it" }.orEmpty()
        return IOException("$hint$detail")
    }
}
