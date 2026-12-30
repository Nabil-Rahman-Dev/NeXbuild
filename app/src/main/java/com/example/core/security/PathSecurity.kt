package com.example.core.security

import java.io.File

/**
 * Enforces strict path containment, preventing ZIP Slip and AI path-traversal writes.
 */
object PathSecurity {

    private val forbiddenSegments = setOf("..", ".", "")
    private val safePackageRegex = Regex("""^[a-z][a-z0-9_]*(\.[a-z][a-z0-9_]*)+$""")

    fun sanitizeRelativePath(rawPath: String): String? {
        val normalized = rawPath.replace('\\', '/').trim().trim('/')
        if (normalized.isEmpty() || normalized.contains('\u0000')) return null
        if (normalized.matches(Regex("""^[A-Za-z]:/.*"""))) return null
        val parts = normalized.split('/')
        if (parts.any { it in forbiddenSegments }) return null
        return parts.joinToString("/")
    }

    fun resolveSafeChild(baseDir: File, relativePath: String): File? {
        val clean = sanitizeRelativePath(relativePath) ?: return null
        val canonicalBase = baseDir.canonicalFile
        val target = File(canonicalBase, clean).canonicalFile
        val basePath = canonicalBase.path
        val targetPath = target.path
        if (targetPath == basePath || targetPath.startsWith(basePath + File.separator)) {
            return target
        }
        return null
    }

    fun isValidPackageName(pkg: String): Boolean = safePackageRegex.matches(pkg.trim())

    fun sanitizeFolderName(name: String): String {
        val cleaned = name.trim()
            .replace(Regex("""[^A-Za-z0-9_\- ]"""), "")
            .replace(Regex("""\s+"""), "_")
            .take(48)
        return cleaned.ifBlank { "nexbuild_project" }
    }
}
