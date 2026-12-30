package com.example.gemini

import android.util.Log
import com.example.core.security.PathSecurity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import java.io.IOException
import java.util.concurrent.TimeUnit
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

data class ModelOption(val id: String, val displayName: String, val subtitle: String, val thinking: String)

/** Models that have a free tier in the Gemini API. */
object GeminiModels {
    const val FLASH_LITE = "gemini-3.5-flash-lite"
    const val FLASH_LITE_31 = "gemini-3.1-flash-lite"
    const val FLASH_38 = "gemini-3.8-flash"

    val supportedModels = listOf(
        ModelOption(FLASH_LITE, "Gemini 3.5 Flash-Lite", "Default: fast, good for code", "minimal"),
        ModelOption(FLASH_LITE_31, "Gemini 3.1 Flash-Lite", "Fast and light", "minimal"),
        ModelOption(FLASH_38, "Gemini 3.8 Flash", "Smarter but slower, lower free limits", "low")
    )

    fun valid(id: String) = if (supportedModels.any { it.id == id }) id else FLASH_LITE
    fun fallbackFor(id: String) = if (id == FLASH_LITE) FLASH_LITE_31 else FLASH_LITE
    fun thinkingFor(id: String) = supportedModels.firstOrNull { it.id == id }?.thinking ?: "low"
}

class GeminiApiException(val code: Int, message: String) : IOException(message)

class NexBuildAiEngine(private val apiKey: () -> String?) {

    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()

    private fun str() = JSONObject().put("type", "STRING")
    private fun obj(vararg p: Pair<String, JSONObject>) = JSONObject()
        .put("type", "OBJECT")
        .put("properties", JSONObject().apply { p.forEach { put(it.first, it.second) } })
        .put("required", JSONArray(p.map { it.first }))

    private val repairSchema = obj(
        "summary" to str(),
        "rootCause" to str(),
        "confidence" to str().put("enum", JSONArray(listOf("HIGH", "MEDIUM", "LOW"))),
        "patches" to JSONObject().put("type", "ARRAY").put(
            "items", obj("filePath" to str(), "explanation" to str(), "updatedContent" to str())
        )
    )

    private val systemText =
        "You are NexBuild AI, an expert Android & Kotlin/Jetpack Compose development engineer inside NexBuild IDE (by NexBrand). " +
            "Give precise, production-ready guidance, real Kotlin/Gradle/XML code, and concise explanations. " +
            "Never suggest unrestricted shell commands or hardcoded secrets. Respect Android edge-to-edge, Material 3, and ARM64 device constraints."

    private fun message(role: String, text: String, jpeg: ByteArray? = null): JSONObject {
        val parts = JSONArray().put(JSONObject().put("text", text))
        if (jpeg != null) {
            val data = android.util.Base64.encodeToString(jpeg, android.util.Base64.NO_WRAP)
            parts.put(JSONObject().put("inlineData", JSONObject().put("mimeType", "image/jpeg").put("data", data)))
        }
        return JSONObject().put("role", role).put("parts", parts)
    }

    /** Asks for whole project files; returns relative path to content. */
    suspend fun generateFiles(prompt: String, jpeg: ByteArray?, model: String, allowFailover: Boolean): Map<String, String> {
        val schema = obj("files" to JSONObject().put("type", "ARRAY").put("items", obj("path" to str(), "content" to str())))
        val text = executeWithFailover(model, allowFailover, 180_000L, 180_000L) {
            generate(it, listOf(message("user", prompt, jpeg)), schema, 32_768)
        }
        val files = JSONObject(text).getJSONArray("files")
        return (0 until files.length()).associate {
            val file = files.getJSONObject(it)
            file.getString("path").removePrefix("/") to file.getString("content")
        }
    }

