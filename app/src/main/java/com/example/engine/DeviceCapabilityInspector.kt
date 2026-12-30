package com.example.engine

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.os.StatFs

data class DeviceTelemetry(
    val primaryAbi: String,
    val supportedAbis: List<String>,
    val isArm64: Boolean,
    val androidVersion: String,
    val sdkInt: Int,
    val cpuCores: Int,
    val totalRamMb: Long,
    val availableRamMb: Long,
    val isLowMemory: Boolean,
    val totalStorageMb: Long,
    val freeStorageMb: Long,
    val thermalStatusLabel: String,
    val isThermallyThrottled: Boolean,
    val recommendedGradleHeapMb: Int
)

class DeviceCapabilityInspector(private val context: Context) {

    fun snapshot(): DeviceTelemetry {
        val abis = Build.SUPPORTED_ABIS?.toList().orEmpty()
        val primaryAbi = abis.firstOrNull() ?: "unknown"
        val isArm64 = abis.any { it.contains("arm64", ignoreCase = true) }

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val totalRamMb = memInfo.totalMem / (1024L * 1024L)
        val availRamMb = memInfo.availMem / (1024L * 1024L)

        val statFs = StatFs(context.filesDir.absolutePath)
        val totalStorageMb = (statFs.blockCountLong * statFs.blockSizeLong) / (1024L * 1024L)
        val freeStorageMb = (statFs.availableBlocksLong * statFs.blockSizeLong) / (1024L * 1024L)

        val thermal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            when (pm?.currentThermalStatus) {
                PowerManager.THERMAL_STATUS_NONE -> "Nominal" to false
                PowerManager.THERMAL_STATUS_LIGHT -> "Light" to false
                PowerManager.THERMAL_STATUS_MODERATE -> "Moderate" to false
                PowerManager.THERMAL_STATUS_SEVERE -> "Severe" to true
                PowerManager.THERMAL_STATUS_CRITICAL -> "Critical" to true
                PowerManager.THERMAL_STATUS_EMERGENCY -> "Emergency" to true
                PowerManager.THERMAL_STATUS_SHUTDOWN -> "Shutdown" to true
                else -> "Nominal" to false
            }
        } else {
            "API <29 (N/A)" to false
        }

        val recommendedHeap = when {
            availRamMb >= 4096 -> 2048
            availRamMb >= 2560 -> 1536
            availRamMb >= 1536 -> 1024
            else -> 512
        }

        return DeviceTelemetry(
            primaryAbi = primaryAbi,
            supportedAbis = abis,
            isArm64 = isArm64,
            androidVersion = "Android ${Build.VERSION.RELEASE}",
            sdkInt = Build.VERSION.SDK_INT,
            cpuCores = Runtime.getRuntime().availableProcessors(),
            totalRamMb = totalRamMb,
            availableRamMb = availRamMb,
            isLowMemory = memInfo.lowMemory,
            totalStorageMb = totalStorageMb,
            freeStorageMb = freeStorageMb,
            thermalStatusLabel = thermal.first,
            isThermallyThrottled = thermal.second,
            recommendedGradleHeapMb = recommendedHeap
        )
    }
}
