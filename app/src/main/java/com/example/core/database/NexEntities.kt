package com.example.core.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val packageName: String,
    val projectType: String,
    val language: String,
    val framework: String,
    val agpVersion: String,
    val gradleVersion: String,
    val minSdk: Int,
    val targetSdk: Int,
    val isCompose: Boolean,
    val rootPath: String,
    val fileCount: Int,
    val sizeBytes: Long,
    val buildStatus: String,
    val sourceOrigin: String, // "AI_GENERATED", "TEMPLATE", "ZIP_IMPORT"
    val createdAt: Long,
    val lastModified: Long
)

@Entity(tableName = "snapshots")
data class SnapshotEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val label: String,
    val zipPath: String,
    val sizeBytes: Long,
    val fileCount: Int,
    val createdAt: Long
)

@Entity(tableName = "build_records")
data class BuildRecordEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val projectName: String,
    val taskType: String,
    val status: String, // "PREFLIGHT_OK", "TOOLCHAIN_MISSING", "FAILED", "CANCELLED", "SUCCESS"
    val startedAt: Long,
    val durationMs: Long,
    val logPath: String,
    val errorCount: Int,
    val warningCount: Int,
    val summary: String
)

@Entity(tableName = "artifacts")
data class ArtifactEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val projectName: String,
    val type: String, // "DEBUG_APK", "RELEASE_APK", "AAB", "BUILD_REPORT", "BUILD_LOG", "PROJECT_ZIP"
    val fileName: String,
    val filePath: String,
    val sizeBytes: Long,
    val sha256: String,
    val packageName: String,
    val versionName: String,
    val createdAt: Long
)

@Entity(tableName = "ai_messages")
data class AiMessageEntity(
    @PrimaryKey val id: String,
    val projectId: String, // "global" if not scoped to a project
    val role: String, // "user", "model", "system"
    val content: String,
    val modelUsed: String,
    val createdAt: Long,
    val appliedPatchCount: Int = 0
)

@Entity(tableName = "runtime_components")
data class RuntimeComponentEntity(
    @PrimaryKey val id: String,
    val name: String,
    val category: String,
    val version: String,
    val abi: String,
    val required: Boolean,
    val status: String, // "NOT_INSTALLED", "INSTALLED", "VERIFIED", "INCOMPATIBLE", "CORRUPTED"
    val installPath: String,
    val expectedSha256: String,
    val verifiedSha256: String,
    val sizeBytes: Long,
    val updatedAt: Long,
    val notes: String
)
