package com.example.gemini

import android.util.Log
import com.example.core.security.PathSecurity
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class AiFilePatch(
    val filePath: String,
    val explanation: String,
    val updatedContent: String
)

data class AiRepairProposal(
    val summary: String,
    val rootCause: String,
    val confidence: String,
    val modelUsed: String,
    val patches: List<AiFilePatch>
)

data class ModelOption(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val recommendedThinking: ThinkingLevel
)

object GeminiModels {
    const val HYDROGEN = "gemini-4-hydrogen"
    const val FLASH_LITE = "gemini-3.5-flash-lite"
    const val FLASH_38 = "gemini-3.8-flash"

    val supportedModels = listOf(
        ModelOption(
            id = HYDROGEN,
            displayName = "Gemini 4 Hydrogen",
            subtitle = "Default flagship model for code generation, debugging, and architecture",
            recommendedThinking = ThinkingLevel.LOW
        ),
        ModelOption(
            id = FLASH_LITE,
            displayName = "Gemini 3.5 Flash-Lite",
            subtitle = "Ultra-fast model for quick code Q&A and automatic transient failover",
            recommendedThinking = ThinkingLevel.MINIMAL
        ),
        ModelOption(
            id = FLASH_38,
            displayName = "Gemini 3.8 Flash",
            subtitle = "Balanced high-throughput model for iterative refactoring and tests",
            recommendedThinking = ThinkingLevel.LOW
        )
    )

    fun thinkingFor(modelId: String): ThinkingLevel = when (modelId) {
        FLASH_LITE -> ThinkingLevel.MINIMAL
        else -> ThinkingLevel.LOW
    }
}

class NexBuildAiEngine {


