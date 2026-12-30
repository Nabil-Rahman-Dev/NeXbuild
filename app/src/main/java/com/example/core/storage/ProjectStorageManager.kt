package com.example.core.storage

import android.content.Context
import com.example.core.database.SnapshotEntity
import com.example.core.security.PathSecurity
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ProjectFileNode(
    val relativePath: String,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val extension: String
)

data class ProjectSearchHit(
    val relativePath: String,
    val lineNumber: Int,
    val linePreview: String
)

class ProjectStorageManager(private val context: Context) {

    val projectsRoot: File = File(context.filesDir, "projects").apply { mkdirs() }
    val snapshotsRoot: File = File(context.filesDir, "snapshots").apply { mkdirs() }
    val artifactsRoot: File = File(context.filesDir, "artifacts").apply { mkdirs() }
    val exportsRoot: File = File(context.filesDir, "exports").apply { mkdirs() }
    val nelbeRoot: File = File(context.filesDir, "nelbe").apply { mkdirs() }
    val tmpRoot: File = File(context.cacheDir, "nex_tmp").apply { mkdirs() }

    fun getProjectDir(projectId: String): File = File(projectsRoot, projectId).apply { mkdirs() }

    fun writeFiles(projectId: String, files: Map<String, String>): Int {
        val root = getProjectDir(projectId)
        var written = 0
        for ((rawPath, content) in files) {
            val target = PathSecurity.resolveSafeChild(root, rawPath) ?: continue
            target.parentFile?.mkdirs()
            target.writeText(content)
            written++
        }
        return written
    }

    fun writeSingleFile(projectId: String, relativePath: String, content: String): Boolean {
        val root = getProjectDir(projectId)
        val target = PathSecurity.resolveSafeChild(root, relativePath) ?: return false
        target.parentFile?.mkdirs()
        target.writeText(content)
        return true
    }

    fun readFile(projectId: String, relativePath: String): String? {
        val root = getProjectDir(projectId)
        val target = PathSecurity.resolveSafeChild(root, relativePath) ?: return null
        if (!target.exists() || !target.isFile) return null
        return runCatching { target.readText() }.getOrNull()
    }

    fun deleteFile(projectId: String, relativePath: String): Boolean {
        val root = getProjectDir(projectId)
        val target = PathSecurity.resolveSafeChild(root, relativePath) ?: return false
        if (target.canonicalPath == root.canonicalPath) return false
        return if (target.isDirectory) target.deleteRecursively() else target.delete()
    }

    fun listAllFiles(projectId: String): List<ProjectFileNode> {
        val root = getProjectDir(projectId)
        if (!root.exists()) return emptyList()
        val result = mutableListOf<ProjectFileNode>()
        root.walkTopDown()
            .filter { it.canonicalPath != root.canonicalPath }
            .forEach { file ->
                val rel = file.relativeTo(root).path.replace('\\', '/')
                if (rel.startsWith(".git/") || rel.startsWith("build/") || rel.startsWith(".gradle/")) {
                    return@forEach
                }
                result.add(
                    ProjectFileNode(
                        relativePath = rel,
                        name = file.name,
                        isDirectory = file.isDirectory,
                        sizeBytes = if (file.isFile) file.length() else 0L,
                        extension = file.extension.lowercase()
                    )
                )
            }
        return result.sortedWith(compareBy<ProjectFileNode>({ !it.isDirectory }, { it.relativePath.lowercase() }))
    }

    fun countFilesAndBytes(projectDir: File): Pair<Int, Long> {
        var count = 0
        var bytes = 0L
        projectDir.walkTopDown()
            .filter { it.isFile }
            .forEach {
                count++
                bytes += it.length()
            }
        return count to bytes
    }

    fun searchInProject(projectId: String, query: String, maxHits: Int = 80): List<ProjectSearchHit> {
        if (query.isBlank()) return emptyList()
        val root = getProjectDir(projectId)
        val textExtensions = setOf(
            "kt", "java", "xml", "gradle", "kts", "json", "pro", "properties", "md", "txt", "yml", "yaml", "toml"
        )
        val hits = mutableListOf<ProjectSearchHit>()
        val lowerQuery = query.lowercase()
        root.walkTopDown().filter { it.isFile && it.extension.lowercase() in textExtensions && it.length() < 512_000L }
            .forEach { file ->
                if (hits.size >= maxHits) return@forEach
                val rel = file.relativeTo(root).path.replace('\\', '/')
                runCatching {
                    file.useLines { lines ->
                        lines.forEachIndexed { idx, line ->
                            if (hits.size < maxHits && line.lowercase().contains(lowerQuery)) {
                                hits.add(
                                    ProjectSearchHit(
                                        relativePath = rel,
                                        lineNumber = idx + 1,
                                        linePreview = line.trim().take(120)
                                    )
                                )
                            }
                        }
                    }
                }
            }
        return hits
    }

