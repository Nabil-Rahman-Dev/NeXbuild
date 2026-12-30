package com.example.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.database.ProjectEntity
import com.example.core.database.SnapshotEntity
import com.example.core.storage.Sha256Util
import com.example.ui.components.NexCard
import com.example.ui.components.NexEmptyState
import com.example.ui.components.NexGradientButton
import com.example.ui.components.NexStatusPill
import com.example.ui.components.NexTopBar
import com.example.ui.components.StatusTone
import com.example.ui.components.statusToneFor
import com.example.ui.theme.NexAmber
import com.example.ui.theme.NexBorder
import com.example.ui.theme.NexCobalt
import com.example.ui.theme.NexCobaltBright
import com.example.ui.theme.NexEmerald
import com.example.ui.theme.NexObsidian
import com.example.ui.theme.NexRose
import com.example.ui.theme.NexSurfaceCard
import com.example.ui.theme.NexTextMuted
import com.example.ui.theme.NexTextPrimary
import com.example.ui.theme.NexTextSecondary
import com.example.ui.theme.NexVioletBright
import com.example.ui.viewmodel.ImportState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ProjectManagerScreen(
    projects: List<ProjectEntity>,
    snapshots: List<SnapshotEntity>,
    onOpenInEditor: (String) -> Unit,
    onImportZip: () -> Unit,
    onCreateTemplate: (name: String, pkg: String, kotlin: Boolean, compose: Boolean) -> Unit,
    onRename: (ProjectEntity, String) -> Unit,
    onDuplicate: (ProjectEntity) -> Unit,
    onDelete: (ProjectEntity) -> Unit,
    onCreateSnapshot: (ProjectEntity, String) -> Unit,
    onRestoreSnapshot: (SnapshotEntity) -> Unit,
    onExportZip: (ProjectEntity) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var showNewDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<ProjectEntity?>(null) }
    var snapshotTarget by remember { mutableStateOf<ProjectEntity?>(null) }

    val filtered = remember(projects, query) {
        if (query.isBlank()) projects else projects.filter {
            it.name.contains(query, true) || it.packageName.contains(query, true) || it.language.contains(query, true)
        }
    }
    val dateFmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.US) }

    Column(modifier = Modifier.fillMaxSize().background(NexObsidian)) {
        NexTopBar(
            title = "Projects",
            subtitle = "${projects.size} local project(s) in isolated storage",
            actions = {
                IconButton(onClick = onImportZip, modifier = Modifier.testTag("projects_import_zip_btn")) {
                    Icon(Icons.Default.FolderZip, contentDescription = "Import ZIP", tint = NexVioletBright)
                }
                IconButton(onClick = { showNewDialog = true }, modifier = Modifier.testTag("projects_new_template_btn")) {
                    Icon(Icons.Default.Add, contentDescription = "New Template", tint = NexCobaltBright)
                }
            }
        )

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search projects, package, or language…") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = NexTextMuted) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .testTag("projects_search_input")
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = { showNewDialog = true },
                        modifier = Modifier.weight(1f).height(50.dp).testTag("projects_blank_btn"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Template")
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    NexCard {
                        NexEmptyState(
                            icon = Icons.Default.Code,
                            title = if (query.isBlank()) "Your workspace is ready" else "No matching projects",
                            description = "Create a real Jetpack Compose template, generate a full multi-file app with Gemini, or import a ZIP project.",
                            primaryLabel = "Import Project ZIP",
                            onPrimary = onImportZip
                        )
                    }
                }
            } else {
                items(filtered, key = { it.id }) { project ->
                    var menuOpen by remember { mutableStateOf(false) }
                    val projSnapshots = snapshots.count { it.projectId == project.id }
                    NexCard(
                        onClick = { onOpenInEditor(project.id) },
                        modifier = Modifier.fillMaxWidth().testTag("project_card_${project.id}")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        project.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = NexTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    NexStatusPill(project.buildStatus.replace('_', ' '), statusToneFor(project.buildStatus))
                                }
                                Text(
                                    project.packageName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NexTextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Box {
                                IconButton(onClick = { menuOpen = true }) {
                                    Icon(Icons.Default.MoreVert, contentDescription = "Project options", tint = NexTextSecondary)
                                }
                                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                    DropdownMenuItem(
                                        text = { Text("Open in Editor") },
                                        leadingIcon = { Icon(Icons.Default.Code, null) },
                                        onClick = { menuOpen = false; onOpenInEditor(project.id) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Rename") },
                                        leadingIcon = { Icon(Icons.Default.DriveFileRenameOutline, null) },
                                        onClick = { menuOpen = false; renameTarget = project }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Duplicate") },
                                        leadingIcon = { Icon(Icons.Default.ContentCopy, null) },
                                        onClick = { menuOpen = false; onDuplicate(project) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Snapshots ($projSnapshots)") },
                                        leadingIcon = { Icon(Icons.Default.History, null) },
                                        onClick = { menuOpen = false; snapshotTarget = project }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Export ZIP") },
                                        leadingIcon = { Icon(Icons.Default.Archive, null) },
                                        onClick = { menuOpen = false; onExportZip(project) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Delete", color = NexRose) },
                                        leadingIcon = { Icon(Icons.Default.Delete, null, tint = NexRose) },
                                        onClick = { menuOpen = false; onDelete(project) }
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${project.language} • ${project.framework}", style = MaterialTheme.typography.bodySmall, color = NexTextSecondary)
                            Text("AGP ${project.agpVersion}", style = MaterialTheme.typography.labelSmall, color = NexCobaltBright)
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "${project.fileCount} files • ${Sha256Util.formatBytes(project.sizeBytes)} • ${project.sourceOrigin}",
                                style = MaterialTheme.typography.bodySmall,
                                color = NexTextMuted
                            )
                            Text(dateFmt.format(Date(project.lastModified)), style = MaterialTheme.typography.bodySmall, color = NexTextMuted)
                        }
                    }
                }
            }
        }
    }

    if (showNewDialog) {
        NewTemplateDialog(
            onDismiss = { showNewDialog = false },
            onCreate = { name, pkg, kt, compose ->
                showNewDialog = false
                onCreateTemplate(name, pkg, kt, compose)
            }
        )
    }

    renameTarget?.let { target ->
        var text by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Project") },
            text = {
                OutlinedTextField(value = text, onValueChange = { text = it }, label = { Text("Project name") }, singleLine = true)
            },
            confirmButton = {
                Button(onClick = { onRename(target, text); renameTarget = null }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Cancel") } }
        )
    }

    snapshotTarget?.let { target ->
        val projectSnaps = snapshots.filter { it.projectId == target.id }
        var label by remember { mutableStateOf("Backup ${projectSnaps.size + 1}") }
        AlertDialog(
            onDismissRequest = { snapshotTarget = null },
            title = { Text("Snapshots: ${target.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = label,
                            onValueChange = { label = it },
                            label = { Text("Snapshot label") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = { onCreateSnapshot(target, label) }) { Text("Save") }
                    }
                    if (projectSnaps.isEmpty()) {
                        Text("No snapshots yet. Save one before major refactors.", style = MaterialTheme.typography.bodySmall, color = NexTextMuted)
                    } else {
                        projectSnaps.take(6).forEach { snap ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(NexObsidian)
                                    .border(1.dp, NexBorder, RoundedCornerShape(10.dp))
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(snap.label, style = MaterialTheme.typography.titleSmall, color = NexTextPrimary)
                                    Text(
                                        "${snap.fileCount} files • ${Sha256Util.formatBytes(snap.sizeBytes)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NexTextMuted
                                    )
                                }
                                IconButton(onClick = { onRestoreSnapshot(snap); snapshotTarget = null }) {
                                    Icon(Icons.Default.Restore, contentDescription = "Restore snapshot", tint = NexEmerald)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { snapshotTarget = null }) { Text("Close") } }
        )
    }
}

@Composable
private fun NewTemplateDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String, Boolean, Boolean) -> Unit
) {
    var name by remember { mutableStateOf("NexStarter") }
    var pkg by remember { mutableStateOf("com.nabil.nexstarter") }
    var useKotlin by remember { mutableStateOf(true) }
    var useCompose by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Android Template") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("App Name") }, singleLine = true)
                OutlinedTextField(value = pkg, onValueChange = { pkg = it }, label = { Text("Package Name") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = useKotlin, onClick = { useKotlin = true }, label = { Text("Kotlin") })
                    FilterChip(selected = !useKotlin, onClick = { useKotlin = false; useCompose = false }, label = { Text("Java") })
                }
                if (useKotlin) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = useCompose, onClick = { useCompose = true }, label = { Text("Compose") })
                        FilterChip(selected = !useCompose, onClick = { useCompose = false }, label = { Text("Views") })
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onCreate(name, pkg, useKotlin, useCompose) }) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun ZipImporterScreen(
    importState: ImportState,
    onBack: () -> Unit,
    onPickZip: (Uri, String) -> Unit,
    onCommitImport: (ImportState.Preview) -> Unit,
    onReset: () -> Unit
) {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val displayName = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            } ?: "project.zip"
            onPickZip(uri, displayName)
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(NexObsidian)) {
        NexTopBar(
            title = "ZIP Project Importer",
            subtitle = "Safe Android archive scanner & extractor",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                NexCard(
                    onClick = { launcher.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) },
                    modifier = Modifier.fillMaxWidth().testTag("zip_picker_card")
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Default.UploadFile, contentDescription = "Pick ZIP", tint = NexCobaltBright, modifier = Modifier.size(44.dp))
                        Spacer(Modifier.height(10.dp))
                        Text("Select Android Project .ZIP", style = MaterialTheme.typography.titleMedium, color = NexTextPrimary)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Uses Android Storage Access Framework — zero broad storage permissions required.",
                            style = MaterialTheme.typography.bodySmall,
                            color = NexTextSecondary
                        )
                    }
                }
            }

            item {
                NexCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Shield, contentDescription = null, tint = NexEmerald, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Active Security Guards", style = MaterialTheme.typography.titleSmall, color = NexTextPrimary)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("• Zip Slip canonical path containment", style = MaterialTheme.typography.bodySmall, color = NexTextSecondary)
                    Text("• Archive bomb ratio guard (max 120:1, 150 MB total)", style = MaterialTheme.typography.bodySmall, color = NexTextSecondary)
                    Text("• Single file limit 25 MB / max 5,000 entries", style = MaterialTheme.typography.bodySmall, color = NexTextSecondary)
                    Text("• Isolated private app storage per project", style = MaterialTheme.typography.bodySmall, color = NexTextSecondary)
                }
            }

            when (importState) {
                ImportState.Scanning -> {
                    item {
                        NexCard {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                CircularProgressIndicator(color = NexCobaltBright, modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                                Text("Scanning archive security & Gradle structure…", color = NexTextPrimary)
                            }
                        }
                    }
                }
                is ImportState.Error -> {
                    item {
                        NexCard(borderColor = NexRose.copy(alpha = 0.5f)) {
                            Text("Import Rejected", style = MaterialTheme.typography.titleMedium, color = NexRose)
                            Spacer(Modifier.height(6.dp))
                            Text(importState.message, style = MaterialTheme.typography.bodyMedium, color = NexTextSecondary)
                            Spacer(Modifier.height(10.dp))
                            TextButton(onClick = onReset) { Text("Try Another Archive") }
                        }
                    }
                }
                is ImportState.Preview -> {
                    val m = importState.metadata
                    val sec = m.securityReport
                    item {
                        NexCard(borderColor = NexCobalt.copy(alpha = 0.5f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(m.projectName, style = MaterialTheme.typography.titleLarge, color = NexTextPrimary)
                                NexStatusPill(
                                    if (m.isAndroidProject) "ANDROID DETECTED" else "SOURCE ARCHIVE",
                                    if (m.isAndroidProject) StatusTone.SUCCESS else StatusTone.WARNING
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(m.packageName, style = MaterialTheme.typography.labelMedium, color = NexCobaltBright)
                            Spacer(Modifier.height(12.dp))
                            MetaRow("Language", if (m.hasKotlin && m.hasJava) "Kotlin & Java" else if (m.hasKotlin) "Kotlin" else if (m.hasJava) "Java" else "Other")
                            MetaRow("UI Stack", if (m.isCompose) "Jetpack Compose" else "Android Views / XML")
                            MetaRow("Gradle Wrapper", if (m.hasGradleWrapper) "Present (${m.gradleVersion})" else "Not bundled")
                            MetaRow("AGP Version", m.agpVersion)
                            MetaRow("SDK Range", "minSdk ${m.minSdk} / targetSdk ${m.targetSdk}")
                            MetaRow("Files Extracted", "${sec.extractedFiles} (${Sha256Util.formatBytes(sec.totalExtractedBytes)})")
                            if (sec.warningMessage != null) {
                                Spacer(Modifier.height(8.dp))
                                Text(sec.warningMessage, style = MaterialTheme.typography.bodySmall, color = NexAmber)
                            }
                            if (m.detectedDependencies.isNotEmpty()) {
                                Spacer(Modifier.height(12.dp))
                                Text("Detected Dependencies (${m.detectedDependencies.size})", style = MaterialTheme.typography.titleSmall, color = NexTextPrimary)
                                Spacer(Modifier.height(6.dp))
                                m.detectedDependencies.take(10).forEach { dep ->
                                    Text("• $dep", style = MaterialTheme.typography.labelSmall, color = NexTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            Spacer(Modifier.height(16.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(onClick = onReset, modifier = Modifier.weight(1f)) { Text("Cancel") }
                                NexGradientButton(
                                    text = "Import Project",
                                    onClick = { onCommitImport(importState) },
                                    modifier = Modifier.weight(1f),
                                    testTag = "zip_commit_import_btn"
                                )
                            }
                        }
                    }
                }
                is ImportState.Imported -> {
                    item {
                        NexCard(borderColor = NexEmerald.copy(alpha = 0.5f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.CheckCircle, null, tint = NexEmerald)
                                Spacer(Modifier.width(8.dp))
                                Text("Imported '${importState.projectName}' successfully", color = NexEmerald, style = MaterialTheme.typography.titleSmall)
                            }
                        }
                    }
                }
                ImportState.Idle -> {}
            }
        }
    }
}

@Composable
private fun MetaRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = NexTextMuted)
        Text(value, style = MaterialTheme.typography.labelMedium, color = NexTextPrimary)
    }
}
