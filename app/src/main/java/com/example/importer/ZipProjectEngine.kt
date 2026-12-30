package com.example.importer

import android.content.Context
import android.net.Uri
import com.example.core.security.PathSecurity
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ZipSecurityReport(
    val archiveName: String,
    val totalEntries: Int,
    val extractedFiles: Int,
    val totalExtractedBytes: Long,
    val blockedPaths: List<String>,
    val bombDetected: Boolean,
    val warningMessage: String? = null
)

data class DetectedProjectMetadata(
    val projectName: String,
    val packageName: String,
    val isAndroidProject: Boolean,
    val hasGradleWrapper: Boolean,
    val hasKotlin: Boolean,
    val hasJava: Boolean,
    val isCompose: Boolean,
    val agpVersion: String,
    val gradleVersion: String,
    val minSdk: Int,
    val targetSdk: Int,
    val detectedDependencies: List<String>,
    val securityReport: ZipSecurityReport
)

class ZipProjectEngine {

    fun importFromUri(
        context: Context,
        uri: Uri,
        archiveDisplayName: String,
        targetDir: File
    ): DetectedProjectMetadata {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Unable to open selected ZIP archive.")
        return stream.use { input ->
            extractAndInspect(input, archiveDisplayName, targetDir)
        }
    }

    fun extractAndInspect(
        inputStream: InputStream,
        archiveDisplayName: String,
        targetDir: File
    ): DetectedProjectMetadata {
        targetDir.deleteRecursively()
        targetDir.mkdirs()

        val security = safeExtract(inputStream, archiveDisplayName, targetDir)
        unwrapSingleRootFolderIfNeeded(targetDir)
        return inspectProjectDirectory(targetDir, archiveDisplayName, security)
    }

    private fun safeExtract(
        inputStream: InputStream,
        archiveDisplayName: String,
        targetDir: File
    ): ZipSecurityReport {
        var entryCount = 0
        var extractedFiles = 0
        var totalBytes = 0L
        val blockedPaths = mutableListOf<String>()
        var bombDetected = false
        var warning: String? = null
        val buffer = ByteArray(8192)

        ZipInputStream(BufferedInputStream(inputStream)).use { zis ->
            while (true) {
                val entry: ZipEntry = zis.nextEntry ?: break
                entryCount++
                if (entryCount > MAX_ENTRIES) {
                    bombDetected = true
                    warning = "Archive exceeded max allowed entry count ($MAX_ENTRIES)."
                    break
                }

                val safeTarget = PathSecurity.resolveSafeChild(targetDir, entry.name)
                if (safeTarget == null) {
                    blockedPaths.add(entry.name)
                    zis.closeEntry()
                    continue
                }

                if (entry.isDirectory) {
                    safeTarget.mkdirs()
                    zis.closeEntry()
                    continue
                }

                safeTarget.parentFile?.mkdirs()
                var entryBytes = 0L
                FileOutputStream(safeTarget).use { fos ->
                    BufferedOutputStream(fos).use { bos ->
                        while (true) {
                            val read = zis.read(buffer)
                            if (read <= 0) break
                            entryBytes += read
                            totalBytes += read
                            if (entryBytes > MAX_SINGLE_FILE_BYTES) {
                                bombDetected = true
                                warning = "Entry '${entry.name}' exceeded single-file limit (25 MB)."
                                break
                            }
                            if (totalBytes > MAX_TOTAL_BYTES) {
                                bombDetected = true
                                warning = "Archive exceeded total extraction limit (150 MB)."
                                break
                            }
                            val compressedSize = entry.compressedSize
                            if (compressedSize > 1024L && entryBytes / compressedSize > MAX_COMPRESSION_RATIO) {
                                bombDetected = true
                                warning = "High compression ratio detected in '${entry.name}' (zip bomb guard)."
                                break
                            }
                            bos.write(buffer, 0, read)
                        }
                    }
                }
                zis.closeEntry()
                if (bombDetected) {
                    safeTarget.delete()
                    break
                }
                extractedFiles++
            }
        }

        if (bombDetected) {
            targetDir.deleteRecursively()
            throw SecurityException(warning ?: "Archive rejected by archive-bomb guard.")
        }

        return ZipSecurityReport(
            archiveName = archiveDisplayName,
            totalEntries = entryCount,
            extractedFiles = extractedFiles,
            totalExtractedBytes = totalBytes,
            blockedPaths = blockedPaths,
            bombDetected = false,
            warningMessage = if (blockedPaths.isNotEmpty()) {
                "Blocked ${blockedPaths.size} unsafe path(s) via Zip Slip protection."
            } else {
                null
            }
        )
    }

    /**
     * GitHub / Android Studio ZIP exports often wrap everything in a single root folder.
     */
    private fun unwrapSingleRootFolderIfNeeded(targetDir: File) {
        val children = targetDir.listFiles()?.filter { it.name != "__MACOSX" }.orEmpty()
        if (children.size == 1 && children.first().isDirectory) {
            val singleRoot = children.first()
            val markerExists = File(singleRoot, "settings.gradle").exists() ||
                File(singleRoot, "settings.gradle.kts").exists() ||
                File(singleRoot, "build.gradle").exists() ||
                File(singleRoot, "build.gradle.kts").exists() ||
                File(singleRoot, "app").isDirectory
            if (markerExists) {
                // Rename the wrapper first so a child with the same name cannot collide with it.
                val wrapper = File(targetDir, "__nex_unwrap__")
                if (!singleRoot.renameTo(wrapper)) return
                val moved = wrapper.listFiles().orEmpty().map { it.renameTo(File(targetDir, it.name)) }
                if (moved.all { it }) wrapper.deleteRecursively()
            }
        }
    }