    fun replaceAllInProject(projectId: String, search: String, replacement: String): Int {
        if (search.isEmpty()) return 0
        val root = getProjectDir(projectId)
        val textExtensions = setOf(
            "kt", "java", "xml", "gradle", "kts", "json", "pro", "properties", "md", "txt", "yml", "yaml", "toml"
        )
        var modifiedFiles = 0
        root.walkTopDown().filter { it.isFile && it.extension.lowercase() in textExtensions && it.length() < 512_000L }
            .forEach { file ->
                runCatching {
                    val original = file.readText()
                    if (original.contains(search)) {
                        file.writeText(original.replace(search, replacement))
                        modifiedFiles++
                    }
                }
            }
        return modifiedFiles
    }

    fun duplicateProjectFiles(sourceId: String, targetId: String): Pair<Int, Long> {
        val src = getProjectDir(sourceId)
        val dst = getProjectDir(targetId)
        if (src.exists()) {
            src.copyRecursively(dst, overwrite = true)
        }
        return countFilesAndBytes(dst)
    }

    fun deleteProjectCompletely(projectId: String) {
        File(projectsRoot, projectId).deleteRecursively()
        File(snapshotsRoot, projectId).deleteRecursively()
    }

    fun createSnapshot(projectId: String, label: String): SnapshotEntity {
        val projDir = getProjectDir(projectId)
        val snapDir = File(snapshotsRoot, projectId).apply { mkdirs() }
        val snapId = UUID.randomUUID().toString()
        val zipFile = File(snapDir, "$snapId.zip")
        var fileCount = 0
        ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile))).use { zos ->
            projDir.walkTopDown().filter { it.isFile }.forEach { file ->
                val rel = file.relativeTo(projDir).path.replace('\\', '/')
                zos.putNextEntry(ZipEntry(rel))
                FileInputStream(file).use { it.copyTo(zos) }
                zos.closeEntry()
                fileCount++
            }
        }
        return SnapshotEntity(
            id = snapId,
            projectId = projectId,
            label = label.ifBlank { "Snapshot" },
            zipPath = zipFile.absolutePath,
            sizeBytes = zipFile.length(),
            fileCount = fileCount,
            createdAt = System.currentTimeMillis()
        )
    }

    fun restoreSnapshot(projectId: String, snapshotZipPath: String): Boolean {
        val zipFile = File(snapshotZipPath)
        if (!zipFile.exists()) return false
        val projDir = getProjectDir(projectId)
        // Extract beside the project first; the current files are replaced only on success.
        val staging = File(projectsRoot, "$projectId.restore").apply { deleteRecursively(); mkdirs() }
        val previous = File(projectsRoot, "$projectId.old")
        return try {
            ZipInputStream(FileInputStream(zipFile)).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    val safeFile = PathSecurity.resolveSafeChild(staging, entry.name) ?: continue
                    if (entry.isDirectory) {
                        safeFile.mkdirs()
                    } else {
                        safeFile.parentFile?.mkdirs()
                        FileOutputStream(safeFile).use { out -> zis.copyTo(out) }
                    }
                    zis.closeEntry()
                }
            }
            check(!staging.listFiles().isNullOrEmpty()) { "Empty snapshot" }
            previous.deleteRecursively()
            check(projDir.renameTo(previous)) { "Could not move current project" }
            if (!staging.renameTo(projDir)) {
                previous.renameTo(projDir)
                error("Could not activate snapshot")
            }
            previous.deleteRecursively()
            true
        } catch (_: Exception) {
            staging.deleteRecursively()
            false
        }
    }

    fun clearTempCache(): Long {
        var reclaimed = 0L
        tmpRoot.walkTopDown().filter { it.isFile }.forEach {
            reclaimed += it.length()
            it.delete()
        }
        File(context.cacheDir, "share").deleteRecursively()
        return reclaimed
    }

    fun getTotalStorageBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        var sum = 0L
        dir.walkTopDown().filter { it.isFile }.forEach { sum += it.length() }
        return sum
    }
}
