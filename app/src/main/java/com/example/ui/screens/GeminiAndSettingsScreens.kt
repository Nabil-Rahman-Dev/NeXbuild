package com.example.ui.screens

import com.example.ui.theme.NexPalette
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.security.SigningProfile
import com.example.core.storage.Sha256Util
import com.example.core.storage.StudioSettings
import com.example.gemini.GeminiModels
import com.example.ui.components.NexCard
import com.example.ui.components.NexStatusPill
import com.example.ui.components.NexTopBar
import com.example.ui.components.StatusTone
import com.example.ui.navigation.NexRoutes
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NexBorder
import com.example.ui.theme.NexCobalt
import com.example.ui.theme.NexCobaltBright
import com.example.ui.theme.NexEmerald
import com.example.ui.theme.NexObsidian
import com.example.ui.theme.NexRose
import com.example.ui.theme.NexTextMuted
import com.example.ui.theme.NexTextPrimary
import com.example.ui.theme.NexTextSecondary
import com.example.ui.theme.NexVioletBright

@Composable
fun MoreHubScreen(onNavigate: (String) -> Unit) {
    Column(modifier = Modifier.fillMaxSize().background(NexObsidian)) {
        NexTopBar(title = "Studio Tools", subtitle = "NexBuild • Powered by NexBrand")
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item { ToolRow(Icons.Default.FolderZip, "ZIP Project Importer", "Safe extraction & Gradle inspection", NexVioletBright) { onNavigate(NexRoutes.ZIP_IMPORTER) } }
            item { ToolRow(Icons.Default.Terminal, "Build Logs & AI Repair", "Diagnostics, redaction & diff patching", NexCobaltBright) { onNavigate(NexRoutes.BUILD_LOGS) } }
            item { ToolRow(Icons.Default.Inventory2, "Artifact Manager", "APKs, AABs, logs, exports & SHA-256", NexEmerald) { onNavigate(NexRoutes.ARTIFACTS) } }
            item { ToolRow(Icons.Default.Memory, "NELBE Runtime Manager", "ARM64 device probe & toolchain bundles", NexCobaltBright) { onNavigate(NexRoutes.RUNTIME_MANAGER) } }
            item { ToolRow(Icons.Default.AutoAwesome, "Gemini Configuration", "Model selection, failover & permissions", NexVioletBright) { onNavigate(NexRoutes.GEMINI_CONFIG) } }
            item { ToolRow(Icons.Default.Settings, "Settings & Keystore Vault", "Editor prefs, RSA signing & cache", NexTextSecondary) { onNavigate(NexRoutes.SETTINGS) } }
            item { ToolRow(Icons.Default.Build, "Build Center", "Pre-flight checks & Gradle runner", NexCobaltBright) { onNavigate(NexRoutes.BUILD_CENTER) } }
            item {
                Spacer(Modifier.height(16.dp))
                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("NexBuild — Build Apps. Anywhere. Anytime.", style = MaterialTheme.typography.labelSmall, color = NexTextSecondary)
                    Text("Powered by NexBrand • © 2026 Nabil Rahman", style = MaterialTheme.typography.bodySmall, color = NexTextMuted)
                }
            }
        }
    }
}

@Composable
private fun ToolRow(icon: ImageVector, title: String, subtitle: String, tint: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    NexCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = NexTextPrimary)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = NexTextSecondary)
            }
        }
    }
}

