package com.example.ui.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.database.AiMessageEntity
import com.example.core.database.ProjectEntity
import com.example.core.security.PathSecurity
import com.example.core.security.SecretRedactor
import com.example.core.security.formatFirebaseAiError
import com.example.core.storage.StudioSettings
import com.example.engine.DiagnosticLogEntry
import com.example.gemini.AiFilePatch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID

class EditorAiViewModel(application: Application) : AndroidViewModel(application) {

    private val saveMutex = Mutex()

    private val container = NexStudioContainer(application)

    private val _chatScopeId = MutableStateFlow("global")
    val chatScopeId: StateFlow<String> = _chatScopeId.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val chatMessages: StateFlow<List<AiMessageEntity>> = _chatScopeId
        .flatMapLatest { scope -> container.database.aiMessageDao().observeForProject(scope) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _streamingChatText = MutableStateFlow<String?>(null)
    val streamingChatText: StateFlow<String?> = _streamingChatText.asStateFlow()

    private val _chatError = MutableStateFlow<String?>(null)
    val chatError: StateFlow<String?> = _chatError.asStateFlow()


    private val _aiAssistState = MutableStateFlow<AiAssistState>(AiAssistState.Idle)
    val aiAssistState: StateFlow<AiAssistState> = _aiAssistState.asStateFlow()

    private val _repairState = MutableStateFlow<RepairState>(RepairState.Idle)
    val repairState: StateFlow<RepairState> = _repairState.asStateFlow()

    private val _editorState = MutableStateFlow(EditorUiState())
    val editorState: StateFlow<EditorUiState> = _editorState.asStateFlow()

    fun setChatScope(projectId: String?) {
        _chatScopeId.value = projectId ?: "global"
    }

    fun clearChatError() {
        _chatError.value = null
    }

    fun clearChatHistory() {
        val scope = _chatScopeId.value
        viewModelScope.launch(Dispatchers.IO) {
            container.database.aiMessageDao().clearForProject(scope)
        }
    }


    fun resetAiAssist() {
        _aiAssistState.value = AiAssistState.Idle
    }

    fun resetRepairState() {
        _repairState.value = RepairState.Idle
    }

    // ---- Editor Operations ----
    fun openProjectInEditor(projectId: String, initialFilePath: String? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            val files = container.storage.listAllFiles(projectId)
            val currentTabs = if (_editorState.value.projectId == projectId) _editorState.value.tabs else emptyList()
            _editorState.value = EditorUiState(
                projectId = projectId,
                files = files,
                tabs = currentTabs,
                activeTabPath = _editorState.value.activeTabPath.takeIf { _editorState.value.projectId == projectId }
            )
            val fileToOpen = initialFilePath
                ?: files.firstOrNull { it.name == "MainActivity.kt" || it.name == "MainActivity.java" }?.relativePath
                ?: files.firstOrNull { !it.isDirectory && it.extension in setOf("kt", "java", "xml", "kts", "gradle", "md") }?.relativePath
            if (fileToOpen != null) {
                openFileTab(fileToOpen)
            }
        }
    }