    /** Streams one generateContent call and returns the whole text. */
    private suspend fun generate(
        model: String,
        contents: List<JSONObject>,
        schema: JSONObject? = null,
        maxTokens: Int? = null,
        onText: (String) -> Unit = {}
    ): String = withContext(Dispatchers.IO) {
        val key = apiKey()?.takeIf { it.isNotBlank() }
            ?: throw GeminiApiException(401, "No Gemini API key. Add it in Tools → Gemini Configuration.")
        val config = JSONObject()
            .put("thinkingConfig", JSONObject().put("thinkingLevel", GeminiModels.thinkingFor(model)))
        if (schema != null) config.put("responseMimeType", "application/json").put("responseSchema", schema)
        if (maxTokens != null) config.put("maxOutputTokens", maxTokens)
        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemText))))
            .put("contents", JSONArray(contents))
            .put("generationConfig", config)
        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$model:streamGenerateContent?alt=sse")
            .header("x-goog-api-key", key)
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()
        val call = http.newCall(request)
        coroutineScope {
            // Cancels the socket when the coroutine is cancelled or times out.
            val watcher = launch(start = CoroutineStart.UNDISPATCHED) {
                try { awaitCancellation() } finally { call.cancel() }
            }
            try {
                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        val raw = response.body?.string().orEmpty()
                        val detail = runCatching { JSONObject(raw).getJSONObject("error").getString("message") }
                            .getOrDefault(raw.take(300))
                        throw GeminiApiException(response.code, "HTTP ${response.code}: $detail")
                    }
                    val source = response.body!!.source()
                    val out = StringBuilder()
                    while (true) {
                        val line = source.readUtf8Line() ?: break
                        if (!line.startsWith("data:")) continue
                        val parts = JSONObject(line.substring(5).trim()).optJSONArray("candidates")
                            ?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts") ?: continue
                        for (n in 0 until parts.length()) {
                            val part = parts.getJSONObject(n)
                            if (!part.optBoolean("thought")) out.append(part.optString("text"))
                        }
                        onText(out.toString())
                    }
                    out.toString()
                }
            } catch (e: IOException) {
                ensureActive()
                throw e
            } finally {
                watcher.cancel()
            }
        }
    }

    /** Round-trip time of a tiny request in ms; throws if the key or model is rejected. */
    suspend fun ping(model: String): Long {
        val start = System.currentTimeMillis()
        withTimeout(20_000L) { generate(model, listOf(message("user", "Reply with OK")), maxTokens = 64) }
        return System.currentTimeMillis() - start
    }

    private fun isTransientFailure(e: Exception): Boolean =
        (e is GeminiApiException && e.code in setOf(404, 429, 500, 503, 504)) ||
            (e is IOException && e !is GeminiApiException)

    private suspend fun <T> executeWithFailover(
        primaryModelName: String,
        allowFailover: Boolean,
        primaryTimeoutMs: Long = PRIMARY_TIMEOUT_MS,
        fallbackTimeoutMs: Long = FALLBACK_TIMEOUT_MS,
        block: suspend (String) -> T
    ): T {
        val primary = GeminiModels.valid(primaryModelName)
        try {
            return withTimeout(primaryTimeoutMs) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            if (!allowFailover) throw e
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!allowFailover || !isTransientFailure(e)) throw e
            Log.w(TAG, "Failing over from $primary", e)
        }
        val fallback = GeminiModels.fallbackFor(primary)
        return withTimeout(fallbackTimeoutMs) { block(fallback) }
    }

    suspend fun diagnoseAndProposeFix(
        projectName: String,
        sanitizedLogs: String,
        relevantFiles: Map<String, String>,
        primaryModelName: String,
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
            primaryModelName, allowFailover, LONG_PRIMARY_TIMEOUT_MS, LONG_FALLBACK_TIMEOUT_MS
        ) { model ->
            onStatus("Analyzing build diagnostics with $model…")
            generate(model, listOf(message("user", repairPrompt)), repairSchema, 32_768) to model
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
        imageJpeg: ByteArray? = null,
        projectContextSummary: String?,
        primaryModelName: String,
        allowFailover: Boolean,
        onChunk: (accumulated: String, activeModel: String) -> Unit
    ): Pair<String, String> {
        val contents = mutableListOf<JSONObject>()
        if (!projectContextSummary.isNullOrBlank()) {
            contents.add(message("user", "Active NexBuild project context:\n$projectContextSummary"))
            contents.add(message("model", "Understood. I have the active project context ready."))
        }
        historyPairs.takeLast(12).forEach { (role, text) -> contents.add(message(role, text)) }
        contents.add(message("user", userMessage, imageJpeg))

        return executeWithFailover(primaryModelName, allowFailover) { model ->
            generate(model, contents) { onChunk(it, model) } to model
        }
    }

    suspend fun streamCodeAction(
        actionLabel: String,
        filePath: String,
        codeContent: String,
        primaryModelName: String,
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

        return executeWithFailover(primaryModelName, allowFailover) { model ->
            generate(model, listOf(message("user", prompt)), onText = onChunk) to model
        }
    }

    companion object {
        private const val TAG = "NexBuildAiEngine"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private const val LONG_PRIMARY_TIMEOUT_MS = 150_000L
        private const val LONG_FALLBACK_TIMEOUT_MS = 180_000L
    }
}