    private val repairSchema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string(description = "Short headline of the repair"),
            "rootCause" to Schema.string(description = "Clear explanation of why the error occurred"),
            "confidence" to Schema.enumeration(
                values = listOf("HIGH", "MEDIUM", "LOW"),
                description = "Confidence level in the proposed patch"
            ),
            "patches" to Schema.array(
                description = "Targeted file modifications required to resolve the error",
                items = Schema.obj(
                    properties = mapOf(
                        "filePath" to Schema.string(description = "Relative path of the file to update"),
                        "explanation" to Schema.string(description = "What changed in this file and why"),
                        "updatedContent" to Schema.string(description = "Complete updated content of this file")
                    )
                )
            )
        )
    )

    private val chatSystemInstruction = content {
        text(
            "You are NexBuild AI, an expert Android & Kotlin/Jetpack Compose development engineer inside NexBuild IDE (by NexBrand). " +
                "Give precise, production-ready guidance, real Kotlin/Gradle/XML code, and concise explanations. " +
                "Never suggest unrestricted shell commands or hardcoded secrets. Respect Android edge-to-edge, Material 3, and ARM64 device constraints."
        )
    }

    private fun buildTextModel(modelName: String): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = chatSystemInstruction,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = GeminiModels.thinkingFor(modelName)
                }
            }
        )

    private fun buildStructuredModel(modelName: String, schema: Schema, maxTokens: Int = 8192): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
                maxOutputTokens = maxTokens
                thinkingConfig = thinkingConfig {
                    thinkingLevel = GeminiModels.thinkingFor(modelName)
                }
            }
        )

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> executeWithFailover(
        primaryModelName: String,
        fallbackModelName: String,
        allowFailover: Boolean,
        factory: (String) -> GenerativeModel,
        primaryTimeoutMs: Long = PRIMARY_TIMEOUT_MS,
        fallbackTimeoutMs: Long = FALLBACK_TIMEOUT_MS,
        block: suspend (GenerativeModel, String) -> T
    ): T {
        val primary = factory(primaryModelName)
        try {
            return withTimeout(primaryTimeoutMs) { block(primary, primaryModelName) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            if (!allowFailover || primaryModelName == fallbackModelName) throw e
            Log.w(TAG, "Primary model $primaryModelName timed out; failing over to $fallbackModelName", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!allowFailover || primaryModelName == fallbackModelName || !isTransientFailure(e)) {
                throw e
            }
            Log.w(TAG, "Transient failure on $primaryModelName; failing over to $fallbackModelName", e)
        }
        val fallback = factory(fallbackModelName)
        return withTimeout(fallbackTimeoutMs) { block(fallback, fallbackModelName) }
    }

    suspend fun diagnoseAndProposeFix(
        projectName: String,
        sanitizedLogs: String,
        relevantFiles: Map<String, String>,
        primaryModelName: String,
        fallbackModelName: String,
        allowFailover: Boolean,
        onStatus: (String) -> Unit
    ): AiRepairProposal {
        // Callers pass whole files only; truncating here would make the model return cut-off files.
        val fileContext = relevantFiles.entries.joinToString("\n\n") { (path, content) ->
            "=== FILE: $path ===\n$content"
        }
        val repairPrompt = """
Analyze the following Android build/diagnostic logs for project "$projectName".
Secrets have already been redacted. Propose minimal, surgical, syntactically valid file fixes ONLY for files present in the context or clearly implicated. Never overwrite unrelated files.

=== DIAGNOSTIC LOGS ===
${sanitizedLogs.take(6000)}

=== PROJECT FILES ===
$fileContext
        """.trimIndent()

        val (jsonText, modelUsed) = executeWithFailover(
            primaryModelName = primaryModelName,
            fallbackModelName = fallbackModelName,
            allowFailover = allowFailover,
            factory = { modelId -> buildStructuredModel(modelId, repairSchema, maxTokens = 32_768) },
            primaryTimeoutMs = LONG_PRIMARY_TIMEOUT_MS,
            fallbackTimeoutMs = LONG_FALLBACK_TIMEOUT_MS
        ) { model, activeModel ->
            onStatus("Analyzing build diagnostics with $activeModel…")
            val buffer = StringBuilder()
            model.generateContentStream(repairPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString() to activeModel
        }

        if (jsonText.isBlank()) throw IllegalStateException("Empty repair proposal returned.")
        val json = JSONObject(jsonText)
        val patchesArr = json.optJSONArray("patches")
        val patches = mutableListOf<AiFilePatch>()
        if (patchesArr != null) {
            for (i in 0 until patchesArr.length()) {
                val p = patchesArr.getJSONObject(i)
                val safePath = PathSecurity.sanitizeRelativePath(p.getString("filePath")) ?: continue
                patches.add(
                    AiFilePatch(
                        filePath = safePath,
                        explanation = p.optString("explanation", "Targeted fix"),
                        updatedContent = p.getString("updatedContent")
                    )
                )
            }
        }
        return AiRepairProposal(
            summary = json.optString("summary", "Proposed repair"),
            rootCause = json.optString("rootCause", "Unknown root cause"),
            confidence = json.optString("confidence", "MEDIUM"),
            modelUsed = modelUsed,
            patches = patches
        )
    }

    suspend fun streamChatReply(
        historyPairs: List<Pair<String, String>>,
        userMessage: String,
        projectContextSummary: String?,
        primaryModelName: String,
        fallbackModelName: String,
        allowFailover: Boolean,
        onChunk: (accumulated: String, activeModel: String) -> Unit
    ): Pair<String, String> {
        val chatHistory = mutableListOf<Content>()
        if (!projectContextSummary.isNullOrBlank()) {
            chatHistory.add(content("user") { text("Active NexBuild project context:\n$projectContextSummary") })
            chatHistory.add(content("model") { text("Understood. I have the active project context ready.") })
        }
        historyPairs.takeLast(12).forEach { (role, text) ->
            chatHistory.add(content(role) { text(text) })
        }

        return executeWithFailover(
            primaryModelName = primaryModelName,
            fallbackModelName = fallbackModelName,
            allowFailover = allowFailover,
            factory = { modelId -> buildTextModel(modelId) }
        ) { model, activeModel ->
            val chat = model.startChat(history = chatHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(userMessage).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString(), activeModel)
                }
            }
            buffer.toString() to activeModel
        }
    }

    suspend fun streamCodeAction(
        actionLabel: String,
        filePath: String,
        codeContent: String,
        primaryModelName: String,
        fallbackModelName: String,
        allowFailover: Boolean,
        onChunk: (String) -> Unit
    ): Pair<String, String> {
        val prompt = """
Perform the following Android IDE task: $actionLabel
Target file: $filePath

```
${codeContent.take(10_000)}
```
Provide clear, well-formatted output suitable for a mobile developer IDE.
        """.trimIndent()

        return executeWithFailover(
            primaryModelName = primaryModelName,
            fallbackModelName = fallbackModelName,
            allowFailover = allowFailover,
            factory = { modelId -> buildTextModel(modelId) }
        ) { model, activeModel ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
            }
            buffer.toString() to activeModel
        }
    }

    companion object {
        private const val TAG = "NexBuildAiEngine"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private const val LONG_PRIMARY_TIMEOUT_MS = 150_000L
        private const val LONG_FALLBACK_TIMEOUT_MS = 180_000L

        private val TRANSIENT_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_PHRASES = listOf(
            "unavailable", "overloaded", "high demand", "resource exhausted",
            "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
        )
    }
}
