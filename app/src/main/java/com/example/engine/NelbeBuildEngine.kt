package com.example.engine

import android.os.Build
import com.example.core.database.ArtifactEntity
import com.example.core.database.BuildRecordEntity
import com.example.core.database.ProjectEntity
import com.example.core.database.RuntimeComponentEntity
import com.example.core.storage.ProjectStorageManager
import com.example.core.storage.Sha256Util
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class BuildTaskType(val label: String, val gradleTask: String) {
    PREFLIGHT_VALIDATE("Pre-Flight Validate", "validate"),
    DEBUG_APK("Debug APK", "assembleDebug"),
    RELEASE_APK("Release APK", "assembleRelease"),
    BUNDLE_AAB("Release AAB", "bundleRelease"),
    GRADLE_CLEAN("Gradle Clean", "clean"),
    GRADLE_REBUILD("Clean & Rebuild", "clean assembleDebug")
}

data class BuildExecutionOutput(
    val record: BuildRecordEntity,
    val logs: List<DiagnosticLogEntry>,
    val generatedArtifacts: List<ArtifactEntity>
)

/**
 * NELBE — NexBuild Embedded Local Build Engine.
 * Executes real static pre-flight diagnostics and, when a compatible ARM64 native
 * toolchain is installed and verified, invokes Gradle/javac/aapt2 in a sandboxed
 * ProcessBuilder with stripped environment variables and cancellation support.
 * Never fabricates APK build success when the native toolchain is absent.
 */
