package com.example.ui.screens

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.database.ArtifactEntity
import com.example.core.database.ProjectEntity
import com.example.core.storage.ArtifactShareHelper
import com.example.core.storage.ProjectTemplates
import com.example.engine.BuildTaskType
import com.example.engine.LogSeverity
import com.example.ui.viewmodel.NexStudioContainer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

private const val MAX_ATTEMPTS = 4

/** Reads a picked image, scaled so its longer side is at most [max] pixels. */
fun loadScaledBitmap(context: Context, uri: Uri, max: Int): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > max * 2) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val bitmap = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }!!
    val scale = minOf(1f, max.toFloat() / maxOf(bitmap.width, bitmap.height))
    Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt().coerceAtLeast(1), (bitmap.height * scale).toInt().coerceAtLeast(1), true)
}.getOrNull()

fun loadJpeg(context: Context, uri: Uri): ByteArray? = loadScaledBitmap(context, uri, 1280)?.let { bitmap ->
    ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
}

private fun letterIcon(name: String): Bitmap {
    val bitmap = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF12A37F.toInt() }
    val canvas = Canvas(bitmap)
    canvas.drawRoundRect(0f, 0f, 192f, 192f, 44f, 44f, paint)
    paint.color = 0xFFFFFFFF.toInt()
    paint.textSize = 110f
    paint.textAlign = Paint.Align.CENTER
    paint.isFakeBoldText = true
    canvas.drawText(name.take(1).uppercase(), 96f, 134f, paint)
    return bitmap
}

data class AiAppSpec(
    val name: String,
    val packageName: String,
    val version: String,
    val color: String,
    val description: String,
    val release: Boolean
)

class AiBuilderViewModel(application: Application) : AndroidViewModel(application) {
    private val container = NexStudioContainer(application)

    var log by mutableStateOf(listOf<String>())
        private set
    var running by mutableStateOf(false)
        private set
    var projectId by mutableStateOf<String?>(null)
        private set
    var apk by mutableStateOf<ArtifactEntity?>(null)
        private set
    private var job: Job? = null

    private fun say(text: String) { log = log + text }

    fun stop() {
        job?.cancel()
        container.buildEngine.cancelActiveBuild()
    }

    fun reset() {
        projectId = null
        apk = null
        log = emptyList()
    }

