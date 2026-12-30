package com.example

import com.example.core.security.PathSecurity
import com.example.core.security.SecretRedactor
import com.example.core.storage.ProjectTemplates
import com.example.engine.DiffEngine
import com.example.engine.DiffLineType
import com.example.engine.ProjectStaticAnalyzer
import com.example.importer.ZipProjectEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.createTempDirectory

class NexBuildCoreTest {

    @Test
    fun secretRedactorScrubsKeysTokensAndPasswords() {
        val sample = """
            val apiKey = "AIzaSyExampleKey1234567890abcdefghijk"
            Authorization: Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.abc
            storePassword = "superSecretPassword123"
        """.trimIndent()
        val result = SecretRedactor.redactWithReport(sample)
        assertTrue(result.redactedCount >= 3)
        assertFalse(result.sanitizedText.contains("AIzaSyExampleKey"))
        assertFalse(result.sanitizedText.contains("superSecretPassword123"))
        assertTrue(result.sanitizedText.contains("[REDACTED"))
    }

    @Test
    fun pathSecurityBlocksZipSlipAndAllowsSafePaths() {
        val base = createTempDirectory("nex_safe_base").toFile()
        try {
            assertNull(PathSecurity.resolveSafeChild(base, "../../etc/passwd"))
            assertNull(PathSecurity.resolveSafeChild(base, "C:/Windows/system32"))
            assertNotNull(PathSecurity.resolveSafeChild(base, "app/src/main/java/Main.kt"))
            assertTrue(PathSecurity.isValidPackageName("com.nabil.nexbuild"))
            assertFalse(PathSecurity.isValidPackageName("Invalid..Package"))
        } finally {
            base.deleteRecursively()
        }
    }

    @Test
    fun diffEngineDetectsAdditionsAndRemovals() {
        val oldText = "fun hello() {\n    val x = 1\n}"
        val newText = "fun hello() {\n    val x = 2\n    println(x)\n}"
        val diff = DiffEngine.computeDiff(oldText, newText)
        assertTrue(diff.any { it.type == DiffLineType.REMOVED && it.text.contains("val x = 1") })
        assertTrue(diff.any { it.type == DiffLineType.ADDED && it.text.contains("val x = 2") })
        assertTrue(diff.any { it.type == DiffLineType.ADDED && it.text.contains("println(x)") })
    }

    @Test
    fun projectTemplateGeneratesValidGradleAndComposeFiles() {
        val files = ProjectTemplates.generateComposeProject(
            appName = "SampleApp",
            packageName = "com.nabil.sampleapp",
            useKotlin = true,
            useCompose = true
        )
        assertTrue(files.containsKey("settings.gradle.kts"))
        assertTrue(files.containsKey("app/build.gradle.kts"))
        assertTrue(files.containsKey("app/src/main/AndroidManifest.xml"))
        assertTrue(files.containsKey("app/src/main/java/com/nabil/sampleapp/MainActivity.kt"))
    }

    @Test
    fun zipImporterBlocksZipSlipAndDetectsComposeAndroidProject() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zos ->
            zos.putNextEntry(ZipEntry("../evil.sh"))
            zos.write("echo bad".toByteArray())
            zos.closeEntry()

            val template = ProjectTemplates.generateComposeProject("DemoZip", "com.nabil.demozip", true, true)
            template.forEach { (path, content) ->
                zos.putNextEntry(ZipEntry("DemoZip/$path"))
                zos.write(content.toByteArray())
                zos.closeEntry()
            }
        }
        val target = createTempDirectory("nex_zip_test").toFile()
        try {
            val meta = ZipProjectEngine().extractAndInspect(
                ByteArrayInputStream(out.toByteArray()),
                "DemoZip.zip",
                target
            )
            assertTrue(meta.isAndroidProject)
            assertTrue(meta.isCompose)
            assertTrue(meta.hasKotlin)
            assertEquals("com.nabil.demozip", meta.packageName)
            assertEquals(1, meta.securityReport.blockedPaths.size)
            assertFalse(File(target.parentFile, "evil.sh").exists())
        } finally {
            target.deleteRecursively()
        }
    }

    @Test
    fun staticAnalyzerFindsMalformedBraceInKotlin() {
        val dir = createTempDirectory("nex_analyzer").toFile()
        try {
            File(dir, "settings.gradle.kts").writeText("rootProject.name = \"Bad\"")
            File(dir, "app/build.gradle.kts").apply { parentFile?.mkdirs() }.writeText("android { compileSdk = 35 }")
            File(dir, "app/src/main/AndroidManifest.xml").apply { parentFile?.mkdirs() }.writeText("<manifest/>")
            File(dir, "app/src/main/java/Broken.kt").apply { parentFile?.mkdirs() }.writeText("package com.bad\nclass Broken {\n")

            val report = ProjectStaticAnalyzer().analyzeProject(dir)
            assertTrue(report.errors.any { it.filePath?.endsWith("Broken.kt") == true })
        } finally {
            dir.deleteRecursively()
        }
    }
}
