package com.example.engine

import com.example.core.security.SecretRedactor
import org.xml.sax.InputSource
import java.io.File
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory

enum class LogSeverity { INFO, WARN, ERROR }

data class DiagnosticLogEntry(
    val timestampMs: Long,
    val severity: LogSeverity,
    val tag: String,
    val filePath: String? = null,
    val message: String
)

data class StaticAnalysisReport(
    val errors: List<DiagnosticLogEntry>,
    val warnings: List<DiagnosticLogEntry>,
    val info: List<DiagnosticLogEntry>,
    val scannedFiles: Int,
    val secretsDetected: Int
)

/**
 * Real on-device static analyzer checking Gradle files, XML well-formedness via DocumentBuilder,
 * AndroidManifest declarations, Kotlin/Java brace balance, package declarations, and secrets.
 */
class ProjectStaticAnalyzer {

    fun analyzeProject(projectDir: File): StaticAnalysisReport {
        val errors = mutableListOf<DiagnosticLogEntry>()
        val warnings = mutableListOf<DiagnosticLogEntry>()
        val info = mutableListOf<DiagnosticLogEntry>()
        var secretsFound = 0

        fun log(sev: LogSeverity, tag: String, msg: String, file: String? = null) {
            val entry = DiagnosticLogEntry(System.currentTimeMillis(), sev, tag, file, msg)
            when (sev) {
                LogSeverity.ERROR -> errors.add(entry)
                LogSeverity.WARN -> warnings.add(entry)
                LogSeverity.INFO -> info.add(entry)
            }
        }

        val hasSettings = File(projectDir, "settings.gradle.kts").exists() || File(projectDir, "settings.gradle").exists()
        val hasRootBuild = File(projectDir, "build.gradle.kts").exists() || File(projectDir, "build.gradle").exists()
        val hasAppBuild = File(projectDir, "app/build.gradle.kts").exists() || File(projectDir, "app/build.gradle").exists()
        val manifestFile = File(projectDir, "app/src/main/AndroidManifest.xml")

        if (!hasSettings) log(LogSeverity.ERROR, "GRADLE", "Missing settings.gradle[.kts] at project root.", "settings.gradle.kts")
        else log(LogSeverity.INFO, "GRADLE", "Detected settings Gradle descriptor.")

        if (!hasRootBuild) log(LogSeverity.WARN, "GRADLE", "Missing root build.gradle[.kts] file.", "build.gradle.kts")
        if (!hasAppBuild) log(LogSeverity.ERROR, "GRADLE", "Missing app/build.gradle[.kts] module configuration.", "app/build.gradle.kts")
        else log(LogSeverity.INFO, "GRADLE", "Detected Android application module script.")

        if (!manifestFile.exists()) {
            log(LogSeverity.ERROR, "MANIFEST", "Missing app/src/main/AndroidManifest.xml.", "app/src/main/AndroidManifest.xml")
        } else {
            val text = runCatching { manifestFile.readText() }.getOrDefault("")
            if (!text.contains("android.intent.action.MAIN")) {
                log(LogSeverity.WARN, "MANIFEST", "No MAIN launcher intent-filter found in AndroidManifest.xml.", "app/src/main/AndroidManifest.xml")
            }
        }

        val xmlFactory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            isExpandEntityReferences = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        }
        val files = projectDir.walkTopDown().filter { it.isFile }.toList()