    fun create(spec: AiAppSpec, logo: Uri?, image: ByteArray?, onProject: (String) -> Unit) = launchJob {
        val id = UUID.randomUUID().toString()
        val project = withContext(Dispatchers.IO) {
            say("Project তৈরি হচ্ছে…")
            val files = ProjectTemplates.generateComposeProject(spec.name, spec.packageName, useKotlin = false, useCompose = false)
                .toMutableMap()
            files["app/build.gradle.kts"] = files.getValue("app/build.gradle.kts")
                .replace("versionName = \"1.0.0\"", "versionName = \"${spec.version.filter { it.isDigit() || it == '.' }.ifBlank { "1.0.0" }}\"")
            container.storage.writeFiles(id, files)
            val dir = container.storage.getProjectDir(id)
            val icon = logo?.let { loadScaledBitmap(getApplication(), it, 192) } ?: letterIcon(spec.name)
            val iconFile = File(dir, "app/src/main/res/drawable/ic_launcher.png")
            iconFile.parentFile?.mkdirs()
            iconFile.outputStream().use { icon.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val (count, size) = container.storage.countFilesAndBytes(dir)
            val now = System.currentTimeMillis()
            ProjectEntity(
                id = id, name = spec.name, packageName = spec.packageName, projectType = "Android App",
                language = "Java", framework = "Android Views", agpVersion = "8.7.3", gradleVersion = "8.10.2",
                minSdk = 24, targetSdk = 35, isCompose = false, rootPath = dir.absolutePath,
                fileCount = count, sizeBytes = size, buildStatus = "NEW", sourceOrigin = "TEMPLATE",
                createdAt = now, lastModified = now
            ).also { container.database.projectDao().upsert(it) }
        }
        projectId = id
        onProject(id)
        val task = "Build a complete, polished, professional Android app.\n" +
            "App name: ${spec.name}\nPackage: ${spec.packageName}\nPrimary color: ${spec.color}\n" +
            "What it must do:\n${spec.description}"
        generateAndBuild(project, task, image, spec.release)
    }

    fun change(request: String, image: ByteArray?, release: Boolean) = launchJob {
        val id = projectId ?: return@launchJob
        val project = container.database.projectDao().observeAll().first().firstOrNull { it.id == id } ?: return@launchJob
        generateAndBuild(project, "Change or fix this existing app as requested:\n$request", image, release)
    }

    private fun launchJob(block: suspend () -> Unit) {
        if (running) return
        running = true
        apk = null
        job = viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                say("বন্ধ করা হয়েছে।")
                throw e
            } catch (e: Exception) {
                say("সমস্যা: ${e.message}")
            } finally {
                running = false
            }
        }
    }

    private fun sources(id: String): String = container.storage.listAllFiles(id)
        .filter { !it.isDirectory && it.relativePath.startsWith("app/src/main/") && it.extension in setOf("java", "xml") }
        .joinToString("\n\n") { "=== ${it.relativePath} ===\n${container.storage.readFile(id, it.relativePath).orEmpty()}" }

    private fun apply(project: ProjectEntity, files: Map<String, String>) {
        val safe = files.filterKeys {
            it == "app/src/main/AndroidManifest.xml" ||
                (it.startsWith("app/src/main/java/") && it.endsWith(".java")) ||
                (it.startsWith("app/src/main/res/") && it.endsWith(".xml"))
        }
        check(safe.isNotEmpty()) { "AI কোনো ব্যবহারযোগ্য ফাইল দেয়নি।" }
        container.storage.writeFiles(project.id, safe)
        val path = "app/src/main/AndroidManifest.xml"
        val manifest = container.storage.readFile(project.id, path).orEmpty()
        if ("android:icon=" !in manifest) {
            container.storage.writeSingleFile(project.id, path, manifest.replaceFirst("<application", "<application android:icon=\"@drawable/ic_launcher\""))
        }
        say("${safe.size}টা ফাইল লেখা হয়েছে।")
    }

    private suspend fun generateAndBuild(project: ProjectEntity, task: String, image: ByteArray?, release: Boolean) {
        val rules = "Rules: Java only. Android framework classes only: NO AndroidX, Material library, Kotlin, Compose or any dependency. " +
            "UI in res/layout XML with drawables for a clean modern look. Keep package ${project.packageName}, activity .MainActivity, " +
            "android:label=\"@string/app_name\" and android:icon=\"@drawable/ic_launcher\" (that PNG already exists; do not create it). " +
            "Return every file you create or change with its FULL content and path relative to the project root."
        var prompt = "$task\n\n$rules\n\nCurrent files:\n"
        var picture = image
        val settings = container.settings.settingsFlow.first()
        for (attempt in 1..MAX_ATTEMPTS) {
            say(if (attempt == 1) "AI code লিখছে…" else "AI error ঠিক করছে (চেষ্টা $attempt/$MAX_ATTEMPTS)…")
            val current = withContext(Dispatchers.IO) { sources(project.id) }
            val files = container.aiEngine.generateFiles(prompt + current, picture, settings.selectedModel, settings.allowAutoFailover)
            picture = null
            withContext(Dispatchers.IO) { apply(project, files) }

            say("APK build হচ্ছে…")
            val output = container.buildEngine.runTask(
                project = project,
                taskType = if (release) BuildTaskType.RELEASE_APK else BuildTaskType.DEBUG_APK,
                components = container.database.runtimeComponentDao().observeAll().first(),
                maxRamMb = settings.maxRamAllocationMb,
                thermalGuard = settings.thermalGuardEnabled,
                onLog = {}
            )
            container.database.buildRecordDao().upsert(output.record)
            output.generatedArtifacts.forEach { container.database.artifactDao().upsert(it) }
            container.database.projectDao().update(project.copy(buildStatus = output.record.status, lastModified = System.currentTimeMillis()))

            val built = output.generatedArtifacts.firstOrNull { it.type.endsWith("_APK") }
            if (output.record.status == "SUCCESS" && built != null) {
                apk = built
                say("APK তৈরি হয়েছে ✅")
                return
            }
            val errors = output.logs.filter { it.severity == LogSeverity.ERROR }
                .joinToString("\n") { "${it.filePath.orEmpty()} ${it.message}" }.takeLast(6000)
            say("Build error:\n${errors.takeLast(600).ifBlank { output.record.summary }}")
            prompt = "$task\n\n$rules\n\nThe build failed. Fix these errors:\n$errors\n${output.record.summary}\n\nCurrent files:\n"
        }
        say("$MAX_ATTEMPTS বার চেষ্টায়ও ঠিক হয়নি। নিচে সমস্যাটা লিখে আবার চালান।")
    }
}

