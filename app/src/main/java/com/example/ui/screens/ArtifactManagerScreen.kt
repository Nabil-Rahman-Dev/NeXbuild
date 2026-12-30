package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.database.ArtifactEntity
import com.example.core.storage.ArtifactShareHelper
import com.example.core.storage.Sha256Util
import com.example.ui.components.NexCard
import com.example.ui.components.NexEmptyState
import com.example.ui.components.NexStatusPill
import com.example.ui.components.NexTopBar
import com.example.ui.components.StatusTone
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NexCobaltBright
import com.example.ui.theme.NexEmerald
import com.example.ui.theme.NexObsidian
import com.example.ui.theme.NexRose
import com.example.ui.theme.NexTextMuted
import com.example.ui.theme.NexTextPrimary
import com.example.ui.theme.NexTextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ArtifactManagerScreen(
    artifacts: List<ArtifactEntity>,
    onBack: () -> Unit,
    onDelete: (ArtifactEntity) -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val dateFmt = remember { SimpleDateFormat("MMM d, yyyy HH:mm", Locale.US) }
    var pendingExport by remember { mutableStateOf<ArtifactEntity?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        val art = pendingExport
        pendingExport = null
        if (uri != null && art != null) {
            val ok = ArtifactShareHelper.exportToUri(context, art.filePath, uri)
            onMessage(if (ok) "Exported ${art.fileName}" else "Export failed.")
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(NexObsidian)) {
        NexTopBar(
            title = "Artifact Manager",
            subtitle = "${artifacts.size} real output file(s) with SHA-256 verification",
            onBack = onBack
        )

        if (artifacts.isEmpty()) {
            NexEmptyState(
                icon = Icons.Default.Inventory2,
                title = "No artifacts yet",
                description = "Run a Pre-Flight Validation, export a project ZIP, or compile an APK/AAB to inspect SHA-256 checksums, share, and export files here."
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(artifacts, key = { it.id }) { art ->
                    val tone = when (art.type) {
                        "DEBUG_APK", "RELEASE_APK", "AAB" -> StatusTone.SUCCESS
                        "PROJECT_ZIP" -> StatusTone.INFO
                        else -> StatusTone.NEUTRAL
                    }
                    NexCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(art.fileName, style = MaterialTheme.typography.titleSmall, color = NexTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${art.projectName} • ${art.packageName}", style = MaterialTheme.typography.bodySmall, color = NexTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Spacer(Modifier.width(8.dp))
                            NexStatusPill(art.type.replace('_', ' '), tone)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "${Sha256Util.formatBytes(art.sizeBytes)} • ${art.versionName} • ${dateFmt.format(Date(art.createdAt))}",
                            style = MaterialTheme.typography.bodySmall,
                            color = NexTextMuted
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "SHA-256: ${art.sha256.take(24)}…${art.sha256.takeLast(8)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFamily,
                            color = NexCobaltBright
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            if (art.type == "DEBUG_APK" || art.type == "RELEASE_APK") {
                                IconButton(onClick = { ArtifactShareHelper.installApk(context, art) }) {
                                    Icon(Icons.Default.InstallMobile, contentDescription = "Install APK", tint = NexEmerald, modifier = Modifier.size(20.dp))
                                }
                            }
                            IconButton(onClick = { ArtifactShareHelper.shareArtifact(context, art) }) {
                                Icon(Icons.Default.Share, contentDescription = "Share artifact", tint = NexCobaltBright, modifier = Modifier.size(20.dp))
                            }
                            IconButton(onClick = { pendingExport = art; exportLauncher.launch(art.fileName) }) {
                                Icon(Icons.Default.Download, contentDescription = "Export artifact", tint = NexTextSecondary, modifier = Modifier.size(20.dp))
                            }
                            IconButton(onClick = { onDelete(art) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete artifact", tint = NexRose, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
