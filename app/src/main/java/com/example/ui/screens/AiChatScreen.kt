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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.database.AiMessageEntity
import com.example.core.database.ProjectEntity
import com.example.core.storage.StudioSettings
import com.example.ui.components.NexEmptyState
import com.example.ui.components.NexStatusPill
import com.example.ui.components.NexTopBar
import com.example.ui.components.StatusTone
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NexBorder
import com.example.ui.theme.NexCobalt
import com.example.ui.theme.NexCobaltBright
import com.example.ui.theme.NexCobaltDim
import com.example.ui.theme.NexObsidian
import com.example.ui.theme.NexRose
import com.example.ui.theme.NexRoseDim
import com.example.ui.theme.NexSurfaceCard
import com.example.ui.theme.NexTextMuted
import com.example.ui.theme.NexTextPrimary
import com.example.ui.theme.NexTextSecondary

@Composable
fun AiChatScreen(
    messages: List<AiMessageEntity>,
    streamingText: String?,
    errorMessage: String?,
    activeProject: ProjectEntity?,
    settings: StudioSettings,
    onBack: () -> Unit,
    onSend: (String, ByteArray?) -> Unit,
    onClear: () -> Unit,
    onDismissError: () -> Unit
) {
    var input by remember { mutableStateOf("") }
    var image by remember { mutableStateOf<ByteArray?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val pickImage = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.GetContent()
    ) { uri -> if (uri != null) image = loadJpeg(context, uri) }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size, streamingText) {
        if (messages.isNotEmpty() || streamingText != null) {
            listState.animateScrollToItem((messages.size + if (streamingText != null) 1 else 0).coerceAtLeast(0))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NexObsidian)
            .imePadding()
    ) {
        NexTopBar(
            title = "Gemini AI Chat",
            subtitle = activeProject?.let { "Context: ${it.name}" } ?: "Global Android Studio assistant",
            onBack = onBack,
            actions = {
                IconButton(onClick = onClear) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = "Clear conversation", tint = NexTextSecondary)
                }
            }
        )

        if (settings.includeProjectContextInAi && activeProject != null) {
            Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)) {
                NexStatusPill(
                    text = if (settings.redactSecretsBeforeAi) "CONTEXT + REDACTION ON" else "PROJECT CONTEXT ON",
                    tone = StatusTone.INFO
                )
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (messages.isEmpty() && streamingText == null) {
                item {
                    NexEmptyState(
                        icon = Icons.Default.AutoAwesome,
                        title = "Ask Gemini anything",
                        description = "Get Jetpack Compose layouts, Gradle troubleshooting, Kotlin refactoring, unit tests, or architecture reviews tailored to your active project."
                    )
                    Spacer(Modifier.height(8.dp))
                    val chips = listOf(
                        "Explain my Gradle dependencies",
                        "Review MainActivity for bugs",
                        "Write a Compose dark card component",
                        "How to optimize APK size with R8?"
                    )
                    chips.forEach { suggestion ->
                        AssistChip(
                            onClick = { onSend(suggestion, null) },
                            label = { Text(suggestion) },
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }
                }
            } else {
                items(messages, key = { it.id }) { msg ->
                    ChatBubble(role = msg.role, text = msg.content, modelLabel = msg.modelUsed)
                }
            }

            if (streamingText != null) {
                item {
                    if (streamingText.isEmpty()) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = NexCobaltBright)
                            Spacer(Modifier.width(8.dp))
                            Text("Thinking with ${settings.selectedModel}…", style = MaterialTheme.typography.bodySmall, color = NexTextSecondary)
                        }
                    } else {
                        ChatBubble(role = "model", text = streamingText, modelLabel = settings.selectedModel)
                    }
                }
            }
        }

        if (errorMessage != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(NexRoseDim)
                    .border(1.dp, NexRose.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(errorMessage, style = MaterialTheme.typography.bodySmall, color = NexRose, modifier = Modifier.weight(1f))
                Text("Dismiss", style = MaterialTheme.typography.labelSmall, color = NexTextPrimary, modifier = Modifier.padding(start = 8.dp))
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            androidx.compose.material3.TextButton(
                onClick = { if (image == null) pickImage.launch("image/*") else image = null }
            ) { Text(if (image == null) "📷" else "📷 ✕") }
            OutlinedTextField(
                value = input,
                onValueChange = { input = it; if (errorMessage != null) onDismissError() },
                placeholder = { Text("Ask about Kotlin, Compose, Gradle…") },
                maxLines = 4,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.weight(1f).testTag("ai_chat_input")
            )
            IconButton(
                onClick = {
                    val text = input.trim()
                    if (text.isNotEmpty() || image != null) {
                        onSend(text.ifEmpty { "এই ছবিটা দেখে সমস্যা ও সমাধান বলো।" }, image)
                        image = null
                        input = ""
                    }
                },
                enabled = (input.isNotBlank() || image != null) && streamingText == null,
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (input.isNotBlank() && streamingText == null) NexCobalt else NexSurfaceCard)
                    .testTag("ai_chat_send_btn")
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Send prompt",
                    tint = if (input.isNotBlank() && streamingText == null) NexObsidian else NexTextMuted
                )
            }
        }
    }
}

@Composable
private fun ChatBubble(role: String, text: String, modelLabel: String) {
    val isUser = role == "user"
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 330.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(if (isUser) NexCobaltDim else NexSurfaceCard)
                .border(1.dp, if (isUser) NexCobalt.copy(alpha = 0.45f) else NexBorder, RoundedCornerShape(16.dp))
                .padding(12.dp)
        ) {
            if (!isUser) {
                Text(modelLabel, style = MaterialTheme.typography.labelSmall, color = NexCobaltBright)
                Spacer(Modifier.height(4.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = if (!isUser && text.contains("```")) JetBrainsMonoFamily else null,
                color = NexTextPrimary
            )
        }
    }
}
