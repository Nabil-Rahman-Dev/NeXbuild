package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.database.ProjectEntity
import com.example.engine.DiagnosticLogEntry
import com.example.engine.DiffEngine
import com.example.engine.LogSeverity
import com.example.gemini.AiFilePatch
import com.example.ui.components.DiffViewerBlock
import com.example.ui.components.NexCard
import com.example.ui.components.NexEmptyState
import com.example.ui.components.NexGradientButton
import com.example.ui.components.NexStatusPill
import com.example.ui.components.NexTopBar
import com.example.ui.components.statusToneFor
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NexAmber
import com.example.ui.theme.NexBorder
import com.example.ui.theme.NexCobaltBright
import com.example.ui.theme.NexEmerald
import com.example.ui.theme.NexObsidian
import com.example.ui.theme.NexRose
import com.example.ui.theme.NexSurfaceCard
import com.example.ui.theme.NexTextMuted
import com.example.ui.theme.NexTextPrimary
import com.example.ui.theme.NexTextSecondary
import com.example.ui.viewmodel.RepairState

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun BuildLogsScreen(
    activeProject: ProjectEntity?,
    logs: List<DiagnosticLogEntry>,
    repairState: RepairState,
    onBack: () -> Unit,
    onDiagnoseWithAi: (ProjectEntity, List<DiagnosticLogEntry>) -> Unit,
    onReadFileForDiff: (String, String) -> String,
    onApplyPatches: (ProjectEntity, List<AiFilePatch>) -> Unit,
    onDismissRepair: () -> Unit
) {
    var filter by remember { mutableStateOf("ALL") }
    val filtered = remember(logs, filter) {
        when (filter) {
            "ERRORS" -> logs.filter { it.severity == LogSeverity.ERROR }
            "WARN" -> logs.filter { it.severity == LogSeverity.WARN }
            "INFO" -> logs.filter { it.severity == LogSeverity.INFO }
            else -> logs
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(NexObsidian)) {
        NexTopBar(
            title = "Build Logs & AI Repair",
            subtitle = "${logs.count { it.severity == LogSeverity.ERROR }} error(s) • ${logs.count { it.severity == LogSeverity.WARN }} warning(s)",
            onBack = onBack
        )

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("ALL", "ERRORS", "WARN", "INFO").forEach { key ->
                FilterChip(
                    selected = filter == key,
                    onClick = { filter = key },
                    label = { Text(key) }
                )
            }
        }

        if (activeProject != null && logs.isNotEmpty()) {
            NexGradientButton(
                text = "Diagnose & Fix with Gemini AI",
                icon = Icons.Default.AutoAwesome,
                onClick = { onDiagnoseWithAi(activeProject, logs) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                testTag = "logs_fix_with_ai_btn"
            )
        }

        if (filtered.isEmpty()) {
            NexEmptyState(
                icon = Icons.Default.Terminal,
                title = "No logs in view",
                description = "Run Pre-Flight Validation or a Build task from Build Center to inspect structured diagnostics here."
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(filtered) { entry ->
                    val fg = when (entry.severity) {
                        LogSeverity.ERROR -> NexRose
                        LogSeverity.WARN -> NexAmber
                        LogSeverity.INFO -> NexTextSecondary
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(NexSurfaceCard)
                            .border(1.dp, if (entry.severity == LogSeverity.ERROR) NexRose.copy(alpha = 0.4f) else NexBorder, RoundedCornerShape(10.dp))
                            .padding(10.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("[${entry.severity}] [${entry.tag}]", style = MaterialTheme.typography.labelSmall, color = fg)
                            if (entry.filePath != null) {
                                Text(entry.filePath, style = MaterialTheme.typography.labelSmall, color = NexCobaltBright)
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(entry.message, style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFamily, color = NexTextPrimary)
                    }
                }
            }
        }
    }

    if (repairState !is RepairState.Idle && activeProject != null) {
        ModalBottomSheet(onDismissRequest = onDismissRepair, containerColor = NexSurfaceCard) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (repairState) {
                    is RepairState.Analyzing -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = NexCobaltBright)
                            Spacer(Modifier.width(12.dp))
                            Text(repairState.status, color = NexTextPrimary)
                        }
                    }
                    is RepairState.Error -> {
                        Text("AI Repair Error", style = MaterialTheme.typography.titleMedium, color = NexRose)
                        Text(repairState.message, color = NexTextSecondary)
                        OutlinedButton(onClick = onDismissRepair, modifier = Modifier.fillMaxWidth()) { Text("Close") }
                    }
                    is RepairState.Ready -> {
                        val prop = repairState.proposal
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("AI Repair Proposal", style = MaterialTheme.typography.titleLarge, color = NexTextPrimary)
                            NexStatusPill(prop.confidence, statusToneFor(prop.confidence))
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Shield, null, tint = NexEmerald, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "${repairState.redactedCount} secret(s) scrubbed • via ${prop.modelUsed}",
                                style = MaterialTheme.typography.labelSmall,
                                color = NexEmerald
                            )
                        }
                        NexCard(containerColor = NexObsidian) {
                            Text(prop.summary, style = MaterialTheme.typography.titleSmall, color = NexCobaltBright)
                            Spacer(Modifier.height(4.dp))
                            Text(prop.rootCause, style = MaterialTheme.typography.bodySmall, color = NexTextSecondary)
                        }
                        prop.patches.forEach { patch ->
                            val original = remember(patch.filePath) { onReadFileForDiff(activeProject.id, patch.filePath) }
                            val diff = remember(original, patch.updatedContent) { DiffEngine.computeDiff(original, patch.updatedContent) }
                            Text(patch.filePath, style = MaterialTheme.typography.labelMedium, color = NexCobaltBright)
                            Text(patch.explanation, style = MaterialTheme.typography.bodySmall, color = NexTextMuted)
                            DiffViewerBlock(diff)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(onClick = onDismissRepair, modifier = Modifier.weight(1f)) { Text("Reject") }
                            Button(
                                onClick = { onApplyPatches(activeProject, prop.patches) },
                                enabled = prop.patches.isNotEmpty(),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Snapshot & Apply")
                            }
                        }
                    }
                    RepairState.Idle -> {}
                }
                Spacer(Modifier.height(14.dp))
            }
        }
    }
}
