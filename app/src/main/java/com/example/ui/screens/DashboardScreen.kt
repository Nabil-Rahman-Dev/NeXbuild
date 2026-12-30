package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.database.BuildRecordEntity
import com.example.core.database.ProjectEntity
import com.example.core.database.RuntimeComponentEntity
import com.example.core.storage.Sha256Util
import com.example.engine.DeviceTelemetry
import com.example.ui.components.NexCard
import com.example.ui.components.NexEmptyState
import com.example.ui.components.NexSectionHeader
import com.example.ui.components.NexStatusPill
import com.example.ui.components.StatusTone
import com.example.ui.components.statusToneFor
import com.example.ui.navigation.NexRoutes
import com.example.ui.theme.NexBorder
import com.example.ui.theme.NexCobalt
import com.example.ui.theme.NexCobaltBright
import com.example.ui.theme.NexCobaltDim
import com.example.ui.theme.NexEmerald
import com.example.ui.theme.NexObsidian
import com.example.ui.theme.NexSurfaceCard
import com.example.ui.theme.NexSurfaceElevated
import com.example.ui.theme.NexTextMuted
import com.example.ui.theme.NexTextPrimary
import com.example.ui.theme.NexTextSecondary
import com.example.ui.theme.NexViolet
import com.example.ui.theme.NexVioletBright
import com.example.ui.theme.NexVioletDim