    fun refreshProjectFiles() {
        val pid = _editorState.value.projectId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val files = container.storage.listAllFiles(pid)
            _editorState.value = _editorState.value.copy(files = files)
        }
    }

    fun openFileTab(relativePath: String) {
        val pid = _editorState.value.projectId ?: return
        val existing = _editorState.value.tabs.firstOrNull { it.relativePath == relativePath }
        if (existing != null) {
            _editorState.value = _editorState.value.copy(activeTabPath = relativePath)
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val content = container.storage.readFile(pid, relativePath) ?: return@launch
            val tab = OpenEditorTab(relativePath = relativePath, content = content, savedContent = content)
            _editorState.value = _editorState.value.copy(
                tabs = _editorState.value.tabs + tab,
                activeTabPath = relativePath
            )
        }
    }

    fun closeTab(relativePath: String) {
        val nextTabs = _editorState.value.tabs.filterNot { it.relativePath == relativePath }
        val nextActive = if (_editorState.value.activeTabPath == relativePath) {
            nextTabs.lastOrNull()?.relativePath
        } else {
            _editorState.value.activeTabPath
        }
        _editorState.value = _editorState.value.copy(tabs = nextTabs, activeTabPath = nextActive)
    }

    fun updateActiveTabContent(newContent: String, autosave: Boolean) {
        val state = _editorState.value
        val activePath = state.activeTabPath ?: return
        val pid = state.projectId ?: return
        val updatedTabs = state.tabs.map { tab ->
            if (tab.relativePath == activePath && tab.content != newContent) {
                tab.copy(
                    content = newContent,
                    undoStack = (tab.undoStack + tab.content).takeLast(25),
                    redoStack = emptyList()
                )
            } else tab
        }
        _editorState.value = state.copy(tabs = updatedTabs)
        if (autosave) {
            viewModelScope.launch(Dispatchers.IO) {
                saveMutex.withLock {
                    // Always write the newest text, so an older keystroke can never win.
                    val current = _editorState.value
                    if (current.projectId != pid) return@withLock
                    val latest = current.tabs.firstOrNull { it.relativePath == activePath } ?: return@withLock
                    if (!latest.isDirty) return@withLock
                    if (container.storage.writeSingleFile(pid, activePath, latest.content)) {
                        _editorState.update { st ->
                            st.copy(
                                tabs = st.tabs.map {
                                    if (it.relativePath == activePath) it.copy(savedContent = latest.content) else it
                                },
                                lastSavedMessage = "Autosaved"
                            )
                        }
                    }
                }
            }
        }
    }

    /** Re-reads open tabs after files changed on disk (snapshot restore, patches). */
    fun reloadFromDisk(projectId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            saveMutex.withLock {
                if (_editorState.value.projectId != projectId) return@withLock
                val files = container.storage.listAllFiles(projectId)
                _editorState.update { st ->
                    val tabs = st.tabs.mapNotNull { tab ->
                        container.storage.readFile(projectId, tab.relativePath)
                            ?.let { tab.copy(content = it, savedContent = it) }
                    }
                    st.copy(
                        files = files,
                        tabs = tabs,
                        activeTabPath = st.activeTabPath?.takeIf { p -> tabs.any { it.relativePath == p } }
                            ?: tabs.lastOrNull()?.relativePath
                    )
                }
            }
        }
    }

    fun undoActiveTab() {
        val state = _editorState.value
        val active = state.activeTab ?: return
        val prev = active.undoStack.lastOrNull() ?: return
        _editorState.value = state.copy(
            tabs = state.tabs.map {
                if (it.relativePath == active.relativePath) {
                    it.copy(
                        content = prev,
                        undoStack = it.undoStack.dropLast(1),
                        redoStack = it.redoStack + it.content
                    )
                } else it
            }
        )
    }

    fun redoActiveTab() {
        val state = _editorState.value
        val active = state.activeTab ?: return
        val next = active.redoStack.lastOrNull() ?: return
        _editorState.value = state.copy(
            tabs = state.tabs.map {
                if (it.relativePath == active.relativePath) {
                    it.copy(
                        content = next,
                        undoStack = it.undoStack + it.content,
                        redoStack = it.redoStack.dropLast(1)
                    )
                } else it
            }
        )
    }

    fun saveActiveTab() {
        val state = _editorState.value
        val active = state.activeTab ?: return
        val pid = state.projectId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            if (container.storage.writeSingleFile(pid, active.relativePath, active.content)) {
                _editorState.value = _editorState.value.copy(
                    tabs = _editorState.value.tabs.map {
                        if (it.relativePath == active.relativePath) it.copy(savedContent = active.content) else it
                    },
                    lastSavedMessage = "Saved ${active.fileName}"
                )
            }
        }
    }

    fun createNewFile(relativePath: String, initialContent: String = "") {
        val pid = _editorState.value.projectId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val safe = PathSecurity.sanitizeRelativePath(relativePath) ?: return@launch
            if (container.storage.readFile(pid, safe) != null) {
                // Never overwrite an existing file: just open it.
                openFileTab(safe)
                return@launch
            }
            if (container.storage.writeSingleFile(pid, safe, initialContent)) {
                val files = container.storage.listAllFiles(pid)
                _editorState.value = _editorState.value.copy(files = files)
                openFileTab(safe)
            }
        }
    }

    fun runProjectSearch(query: String) {
        val pid = _editorState.value.projectId ?: return
        _editorState.value = _editorState.value.copy(searchQuery = query)
        viewModelScope.launch(Dispatchers.IO) {
            val hits = container.storage.searchInProject(pid, query)
            _editorState.value = _editorState.value.copy(searchHits = hits)
        }
    }

    fun replaceAcrossProject(search: String, replacement: String, onDone: (Int) -> Unit) {
        val pid = _editorState.value.projectId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val count = container.storage.replaceAllInProject(pid, search, replacement)
            val hits = container.storage.searchInProject(pid, search)
            // Reload open tabs from disk
            val reloadedTabs = _editorState.value.tabs.map { tab ->
                val disk = container.storage.readFile(pid, tab.relativePath) ?: tab.content
                tab.copy(content = disk, savedContent = disk)
            }
            _editorState.value = _editorState.value.copy(tabs = reloadedTabs, searchHits = hits)
            withContext(Dispatchers.Main) { onDone(count) }
        }
    }

    // ---- Gemini AI Multi-Turn Chat ----
    fun sendChatMessage(
        userText: String,
        activeProject: ProjectEntity?,
        settings: StudioSettings
    ) {
        if (userText.isBlank() || _streamingChatText.value != null) return
        val scopeId = activeProject?.id ?: "global"
        _chatScopeId.value = scopeId
        _chatError.value = null
        val sanitizedText = if (settings.redactSecretsBeforeAi) SecretRedactor.redact(userText) else userText

        viewModelScope.launch {
            val existing = chatMessages.value.map { it.role to it.content }
            container.database.aiMessageDao().insert(
                AiMessageEntity(
                    id = UUID.randomUUID().toString(),
                    projectId = scopeId,
                    role = "user",
                    content = sanitizedText,
                    modelUsed = "user",
                    createdAt = System.currentTimeMillis()
                )
            )
            _streamingChatText.value = ""

            val contextSummary = if (settings.includeProjectContextInAi && activeProject != null) {
                val filesList = withContext(Dispatchers.IO) {
                    container.storage.listAllFiles(activeProject.id).filter { !it.isDirectory }.take(25).joinToString(", ") { it.relativePath }
                }
                val openFile = _editorState.value.activeTab?.let {
                    val safeBody = if (settings.redactSecretsBeforeAi) SecretRedactor.redact(it.content) else it.content
                    "\nOpen file (${it.relativePath}):\n${safeBody.take(2500)}"
                }.orEmpty()
                "Project: ${activeProject.name} (${activeProject.packageName}), ${activeProject.language}/${activeProject.framework}\nFiles: $filesList$openFile"
            } else null

            try {
                val (reply, modelUsed) = container.aiEngine.streamChatReply(
                    historyPairs = existing,
                    userMessage = sanitizedText,
                    projectContextSummary = contextSummary,
                    primaryModelName = settings.selectedModel,
                    fallbackModelName = settings.fallbackModel,
                    allowFailover = settings.allowAutoFailover,
                    onChunk = { accumulated, _ ->
                        _streamingChatText.value = accumulated
                    }
                )
                _streamingChatText.value = null
                if (reply.isNotBlank()) {
                    container.database.aiMessageDao().insert(
                        AiMessageEntity(
                            id = UUID.randomUUID().toString(),
                            projectId = scopeId,
                            role = "model",
                            content = reply,
                            modelUsed = modelUsed,
                            createdAt = System.currentTimeMillis()
                        )
                    )
                }
            } catch (e: TimeoutCancellationException) {
                _streamingChatText.value = null
                _chatError.value = "Gemini request timed out. Please retry."
            } catch (e: CancellationException) {
                _streamingChatText.value = null
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI Chat failed", e)
                _streamingChatText.value = null
                _chatError.value = formatFirebaseAiError(e, "Failed to reach Gemini AI.")
            }
        }
    }

    // ---- Inline Code Editor AI Assist ----
    fun runCodeAssist(actionLabel: String, settings: StudioSettings) {
        val active = _editorState.value.activeTab ?: return
        val content = if (settings.redactSecretsBeforeAi) SecretRedactor.redact(active.content) else active.content
        _aiAssistState.value = AiAssistState.Streaming(actionLabel, "")

        viewModelScope.launch {
            try {
                val (result, modelUsed) = container.aiEngine.streamCodeAction(
                    actionLabel = actionLabel,
                    filePath = active.relativePath,
                    codeContent = content,
                    primaryModelName = settings.selectedModel,
                    fallbackModelName = settings.fallbackModel,
                    allowFailover = settings.allowAutoFailover,
                    onChunk = { acc -> _aiAssistState.value = AiAssistState.Streaming(actionLabel, acc) }
                )
                _aiAssistState.value = AiAssistState.Done(actionLabel, result, modelUsed)
            } catch (e: TimeoutCancellationException) {
                _aiAssistState.value = AiAssistState.Error("Code assist timed out.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _aiAssistState.value = AiAssistState.Error(formatFirebaseAiError(e, "AI assist failed."))
            }
        }
    }

    // ---- AI Error Fixing Engine ----
    fun diagnoseLogsWithAi(
        project: ProjectEntity,
        logs: List<DiagnosticLogEntry>,
        settings: StudioSettings
    ) {
        val rawLogs = logs.joinToString("\n") {
            val f = if (it.filePath != null) " (${it.filePath})" else ""
            "[${it.severity}] [${it.tag}]$f ${it.message}"
        }
        val redaction = SecretRedactor.redactWithReport(rawLogs)
        _repairState.value = RepairState.Analyzing("Collecting sanitized diagnostics (${redaction.redactedCount} secret(s) redacted)…")

        viewModelScope.launch {
            try {
                val filesMap = withContext(Dispatchers.IO) {
                    val pathsToGrab = logs.mapNotNull { it.filePath }.distinct().take(5).toMutableList()
                    if (pathsToGrab.isEmpty()) {
                        container.storage.listAllFiles(project.id)
                            .filter { !it.isDirectory && it.extension in setOf("kt", "java", "xml", "kts", "gradle") }
                            .take(4)
                            .forEach { pathsToGrab.add(it.relativePath) }
                    }
                    var budget = MAX_REPAIR_CONTEXT_CHARS
                    pathsToGrab.mapNotNull { path ->
                        val body = container.storage.readFile(project.id, path) ?: return@mapNotNull null
                        val safe = if (settings.redactSecretsBeforeAi) SecretRedactor.redact(body) else body
                        if (safe.length > budget) return@mapNotNull null
                        budget -= safe.length
                        path to safe
                    }.toMap()
                }

                val proposal = container.aiEngine.diagnoseAndProposeFix(
                    projectName = project.name,
                    sanitizedLogs = redaction.sanitizedText,
                    relevantFiles = filesMap,
                    primaryModelName = settings.selectedModel,
                    fallbackModelName = settings.fallbackModel,
                    allowFailover = settings.allowAutoFailover,
                    onStatus = { status -> _repairState.value = RepairState.Analyzing(status) }
                )
                // Reject patches that would destroy data: files the model never saw in full,
                // or output that still carries redaction placeholders.
                val (safePatches, unsafe) = withContext(Dispatchers.IO) {
                    proposal.patches.partition { patch ->
                        val original = container.storage.readFile(project.id, patch.filePath)
                        val seenInFull = original == null || patch.filePath in filesMap
                        val leaksPlaceholder = "[REDACTED_" in patch.updatedContent &&
                            original?.contains("[REDACTED_") != true
                        seenInFull && !leaksPlaceholder
                    }
                }
                val note = if (unsafe.isEmpty()) "" else
                    "\n\nSkipped ${unsafe.size} unsafe patch(es), fix by hand: ${unsafe.joinToString { it.filePath }}"
                _repairState.value = RepairState.Ready(
                    proposal.copy(patches = safePatches, rootCause = proposal.rootCause + note),
                    redaction.redactedCount
                )
            } catch (e: TimeoutCancellationException) {
                _repairState.value = RepairState.Error("Diagnostics timed out. Please retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI error diagnosis failed", e)
                _repairState.value = RepairState.Error(formatFirebaseAiError(e, "Diagnosis failed."))
            }
        }
    }

    fun applyApprovedPatches(project: ProjectEntity, patches: List<AiFilePatch>, onApplied: (Int) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            // Always create a rollback snapshot before applying AI patches
            val snap = container.storage.createSnapshot(project.id, "Before AI Fix")
            container.database.snapshotDao().upsert(snap)
            var applied = 0
            patches.forEach { patch ->
                if (container.storage.writeSingleFile(project.id, patch.filePath, patch.updatedContent)) {
                    applied++
                }
            }
            // Refresh editor tabs if open
            if (_editorState.value.projectId == project.id) {
                val refreshedTabs = _editorState.value.tabs.map { tab ->
                    val disk = container.storage.readFile(project.id, tab.relativePath) ?: tab.content
                    tab.copy(content = disk, savedContent = disk)
                }
                _editorState.value = _editorState.value.copy(
                    files = container.storage.listAllFiles(project.id),
                    tabs = refreshedTabs
                )
            }
            _repairState.value = RepairState.Idle
            withContext(Dispatchers.Main) { onApplied(applied) }
        }
    }

    fun readFileForDiff(projectId: String, relativePath: String): String {
        return container.storage.readFile(projectId, relativePath).orEmpty()
    }

    companion object {
        private const val TAG = "EditorAiViewModel"
        private const val MAX_REPAIR_CONTEXT_CHARS = 60_000
    }
}