        for (file in files) {
            val rel = file.relativeTo(projectDir).path.replace('\\', '/')
            if (rel.startsWith("build/") || rel.startsWith(".gradle/") || file.length() > 512_000L) continue
            val ext = file.extension.lowercase()
            if (ext !in setOf("kt", "java", "xml", "kts", "gradle", "json", "properties")) continue

            val content = runCatching { file.readText() }.getOrNull() ?: continue

            // Secret leak check
            val redaction = SecretRedactor.redactWithReport(content)
            if (redaction.redactedCount > 0) {
                secretsFound += redaction.redactedCount
                log(
                    LogSeverity.WARN,
                    "SECURITY",
                    "Detected ${redaction.redactedCount} potential hardcoded secret(s): ${redaction.matchedCategories.joinToString()}",
                    rel
                )
            }

            // Real XML validation with XXE/entity expansion disabled
            if (ext == "xml") {
                try {
                    val builder = xmlFactory.newDocumentBuilder()
                    builder.setErrorHandler(null)
                    builder.parse(InputSource(StringReader(content)))
                } catch (e: Exception) {
                    log(LogSeverity.ERROR, "XML", "Malformed XML: ${e.message?.lineSequence()?.firstOrNull() ?: "parse failure"}", rel)
                }
            }

            // Real brace/paren balance & package sanity check for Kotlin / Java
            if (ext == "kt" || ext == "java") {
                val balanceError = checkDelimiterBalance(content)
                if (balanceError != null) {
                    log(LogSeverity.ERROR, ext.uppercase(), balanceError, rel)
                }
                if (ext == "kt" && content.contains("class ") && !content.contains("package ")) {
                    log(LogSeverity.WARN, "KOTLIN", "Source file defines a class without a package declaration.", rel)
                }
                if (ext == "java" && !content.trimEnd().endsWith("}") && content.contains("class ")) {
                    log(LogSeverity.WARN, "JAVA", "Java source file may have trailing tokens after closing brace.", rel)
                }
            }

            // Check gradle files for deprecated/risky patterns
            if (file.name == "build.gradle" || file.name == "build.gradle.kts") {
                if (content.contains("jcenter(")) {
                    log(LogSeverity.WARN, "GRADLE", "Deprecated jcenter() repository detected; replace with mavenCentral().", rel)
                }
                if (rel.startsWith("app/") && !content.contains("compileSdk")) {
                    log(LogSeverity.WARN, "GRADLE", "Could not verify compileSdk declaration in module Gradle file.", rel)
                }
            }
        }

        log(LogSeverity.INFO, "ANALYZER", "Scanned ${files.size} project file(s) with ${errors.size} error(s) and ${warnings.size} warning(s).")
        return StaticAnalysisReport(errors, warnings, info, files.size, secretsFound)
    }

    /** Delimiter check that understands comments, chars, raw strings and nested `${}` templates. */
    private fun checkDelimiterBalance(source: String): String? {
        val open = ArrayDeque<Char>()
        // '"' = normal string, 'R' = raw string, '{' / '(' / '[' = code delimiters, 'T' = template body
        var i = 0
        while (i < source.length) {
            val c = source[i]
            val top = open.lastOrNull()
            if (top == '"' || top == 'R') {
                when {
                    top == '"' && c == '\\' -> i++
                    c == '$' && source.startsWith("{", i + 1) -> { open.addLast('T'); i++ }
                    top == '"' && c == '"' -> open.removeLast()
                    top == 'R' && source.startsWith("\"\"\"", i) && !source.startsWith("\"\"\"\"", i) -> {
                        open.removeLast(); i += 2
                    }
                }
            } else when {
                source.startsWith("//", i) -> {
                    val end = source.indexOf('\n', i)
                    i = if (end < 0) source.length else end
                }
                source.startsWith("/*", i) -> {
                    val end = source.indexOf("*/", i + 2)
                    i = if (end < 0) source.length else end + 1
                }
                source.startsWith("\"\"\"", i) -> { open.addLast('R'); i += 2 }
                c == '"' -> open.addLast('"')
                c == '\'' -> {
                    var j = i + 1
                    while (j < source.length && source[j] != '\'' && source[j] != '\n') {
                        if (source[j] == '\\') j++
                        j++
                    }
                    i = j
                }
                c == '{' || c == '(' || c == '[' -> open.addLast(c)
                c == '}' && top == 'T' -> open.removeLast()
                c == '}' || c == ')' || c == ']' -> {
                    val expected = when (c) { '}' -> '{'; ')' -> '('; else -> '[' }
                    if (top != expected) return "Unmatched closing '$c' detected."
                    open.removeLast()
                }
            }
            i++
        }
        val left = open.lastOrNull() ?: return null
        return when (left) {
            '"', 'R' -> "Unterminated string literal detected."
            'T' -> "Unclosed string template detected."
            else -> "Unclosed '$left' detected."
        }
    }
}
