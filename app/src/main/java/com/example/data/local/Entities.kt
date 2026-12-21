package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class BuildStatus {
    IDLE,
    EXTRACTING,
    PUSHING,
    SETTING_SECRETS,
    ADDING_WORKFLOW,
    BUILDING,
    COLLECTING_ARTIFACTS,
    SUCCESS,
    FAILED
}

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val repoOwner: String,
    val repoName: String,
    val repoFullName: String,
    val isPrivate: Boolean,
    val defaultBranch: String = "main",
    val lastStatus: String = BuildStatus.IDLE.name,
    val lastRunId: Long? = null,
    val lastBuildId: Long? = null,
    val lastCommitSha: String? = null,
    val keystoreGenerated: Boolean = false,
    val keystoreAlias: String = "mohasin_release",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "builds",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("projectId")]
)
data class BuildEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val runId: Long? = null,
    val commitSha: String? = null,
    val status: String = BuildStatus.IDLE.name,
    val stepIndex: Int = 0,
    val stepMessage: String = "",
    val startedAt: Long = System.currentTimeMillis(),
    val finishedAt: Long? = null,
    val logText: String = "",
    val htmlUrl: String = "",
    val debugApkArtifactId: Long? = null,
    val debugApkSize: Long = 0L,
    val releaseApkArtifactId: Long? = null,
    val releaseApkSize: Long = 0L,
    val releaseAabArtifactId: Long? = null,
    val releaseAabSize: Long = 0L
)
