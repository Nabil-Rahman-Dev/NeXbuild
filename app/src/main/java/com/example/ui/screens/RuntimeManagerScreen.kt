package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.database.RuntimeComponentEntity
import com.example.core.storage.Sha256Util
import com.example.engine.DeviceTelemetry
import com.example.ui.components.NexCard
import com.example.ui.components.NexStatusPill
import com.example.ui.components.NexTopBar
import com.example.ui.components.StatusTone
import com.example.ui.components.statusToneFor
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NexBorder
import com.example.ui.theme.NexCobaltBright
import com.example.ui.theme.NexObsidian
import com.example.ui.theme.NexTextMuted
import com.example.ui.theme.NexTextPrimary
import com.example.ui.theme.NexTextSecondary

@Composable
fun RuntimeManagerScreen(
    telemetry: DeviceTelemetry,
    components: List<RuntimeComponentEntity>,
    busy: Boolean,
    cacheBytes: Long,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onImportBundle: (Uri, String) -> Unit,
    onClearCache: () -> Unit,
    environment: com.example.ui.viewmodel.EnvironmentState,
    onInstallEnvironment: () -> Unit
) {
    val previewPainter = if (LocalInspectionMode.current) painterResource(R.drawable.img_nelbe_engine) else null
    var pendingComponentId by remember { mutableStateOf("arm64-jdk") }

    val bundlePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImportBundle(uri, pendingComponentId)
    }

    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(environment.installing) {
        view.keepScreenOn = environment.installing
        onDispose { view.keepScreenOn = false }
    }

    Column(modifier = Modifier.fillMaxSize().background(NexObsidian)) {
        NexTopBar(
            title = "Runtime Manager",
            subtitle = "NELBE • ARM64 Toolchain Integrity",
            onBack = onBack,
            actions = {
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Default.Refresh, contentDescription = "Re-scan environment", tint = NexCobaltBright)
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 7.5f)
                        .clip(RoundedCornerShape(18.dp))
                        .border(1.dp, NexBorder, RoundedCornerShape(18.dp))
                ) {
                    AsyncImage(
                        model = R.drawable.img_nelbe_engine,
                        contentDescription = "NELBE embedded build engine",
                        placeholder = previewPainter,
                        error = previewPainter,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Brush.horizontalGradient(listOf(NexObsidian.copy(alpha = 0.92f), Color.Transparent)))
                    )
                    Column(modifier = Modifier.align(Alignment.CenterStart).padding(18.dp).fillMaxWidth(0.72f)) {
                        NexStatusPill(
                            text = if (telemetry.isArm64) "ARM64 COMPATIBLE" else "NON-ARM64 (${telemetry.primaryAbi})",
                            tone = if (telemetry.isArm64) StatusTone.SUCCESS else StatusTone.WARNING
                        )
                        Spacer(Modifier.height(8.dp))
                        Text("Local Toolchain Adapter", style = MaterialTheme.typography.titleLarge, color = NexTextPrimary)
                        Text(
                            "Checks real binaries in private storage. Desktop glibc Linux binaries are never falsely marked compatible.",
                            style = MaterialTheme.typography.bodySmall,
                            color = NexTextSecondary
                        )
                    }
                }
            }

            item {
                NexCard {
                    Text("Full Build Environment", style = MaterialTheme.typography.titleMedium, color = NexTextPrimary)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (environment.ready) "Ready: JDK 17, Gradle, Android SDK and NDK."
                        else "Ubuntu + JDK 17 + Gradle + Android SDK + NDK. Downloads several GB; use Wi-Fi and keep this app open.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NexTextSecondary
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onInstallEnvironment,
                        enabled = !environment.installing,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (environment.installing) "Installing…" else if (environment.ready) "Repair / Update" else "Install All (SDK, NDK, Java, Gradle)")
                    }
                    if (environment.log.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(environment.log.lines().takeLast(12).joinToString("\n"), style = MaterialTheme.typography.bodySmall, color = NexTextSecondary)
                    }
                }
            }

            item {
                NexCard {
                    Text("Host Device Probe", style = MaterialTheme.typography.titleMedium, color = NexTextPrimary)
                    Spacer(Modifier.height(8.dp))
                    ProbeLine("Supported ABIs", telemetry.supportedAbis.joinToString(", "))
                    ProbeLine("Android Version", "${telemetry.androidVersion} (API ${telemetry.sdkInt})")
                    ProbeLine("CPU Cores", "${telemetry.cpuCores}")
                    ProbeLine("Memory (Free / Total)", "${telemetry.availableRamMb} MB / ${telemetry.totalRamMb} MB")
                    ProbeLine("Storage (Free / Total)", "${telemetry.freeStorageMb / 1024} GB / ${telemetry.totalStorageMb / 1024} GB")
                    ProbeLine("Thermal Status", telemetry.thermalStatusLabel)
                    ProbeLine("Recommended Heap", "-Xmx${telemetry.recommendedGradleHeapMb}m")
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(onClick = onClearCache, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.CleaningServices, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Clear Cache (${Sha256Util.formatBytes(cacheBytes)})")
                    }
                }
            }

            if (busy) {
                item {
                    NexCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = NexCobaltBright)
                            Spacer(Modifier.width(12.dp))
                            Text("Extracting & verifying runtime bundle…", color = NexTextPrimary)
                        }
                    }
                }
            }

            items(components, key = { it.id }) { comp ->
                NexCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(comp.name, style = MaterialTheme.typography.titleSmall, color = NexTextPrimary)
                            Text(
                                "${comp.version} • ${comp.abi} • ${if (comp.required) "Required" else "Optional"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = NexTextMuted
                            )
                        }
                        NexStatusPill(comp.status.replace('_', ' '), statusToneFor(comp.status))
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(comp.notes, style = MaterialTheme.typography.bodySmall, color = NexTextSecondary)
                    if (comp.verifiedSha256.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "SHA-256: ${comp.verifiedSha256.take(24)}…",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFamily,
                            color = NexCobaltBright
                        )
                    }
                    if (comp.status != "VERIFIED") {
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onInstallEnvironment,
                            enabled = !environment.installing,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (environment.installing) "Installing…" else "Install")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProbeLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = NexTextMuted)
        Text(value, style = MaterialTheme.typography.labelSmall, color = NexTextPrimary)
    }
}
