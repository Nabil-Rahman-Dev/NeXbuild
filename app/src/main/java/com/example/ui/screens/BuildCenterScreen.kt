package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.database.BuildRecordEntity
import com.example.core.database.ProjectEntity
import com.example.core.database.RuntimeComponentEntity
import com.example.engine.BuildTaskType
import com.example.engine.DeviceTelemetry
import com.example.engine.LogSeverity
import com.example.ui.components.NexCard
import com.example.ui.components.NexEmptyState
import com.example.ui.components.NexGradientButton
import com.example.ui.components.NexSectionHeader
import com.example.ui.components.NexStatusPill
import com.example.ui.components.NexTopBar
import com.example.ui.components.StatusTone
import com.example.ui.components.statusToneFor
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NexAmber
import com.example.ui.theme.NexBorder
import com.example.ui.theme.NexCobaltBright
import com.example.ui.theme.NexEmerald
import com.example.ui.theme.NexObsidian
import com.example.ui.theme.NexRose
import com.example.ui.theme.NexTextMuted
import com.example.ui.theme.NexTextPrimary
import com.example.ui.theme.NexTextSecondary
import com.example.ui.viewmodel.BuildLiveState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BuildCenterScreen(
    activeProject: ProjectEntity?,
    components: List<RuntimeComponentEntity>,
    telemetry: DeviceTelemetry,
    buildLive: BuildLiveState,
    buildHistory: List<BuildRecordEntity>,
    activeSigningAlias: String?,
    latestApk: com.example.core.database.ArtifactEntity?,
    onStartBuild: (ProjectEntity, BuildTaskType) -> Unit,
    onCancelBuild: () -> Unit,
    onOpenLogs: () -> Unit,
    onOpenRuntime: () -> Unit,
    onOpenProjects: () -> Unit,
    onOpenSettings: () -> Unit
) {
    var selectedTask by remember { mutableStateOf(BuildTaskType.PREFLIGHT_VALIDATE) }
    val verifiedReq = components.count { it.required && it.status == "VERIFIED" }
    val totalReq = components.count { it.required }.coerceAtLeast(1)
    val nativeReady = verifiedReq == totalReq
    val context = androidx.compose.ui.platform.LocalContext.current

    // Opens the system installer as soon as a build started from this screen produces an APK.
    var buildStartedAt by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(0L) }
    androidx.compose.runtime.LaunchedEffect(buildLive.isRunning, buildLive.lastStatus, latestApk?.id) {
        if (buildLive.isRunning) {
            if (buildStartedAt == 0L) buildStartedAt = System.currentTimeMillis()
        } else if (buildStartedAt > 0L && buildLive.lastStatus == "SUCCESS" &&
            latestApk != null && latestApk.createdAt >= buildStartedAt - 2000
        ) {
            buildStartedAt = 0L
            com.example.core.storage.ArtifactShareHelper.installApk(context, latestApk)
        } else if (buildLive.lastStatus != "SUCCESS") {
            buildStartedAt = 0L
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(NexObsidian)) {
        NexTopBar(
            title = "Build Center",
            subtitle = "NELBE • Embedded Local Build Engine",
            actions = {
                OutlinedButton(
                    onClick = onOpenLogs,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.Terminal, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Logs")
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (activeProject == null) {
                item {
                    NexCard {
                        NexEmptyState(
                            icon = Icons.Default.Build,
                            title = "No active project",
                            description = "Select or generate a project before running NELBE validation or compilation tasks.",
                            primaryLabel = "Choose Project",
                            onPrimary = onOpenProjects
                        )
                    }
                }
            } else {
                item {
                    NexCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(activeProject.name, style = MaterialTheme.typography.titleLarge, color = NexTextPrimary)
                                Text(activeProject.packageName, style = MaterialTheme.typography.labelSmall, color = NexCobaltBright)
                            }
                            NexStatusPill(
                                text = if (nativeReady) "TOOLCHAIN READY" else "PREFLIGHT ONLY",
                                tone = if (nativeReady) StatusTone.SUCCESS else StatusTone.WARNING
                            )
                        }
                        if (!nativeReady) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "Native ARM64 toolchain components ($verifiedReq/$totalReq verified) are not yet installed. Pre-flight validation runs real XML, Manifest, Kotlin/Java, and secret checks. Tap Install All in Runtime Manager to enable local Gradle compilation — NexBuild never fakes APK output.",
                                style = MaterialTheme.typography.bodySmall,
                                color = NexAmber
                            )
                        }
                    }
                }

                item {
                    NexCard {
                        Text("Select Build Task", style = MaterialTheme.typography.titleMedium, color = NexTextPrimary)
                        Spacer(Modifier.height(8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            BuildTaskType.entries.forEach { task ->
                                FilterChip(
                                    selected = selectedTask == task,
                                    onClick = { selectedTask = task },
                                    label = { Text(task.label) }
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        if (buildLive.isRunning) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp, color = NexCobaltBright)
                                Text("Running ${buildLive.activeTaskLabel}…", color = NexTextPrimary, modifier = Modifier.weight(1f))
                                Button(
                                    onClick = onCancelBuild,
                                    colors = ButtonDefaults.buttonColors(containerColor = NexRose, contentColor = NexObsidian)
                                ) {
                                    Icon(Icons.Default.Cancel, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Cancel")
                                }
                            }
                        } else {
                            NexGradientButton(
                                text = "Run ${selectedTask.label}",
                                icon = Icons.Default.PlayArrow,
                                onClick = { onStartBuild(activeProject, selectedTask) },
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "build_center_run_btn"
                            )
                        }
                    }
                }
            }

            if (latestApk != null && !buildLive.isRunning) {
                item {
                    NexCard {
                        Text("APK ready: ${latestApk.fileName}", style = MaterialTheme.typography.titleMedium, color = NexTextPrimary)
                        Spacer(Modifier.height(10.dp))
                        NexGradientButton(
                            text = "Install APK",
                            icon = Icons.Default.PlayArrow,
                            onClick = { com.example.core.storage.ArtifactShareHelper.installApk(context, latestApk) },
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "build_center_install_btn"
                        )
                        OutlinedButton(
                            onClick = { com.example.core.storage.ArtifactShareHelper.shareArtifact(context, latestApk) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Share APK") }
                    }
                }
            }

            // Signing & Resource Row
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NexCard(onClick = onOpenSettings, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Key, null, tint = NexCobaltBright, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.height(6.dp))
                        Text("Signing Key", style = MaterialTheme.typography.labelSmall, color = NexTextMuted)
                        Text(activeSigningAlias ?: "Not set", style = MaterialTheme.typography.titleSmall, color = NexTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    NexCard(onClick = onOpenRuntime, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Memory, null, tint = NexEmerald, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.height(6.dp))
                        Text("RAM / Heap Cap", style = MaterialTheme.typography.labelSmall, color = NexTextMuted)
                        Text("${telemetry.availableRamMb} / ${telemetry.recommendedGradleHeapMb}m", style = MaterialTheme.typography.titleSmall, color = NexTextPrimary)
                    }
                }
            }

            // Live Console Preview
            if (buildLive.logs.isNotEmpty() || buildLive.lastSummary != null) {
                item {
                    NexCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Console Output", style = MaterialTheme.typography.titleMedium, color = NexTextPrimary)
                            buildLive.lastStatus?.let { NexStatusPill(it.replace('_', ' '), statusToneFor(it)) }
                        }
                        buildLive.lastSummary?.let {
                            Spacer(Modifier.height(6.dp))
                            Text(it, style = MaterialTheme.typography.bodySmall, color = NexTextSecondary)
                        }
                        Spacer(Modifier.height(10.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(NexObsidian)
                                .border(1.dp, NexBorder, RoundedCornerShape(10.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            buildLive.logs.takeLast(14).forEach { entry ->
                                val color = when (entry.severity) {
                                    LogSeverity.ERROR -> NexRose
                                    LogSeverity.WARN -> NexAmber
                                    LogSeverity.INFO -> NexTextSecondary
                                }
                                Text(
                                    text = "[${entry.tag}] ${entry.message}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFamily,
                                    color = color,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            if (buildHistory.isNotEmpty()) {
                item { NexSectionHeader("Build History") }
                items(buildHistory.take(8), key = { it.id }) { rec ->
                    NexCard(onClick = onOpenLogs) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${rec.projectName} — ${rec.taskType}", style = MaterialTheme.typography.titleSmall, color = NexTextPrimary)
                                Text(rec.summary, style = MaterialTheme.typography.bodySmall, color = NexTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${rec.durationMs}ms • ${rec.errorCount} err / ${rec.warningCount} warn", style = MaterialTheme.typography.labelSmall, color = NexTextMuted)
                            }
                            Spacer(Modifier.width(8.dp))
                            NexStatusPill(rec.status.replace('_', ' '), statusToneFor(rec.status))
                        }
                    }
                }
            }
        }
    }
}
