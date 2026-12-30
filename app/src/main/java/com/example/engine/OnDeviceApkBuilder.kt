package com.example.engine

import android.content.Context
import com.android.apksig.ApkSigner
import com.android.tools.r8.CompilationMode
import com.android.tools.r8.D8
import com.android.tools.r8.D8Command
import com.android.tools.r8.OutputMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.PrintStream
import java.io.PrintWriter
import java.io.StringWriter
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import org.jetbrains.kotlin.cli.common.ExitCode
import org.jetbrains.kotlin.cli.jvm.K2JVMCompiler
import org.eclipse.jdt.internal.compiler.batch.Main as Ecj

/**
 * AIDE-style APK pipeline that runs entirely on the device:
 * aapt2 (shipped as a native library) -> kotlinc -> ECJ -> D8 -> package -> apksig.
 * Supports Java/Kotlin + XML projects without Maven dependencies.
 */
class OnDeviceApkBuilder(
    private val aapt2: File,
    private val androidJarProvider: () -> File,
    private val signingKey: () -> Pair<PrivateKey, X509Certificate>,
    private val kotlinStdlib: () -> File,
    private val kotlinPluginRoot: () -> File
) {
    constructor(context: Context, signingKey: () -> Pair<PrivateKey, X509Certificate>) : this(
        aapt2 = File(context.applicationInfo.nativeLibraryDir, "libaapt2.so"),
        androidJarProvider = { extractAsset(context, "android.jar", "nelbe/android-34.jar") },
        signingKey = signingKey,
        kotlinStdlib = { extractAsset(context, "kotlin-stdlib.jar", "nelbe/kotlin-2.1.0/kotlin-stdlib.jar") },
        kotlinPluginRoot = {
            extractAsset(context, "compiler.xml", "nelbe/kotlin-2.1.0/root/META-INF/extensions/compiler.xml")
                .parentFile!!.parentFile!!.parentFile!!
        }
    )

    /** Null when this project can be built here, otherwise the reason it cannot. */
    fun unsupportedReason(projectDir: File): String? {
        val main = File(projectDir, "app/src/main")
        val gradle = gradleText(projectDir)
        return when {
            !aapt2.exists() -> "aapt2 is only bundled for arm64 devices."
            !File(main, "AndroidManifest.xml").exists() -> "app/src/main/AndroidManifest.xml is missing."
            Regex("""compose\s*=\s*true|kotlin\.plugin\.compose""").containsMatchIn(gradle) ->
                "Jetpack Compose cannot be compiled on device; use Kotlin or Java with XML/Views."
            Regex("""(?m)^\s*(implementation|api|compileOnly|runtimeOnly)\b(?!\s*\(?\s*(fileTree|files))""")
                .containsMatchIn(gradle) ->
                "Maven/AndroidX dependencies are not supported on device; only jars in app/libs."
            File(main, "jniLibs").exists() -> "Native libraries (jniLibs) are not supported on device yet."
            else -> null
        }
    }

    /** Builds a signed APK at [output]. Throws with the compiler's own message on failure. */
    fun build(projectDir: File, workDir: File, output: File, debug: Boolean, log: (String) -> Unit) {
        workDir.deleteRecursively()
        workDir.mkdirs()
        try {
            val main = File(projectDir, "app/src/main")
            val gradle = gradleText(projectDir)
            val androidJar = androidJarProvider()
            val minSdk = maxOf(number(gradle, "minSdk") ?: 24, 24)
            val targetSdk = minOf(number(gradle, "targetSdk") ?: 34, 34)
            val manifest = prepareManifest(main, gradle, File(workDir, "AndroidManifest.xml"))

            val gen = File(workDir, "gen").apply { mkdirs() }
            val baseApk = File(workDir, "base.apk")
            val link = mutableListOf(
                "link", "-o", baseApk.path, "-I", androidJar.path,
                "--manifest", manifest.path, "--java", gen.path,
                "--min-sdk-version", "$minSdk", "--target-sdk-version", "$targetSdk",
                "--version-code", "${number(gradle, "versionCode") ?: 1}",
                "--version-name", text(gradle, "versionName") ?: "1.0",
                "--auto-add-overlay"
            )
            if (debug) link.add("--debug-mode")
            val res = File(main, "res")
            if (res.isDirectory) {
                log("aapt2: compiling resources")
                val compiled = File(workDir, "res.zip")
                runAapt2(listOf("compile", "--dir", res.path, "-o", compiled.path), workDir)
                link.add(compiled.path)
            }
            val assets = File(main, "assets")
            if (assets.isDirectory) link.addAll(listOf("-A", assets.path))
            log("aapt2: linking")
            runAapt2(link, workDir)

            val jars = File(projectDir, "app/libs").listFiles { f -> f.extension == "jar" }?.toList().orEmpty()
            val all = (File(main, "java").walkTopDown() + File(main, "kotlin").walkTopDown() + gen.walkTopDown())
                .filter { it.isFile }.toList()
            val javaSources = all.filter { it.extension == "java" }.map { it.path }
            val kotlinSources = all.filter { it.extension == "kt" }.map { it.path }
            val classes = File(workDir, "classes").apply { mkdirs() }
            val libraries = jars.toMutableList()
            if (kotlinSources.isNotEmpty()) {
                log("kotlinc: compiling Kotlin (first build can take minutes)")
                libraries.add(kotlinStdlib())
                // Java sources are passed too so Kotlin can resolve references to them.
                compileKotlin(kotlinSources + javaSources, androidJar, libraries, classes)
            }
            log("ecj: compiling Java")
            compileJava(javaSources, androidJar, libraries + classes, classes)

            log("d8: converting to DEX")
            val dex = File(workDir, "dex").apply { mkdirs() }
            val program = classes.walkTopDown().filter { it.extension == "class" }.toList() + libraries
            D8.run(
                D8Command.builder()
                    .addProgramFiles(program.map { it.toPath() })
                    .addLibraryFiles(androidJar.toPath())
                    .setMinApiLevel(minSdk)
                    .setMode(if (debug) CompilationMode.DEBUG else CompilationMode.RELEASE)
                    .setOutput(dex.toPath(), OutputMode.DexIndexed)
                    .build()
            )

            log("package: adding DEX")
            val unsigned = File(workDir, "unsigned.apk")
            packageApk(baseApk, dex.listFiles().orEmpty().filter { it.extension == "dex" }, unsigned)

            log("apksig: signing")
            val (key, cert) = signingKey()
            output.parentFile?.mkdirs()
            val signer = ApkSigner.SignerConfig.Builder("NEXBUILD", key, listOf(cert)).build()
            ApkSigner.Builder(listOf(signer))
                .setInputApk(unsigned)
                .setOutputApk(output)
                .setMinSdkVersion(minSdk)
                .setV1SigningEnabled(false)
                .setV2SigningEnabled(true)
                .build()
                .sign()
        } finally {
            workDir.deleteRecursively()
        }
    }

    private fun runAapt2(args: List<String>, workDir: File) {
        val process = ProcessBuilder(listOf(aapt2.path) + args)
            .directory(workDir)
            .redirectErrorStream(true)
            .start()
        val outputText = process.inputStream.bufferedReader().readText()
        check(process.waitFor() == 0) { "aapt2 ${args.first()} failed:\n$outputText" }
    }

    private fun compileKotlin(sources: List<String>, androidJar: File, libraries: List<File>, classes: File) {
        // Android has no AWT and only part of NIO that the embedded IntelliJ core expects.
        System.setProperty("java.awt.headless", "true")
        System.setProperty("idea.io.use.nio2", "false")
        System.setProperty("idea.use.native.fs.for.win", "false")
        val args = mutableListOf(
            "-d", classes.path,
            "-classpath", (listOf(androidJar) + libraries).joinToString(File.pathSeparator) { it.path },
            "-no-jdk", "-no-stdlib", "-no-reflect",
            "-jvm-target", "1.8", "-module-name", "app",
            "-Xlambdas=class", "-Xsam-conversions=class", "-Xstring-concat=inline",
            "-Xintellij-plugin-root=${kotlinPluginRoot().path}"
        )
        args.addAll(sources)
        val bytes = ByteArrayOutputStream()
        val code = PrintStream(bytes, true, "UTF-8").use { K2JVMCompiler().exec(it, *args.toTypedArray()) }
        check(code == ExitCode.OK) { "Kotlin compile failed ($code):\n${bytes.toString("UTF-8")}" }
    }

    private fun compileJava(sources: List<String>, androidJar: File, jars: List<File>, classes: File) {
        val args = mutableListOf(
            "-1.7", "-nowarn", "-proc:none", "-encoding", "UTF-8",
            "-bootclasspath", androidJar.path, "-d", classes.path
        )
        if (jars.isNotEmpty()) args.addAll(listOf("-classpath", jars.joinToString(File.pathSeparator) { it.path }))
        args.addAll(sources)
        if (sources.isEmpty()) return
        val errors = StringWriter()
        val ok = Ecj(PrintWriter(StringWriter()), PrintWriter(errors), false, null, null)
            .compile(args.toTypedArray())
        check(ok) { "Java compile failed:\n$errors" }
    }

    private fun prepareManifest(main: File, gradle: String, out: File): File {
        var xml = File(main, "AndroidManifest.xml").readText()
        val applicationId = text(gradle, "applicationId") ?: text(gradle, "namespace")
        val namespace = text(gradle, "namespace") ?: applicationId
        if (!Regex("""<manifest[^>]*\spackage\s*=""").containsMatchIn(xml)) {
            requireNotNull(namespace) { "No namespace in app/build.gradle." }
            xml = xml.replaceFirst("<manifest", "<manifest package=\"$namespace\"")
        }
        if (applicationId != null) xml = xml.replace("\${applicationId}", applicationId)
        out.writeText(xml)
        return out
    }

    private fun packageApk(baseApk: File, dexFiles: List<File>, out: File) {
        check(dexFiles.isNotEmpty()) { "D8 produced no DEX file." }
        ZipOutputStream(out.outputStream().buffered()).use { zos ->
            ZipFile(baseApk).use { zip ->
                for (entry in zip.entries()) {
                    val copy = ZipEntry(entry.name)
                    val bytes = zip.getInputStream(entry).readBytes()
                    // resources.arsc must stay uncompressed (apksig then aligns it).
                    if (entry.method == ZipEntry.STORED) {
                        copy.method = ZipEntry.STORED
                        copy.size = bytes.size.toLong()
                        copy.compressedSize = bytes.size.toLong()
                        copy.crc = CRC32().apply { update(bytes) }.value
                    }
                    zos.putNextEntry(copy)
                    zos.write(bytes)
                    zos.closeEntry()
                }
            }
            for (dex in dexFiles) {
                zos.putNextEntry(ZipEntry(dex.name))
                dex.inputStream().use { it.copyTo(zos) }
                zos.closeEntry()
            }
        }
    }

    private fun gradleText(projectDir: File): String =
        listOf("app/build.gradle.kts", "app/build.gradle")
            .map { File(projectDir, it) }
            .firstOrNull { it.exists() }?.readText().orEmpty()

    private fun number(gradle: String, key: String): Int? =
        Regex("""\b$key(?:Version)?\s*=?\s*(\d+)""").find(gradle)?.groupValues?.get(1)?.toIntOrNull()

    private fun text(gradle: String, key: String): String? =
        Regex("""\b$key\s*=?\s*["']([^"'$]+)["']""").find(gradle)?.groupValues?.get(1)

    private companion object {
        fun extractAsset(context: Context, asset: String, relativeTarget: String): File {
            val target = File(context.filesDir, relativeTarget)
            if (!target.exists()) {
                target.parentFile?.mkdirs()
                val partial = File(target.path + ".part")
                context.assets.open("aide/$asset").use { input ->
                    partial.outputStream().use { input.copyTo(it) }
                }
                check(partial.renameTo(target)) { "Could not prepare $asset." }
            }
            return target
        }
    }
}
