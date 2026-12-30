package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.database.ProjectEntity
import com.example.core.storage.StudioSettings
import com.example.ui.components.NexEmptyState
import com.example.ui.components.NexTopBar
import com.example.ui.components.SyntaxHighlighter
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NexBorder
import com.example.ui.theme.NexCobalt
import com.example.ui.theme.NexCobaltBright
import com.example.ui.theme.NexCobaltDim
import com.example.ui.theme.NexEmerald
import com.example.ui.theme.NexObsidian
import com.example.ui.theme.NexRose
import com.example.ui.theme.NexSurfaceBase
import com.example.ui.theme.NexSurfaceCard
import com.example.ui.theme.NexTextMuted
import com.example.ui.theme.NexTextPrimary
import com.example.ui.theme.NexTextSecondary
import com.example.ui.theme.NexVioletBright
import com.example.ui.viewmodel.AiAssistState
import com.example.ui.viewmodel.EditorUiState

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun CodeEditorScreen(
    activeProject: ProjectEntity?,
    editorState: EditorUiState,
    assistState: AiAssistState,
    settings: StudioSettings,
    onOpenProjects: () -> Unit,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onContentChange: (String) -> Unit,
    onSave: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onCreateFile: (String) -> Unit,
    onSearch: (String) -> Unit,
    onReplaceAll: (String, String) -> Unit,
    onRunAiAction: (String) -> Unit,
    onDismissAssist: () -> Unit,
    onRunBuild: () -> Unit
) {
    var showExplorer by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var showNewFile by remember { mutableStateOf(false) }
    var aiMenuOpen by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NexObsidian)
            .imePadding()
    ) {
        if (activeProject == null) {
            NexTopBar(title = "Code Editor", subtitle = "No active project selected")
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                NexEmptyState(
                    icon = Icons.Default.Code,
                    title = "Open a project to code",
                    description = "Select an existing project, create a Kotlin/Compose template, or generate an app with Gemini AI.",
                    primaryLabel = "Browse Projects",
                    onPrimary = onOpenProjects
                )
            }
            return@Column
        }

        NexTopBar(
            title = activeProject.name,
            subtitle = editorState.lastSavedMessage ?: activeProject.packageName,
            actions = {
                IconButton(onClick = { showExplorer = true }, modifier = Modifier.testTag("editor_files_btn")) {
                    Icon(Icons.Default.FolderOpen, contentDescription = "File Explorer", tint = NexCobaltBright)
                }
                IconButton(onClick = { showSearch = true }, modifier = Modifier.testTag("editor_search_btn")) {
                    Icon(Icons.Default.Search, contentDescription = "Search & Replace", tint = NexTextSecondary)
                }
                IconButton(onClick = onRunBuild, modifier = Modifier.testTag("editor_run_build_btn")) {
                    Icon(Icons.Default.PlayArrow, contentDescription = "Open Build Center", tint = NexEmerald)
                }
            }
        )

        // Open Tabs Bar
        if (editorState.tabs.isNotEmpty()) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(NexSurfaceBase)
                    .border(1.dp, NexBorder)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(editorState.tabs, key = { it.relativePath }) { tab ->
                    val selected = tab.relativePath == editorState.activeTabPath
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) NexCobaltDim else NexSurfaceCard)
                            .border(1.dp, if (selected) NexCobalt else NexBorder, RoundedCornerShape(10.dp))
                            .clickable { onSelectTab(tab.relativePath) }
                            .padding(start = 10.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (tab.isDirty) "• ${tab.fileName}" else tab.fileName,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) NexCobaltBright else NexTextSecondary,
                            maxLines = 1
                        )
                        IconButton(onClick = { onCloseTab(tab.relativePath) }) {
                            Icon(Icons.Default.Close, contentDescription = "Close tab", tint = NexTextMuted, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
        }

        // Toolbar row (Undo / Redo / Save / AI Assist)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(NexSurfaceCard)
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onUndo, enabled = editorState.activeTab?.undoStack?.isNotEmpty() == true) {
                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo", tint = NexTextSecondary)
            }
            IconButton(onClick = onRedo, enabled = editorState.activeTab?.redoStack?.isNotEmpty() == true) {
                Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo", tint = NexTextSecondary)
            }
            IconButton(onClick = onSave, modifier = Modifier.testTag("editor_save_btn")) {
                Icon(
                    Icons.Default.Save,
                    contentDescription = "Save file",
                    tint = if (editorState.activeTab?.isDirty == true) NexEmerald else NexTextSecondary
                )
            }
            Spacer(Modifier.weight(1f))
            Box {
                AssistChip(
                    onClick = { aiMenuOpen = true },
                    label = { Text("Gemini Assist") },
                    leadingIcon = { Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = NexVioletBright, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.padding(end = 6.dp).testTag("editor_ai_assist_btn")
                )
                DropdownMenu(expanded = aiMenuOpen, onDismissRequest = { aiMenuOpen = false }) {
                    listOf(
                        "Explain this source file clearly",
                        "Detect bugs, edge cases, and security risks",
                        "Generate JUnit / Robolectric unit tests",
                        "Generate KDoc documentation comments",
                        "Refactor for cleaner Compose / Kotlin style"
                    ).forEach { action ->
                        DropdownMenuItem(
                            text = { Text(action) },
                            onClick = {
                                aiMenuOpen = false
                                onRunAiAction(action)
                            }
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = NexBorder)

        // Editor Canvas
        val activeTab = editorState.activeTab
        if (activeTab == null) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                NexEmptyState(
                    icon = Icons.Default.Description,
                    title = "Select a file",
                    description = "Tap the folder icon to browse ${editorState.files.count { !it.isDirectory }} file(s) in this project.",
                    primaryLabel = "Open File Explorer",
                    onPrimary = { showExplorer = true }
                )
            }
        } else {
            val vScroll = rememberScrollState()
            val hScroll = rememberScrollState()
            val lineCount = remember(activeTab.content) { activeTab.content.count { it == '\n' } + 1 }
            val highlightTransform = remember(activeTab.extension, com.example.ui.theme.NexPalette.current) {
                VisualTransformation { text ->
                    TransformedText(
                        SyntaxHighlighter.highlight(text.text, activeTab.extension),
                        OffsetMapping.Identity
                    )
                }
            }
            val codeStyle = TextStyle(
                fontFamily = JetBrainsMonoFamily,
                fontSize = settings.editorFontSizeSp.sp,
                lineHeight = (settings.editorFontSizeSp * 1.5f).sp,
                color = NexTextPrimary
            )

            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(NexObsidian)
                    .verticalScroll(vScroll)
            ) {
                if (settings.lineNumbersEnabled) {
                    Column(
                        modifier = Modifier
                            .background(NexSurfaceBase)
                            .padding(horizontal = 8.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        for (n in 1..lineCount) {
                            Text(
                                text = n.toString(),
                                style = codeStyle.copy(color = NexTextMuted),
                                maxLines = 1
                            )
                        }
                    }
                    Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(NexBorder))
                }
                BasicTextField(
                    value = activeTab.content,
                    onValueChange = onContentChange,
                    textStyle = codeStyle,
                    cursorBrush = SolidColor(NexCobaltBright),
                    visualTransformation = highlightTransform,
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(hScroll)
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                        .testTag("editor_code_textfield")
                )
            }

            // Status Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(NexSurfaceCard)
                    .border(1.dp, NexBorder)
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(activeTab.relativePath, style = MaterialTheme.typography.labelSmall, color = NexTextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                Text("${activeTab.extension.uppercase()} • $lineCount ln", style = MaterialTheme.typography.labelSmall, color = NexCobaltBright)
            }
        }
    }

    // File Explorer Bottom Sheet
    if (showExplorer) {
        ModalBottomSheet(
            onDismissRequest = { showExplorer = false },
            containerColor = NexSurfaceCard
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Project Files (${editorState.files.count { !it.isDirectory }})", style = MaterialTheme.typography.titleMedium, color = NexTextPrimary)
                    TextButton(onClick = { showExplorer = false; showNewFile = true }) {
                        Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New File")
                    }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(380.dp),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    items(editorState.files, key = { it.relativePath }) { node ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(enabled = !node.isDirectory) {
                                    onSelectTab(node.relativePath)
                                    showExplorer = false
                                }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (node.isDirectory) Icons.Default.Folder else Icons.Default.Description,
                                contentDescription = null,
                                tint = if (node.isDirectory) NexVioletBright else NexCobaltBright,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = node.relativePath,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (node.isDirectory) NexTextSecondary else NexTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // Search & Replace Dialog
    if (showSearch) {
        var searchTxt by remember { mutableStateOf(editorState.searchQuery) }
        var replaceTxt by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSearch = false },
            title = { Text("Search & Replace in Project") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = searchTxt,
                            onValueChange = { searchTxt = it },
                            label = { Text("Find") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = { onSearch(searchTxt) }) { Text("Find") }
                    }
                    OutlinedTextField(
                        value = replaceTxt,
                        onValueChange = { replaceTxt = it },
                        label = { Text("Replace all with") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (editorState.searchHits.isNotEmpty()) {
                        Text("${editorState.searchHits.size} match(es):", style = MaterialTheme.typography.labelSmall, color = NexCobaltBright)
                        LazyColumn(modifier = Modifier.height(160.dp)) {
                            items(editorState.searchHits.take(25)) { hit ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSelectTab(hit.relativePath); showSearch = false }
                                        .padding(vertical = 6.dp)
                                ) {
                                    Text("${hit.relativePath}:${hit.lineNumber}", style = MaterialTheme.typography.labelSmall, color = NexCobaltBright)
                                    Text(hit.linePreview, style = MaterialTheme.typography.labelSmall, color = NexTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = searchTxt.isNotBlank(),
                    onClick = { onReplaceAll(searchTxt, replaceTxt); showSearch = false }
                ) { Text("Replace All") }
            },
            dismissButton = { TextButton(onClick = { showSearch = false }) { Text("Close") } }
        )
    }

    // New File Dialog
    if (showNewFile) {
        var path by remember { mutableStateOf("app/src/main/java/NewScreen.kt") }
        AlertDialog(
            onDismissRequest = { showNewFile = false },
            title = { Text("Create New File") },
            text = {
                OutlinedTextField(
                    value = path,
                    onValueChange = { path = it },
                    label = { Text("Relative path") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = { onCreateFile(path); showNewFile = false }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showNewFile = false }) { Text("Cancel") } }
        )
    }

    // AI Code Assist Result Sheet
    if (assistState !is AiAssistState.Idle) {
        ModalBottomSheet(onDismissRequest = onDismissAssist, containerColor = NexSurfaceCard) {
            Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                when (assistState) {
                    is AiAssistState.Streaming -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = NexCobaltBright)
                            Spacer(Modifier.width(10.dp))
                            Text(assistState.title, style = MaterialTheme.typography.titleMedium, color = NexTextPrimary)
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            assistState.text,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = JetBrainsMonoFamily,
                            color = NexTextSecondary,
                            modifier = Modifier.height(300.dp).verticalScroll(rememberScrollState())
                        )
                    }
                    is AiAssistState.Done -> {
                        Text(assistState.title, style = MaterialTheme.typography.titleMedium, color = NexCobaltBright)
                        Text("via ${assistState.modelUsed}", style = MaterialTheme.typography.labelSmall, color = NexTextMuted)
                        Spacer(Modifier.height(12.dp))
                        Text(
                            assistState.text,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = JetBrainsMonoFamily,
                            color = NexTextPrimary,
                            modifier = Modifier.height(320.dp).verticalScroll(rememberScrollState())
                        )
                    }
                    is AiAssistState.Error -> {
                        Text("AI Assist Error", style = MaterialTheme.typography.titleMedium, color = NexRose)
                        Spacer(Modifier.height(6.dp))
                        Text(assistState.message, color = NexTextSecondary)
                    }
                    AiAssistState.Idle -> {}
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
