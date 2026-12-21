package com.example.core

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

data class ZipValidationResult(
    val extractedDir: File,
    val rootPrefixStripped: String,
    val files: List<ExtractedProjectFile>,
    val totalBytes: Long,
    val hasSettingsGradle: Boolean,
    val hasAppBuildGradle: Boolean,
    val hasGradleWrapper: Boolean,
    val detectedProjectName: String,
    val isValid: Boolean,
    val errorMessage: String? = null
)

data class ExtractedProjectFile(
    val relativePath: String,
    val file: File,
    val sizeBytes: Long
)

object ZipProjectManager {

    private const val MAX_ENTRIES = 8000
    private const val MAX_TOTAL_BYTES = 250L * 1024L * 1024L // 250 MB safety cap

    private val IGNORED_SEGMENTS = setOf(
        ".git",
        ".gradle",
        ".idea",
        "__MACOSX",
        "build"
    )

    private val IGNORED_FILENAMES = setOf(
        "local.properties",
        ".DS_Store",
        "Thumbs.db"
    )

    suspend fun extractAndValidate(
        context: Context,
        zipUri: Uri,
        zipDisplayName: String
    ): ZipValidationResult = withContext(Dispatchers.IO) {
        val cacheRoot = File(context.cacheDir, "extracted_projects")
        if (cacheRoot.exists()) cacheRoot.deleteRecursively()
        val tempDir = File(cacheRoot, "raw_${System.currentTimeMillis()}")
        tempDir.mkdirs()

        val canonicalBase = tempDir.canonicalPath + File.separator
        var entryCount = 0
        var totalBytes = 0L

        val input = context.contentResolver.openInputStream(zipUri)
            ?: return@withContext ZipValidationResult(
                extractedDir = tempDir,
                rootPrefixStripped = "",
                files = emptyList(),
                totalBytes = 0L,
                hasSettingsGradle = false,
                hasAppBuildGradle = false,
                hasGradleWrapper = false,
                detectedProjectName = zipDisplayName.removeSuffix(".zip"),
                isValid = false,
                errorMessage = "ZIP ফাইল খোলা যায়নি। আবার সিলেক্ট করুন।"
            )

        try {
            input.use { rawStream ->
                ZipInputStream(rawStream.buffered()).use { zis ->
                    val buffer = ByteArray(8192)
                    while (true) {
                        val entry = zis.nextEntry ?: break
                        entryCount++
                        if (entryCount > MAX_ENTRIES) {
                            return@withContext ZipValidationResult(
                                extractedDir = tempDir,
                                rootPrefixStripped = "",
                                files = emptyList(),
                                totalBytes = totalBytes,
                                hasSettingsGradle = false,
                                hasAppBuildGradle = false,
                                hasGradleWrapper = false,
                                detectedProjectName = zipDisplayName.removeSuffix(".zip"),
                                isValid = false,
                                errorMessage = "ZIP-এ অতিরিক্ত ফাইল রয়েছে (সর্বোচ্চ $MAX_ENTRIES)।"
                            )
                        }

                        val normalized = entry.name.replace('\\', '/').trimStart('/')
                        if (normalized.isBlank() || shouldSkipEntry(normalized)) {
                            zis.closeEntry()
                            continue
                        }

                        val targetFile = File(tempDir, normalized)
                        val canonicalTarget = targetFile.canonicalPath
                        // Strict Zip Slip protection
                        if (!canonicalTarget.startsWith(canonicalBase)) {
                            zis.closeEntry()
                            continue
                        }

                        if (entry.isDirectory) {
                            targetFile.mkdirs()
                        } else {
                            targetFile.parentFile?.mkdirs()
                            FileOutputStream(targetFile).use { fos ->
                                while (true) {
                                    val read = zis.read(buffer)
                                    if (read <= 0) break
                                    totalBytes += read
                                    if (totalBytes > MAX_TOTAL_BYTES) {
                                        return@withContext ZipValidationResult(
                                            extractedDir = tempDir,
                                            rootPrefixStripped = "",
                                            files = emptyList(),
                                            totalBytes = totalBytes,
                                            hasSettingsGradle = false,
                                            hasAppBuildGradle = false,
                                            hasGradleWrapper = false,
                                            detectedProjectName = zipDisplayName.removeSuffix(".zip"),
                                            isValid = false,
                                            errorMessage = "ZIP এক্সট্র্যাক্ট করলে ২৫০ MB সীমা অতিক্রম করছে।"
                                        )
                                    }
                                    fos.write(buffer, 0, read)
                                }
                            }
                        }
                        zis.closeEntry()
                    }
                }
            }
        } catch (e: Exception) {
            return@withContext ZipValidationResult(
                extractedDir = tempDir,
                rootPrefixStripped = "",
                files = emptyList(),
                totalBytes = totalBytes,
                hasSettingsGradle = false,
                hasAppBuildGradle = false,
                hasGradleWrapper = false,
                detectedProjectName = zipDisplayName.removeSuffix(".zip"),
                isValid = false,
                errorMessage = "ZIP এক্সট্র্যাক্ট করতে সমস্যা হয়েছে: ${e.message ?: "অজানা ত্রুটি"}"
            )
        }

        // Automatically detect and strip a single wrapping root folder (e.g., MyApp-main/)
        val rootPrefix = detectSingleWrapperFolder(tempDir)
        val projectRoot = if (rootPrefix.isNotEmpty()) File(tempDir, rootPrefix) else tempDir

        val projectFiles = mutableListOf<ExtractedProjectFile>()
        val rootCanonical = projectRoot.canonicalPath + File.separator
        projectRoot.walkTopDown().forEach { f ->
            if (f.isFile) {
                val rel = f.canonicalPath.removePrefix(rootCanonical).replace('\\', '/')
                if (rel.isNotBlank() && !shouldSkipEntry(rel)) {
                    projectFiles.add(
                        ExtractedProjectFile(
                            relativePath = rel,
                            file = f,
                            sizeBytes = f.length()
                        )
                    )
                }
            }
        }

        val pathsLower = projectFiles.map { it.relativePath.lowercase() }.toSet()
        val hasSettings = "settings.gradle" in pathsLower || "settings.gradle.kts" in pathsLower
        val hasAppBuild = "app/build.gradle" in pathsLower || "app/build.gradle.kts" in pathsLower
        val hasWrapper = "gradlew" in pathsLower &&
            "gradle/wrapper/gradle-wrapper.properties" in pathsLower

        val detectedName = detectProjectName(projectRoot, zipDisplayName, rootPrefix)
        val totalCleanBytes = projectFiles.sumOf { it.sizeBytes }

        val valid = hasSettings && hasAppBuild && projectFiles.isNotEmpty()
        val errorMsg = when {
            projectFiles.isEmpty() -> "ZIP-এ কোনো প্রজেক্ট ফাইল পাওয়া যায়নি।"
            !hasSettings -> "settings.gradle অথবা settings.gradle.kts পাওয়া যায়নি।"
            !hasAppBuild -> "app/build.gradle অথবা app/build.gradle.kts পাওয়া যায়নি।"
            else -> null
        }

        ZipValidationResult(
            extractedDir = projectRoot,
            rootPrefixStripped = rootPrefix,
            files = projectFiles.sortedBy { it.relativePath },
            totalBytes = totalCleanBytes,
            hasSettingsGradle = hasSettings,
            hasAppBuildGradle = hasAppBuild,
            hasGradleWrapper = hasWrapper,
            detectedProjectName = detectedName,
            isValid = valid,
            errorMessage = errorMsg
        )
    }