class NelbeBuildEngine(
    private val storage: ProjectStorageManager,
    private val runtimeManager: NelbeRuntimeManager,
    private val deviceInspector: DeviceCapabilityInspector,
    private val analyzer: ProjectStaticAnalyzer = ProjectStaticAnalyzer(),
    private val onDevice: OnDeviceApkBuilder? = null,
    private val linux: LinuxEnvironment? = null,
    private val signApk: ((File, File) -> Unit)? = null
) {
    @Volatile
    private var activeProcess: Process? = null

    fun cancelActiveBuild() {
        linux?.cancel()
        runCatching {
            activeProcess?.let {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) it.destroyForcibly() else it.destroy()
            }
        }
        activeProcess = null
    }

    suspend fun runTask(
        project: ProjectEntity,
        taskType: BuildTaskType,
        components: List<RuntimeComponentEntity>,
        maxRamMb: Int,
        thermalGuard: Boolean,
        onLog: (DiagnosticLogEntry) -> Unit
    ): BuildExecutionOutput = withContext(Dispatchers.IO) {
        val startedAt = System.currentTimeMillis()
        val logs = mutableListOf<DiagnosticLogEntry>()
        val artifacts = mutableListOf<ArtifactEntity>()

        fun emit(sev: LogSeverity, tag: String, msg: String, file: String? = null) {
            val entry = DiagnosticLogEntry(System.currentTimeMillis(), sev, tag, file, msg)
            logs.add(entry)
            onLog(entry)
        }

        val telemetry = deviceInspector.snapshot()
        emit(LogSeverity.INFO, "NELBE", "Starting ${taskType.label} for '${project.name}' (${project.packageName})")
        emit(
            LogSeverity.INFO,
            "DEVICE",
            "Host: ${telemetry.primaryAbi} | ${telemetry.androidVersion} | ${telemetry.cpuCores} cores | RAM free: ${telemetry.availableRamMb}/${telemetry.totalRamMb} MB | Disk free: ${telemetry.freeStorageMb} MB | Thermal: ${telemetry.thermalStatusLabel}"
        )

        if (thermalGuard && telemetry.isThermallyThrottled) {
            emit(LogSeverity.WARN, "THERMAL", "Device thermal state is '${telemetry.thermalStatusLabel}'. Build paused or throttled for safety.")
        }

        if (telemetry.availableRamMb in 1..400) {
            emit(LogSeverity.WARN, "MEMORY", "Available RAM is low (${telemetry.availableRamMb} MB). Heap capped conservatively.")
        }

        currentCoroutineContext().ensureActive()

        val projectDir = storage.getProjectDir(project.id)
        if (!projectDir.exists() || projectDir.listFiles().isNullOrEmpty()) {
            emit(LogSeverity.ERROR, "FS", "Project directory is empty or missing.")
            val record = persistBuildRecord(project, taskType, "FAILED", startedAt, logs, "Project files missing.")
            return@withContext BuildExecutionOutput(record.first, logs, listOfNotNull(record.second))
        }

        // Phase 1: Real static analysis (XML PullParser, manifest, brace balance, secrets)
        emit(LogSeverity.INFO, "PREFLIGHT", "Running real structural, XML, syntax, and secret diagnostics…")
        val analysis = analyzer.analyzeProject(projectDir)
        analysis.errors.forEach { logs.add(it); onLog(it) }
        analysis.warnings.forEach { logs.add(it); onLog(it) }
        analysis.info.forEach { logs.add(it); onLog(it) }

        currentCoroutineContext().ensureActive()

        if (taskType == BuildTaskType.PREFLIGHT_VALIDATE) {
            val status = if (analysis.errors.isEmpty()) "PREFLIGHT_OK" else "FAILED"
            val summary = if (analysis.errors.isEmpty()) {
                "Pre-flight validation passed (${analysis.scannedFiles} files, ${analysis.warnings.size} warning(s))."
            } else {
                "Validation found ${analysis.errors.size} error(s) and ${analysis.warnings.size} warning(s)."
            }
            val (record, logArtifact) = persistBuildRecord(project, taskType, status, startedAt, logs, summary)
            if (logArtifact != null) artifacts.add(logArtifact)
            return@withContext BuildExecutionOutput(record, logs, artifacts)
        }

        if (analysis.errors.isNotEmpty()) {
            emit(LogSeverity.ERROR, "NELBE", "Aborting ${taskType.label}: resolve ${analysis.errors.size} static validation error(s) first (use Gemini AI Error Fixer).")
            val (record, logArtifact) = persistBuildRecord(
                project, taskType, "FAILED", startedAt, logs,
                "Blocked by ${analysis.errors.size} validation error(s)."
            )
            if (logArtifact != null) artifacts.add(logArtifact)
            return@withContext BuildExecutionOutput(record, logs, artifacts)
        }

        if (thermalGuard && telemetry.isThermallyThrottled) {
            emit(LogSeverity.ERROR, "THERMAL", "Build stopped by thermal guard. Let the device cool and retry.")
            val (record, logArtifact) = persistBuildRecord(project, taskType, "FAILED", startedAt, logs, "Stopped by thermal guard.")
            if (logArtifact != null) artifacts.add(logArtifact)
            return@withContext BuildExecutionOutput(record, logs, artifacts)
        }

        // Full Gradle build (Kotlin, Compose, NDK) inside the Linux environment, once installed.
        val envTask = taskType == BuildTaskType.DEBUG_APK || taskType == BuildTaskType.RELEASE_APK ||
            taskType == BuildTaskType.GRADLE_REBUILD
        if (linux != null && linux.isReady && envTask) {
            val release = taskType == BuildTaskType.RELEASE_APK
            val variant = if (release) "release" else "debug"
            var status = "FAILED"
            var summary = "Gradle build failed."
            try {
                File(projectDir, "local.properties").writeText("sdk.dir=/opt/android-sdk\n")
                val outputs = File(projectDir, "app/build/outputs/apk/$variant")
                outputs.deleteRecursively()
                // A project's own wrapper pins the Gradle version it needs.
                val gradle = if (File(projectDir, "gradle/wrapper/gradle-wrapper.jar").exists()) "bash ./gradlew"
                else "/opt/gradle-8.10.2/bin/gradle"
                val task = if (release) ":app:assembleRelease" else ":app:assembleDebug"
                val code = linux.run("$gradle $task --no-daemon --console=plain", projectDir) {
                    emit(LogSeverity.INFO, "GRADLE", it)
                }
                currentCoroutineContext().ensureActive()
                val built = outputs.listFiles { f -> f.extension == "apk" }?.firstOrNull()
                if (code == 0 && built != null) {
                    val apk = File(storage.artifactsRoot, "${project.id.take(8)}-$variant.apk")
                    if (built.name.contains("unsigned") && signApk != null) signApk.invoke(built, apk)
                    else built.copyTo(apk, overwrite = true)
                    artifacts.add(
                        ArtifactEntity(
                            id = UUID.randomUUID().toString(),
                            projectId = project.id,
                            projectName = project.name,
                            type = if (release) "RELEASE_APK" else "DEBUG_APK",
                            fileName = apk.name,
                            filePath = apk.absolutePath,
                            sizeBytes = apk.length(),
                            sha256 = Sha256Util.hashFile(apk),
                            packageName = project.packageName,
                            versionName = "1.0.0",
                            createdAt = System.currentTimeMillis()
                        )
                    )
                    status = "SUCCESS"
                    summary = "${taskType.label} built with Gradle."
                } else {
                    emit(LogSeverity.ERROR, "GRADLE", "Gradle exited with code $code.")
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                emit(LogSeverity.ERROR, "GRADLE", "${e.javaClass.simpleName}: ${e.message}")
            }
            val (record, logArtifact) = persistBuildRecord(project, taskType, status, startedAt, logs, summary)
            if (logArtifact != null) artifacts.add(logArtifact)
            return@withContext BuildExecutionOutput(record, logs, artifacts)
        }

        // AIDE-style in-app build for Java + XML projects: no downloaded toolchain needed.
        val apkTasks = setOf(BuildTaskType.DEBUG_APK, BuildTaskType.RELEASE_APK, BuildTaskType.GRADLE_REBUILD)
        if (onDevice != null && taskType in apkTasks) {
            val reason = onDevice.unsupportedReason(projectDir)
            if (reason == null) {
                val debug = taskType != BuildTaskType.RELEASE_APK
                val variant = if (debug) "debug" else "release"
                val apk = File(storage.artifactsRoot, "${project.id.take(8)}-$variant.apk")
                var status = "SUCCESS"
                var summary = "${taskType.label} built on device."
                try {
                    onDevice.build(projectDir, File(storage.tmpRoot, "build_${project.id}"), apk, debug) {
                        emit(LogSeverity.INFO, "BUILD", it)
                    }
                    currentCoroutineContext().ensureActive()
                    artifacts.add(
                        ArtifactEntity(
                            id = UUID.randomUUID().toString(),
                            projectId = project.id,
                            projectName = project.name,
                            type = if (debug) "DEBUG_APK" else "RELEASE_APK",
                            fileName = apk.name,
                            filePath = apk.absolutePath,
                            sizeBytes = apk.length(),
                            sha256 = Sha256Util.hashFile(apk),
                            packageName = project.packageName,
                            versionName = "1.0.0",
                            createdAt = System.currentTimeMillis()
                        )
                    )
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    // Throwable: compiler libraries can fail with Errors (missing class, out of memory).
                    status = "FAILED"
                    summary = "On-device build failed."
                    emit(LogSeverity.ERROR, "BUILD", "${e.javaClass.simpleName}: ${e.message}")
                }
                val (record, logArtifact) = persistBuildRecord(project, taskType, status, startedAt, logs, summary)
                if (logArtifact != null) artifacts.add(logArtifact)
                return@withContext BuildExecutionOutput(record, logs, artifacts)
            }
            emit(LogSeverity.WARN, "BUILD", "In-app builder cannot build this project: $reason")
        }

        // Android 10+ forbids executing files from app-private storage when targetSdk >= 29.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            emit(LogSeverity.WARN, "RUNTIME", "On-device APK compilation is not supported on Android 10+: imported binaries cannot be executed. Export the project ZIP and build it in Android Studio or CI.")
            val (record, logArtifact) = persistBuildRecord(
                project, taskType, "TOOLCHAIN_MISSING", startedAt, logs,
                "Pre-flight OK; on-device compile not supported on this Android version."
            )
            if (logArtifact != null) artifacts.add(logArtifact)
            return@withContext BuildExecutionOutput(record, logs, artifacts)
        }

        // Phase 2: Check whether an Android-compatible ARM64 native toolchain is installed & executable
        val isReady = runtimeManager.isFullNativeBuildReady(components)
        val gradleExec = runtimeManager.findExecutable("gradle")
        val javaExec = runtimeManager.findExecutable("java")

        if (!isReady || gradleExec == null || javaExec == null) {
            val missing = components.filter { it.required && it.status != "VERIFIED" }.map { it.name }
            emit(
                LogSeverity.WARN,
                "RUNTIME",
                "Local native APK compilation requires compatible ARM64 runtime components that are not yet installed: ${missing.joinToString(", ")}."
            )
            emit(
                LogSeverity.INFO,
                "RUNTIME",
                "Pre-flight validation PASSED. NexBuild will NOT fabricate a fake APK. Install a verified ARM64 runtime bundle in Runtime Manager or export this project as an Android Studio ZIP."
            )
            val (record, logArtifact) = persistBuildRecord(
                project, taskType, "TOOLCHAIN_MISSING", startedAt, logs,
                "Pre-flight OK; native toolchain missing (${missing.size} required component(s))."
            )
            if (logArtifact != null) artifacts.add(logArtifact)
            return@withContext BuildExecutionOutput(record, logs, artifacts)
        }

        // Phase 3: Real sandboxed ProcessBuilder execution when toolchain IS installed
        val heapMb = maxRamMb.coerceIn(512, telemetry.recommendedGradleHeapMb.coerceAtLeast(512))
        emit(LogSeverity.INFO, "NELBE", "Executing sandboxed Gradle task '${taskType.gradleTask}' (heap -Xmx${heapMb}m)…")

        val pb = ProcessBuilder(
            gradleExec.absolutePath,
            "--no-daemon",
            "--offline",
            *taskType.gradleTask.split(" ").toTypedArray()
        ).directory(projectDir)
            .redirectErrorStream(true)

        val env = pb.environment()
        env.clear()
        env["PATH"] = "/system/bin:/system/xbin"
        env["JAVA_HOME"] = javaExec.parentFile?.parentFile?.absolutePath ?: ""
        env["GRADLE_USER_HOME"] = runtimeManager.gradleHomeDir.absolutePath
        env["ANDROID_HOME"] = File(runtimeManager.toolchainDir, "sdk").absolutePath
        env["TMPDIR"] = storage.tmpRoot.absolutePath
        env["GRADLE_OPTS"] = "-Xmx${heapMb}m -Dfile.encoding=UTF-8"

        return@withContext try {
            val process = pb.start()
            activeProcess = process
            BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val line = reader.readLine() ?: break
                    val sev = when {
                        line.contains("ERROR", true) || line.contains("FAILED", true) || line.startsWith("e: ") -> LogSeverity.ERROR
                        line.contains("WARN", true) || line.startsWith("w: ") -> LogSeverity.WARN
                        else -> LogSeverity.INFO
                    }
                    emit(sev, "GRADLE", line)
                }
            }
            val exitCode = process.waitFor()
            activeProcess = null
            val status = if (exitCode == 0) "SUCCESS" else "FAILED"
            val summary = if (exitCode == 0) "${taskType.label} completed cleanly (exit 0)." else "${taskType.label} failed (exit $exitCode)."

            // Scan for real compiled APK / AAB output files
            if (exitCode == 0) {
                val outputDir = File(projectDir, "app/build/outputs")
                if (outputDir.exists()) {
                    outputDir.walkTopDown()
                        .filter { it.isFile && it.extension.lowercase() in setOf("apk", "aab") }
                        .forEach { outFile ->
                            val copied = File(storage.artifactsRoot, "${project.id}_${outFile.name}")
                            outFile.copyTo(copied, overwrite = true)
                            val artType = when {
                                outFile.extension.equals("aab", true) -> "AAB"
                                outFile.name.contains("release", true) -> "RELEASE_APK"
                                else -> "DEBUG_APK"
                            }
                            artifacts.add(
                                ArtifactEntity(
                                    id = UUID.randomUUID().toString(),
                                    projectId = project.id,
                                    projectName = project.name,
                                    type = artType,
                                    fileName = outFile.name,
                                    filePath = copied.absolutePath,
                                    sizeBytes = copied.length(),
                                    sha256 = Sha256Util.hashFile(copied),
                                    packageName = project.packageName,
                                    versionName = "1.0.0",
                                    createdAt = System.currentTimeMillis()
                                )
                            )
                        }
                }
            }
            val (record, logArtifact) = persistBuildRecord(project, taskType, status, startedAt, logs, summary)
            if (logArtifact != null) artifacts.add(logArtifact)
            BuildExecutionOutput(record, logs, artifacts)
        } catch (e: kotlinx.coroutines.CancellationException) {
            cancelActiveBuild()
            emit(LogSeverity.WARN, "NELBE", "Build cancelled by user.")
            val (record, logArtifact) = persistBuildRecord(project, taskType, "CANCELLED", startedAt, logs, "Build cancelled.")
            if (logArtifact != null) artifacts.add(logArtifact)
            throw e
        } catch (e: Exception) {
            activeProcess = null
            emit(LogSeverity.ERROR, "NELBE", "Failed launching native build process: ${e.message}")
            val (record, logArtifact) = persistBuildRecord(project, taskType, "FAILED", startedAt, logs, "Runtime execution error: ${e.message}")
            if (logArtifact != null) artifacts.add(logArtifact)
            BuildExecutionOutput(record, logs, artifacts)
        }
    }

    private fun persistBuildRecord(
        project: ProjectEntity,
        taskType: BuildTaskType,
        status: String,
        startedAt: Long,
        logs: List<DiagnosticLogEntry>,
        summary: String
    ): Pair<BuildRecordEntity, ArtifactEntity?> {
        val buildId = UUID.randomUUID().toString()
        val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)
        val logText = logs.joinToString("\n") {
            val f = if (it.filePath != null) " (${it.filePath})" else ""
            "[${timeFormat.format(Date(it.timestampMs))}] [${it.severity}] [${it.tag}]$f ${it.message}"
        }
        val logFile = File(storage.artifactsRoot, "build_${project.id.take(6)}_${System.currentTimeMillis()}.log")
        logFile.writeText(logText)

        val record = BuildRecordEntity(
            id = buildId,
            projectId = project.id,
            projectName = project.name,
            taskType = taskType.label,
            status = status,
            startedAt = startedAt,
            durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L),
            logPath = logFile.absolutePath,
            errorCount = logs.count { it.severity == LogSeverity.ERROR },
            warningCount = logs.count { it.severity == LogSeverity.WARN },
            summary = summary
        )
        val artifact = ArtifactEntity(
            id = UUID.randomUUID().toString(),
            projectId = project.id,
            projectName = project.name,
            type = "BUILD_LOG",
            fileName = logFile.name,
            filePath = logFile.absolutePath,
            sizeBytes = logFile.length(),
            sha256 = Sha256Util.hashFile(logFile),
            packageName = project.packageName,
            versionName = taskType.label,
            createdAt = System.currentTimeMillis()
        )
        return record to artifact
    }
}