@Composable
fun DashboardScreen(
    projects: List<ProjectEntity>,
    builds: List<BuildRecordEntity>,
    components: List<RuntimeComponentEntity>,
    telemetry: DeviceTelemetry,
    artifactCount: Int,
    onNavigate: (String) -> Unit,
    onOpenProjectInEditor: (String) -> Unit
) {
    val previewPainter = if (LocalInspectionMode.current) painterResource(R.drawable.img_nexbuild_hero) else null
    val verifiedCount = components.count { it.required && it.status == "VERIFIED" }
    val requiredCount = components.count { it.required }.coerceAtLeast(1)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(NexObsidian),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "NexBuild",
                        style = MaterialTheme.typography.headlineLarge,
                        color = NexTextPrimary
                    )
                    Text(
                        text = "Powered by NexBrand • On-Device Android IDE",
                        style = MaterialTheme.typography.bodySmall,
                        color = NexTextSecondary
                    )
                }
                IconButton(
                    onClick = { onNavigate(NexRoutes.SETTINGS) },
                    modifier = Modifier.testTag("dashboard_settings_button")
                ) {
                    Icon(Icons.Default.Settings, contentDescription = "Settings", tint = NexTextSecondary)
                }
            }
        }

        // Hero Studio Banner
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 8.5f)
                    .clip(RoundedCornerShape(20.dp))
                    .border(1.dp, NexBorder, RoundedCornerShape(20.dp))
                    .clickable { onNavigate(NexRoutes.PROJECTS) }
                    .testTag("dashboard_hero_ai_card")
            ) {
                AsyncImage(
                    model = R.drawable.img_nexbuild_hero,
                    contentDescription = "NexBuild Studio Hero",
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    NexObsidian.copy(alpha = 0.94f),
                                    NexObsidian.copy(alpha = 0.65f),
                                    Color.Transparent
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxWidth(0.72f)
                        .padding(20.dp)
                ) {
                    NexStatusPill(
                        text = "GEMINI 4 HYDROGEN",
                        tone = StatusTone.INFO
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Build Apps.\nAnywhere. Anytime.",
                        style = MaterialTheme.typography.headlineMedium,
                        color = NexTextPrimary
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Create Kotlin & Compose projects, inspect code, and build APKs.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NexTextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Quick Actions Grid
        item {
            NexSectionHeader("Studio Actions")
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickActionTile(
                    icon = Icons.Default.AutoAwesome,
                    label = "New Project",
                    subtitle = "From template",
                    accent = NexCobaltBright,
                    bg = NexCobaltDim.copy(alpha = 0.55f),
                    onClick = { onNavigate(NexRoutes.PROJECTS) },
                    modifier = Modifier.weight(1f).testTag("qa_ai_creator")
                )
                QuickActionTile(
                    icon = Icons.Default.FolderZip,
                    label = "Import ZIP",
                    subtitle = "Safe extract",
                    accent = NexVioletBright,
                    bg = NexVioletDim.copy(alpha = 0.55f),
                    onClick = { onNavigate(NexRoutes.ZIP_IMPORTER) },
                    modifier = Modifier.weight(1f).testTag("qa_import_zip")
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickActionTile(
                    icon = Icons.Default.Code,
                    label = "Code Editor",
                    subtitle = "Multi-tab IDE",
                    accent = NexCobaltBright,
                    bg = NexSurfaceElevated,
                    onClick = { onNavigate(NexRoutes.CODE_EDITOR) },
                    modifier = Modifier.weight(1f).testTag("qa_code_editor")
                )
                QuickActionTile(
                    icon = Icons.Default.Chat,
                    label = "AI Chat",
                    subtitle = "Fix & explain",
                    accent = NexVioletBright,
                    bg = NexSurfaceElevated,
                    onClick = { onNavigate(NexRoutes.AI_CHAT) },
                    modifier = Modifier.weight(1f).testTag("qa_ai_chat")
                )
            }
        }

        // NELBE Host Telemetry Summary
        item {
            NexCard(
                onClick = { onNavigate(NexRoutes.RUNTIME_MANAGER) },
                modifier = Modifier.fillMaxWidth().testTag("dashboard_nelbe_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(NexCobaltDim),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Memory, contentDescription = null, tint = NexCobaltBright, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("NELBE Build Engine", style = MaterialTheme.typography.titleMedium, color = NexTextPrimary)
                            Text(
                                "${telemetry.primaryAbi} • ${telemetry.androidVersion} • ${telemetry.cpuCores} cores",
                                style = MaterialTheme.typography.bodySmall,
                                color = NexTextSecondary
                            )
                        }
                    }
                    NexStatusPill(
                        text = if (verifiedCount == requiredCount) "READY" else "$verifiedCount/$requiredCount",
                        tone = if (verifiedCount == requiredCount) StatusTone.SUCCESS else StatusTone.WARNING
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricChip("RAM Free", "${telemetry.availableRamMb} MB", Modifier.weight(1f))
                    MetricChip("Disk Free", "${telemetry.freeStorageMb / 1024} GB", Modifier.weight(1f))
                    MetricChip("Thermal", telemetry.thermalStatusLabel, Modifier.weight(1f))
                    MetricChip("Artifacts", "$artifactCount", Modifier.weight(1f))
                }
            }
        }

        // Recent Projects
        item {
            NexSectionHeader(
                title = "Recent Projects",
                actionLabel = "View all",
                onAction = { onNavigate(NexRoutes.PROJECTS) }
            )
        }

        if (projects.isEmpty()) {
            item {
                NexCard {
                    NexEmptyState(
                        icon = Icons.Default.Code,
                        title = "No projects yet",
                        description = "Start from a template or import an Android Studio ZIP archive.",
                        primaryLabel = "New Project",
                        onPrimary = { onNavigate(NexRoutes.PROJECTS) }
                    )
                }
            }
        } else {
            items(projects.take(3), key = { it.id }) { project ->
                NexCard(
                    onClick = { onOpenProjectInEditor(project.id) },
                    modifier = Modifier.fillMaxWidth().testTag("recent_project_${project.id}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = project.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = NexTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = project.packageName,
                                style = MaterialTheme.typography.labelSmall,
                                color = NexTextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        NexStatusPill(
                            text = project.buildStatus.replace('_', ' '),
                            tone = statusToneFor(project.buildStatus)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("${project.language} • ${project.framework}", style = MaterialTheme.typography.bodySmall, color = NexTextSecondary)
                        Text("${project.fileCount} files", style = MaterialTheme.typography.bodySmall, color = NexTextMuted)
                        Text(Sha256Util.formatBytes(project.sizeBytes), style = MaterialTheme.typography.bodySmall, color = NexTextMuted)
                    }
                }
            }
        }

        // Secondary Tool Links
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MiniToolLink(Icons.Default.Build, "Build Center", { onNavigate(NexRoutes.BUILD_CENTER) }, Modifier.weight(1f))
                MiniToolLink(Icons.Default.Terminal, "Build Logs", { onNavigate(NexRoutes.BUILD_LOGS) }, Modifier.weight(1f))
                MiniToolLink(Icons.Default.Inventory2, "Artifacts", { onNavigate(NexRoutes.ARTIFACTS) }, Modifier.weight(1f))
            }
        }

        if (builds.isNotEmpty()) {
            item {
                NexSectionHeader("Latest Build Runs", "Logs", { onNavigate(NexRoutes.BUILD_LOGS) })
            }
            items(builds.take(2), key = { it.id }) { run ->
                NexCard(onClick = { onNavigate(NexRoutes.BUILD_LOGS) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${run.projectName} • ${run.taskType}", style = MaterialTheme.typography.titleSmall, color = NexTextPrimary)
                            Text(run.summary, style = MaterialTheme.typography.bodySmall, color = NexTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Spacer(Modifier.width(8.dp))
                        NexStatusPill(run.status.replace('_', ' '), statusToneFor(run.status))
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    subtitle: String,
    accent: Color,
    bg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    NexCard(
        modifier = modifier,
        containerColor = bg,
        borderColor = accent.copy(alpha = 0.25f),
        contentPadding = PaddingValues(14.dp),
        onClick = onClick
    ) {
        Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(10.dp))
        Text(label, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = NexTextPrimary)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = NexTextSecondary)
    }
}

@Composable
private fun MetricChip(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(NexObsidian)
            .border(1.dp, NexBorder, RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.Start
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = NexTextMuted, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(value, style = MaterialTheme.typography.labelMedium, color = NexEmerald, maxLines = 1)
    }
}

@Composable
private fun MiniToolLink(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(NexSurfaceCard)
            .border(1.dp, NexBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = label, tint = NexCobaltBright, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = NexTextSecondary, maxLines = 1)
    }
}
