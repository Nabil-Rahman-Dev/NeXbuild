package com.example.core.security

/**
 * Scrubs sensitive credentials, tokens, private keys, and keystore passwords
 * from logs and code snippets before transmission to Gemini AI or export.
 */
object SecretRedactor {

    private data class Rule(val label: String, val regex: Regex)

    private val rules = listOf(
        Rule(
            "GOOGLE_API_KEY",
            Regex("""AIza[0-9A-Za-z\-_]{20,}""")
        ),
        Rule(
            "PRIVATE_KEY_BLOCK",
            Regex("""-----BEGIN [A-Z0-9 ]*PRIVATE KEY-----[\s\S]*?-----END [A-Z0-9 ]*PRIVATE KEY-----""")
        ),
        Rule(
            "BEARER_TOKEN",
            Regex("""(?i)(Bearer\s+)[A-Za-z0-9\-._~+/]+=*""")
        ),
        Rule(
            "OPENAI_OR_SECRET_KEY",
            Regex("""\b(?:sk|ghp|gho|xoxb|AKIA)[A-Za-z0-9_\-]{16,}\b""")
        ),
        // Only quoted literals: code like `password: String` or `= System.getenv(...)` stays untouched.
        Rule(
            "SECRET_ASSIGNMENT",
            Regex("""(?i)\b([\w.\-]*?(?:password|api_key|apiKey|secret|token))\b(["']?\s*[=:]\s*)(["'])(?!\[REDACTED)([^"'\n]{4,})\3""")
        ),
        // Unquoted .properties / .env lines. A digit is required so identifiers are not matched.
        Rule(
            "SECRET_PROPERTY",
            Regex("""(?im)^([ \t]*[\w.\-]*?(?:password|api_key|apiKey|secret|token))([ \t]*=[ \t]*)(?=[^\s]*\d)([^\s"'(){}\[\],;]{4,})[ \t]*$""")
        )
    )

    data class RedactionResult(
        val sanitizedText: String,
        val redactedCount: Int,
        val matchedCategories: List<String>
    )

    fun redactWithReport(input: String): RedactionResult {
        var output = input
        var total = 0
        val categories = linkedSetOf<String>()

        for (rule in rules) {
            val matches = rule.regex.findAll(output).count()
            if (matches > 0) {
                total += matches
                categories.add(rule.label)
                output = when (rule.label) {
                    "BEARER_TOKEN" -> rule.regex.replace(output) { "${it.groupValues[1]}[REDACTED_TOKEN]" }
                    "SECRET_ASSIGNMENT" -> rule.regex.replace(output) {
                        val q = it.groupValues[3]
                        "${it.groupValues[1]}${it.groupValues[2]}$q[REDACTED_SECRET]$q"
                    }
                    "SECRET_PROPERTY" -> rule.regex.replace(output) {
                        "${it.groupValues[1]}${it.groupValues[2]}[REDACTED_SECRET]"
                    }
                    else -> rule.regex.replace(output, "[REDACTED_${rule.label}]")
                }
            }
        }
        return RedactionResult(output, total, categories.toList())
    }

    fun redact(input: String): String = redactWithReport(input).sanitizedText
}