    private fun shouldSkipEntry(path: String): Boolean {
        val segments = path.split('/').filter { it.isNotBlank() }
        if (segments.isEmpty()) return true
        val fileName = segments.last()
        if (fileName in IGNORED_FILENAMES) return true
        return segments.any { it in IGNORED_SEGMENTS }
    }

    private fun detectSingleWrapperFolder(dir: File): String {
        val children = dir.listFiles()?.filter { it.name != "__MACOSX" }.orEmpty()
        if (children.size == 1 && children[0].isDirectory) {
            return children[0].name
        }
        return ""
    }

    private fun detectProjectName(
        projectRoot: File,
        zipDisplayName: String,
        wrapperName: String
    ): String {
        val settingsFile = listOf("settings.gradle.kts", "settings.gradle")
            .map { File(projectRoot, it) }
            .firstOrNull { it.exists() }
        if (settingsFile != null) {
            val content = runCatching { settingsFile.readText() }.getOrNull().orEmpty()
            val match = Regex("""rootProject\.name\s*=\s*["']([^"']+)["']""").find(content)
            val found = match?.groupValues?.getOrNull(1)?.trim()
            if (!found.isNullOrBlank()) return found
        }
        if (wrapperName.isNotBlank()) return wrapperName
        return zipDisplayName.removeSuffix(".zip").ifBlank { "android-project" }
    }
}
