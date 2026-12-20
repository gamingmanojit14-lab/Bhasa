package com.example.domain.model

/**
 * Snapshot of real on-device resource usage sampled from Android platform APIs.
 */
data class DiagnosticsSnapshot(
    val appRamMb: Int = 0,
    val nativeHeapMb: Int = 0,
    val javaHeapMb: Int = 0,
    val deviceRamUsedPercent: Int = 0,
    val cpuUsagePercent: Float = 0f,
    val cpuCores: Int = 1,
    val renderLoadPercent: Int = 0,
    val renderFps: Int = 0,
    val avgFrameTimeMs: Float = 0f,
    val batteryLevelPercent: Int? = null,
    val batteryCurrentMa: Int? = null,
    val batteryPowerMw: Int? = null,
    val batteryVoltageMv: Int? = null,
    val batteryTempCelsius: Float? = null,
    val isCharging: Boolean = false
)
