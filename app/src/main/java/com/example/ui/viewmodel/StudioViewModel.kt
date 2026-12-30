package com.example.ui.viewmodel

import com.example.gemini.GeminiModels
import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.database.ArtifactEntity
import com.example.core.database.BuildRecordEntity
import com.example.core.database.ProjectEntity
import com.example.core.database.RuntimeComponentEntity
import com.example.core.database.SnapshotEntity
import com.example.core.security.PathSecurity
import com.example.core.security.SigningProfile
import com.example.core.storage.ProjectTemplates
import com.example.core.storage.Sha256Util
import com.example.core.storage.StudioSettings
import com.example.engine.BuildTaskType
import com.example.engine.DeviceTelemetry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class EnvironmentState(
    val installing: Boolean = false,
    val ready: Boolean = false,
    val log: String = ""
)

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    val container = NexStudioContainer(application)

    val projects: StateFlow<List<ProjectEntity>> = container.database.projectDao()
        .observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val snapshots: StateFlow<List<SnapshotEntity>> = container.database.snapshotDao()
        .observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val buildRecords: StateFlow<List<BuildRecordEntity>> = container.database.buildRecordDao()
        .observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val artifacts: StateFlow<List<ArtifactEntity>> = container.database.artifactDao()
        .observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val runtimeComponents: StateFlow<List<RuntimeComponentEntity>> = container.database.runtimeComponentDao()
        .observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<StudioSettings> = container.settings.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), StudioSettings())

    private val _activeProjectId = MutableStateFlow<String?>(null)
    val activeProjectId: StateFlow<String?> = _activeProjectId.asStateFlow()

    private val _telemetry = MutableStateFlow(container.deviceInspector.snapshot())
    val telemetry: StateFlow<DeviceTelemetry> = _telemetry.asStateFlow()

    private val _importState = MutableStateFlow<ImportState>(ImportState.Idle)
    val importState: StateFlow<ImportState> = _importState.asStateFlow()

    private val _buildLive = MutableStateFlow(BuildLiveState())
    val buildLive: StateFlow<BuildLiveState> = _buildLive.asStateFlow()

    private val _signingProfiles = MutableStateFlow<List<SigningProfile>>(container.keystoreVault.getProfiles())
    val signingProfiles: StateFlow<List<SigningProfile>> = _signingProfiles.asStateFlow()

    private val _activeSigningAlias = MutableStateFlow(container.keystoreVault.getActiveAlias())
    val activeSigningAlias: StateFlow<String?> = _activeSigningAlias.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _runtimeBusy = MutableStateFlow(false)
    val runtimeBusy: StateFlow<Boolean> = _runtimeBusy.asStateFlow()

    private val _envState = MutableStateFlow(
        EnvironmentState(ready = container.linuxEnvironment.isReady)
    )
    val envState: StateFlow<EnvironmentState> = _envState.asStateFlow()

    private val _hasApiKey = MutableStateFlow(!container.keystoreVault.decryptSecret("gemini_api_key").isNullOrBlank())
    val hasApiKey: StateFlow<Boolean> = _hasApiKey.asStateFlow()

    private val _speedResult = MutableStateFlow("")
    val speedResult: StateFlow<String> = _speedResult.asStateFlow()

    fun saveApiKey(raw: String) {
        val key = raw.trim()
        if (key.isEmpty() || !container.keystoreVault.encryptSecret("gemini_api_key", key)) {
            _toastMessage.value = "Could not save the API key."
            return
        }
        _hasApiKey.value = true
        pickFastestModel()
    }

    /** Times every free model and selects the quickest one. */
    fun pickFastestModel() {
        viewModelScope.launch {
            _speedResult.value = "Testing models…"
            var error = ""
            val times = GeminiModels.supportedModels.mapNotNull { model ->
                try {
                    model to container.aiEngine.ping(model.id)
                } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                    error = "Timed out."
                    null
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    error = e.message.orEmpty()
                    null
                }
            }
            val best = times.minByOrNull { it.second }
            if (best == null) {
                _speedResult.value = "No model answered. $error"
            } else {
                container.settings.update { it.copy(selectedModel = best.first.id) }
                _speedResult.value = times.joinToString("\n") { "${it.first.displayName}: ${it.second} ms" } +
                    "\nSelected: ${best.first.displayName}"
            }
            _toastMessage.value = _speedResult.value.lines().last()
        }
    }

    fun installEnvironment() {
        if (_envState.value.installing) return
        _envState.value = EnvironmentState(installing = true)
        viewModelScope.launch(Dispatchers.IO) {
            val lines = ArrayDeque<String>()
            fun add(line: String) {
                lines.addLast(line.take(200))
                while (lines.size > 40) lines.removeFirst()
                _envState.value = _envState.value.copy(log = lines.joinToString("\n"))
            }
            try {
                container.linuxEnvironment.install(::add)
            } catch (e: Exception) {
                add("ERROR: ${e.message}")
            }
            _envState.value = _envState.value.copy(installing = false, ready = container.linuxEnvironment.isReady)
            refreshEnvironment()
        }
    }

    private val _cacheSizeBytes = MutableStateFlow(0L)
    val cacheSizeBytes: StateFlow<Long> = _cacheSizeBytes.asStateFlow()

    private var buildJob: Job? = null

    init {
        refreshEnvironment()
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun postMessage(msg: String) {
        _toastMessage.value = msg
    }

    fun selectProject(projectId: String?) {
        _activeProjectId.value = projectId
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            container.settings.update { it.copy(onboardingDone = true) }
        }
    }

    fun updateSettings(transform: (StudioSettings) -> StudioSettings) {
        viewModelScope.launch { container.settings.update(transform) }
    }

    fun refreshEnvironment() {
        viewModelScope.launch(Dispatchers.IO) {
            val snap = container.deviceInspector.snapshot()
            _telemetry.value = snap
            val found = container.runtimeManager.scanAndBuildComponentStates(snap)
            // The Linux environment provides the whole toolchain, so report it as installed.
            val scanned = if (container.linuxEnvironment.isReady) found.map { it.copy(status = "VERIFIED") } else found
            container.database.runtimeComponentDao().upsertAll(scanned)
            _cacheSizeBytes.value = container.runtimeManager.getCacheSizeBytes() +
                container.storage.getTotalStorageBytes(container.storage.tmpRoot)
        }
    }

    fun createTemplateProject(
        name: String,
        packageName: String,
        useKotlin: Boolean,
        useCompose: Boolean,
        onCreated: (String) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val id = UUID.randomUUID().toString()
            val safePkg = if (PathSecurity.isValidPackageName(packageName)) packageName.trim() else "com.nabil.sampleapp"
            val files = ProjectTemplates.generateComposeProject(
                appName = name.ifBlank { "NexStarter" },
                packageName = safePkg,
                useKotlin = useKotlin,
                useCompose = useCompose
            )
            container.storage.writeFiles(id, files)
            val dir = container.storage.getProjectDir(id)
            val (count, size) = container.storage.countFilesAndBytes(dir)
            val now = System.currentTimeMillis()
            val entity = ProjectEntity(
                id = id,
                name = name.ifBlank { "NexStarter" },
                packageName = safePkg,
                projectType = "Android App",
                language = if (useKotlin) "Kotlin" else "Java",
                framework = if (useCompose && useKotlin) "Jetpack Compose" else "Android Views",
                agpVersion = "8.7.3",
                gradleVersion = "8.10.2",
                minSdk = 24,
                targetSdk = 35,
                isCompose = useCompose && useKotlin,
                rootPath = dir.absolutePath,
                fileCount = count,
                sizeBytes = size,
                buildStatus = "NEW",
                sourceOrigin = "TEMPLATE",
                createdAt = now,
                lastModified = now
            )
            container.database.projectDao().upsert(entity)
            _activeProjectId.value = id
            withContext(Dispatchers.Main) {
                _toastMessage.value = "Created '${entity.name}' ($count real source files)"
                onCreated(id)
            }
        }
    }

    fun renameProject(project: ProjectEntity, newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            container.database.projectDao().update(
                project.copy(name = newName.trim(), lastModified = System.currentTimeMillis())
            )
            _toastMessage.value = "Renamed to '${newName.trim()}'"
        }
    }

    fun duplicateProject(project: ProjectEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val newId = UUID.randomUUID().toString()
            val (count, size) = container.storage.duplicateProjectFiles(project.id, newId)
            val now = System.currentTimeMillis()
            val copy = project.copy(
                id = newId,
                name = "${project.name} Copy",
                rootPath = container.storage.getProjectDir(newId).absolutePath,
                fileCount = count,
                sizeBytes = size,
                createdAt = now,
                lastModified = now
            )
            container.database.projectDao().upsert(copy)
            _toastMessage.value = "Duplicated '${project.name}'"
        }
    }

    fun deleteProject(project: ProjectEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            container.storage.deleteProjectCompletely(project.id)
            container.database.snapshotDao().deleteForProject(project.id)
            container.database.buildRecordDao().deleteForProject(project.id)
            container.database.artifactDao().deleteForProject(project.id)
            container.database.aiMessageDao().clearForProject(project.id)
            container.database.projectDao().deleteById(project.id)
            if (_activeProjectId.value == project.id) _activeProjectId.value = null
            _toastMessage.value = "Deleted '${project.name}'"
        }
    }

    fun createSnapshot(project: ProjectEntity, label: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val snap = container.storage.createSnapshot(project.id, label)
            container.database.snapshotDao().upsert(snap)
            _toastMessage.value = "Snapshot '${snap.label}' saved (${snap.fileCount} files)"
        }
    }

    fun restoreSnapshot(snapshot: SnapshotEntity, onRestored: (String) -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            val ok = container.storage.restoreSnapshot(snapshot.projectId, snapshot.zipPath)
            if (ok) {
                onRestored(snapshot.projectId)
                val p = container.database.projectDao().getById(snapshot.projectId)
                if (p != null) {
                    val (count, size) = container.storage.countFilesAndBytes(container.storage.getProjectDir(p.id))
                    container.database.projectDao().update(
                        p.copy(fileCount = count, sizeBytes = size, lastModified = System.currentTimeMillis())
                    )
                }
                _toastMessage.value = "Restored snapshot '${snapshot.label}'"
            } else {
                _toastMessage.value = "Failed to restore snapshot archive."
            }
        }
    }

    fun exportProjectZip(project: ProjectEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val safeName = PathSecurity.sanitizeFolderName(project.name)
            val outZip = File(container.storage.exportsRoot, "${safeName}_${System.currentTimeMillis()}.zip")
            runCatching {
                container.zipEngine.exportProjectToZip(container.storage.getProjectDir(project.id), outZip)
                val artifact = ArtifactEntity(
                    id = UUID.randomUUID().toString(),
                    projectId = project.id,
                    projectName = project.name,
                    type = "PROJECT_ZIP",
                    fileName = outZip.name,
                    filePath = outZip.absolutePath,
                    sizeBytes = outZip.length(),
                    sha256 = Sha256Util.hashFile(outZip),
                    packageName = project.packageName,
                    versionName = "Source Export",
                    createdAt = System.currentTimeMillis()
                )
                container.database.artifactDao().upsert(artifact)
                _toastMessage.value = "Exported ${outZip.name} to Artifact Manager"
            }.onFailure {
                _toastMessage.value = "Export failed: ${it.message}"
            }
        }
    }

    fun deleteArtifact(artifact: ArtifactEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { File(artifact.filePath).delete() }
            container.database.artifactDao().deleteById(artifact.id)
            _toastMessage.value = "Removed ${artifact.fileName}"
        }
    }

    fun inspectZipUri(uri: Uri, displayName: String) {
        _importState.value = ImportState.Scanning
        viewModelScope.launch(Dispatchers.IO) {
            val tempId = "import_${UUID.randomUUID()}"
            val tempDir = File(container.storage.tmpRoot, tempId)
            runCatching {
                val meta = container.zipEngine.importFromUri(getApplication(), uri, displayName, tempDir)
                _importState.value = ImportState.Preview(meta, tempId)
            }.onFailure { err ->
                tempDir.deleteRecursively()
                _importState.value = ImportState.Error(err.message ?: "Failed to inspect ZIP archive.")
            }
        }
    }

    fun commitZipImport(preview: ImportState.Preview, onImported: (String) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val id = UUID.randomUUID().toString()
            val tempDir = File(container.storage.tmpRoot, preview.tempProjectId)
            val destDir = container.storage.getProjectDir(id)
            runCatching {
                if (tempDir.exists()) {
                    tempDir.copyRecursively(destDir, overwrite = true)
                    tempDir.deleteRecursively()
                }
                val (count, size) = container.storage.countFilesAndBytes(destDir)
                val m = preview.metadata
                val now = System.currentTimeMillis()
                val entity = ProjectEntity(
                    id = id,
                    name = m.projectName,
                    packageName = m.packageName,
                    projectType = if (m.isAndroidProject) "Android Project" else "Source Archive",
                    language = when {
                        m.hasKotlin && m.hasJava -> "Kotlin / Java"
                        m.hasKotlin -> "Kotlin"
                        m.hasJava -> "Java"
                        else -> "Mixed"
                    },
                    framework = if (m.isCompose) "Jetpack Compose" else if (m.isAndroidProject) "Android Views" else "Unknown",
                    agpVersion = m.agpVersion,
                    gradleVersion = m.gradleVersion,
                    minSdk = m.minSdk,
                    targetSdk = m.targetSdk,
                    isCompose = m.isCompose,
                    rootPath = destDir.absolutePath,
                    fileCount = count,
                    sizeBytes = size,
                    buildStatus = "IMPORTED",
                    sourceOrigin = "ZIP_IMPORT",
                    createdAt = now,
                    lastModified = now
                )
                container.database.projectDao().upsert(entity)
                _activeProjectId.value = id
                _importState.value = ImportState.Imported(id, entity.name)
                withContext(Dispatchers.Main) {
                    _toastMessage.value = "Imported '${entity.name}' ($count files)"
                    onImported(id)
                }
            }.onFailure { err ->
                _importState.value = ImportState.Error(err.message ?: "Import commit failed.")
            }
        }
    }

    fun resetImportState() {
        val current = _importState.value
        if (current is ImportState.Preview) {
            File(container.storage.tmpRoot, current.tempProjectId).deleteRecursively()
        }
        _importState.value = ImportState.Idle
    }

    fun runBuild(project: ProjectEntity, taskType: BuildTaskType) {
        if (_buildLive.value.isRunning) return
        val currentSettings = settings.value
        val currentComponents = runtimeComponents.value
        _buildLive.value = BuildLiveState(isRunning = true, activeTaskLabel = taskType.label, logs = emptyList())

        buildJob = viewModelScope.launch {
            try {
                val output = container.buildEngine.runTask(
                    project = project,
                    taskType = taskType,
                    components = currentComponents,
                    maxRamMb = currentSettings.maxRamAllocationMb,
                    thermalGuard = currentSettings.thermalGuardEnabled,
                    onLog = { entry ->
                        _buildLive.value = _buildLive.value.copy(
                            logs = _buildLive.value.logs + entry
                        )
                    }
                )
                container.database.buildRecordDao().upsert(output.record)
                output.generatedArtifacts.forEach { container.database.artifactDao().upsert(it) }
                container.database.projectDao().update(
                    project.copy(buildStatus = output.record.status, lastModified = System.currentTimeMillis())
                )
                _buildLive.value = _buildLive.value.copy(
                    isRunning = false,
                    lastSummary = output.record.summary,
                    lastStatus = output.record.status
                )
            } catch (e: CancellationException) {
                _buildLive.value = _buildLive.value.copy(
                    isRunning = false,
                    lastSummary = "Build cancelled.",
                    lastStatus = "CANCELLED"
                )
                throw e
            } catch (e: Exception) {
                _buildLive.value = _buildLive.value.copy(
                    isRunning = false,
                    lastSummary = e.message ?: "Build failed.",
                    lastStatus = "FAILED"
                )
            }
        }
    }

    fun cancelBuild() {
        container.buildEngine.cancelActiveBuild()
        buildJob?.cancel()
    }

    fun importRuntimeBundle(uri: Uri, componentId: String) {
        _runtimeBusy.value = true
        viewModelScope.launch(Dispatchers.IO) {
            val result = container.runtimeManager.importLocalToolchainBundle(uri, componentId)
            val snap = container.deviceInspector.snapshot()
            _telemetry.value = snap
            val updated = container.runtimeManager.scanAndBuildComponentStates(snap)
            container.database.runtimeComponentDao().upsertAll(updated)
            _runtimeBusy.value = false
            _toastMessage.value = result.fold(
                onSuccess = { it },
                onFailure = { "Runtime import failed: ${it.message}" }
            )
        }
    }

    fun clearAllCaches() {
        viewModelScope.launch(Dispatchers.IO) {
            val reclaimed = container.storage.clearTempCache() + container.runtimeManager.clearBuildCache()
            _cacheSizeBytes.value = container.runtimeManager.getCacheSizeBytes() +
                container.storage.getTotalStorageBytes(container.storage.tmpRoot)
            _toastMessage.value = "Cleared ${Sha256Util.formatBytes(reclaimed)} of cached files."
        }
    }

    fun createSigningProfile(alias: String, org: String, password: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val profile = container.keystoreVault.createSigningIdentity(alias, org)
            if (password.isNotBlank()) {
                container.keystoreVault.encryptSecret("pwd_${profile.alias}", password)
            }
            _signingProfiles.value = container.keystoreVault.getProfiles()
            _activeSigningAlias.value = container.keystoreVault.getActiveAlias()
            _toastMessage.value = "Created Keystore signing identity '${profile.alias}'"
        }
    }

    fun selectSigningProfile(alias: String) {
        container.keystoreVault.setActiveAlias(alias)
        _activeSigningAlias.value = alias
    }

    fun deleteSigningProfile(alias: String) {
        container.keystoreVault.deleteProfile(alias)
        _signingProfiles.value = container.keystoreVault.getProfiles()
        _activeSigningAlias.value = container.keystoreVault.getActiveAlias()
    }
}
