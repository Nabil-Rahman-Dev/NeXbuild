package com.example.ui.viewmodel

import android.content.Context
import com.example.core.database.NexBuildDatabase
import com.example.core.security.KeystoreVault
import com.example.core.storage.ProjectStorageManager
import com.example.core.storage.SettingsPreferences
import com.example.engine.DeviceCapabilityInspector
import com.example.engine.NelbeBuildEngine
import com.example.engine.OnDeviceApkBuilder
import com.example.engine.LinuxEnvironment
import com.android.apksig.ApkSigner
import com.example.engine.NelbeRuntimeManager
import com.example.gemini.NexBuildAiEngine
import com.example.importer.ZipProjectEngine

/**
 * Manual dependency container wiring local persistence, storage, security,
 * NELBE build engine, ZIP importer, and Gemini API client.
 */
class NexStudioContainer(context: Context) {
    private val appContext = context.applicationContext

    val database = NexBuildDatabase.getInstance(appContext)
    val storage = ProjectStorageManager(appContext)
    val settings = SettingsPreferences(appContext)
    val keystoreVault = KeystoreVault(appContext)
    val zipEngine = ZipProjectEngine()
    val deviceInspector = DeviceCapabilityInspector(appContext)
    val runtimeManager = NelbeRuntimeManager(appContext)
    val linuxEnvironment = LinuxEnvironment(appContext)
    val buildEngine = NelbeBuildEngine(
        storage, runtimeManager, deviceInspector,
        onDevice = OnDeviceApkBuilder(appContext, keystoreVault::signingKey),
        linux = linuxEnvironment,
        signApk = { input, output ->
            val (key, cert) = keystoreVault.signingKey()
            val signer = ApkSigner.SignerConfig.Builder("NEXBUILD", key, listOf(cert)).build()
            ApkSigner.Builder(listOf(signer)).setInputApk(input).setOutputApk(output)
                .setMinSdkVersion(24).setV1SigningEnabled(false).setV2SigningEnabled(true).build().sign()
        }
    )
    val aiEngine = NexBuildAiEngine { keystoreVault.decryptSecret("gemini_api_key") }
}
