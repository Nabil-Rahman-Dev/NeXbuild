package com.example.ui.viewmodel

import com.example.core.storage.ProjectFileNode
import com.example.core.storage.ProjectSearchHit
import com.example.engine.DiagnosticLogEntry
import com.example.gemini.AiRepairProposal
import com.example.importer.DetectedProjectMetadata

data class OpenEditorTab(
    val relativePath: String,
    val content: String,
    val savedContent: String,
    val undoStack: List<String> = emptyList(),
    val redoStack: List<String> = emptyList()
) {
    val isDirty: Boolean get() = content != savedContent
    val fileName: String get() = relativePath.substringAfterLast('/')
    val extension: String get() = fileName.substringAfterLast('.', "")
}


sealed interface AiAssistState {
    data object Idle : AiAssistState
    data class Streaming(val title: String, val text: String) : AiAssistState
    data class Done(val title: String, val text: String, val modelUsed: String) : AiAssistState
    data class Error(val message: String) : AiAssistState
}

sealed interface RepairState {
    data object Idle : RepairState
    data class Analyzing(val status: String) : RepairState
    data class Ready(val proposal: AiRepairProposal, val redactedCount: Int) : RepairState
    data class Error(val message: String) : RepairState
}

sealed interface ImportState {
    data object Idle : ImportState
    data object Scanning : ImportState
    data class Preview(val metadata: DetectedProjectMetadata, val tempProjectId: String) : ImportState
    data class Imported(val projectId: String, val projectName: String) : ImportState
    data class Error(val message: String) : ImportState
}

data class EditorUiState(
    val projectId: String? = null,
    val files: List<ProjectFileNode> = emptyList(),
    val tabs: List<OpenEditorTab> = emptyList(),
    val activeTabPath: String? = null,
    val searchQuery: String = "",
    val searchHits: List<ProjectSearchHit> = emptyList(),
    val lastSavedMessage: String? = null
) {
    val activeTab: OpenEditorTab? get() = tabs.firstOrNull { it.relativePath == activeTabPath }
}

data class BuildLiveState(
    val isRunning: Boolean = false,
    val activeTaskLabel: String = "",
    val logs: List<DiagnosticLogEntry> = emptyList(),
    val lastSummary: String? = null,
    val lastStatus: String? = null
)