@Composable
fun BuildWithAiScreen(onProject: (String) -> Unit) {
    val context = LocalContext.current
    val vm: AiBuilderViewModel = viewModel(viewModelStoreOwner = context as ComponentActivity)
    var name by rememberSaveable { mutableStateOf("") }
    var pkg by rememberSaveable { mutableStateOf("") }
    var version by rememberSaveable { mutableStateOf("1.0.0") }
    var color by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var change by rememberSaveable { mutableStateOf("") }
    var release by rememberSaveable { mutableStateOf(false) }
    var logo by remember { mutableStateOf<Uri?>(null) }
    var picture by remember { mutableStateOf<Uri?>(null) }
    val pickLogo = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { logo = it }
    val pickPicture = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { picture = it }
    val validPackage = pkg.matches(Regex("[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*)+"))
    val full = Modifier.fillMaxWidth()

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (vm.projectId == null) {
            OutlinedTextField(name, { name = it }, label = { Text("App name") }, singleLine = true, modifier = full)
            OutlinedTextField(
                pkg, { pkg = it.trim() }, label = { Text("Package name (com.nabil.myapp)") },
                isError = pkg.isNotEmpty() && !validPackage, singleLine = true, modifier = full
            )
            OutlinedTextField(version, { version = it }, label = { Text("Version") }, singleLine = true, modifier = full)
            OutlinedTextField(color, { color = it }, label = { Text("Color / style (যেমন: নীল, dark)") }, singleLine = true, modifier = full)
            OutlinedTextField(description, { description = it }, label = { Text("অ্যাপে কী কী থাকবে") }, minLines = 4, modifier = full)
            OutlinedButton(onClick = { pickLogo.launch("image/*") }, modifier = full) {
                Text(if (logo == null) "App logo বেছে নিন" else "Logo যোগ হয়েছে ✓")
            }
        } else {
            OutlinedTextField(change, { change = it }, label = { Text("কী বদলাতে বা ঠিক করতে হবে") }, minLines = 3, modifier = full)
        }
        OutlinedButton(onClick = { pickPicture.launch("image/*") }, modifier = full) {
            Text(if (picture == null) "Screenshot / design ছবি দিন" else "ছবি যোগ হয়েছে ✓")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Switch(checked = release, onCheckedChange = { release = it })
            Text("Release APK", modifier = Modifier.padding(top = 12.dp), color = MaterialTheme.colorScheme.onSurface)
        }

        if (vm.running) {
            LinearProgressIndicator(modifier = full)
            OutlinedButton(onClick = vm::stop, modifier = full) { Text("Stop") }
        } else if (vm.projectId == null) {
            Button(
                enabled = name.isNotBlank() && validPackage && description.isNotBlank(),
                onClick = {
                    vm.create(
                        AiAppSpec(name.trim(), pkg, version, color, description, release),
                        logo, picture?.let { loadJpeg(context, it) }, onProject
                    )
                    picture = null
                },
                modifier = full
            ) { Text("Build with AI") }
        } else {
            Button(
                enabled = change.isNotBlank() || picture != null,
                onClick = {
                    vm.change(change.ifBlank { "Fix the problem shown in the screenshot." }, picture?.let { loadJpeg(context, it) }, release)
                    change = ""
                    picture = null
                },
                modifier = full
            ) { Text("Update & build") }
            TextButton(onClick = vm::reset, modifier = full) { Text("নতুন অ্যাপ") }
        }

        vm.apk?.let { apk ->
            Button(onClick = { ArtifactShareHelper.installApk(context, apk) }, modifier = full) { Text("Install APK") }
            OutlinedButton(onClick = { ArtifactShareHelper.shareArtifact(context, apk) }, modifier = full) { Text("Share APK") }
        }
        vm.log.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface) }
    }
}