@Composable
fun GeminiConfigScreen(
    settings: StudioSettings,
    hasApiKey: Boolean,
    speedResult: String,
    onSaveKey: (String) -> Unit,
    onSpeedTest: () -> Unit,
    onUpdateSettings: ((StudioSettings) -> StudioSettings) -> Unit,
    onBack: () -> Unit
) {
    var keyInput by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize().background(NexObsidian)) {
        NexTopBar(title = "Gemini Configuration", subtitle = "Your own API key • Free-tier models", onBack = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                NexCard {
                    Text(if (hasApiKey) "API key saved" else "Add your Gemini API key", style = MaterialTheme.typography.titleMedium, color = if (hasApiKey) NexEmerald else NexRose)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = keyInput,
                        onValueChange = { keyInput = it },
                        label = { Text(if (hasApiKey) "Replace key" else "Paste key") },
                        singleLine = true,
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth().testTag("gemini_api_key_input")
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { onSaveKey(keyInput); keyInput = "" }, enabled = keyInput.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                        Text("Save key")
                    }
                    OutlinedButton(onClick = onSpeedTest, enabled = hasApiKey, modifier = Modifier.fillMaxWidth()) {
                        Text("Speed test & pick fastest model")
                    }
                    if (speedResult.isNotEmpty()) {
                        Text(speedResult, style = MaterialTheme.typography.bodySmall, color = NexTextSecondary)
                    }
                }
            }

            item {
                NexCard {
                    Text("Active Model", style = MaterialTheme.typography.titleMedium, color = NexTextPrimary)
                    Spacer(Modifier.height(8.dp))
                    GeminiModels.supportedModels.forEach { model ->
                        val selected = settings.selectedModel == model.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onUpdateSettings { it.copy(selectedModel = model.id) } }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selected,
                                onClick = { onUpdateSettings { it.copy(selectedModel = model.id) } }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(model.displayName, style = MaterialTheme.typography.titleSmall, color = NexTextPrimary)
                                Text(model.subtitle, style = MaterialTheme.typography.bodySmall, color = NexTextSecondary)
                            }
                        }
                    }
                }
            }

            item {
                NexCard {
                    Text("Safety & Permission Controls", style = MaterialTheme.typography.titleMedium, color = NexTextPrimary)
                    Spacer(Modifier.height(8.dp))
                    SettingSwitchRow(
                        "Automatic Failover",
                        "Switch to another Flash-Lite model on timeouts/429/503",
                        settings.allowAutoFailover
                    ) { v -> onUpdateSettings { it.copy(allowAutoFailover = v) } }
                    SettingSwitchRow(
                        "Share Project Context",
                        "Attach active file tree & open buffer summary to AI Chat",
                        settings.includeProjectContextInAi
                    ) { v -> onUpdateSettings { it.copy(includeProjectContextInAi = v) } }
                    SettingSwitchRow(
                        "Require Diff Approval",
                        "Always review AI patches before writing to disk",
                        settings.requirePatchApproval
                    ) { v -> onUpdateSettings { it.copy(requirePatchApproval = v) } }
                    SettingSwitchRow(
                        "Redact Secrets Before AI",
                        "Scrub API keys, tokens, and keystore passwords from logs",
                        settings.redactSecretsBeforeAi
                    ) { v -> onUpdateSettings { it.copy(redactSecretsBeforeAi = v) } }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    settings: StudioSettings,
    signingProfiles: List<SigningProfile>,
    activeAlias: String?,
    cacheBytes: Long,
    onUpdateSettings: ((StudioSettings) -> StudioSettings) -> Unit,
    onCreateProfile: (alias: String, org: String, pwd: String) -> Unit,
    onSelectProfile: (String) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onClearCache: () -> Unit,
    onBack: () -> Unit
) {
    var showKeyDialog by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().background(NexObsidian)) {
        NexTopBar(title = "Settings & Keystore", subtitle = "Preferences, security vault & NexBrand info", onBack = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                NexCard {
                    Text("Theme", style = MaterialTheme.typography.titleMedium, color = NexTextPrimary)
                    NexPalette.all.forEach { palette ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { onUpdateSettings { it.copy(themeId = palette.id) } },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = settings.themeId == palette.id, onClick = { onUpdateSettings { it.copy(themeId = palette.id) } })
                            Text(palette.label, color = NexTextPrimary, modifier = Modifier.weight(1f))
                            listOf(palette.background, palette.accent, palette.accent2).forEach {
                                Spacer(Modifier.width(6.dp))
                                Spacer(Modifier.size(18.dp).clip(RoundedCornerShape(9.dp)).background(it).border(1.dp, NexBorder, RoundedCornerShape(9.dp)))
                            }
                        }
                    }
                }
            }

            item {
                NexCard {
                    Text("Code Editor", style = MaterialTheme.typography.titleMedium, color = NexTextPrimary)
                    Spacer(Modifier.height(8.dp))
                    Text("Font Size: ${settings.editorFontSizeSp} sp", style = MaterialTheme.typography.bodySmall, color = NexTextSecondary)
                    Slider(
                        value = settings.editorFontSizeSp.toFloat(),
                        onValueChange = { v -> onUpdateSettings { it.copy(editorFontSizeSp = v.toInt()) } },
                        valueRange = 10f..20f
                    )
                    SettingSwitchRow("Autosave", "Write edits immediately to project storage", settings.autosaveEnabled) { v ->
                        onUpdateSettings { it.copy(autosaveEnabled = v) }
                    }
                    SettingSwitchRow("Line Numbers", "Show gutter line indices in editor", settings.lineNumbersEnabled) { v ->
                        onUpdateSettings { it.copy(lineNumbersEnabled = v) }
                    }
                }
            }

            item {
                NexCard {
                    Text("NELBE Performance", style = MaterialTheme.typography.titleMedium, color = NexTextPrimary)
                    Spacer(Modifier.height(8.dp))
                    Text("Gradle Heap Cap: ${settings.maxRamAllocationMb} MB", style = MaterialTheme.typography.bodySmall, color = NexTextSecondary)
                    Slider(
                        value = settings.maxRamAllocationMb.toFloat(),
                        onValueChange = { v -> onUpdateSettings { it.copy(maxRamAllocationMb = (v.toInt() / 128) * 128) } },
                        valueRange = 512f..3072f
                    )
                    SettingSwitchRow("Thermal Guard", "Warn and throttle builds when device heats up", settings.thermalGuardEnabled) { v ->
                        onUpdateSettings { it.copy(thermalGuardEnabled = v) }
                    }
                    SettingSwitchRow("Offline Cache Mode", "Prefer local cached dependencies only", settings.offlineCacheMode) { v ->
                        onUpdateSettings { it.copy(offlineCacheMode = v) }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = onClearCache, modifier = Modifier.fillMaxWidth()) {
                        Text("Clean Build Cache (${Sha256Util.formatBytes(cacheBytes)})")
                    }
                }
            }

            item {
                NexCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Key, null, tint = NexCobaltBright, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Signing Keystore Vault", style = MaterialTheme.typography.titleMedium, color = NexTextPrimary)
                        }
                        IconButton(onClick = { showKeyDialog = true }, modifier = Modifier.testTag("settings_add_key_btn")) {
                            Icon(Icons.Default.Add, contentDescription = "Create signing key", tint = NexCobaltBright)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    if (signingProfiles.isEmpty()) {
                        Text("No RSA-2048 signing profiles yet. Credentials are encrypted via Android Keystore AES-GCM.", style = MaterialTheme.typography.bodySmall, color = NexTextMuted)
                    } else {
                        signingProfiles.forEach { profile ->
                            val isActive = profile.alias == activeAlias
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(NexObsidian)
                                    .border(1.dp, if (isActive) NexCobalt else NexBorder, RoundedCornerShape(10.dp))
                                    .clickable { onSelectProfile(profile.alias) }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(profile.alias, style = MaterialTheme.typography.titleSmall, color = NexTextPrimary)
                                        if (isActive) {
                                            Spacer(Modifier.width(6.dp))
                                            NexStatusPill("ACTIVE", StatusTone.SUCCESS)
                                        }
                                    }
                                    Text("${profile.organization} • ${profile.keyAlgorithm}", style = MaterialTheme.typography.labelSmall, color = NexTextSecondary)
                                    Text(profile.fingerprintSha256.take(26) + "…", style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFamily, color = NexCobaltBright)
                                }
                                IconButton(onClick = { onDeleteProfile(profile.alias) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete key", tint = NexRose)
                                }
                            }
                        }
                    }
                }
            }

            item {
                NexCard {
                    Text("About NexBuild", style = MaterialTheme.typography.titleMedium, color = NexTextPrimary)
                    Spacer(Modifier.height(6.dp))
                    Text("Package: com.nabil.nexbuild", style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFamily, color = NexCobaltBright)
                    Text("Developer: Nabil Rahman", style = MaterialTheme.typography.bodySmall, color = NexTextSecondary)
                    Text("Organization: NexBrand", style = MaterialTheme.typography.bodySmall, color = NexTextSecondary)
                    Text("© 2026 Nabil Rahman. All rights reserved.", style = MaterialTheme.typography.bodySmall, color = NexTextMuted)
                }
            }
        }
    }

    if (showKeyDialog) {
        var alias by remember { mutableStateOf("nexbrand_release") }
        var org by remember { mutableStateOf("NexBrand") }
        var pwd by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showKeyDialog = false },
            title = { Text("Create Signing Identity") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = alias, onValueChange = { alias = it }, label = { Text("Key Alias") }, singleLine = true)
                    OutlinedTextField(value = org, onValueChange = { org = it }, label = { Text("Organization") }, singleLine = true)
                    OutlinedTextField(value = pwd, onValueChange = { pwd = it }, label = { Text("Keystore Password (AES-GCM encrypted)") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = { onCreateProfile(alias, org, pwd); showKeyDialog = false }) { Text("Generate RSA-2048") }
            },
            dismissButton = { TextButton(onClick = { showKeyDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun SettingSwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = NexTextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = NexTextSecondary)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
