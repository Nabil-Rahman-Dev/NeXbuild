package com.example.core.storage

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.core.database.ArtifactEntity
import java.io.File

object ArtifactShareHelper {

    fun shareArtifact(context: Context, artifact: ArtifactEntity) {
        val file = File(artifact.filePath)
        if (!file.exists()) {
            Toast.makeText(context, "Artifact file not found on disk.", Toast.LENGTH_SHORT).show()
            return
        }
        val shareDir = File(context.cacheDir, "share").apply { mkdirs() }
        val staged = File(shareDir, file.name)
        file.copyTo(staged, overwrite = true)
        val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", staged)
        val mime = when {
            file.extension.equals("apk", true) -> "application/vnd.android.package-archive"
            file.extension.equals("zip", true) -> "application/zip"
            file.extension.equals("log", true) || file.extension.equals("txt", true) -> "text/plain"
            else -> "application/octet-stream"
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, artifact.fileName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share ${artifact.fileName}"))
    }

    fun installApk(context: Context, artifact: ArtifactEntity) {
        val file = File(artifact.filePath)
        if (!file.exists() || !file.extension.equals("apk", true)) {
            Toast.makeText(context, "No installable APK file found.", Toast.LENGTH_SHORT).show()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            Toast.makeText(context, "Allow NexBuild to install apps, then tap Install again.", Toast.LENGTH_LONG).show()
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            return
        }
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            Toast.makeText(
                context,
                "Install prompt blocked by system policy. Export or share the APK to install manually.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    fun exportToUri(context: Context, sourcePath: String, destinationUri: Uri): Boolean {
        val file = File(sourcePath)
        if (!file.exists()) return false
        return runCatching {
            context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                file.inputStream().use { input -> input.copyTo(out) }
            } != null
        }.getOrDefault(false)
    }
}