    fun inspectProjectDirectory(
        root: File,
        fallbackName: String,
        security: ZipSecurityReport
    ): DetectedProjectMetadata {
        val allFiles = root.walkTopDown().filter { it.isFile }.toList()
        val hasKotlin = allFiles.any { it.extension.equals("kt", true) }
        val hasJava = allFiles.any { it.extension.equals("java", true) }
        val hasGradleWrapper = File(root, "gradlew").exists() ||
            File(root, "gradle/wrapper/gradle-wrapper.properties").exists()
        val hasManifest = allFiles.any { it.name == "AndroidManifest.xml" }
        val hasGradle = allFiles.any { it.name == "build.gradle" || it.name == "build.gradle.kts" }

        val gradleFilesText = allFiles
            .filter { it.name == "build.gradle" || it.name == "build.gradle.kts" || it.name == "settings.gradle.kts" || it.name == "libs.versions.toml" }
            .joinToString("\n") { runCatching { it.readText() }.getOrDefault("") }

        val wrapperText = runCatching {
            File(root, "gradle/wrapper/gradle-wrapper.properties").readText()
        }.getOrDefault("")

        val settingsText = runCatching {
            File(root, "settings.gradle.kts").takeIf { it.exists() }?.readText()
                ?: File(root, "settings.gradle").takeIf { it.exists() }?.readText()
                ?: ""
        }.getOrDefault("")

        val isCompose = gradleFilesText.contains("compose = true") ||
            gradleFilesText.contains("androidx.compose") ||
            gradleFilesText.contains("kotlin.plugin.compose")

        val agpVersion = Regex("""(?:com\.android\.application["']?\s*(?:version|:)\s*["']|agp\s*=\s*["'])([0-9]+\.[0-9]+\.[0-9a-zA-Z\-]+)""")
            .find(gradleFilesText)?.groupValues?.get(1) ?: "Unknown"

        val gradleVersion = Regex("""gradle-([0-9]+\.[0-9]+(?:\.[0-9]+)?)-""")
            .find(wrapperText)?.groupValues?.get(1) ?: "Not bundled"

        val rootName = Regex("""rootProject\.name\s*=\s*["']([^"']+)["']""")
            .find(settingsText)?.groupValues?.get(1)
            ?: fallbackName.removeSuffix(".zip").ifBlank { "Imported Project" }

        val pkgName = Regex("""applicationId\s*=\s*["']([^"']+)["']|applicationId\s+["']([^"']+)["']|namespace\s*=\s*["']([^"']+)["']""")
            .find(gradleFilesText)?.let { m ->
                m.groupValues[1].ifBlank { m.groupValues[2].ifBlank { m.groupValues[3] } }
            } ?: "com.imported.app"

        val minSdk = Regex("""minSdk\s*(?:=|\s)\s*(\d+)""").find(gradleFilesText)?.groupValues?.get(1)?.toIntOrNull() ?: 24
        val targetSdk = Regex("""targetSdk\s*(?:=|\s)\s*(\d+)""").find(gradleFilesText)?.groupValues?.get(1)?.toIntOrNull() ?: 35

        val depMatches = Regex("""(?:implementation|api|testImplementation)\s*\(?\s*["']([a-zA-Z0-9._\-]+:[a-zA-Z0-9._\-]+(?::[a-zA-Z0-9._\-]+)?)["']""")
            .findAll(gradleFilesText)
            .map { it.groupValues[1] }
            .distinct()
            .take(20)
            .toList()

        return DetectedProjectMetadata(
            projectName = rootName,
            packageName = pkgName,
            isAndroidProject = hasManifest || hasGradle,
            hasGradleWrapper = hasGradleWrapper,
            hasKotlin = hasKotlin,
            hasJava = hasJava,
            isCompose = isCompose,
            agpVersion = agpVersion,
            gradleVersion = gradleVersion,
            minSdk = minSdk,
            targetSdk = targetSdk,
            detectedDependencies = depMatches,
            securityReport = security
        )
    }

    fun exportProjectToZip(projectDir: File, outputZip: File): File {
        outputZip.parentFile?.mkdirs()
        ZipOutputStream(BufferedOutputStream(FileOutputStream(outputZip))).use { zos ->
            projectDir.walkTopDown().filter { it.isFile }.forEach { file ->
                val rel = file.relativeTo(projectDir).path.replace('\\', '/')
                if (rel.startsWith("build/") || rel.startsWith(".gradle/")) return@forEach
                zos.putNextEntry(ZipEntry(rel))
                FileInputStream(file).use { it.copyTo(zos) }
                zos.closeEntry()
            }
        }
        return outputZip
    }

    companion object {
        const val MAX_ENTRIES = 5_000
        const val MAX_SINGLE_FILE_BYTES = 25L * 1024L * 1024L
        const val MAX_TOTAL_BYTES = 150L * 1024L * 1024L
        const val MAX_COMPRESSION_RATIO = 120L
    }
}
