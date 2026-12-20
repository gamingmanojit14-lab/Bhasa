package com.example.data.diagnostics

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Debug
import android.os.Process
import android.os.SystemClock
import android.view.Choreographer
import com.example.domain.model.DiagnosticsSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Samples real device/process telemetry without requiring root or special permissions:
 * - RAM: Process PSS + native/Java heap via ActivityManager / Debug / Runtime.
 * - CPU: Process CPU time delta via Process.getElapsedCpuTime().
 * - GPU / Render: UI frame duration & FPS via Choreographer (Android restricts raw
 *   hardware GPU utilization counters for regular apps).
 * - Battery: BatteryManager current/capacity + sticky ACTION_BATTERY_CHANGED intent.
 */
class SystemDiagnosticsMonitor(context: Context) {

    private val appContext = context.applicationContext
    private val activityManager =
        appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    private val batteryManager =
        appContext.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    private val pid = Process.myPid()
    private val cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)

    // CPU sampling baselines
    private var lastCpuTimeMs: Long = Process.getElapsedCpuTime()
    private var lastWallTimeMs: Long = SystemClock.elapsedRealtime()

    // Choreographer frame timing window
    private var lastFrameNanos: Long = 0L
    private var frameCount: Int = 0
    private var accumulatedFrameNanos: Long = 0L
    private var accumulatedFrameSpanNanos: Long = 0L
    private var isFrameTrackingActive = false

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!isFrameTrackingActive) return
            if (lastFrameNanos != 0L) {
                val delta = frameTimeNanos - lastFrameNanos
                if (delta in 1L..250_000_000L) {
                    // Measure actual time elapsed between consecutive choreographer vsyncs.
                    accumulatedFrameSpanNanos += delta
                    accumulatedFrameNanos += delta.coerceAtMost(50_000_000L)
                    frameCount++
                }
            }
            lastFrameNanos = frameTimeNanos
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    fun startFrameTracking() {
        if (isFrameTrackingActive) return
        isFrameTrackingActive = true
        lastFrameNanos = 0L
        frameCount = 0
        accumulatedFrameNanos = 0L
        accumulatedFrameSpanNanos = 0L
        lastCpuTimeMs = Process.getElapsedCpuTime()
        lastWallTimeMs = SystemClock.elapsedRealtime()
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    fun stopFrameTracking() {
        if (!isFrameTrackingActive) return
        isFrameTrackingActive = false
        Choreographer.getInstance().removeFrameCallback(frameCallback)
    }

    suspend fun sample(): DiagnosticsSnapshot {
        // Capture Choreographer counters on caller thread (Main), then read memory/battery off Main.
        val frames = frameCount
        val totalSpanNanos = accumulatedFrameSpanNanos
        val totalBusyNanos = accumulatedFrameNanos
        frameCount = 0
        accumulatedFrameSpanNanos = 0L
        accumulatedFrameNanos = 0L

        return withContext(Dispatchers.Default) {
            val (appRamMb, nativeHeapMb, javaHeapMb, deviceRamUsedPercent) = readMemoryMetrics()
            val cpuPercent = readCpuPercent()
            val (renderFps, avgFrameMs, renderLoadPercent) = computeRenderMetrics(
                frames = frames,
                totalSpanNanos = totalSpanNanos,
                totalBusyNanos = totalBusyNanos
            )
            val battery = readBatteryMetrics()

            DiagnosticsSnapshot(
                appRamMb = appRamMb,
                nativeHeapMb = nativeHeapMb,
                javaHeapMb = javaHeapMb,
                deviceRamUsedPercent = deviceRamUsedPercent,
                cpuUsagePercent = cpuPercent,
                cpuCores = cpuCores,
                renderLoadPercent = renderLoadPercent,
                renderFps = renderFps,
                avgFrameTimeMs = avgFrameMs,
                batteryLevelPercent = battery.levelPercent,
                batteryCurrentMa = battery.currentMa,
                batteryPowerMw = battery.powerMw,
                batteryVoltageMv = battery.voltageMv,
                batteryTempCelsius = battery.tempCelsius,
                isCharging = battery.isCharging
            )
        }
    }

    private data class MemorySample(
        val appRamMb: Int,
        val nativeHeapMb: Int,
        val javaHeapMb: Int,
        val deviceRamUsedPercent: Int
    )

    private fun readMemoryMetrics(): MemorySample {
        val runtime = Runtime.getRuntime()
        val javaUsedBytes = (runtime.totalMemory() - runtime.freeMemory()).coerceAtLeast(0L)
        val javaHeapMb = (javaUsedBytes / BYTES_PER_MB).toInt()
        val nativeHeapMb = (Debug.getNativeHeapAllocatedSize() / BYTES_PER_MB).toInt()

        val pssMb = runCatching {
            val info = activityManager.getProcessMemoryInfo(intArrayOf(pid)).firstOrNull()
            if (info != null) info.totalPss / 1024 else javaHeapMb + nativeHeapMb
        }.getOrDefault(javaHeapMb + nativeHeapMb)

        val memInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memInfo)
        val deviceUsedPercent = if (memInfo.totalMem > 0L) {
            val used = (memInfo.totalMem - memInfo.availMem).coerceAtLeast(0L)
            ((used.toDouble() / memInfo.totalMem.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
        } else {
            0
        }

        return MemorySample(
            appRamMb = pssMb.coerceAtLeast(1),
            nativeHeapMb = nativeHeapMb,
            javaHeapMb = javaHeapMb,
            deviceRamUsedPercent = deviceUsedPercent
        )
    }

    private fun readCpuPercent(): Float {
        val nowCpuMs = Process.getElapsedCpuTime()
        val nowWallMs = SystemClock.elapsedRealtime()
        val cpuDelta = (nowCpuMs - lastCpuTimeMs).coerceAtLeast(0L)
        val wallDelta = (nowWallMs - lastWallTimeMs).coerceAtLeast(1L)
        lastCpuTimeMs = nowCpuMs
        lastWallTimeMs = nowWallMs

        val normalized = (cpuDelta.toFloat() / (wallDelta.toFloat() * cpuCores.toFloat())) * 100f
        return normalized.coerceIn(0f, 100f)
    }

    private fun computeRenderMetrics(
        frames: Int,
        totalSpanNanos: Long,
        totalBusyNanos: Long
    ): Triple<Int, Float, Int> {
        if (frames <= 0 || totalSpanNanos <= 0L) {
            return Triple(0, 0f, 0)
        }
        val avgFrameMs = (totalBusyNanos.toFloat() / frames.toFloat()) / 1_000_000f
        val fps = ((frames.toDouble() * 1_000_000_000.0) / totalSpanNanos.toDouble())
            .roundToInt()
            .coerceIn(0, 120)

        // Compare frame interval against standard 60Hz budget (16.67ms) for an honest render-load indicator.
        // Subtract baseline vsync pacing noise smoothly so idle 60fps shows low load instead of 100%.
        val extraFrameMs = (avgFrameMs - 16.67f).coerceAtLeast(0f)
        val loadPercent = if (extraFrameMs > 0f) {
            (40f + (extraFrameMs / 16.67f) * 60f).roundToInt().coerceIn(0, 100)
        } else {
            // Active rendering under budget maps proportionally from FPS activity (typically low load).
            val ratio = (fps / 60f).coerceIn(0f, 1f)
            (ratio * 18f).roundToInt()
        }
        return Triple(fps, avgFrameMs, loadPercent)
    }

    private data class BatterySample(
        val levelPercent: Int?,
        val currentMa: Int?,
        val powerMw: Int?,
        val voltageMv: Int?,
        val tempCelsius: Float?,
        val isCharging: Boolean
    )

    private fun readBatteryMetrics(): BatterySample {
        val intent = runCatching {
            appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()

        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val levelFromIntent = if (intent != null) {
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            if (level >= 0 && scale > 0) ((level * 100f) / scale).roundToInt() else null
        } else {
            null
        }
        val levelFromProp = runCatching {
            batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        }.getOrNull()?.takeIf { it in 0..100 }
        val levelPercent = levelFromProp ?: levelFromIntent

        val voltageMv = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1)
            ?.takeIf { it > 0 }
        val tempRaw = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        val tempCelsius = if (tempRaw != null && tempRaw != Int.MIN_VALUE && tempRaw > 0) {
            tempRaw / 10f
        } else {
            null
        }

        val rawCurrent = runCatching {
            batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        }.getOrNull()
        val currentMa = if (rawCurrent != null && rawCurrent != Int.MIN_VALUE && rawCurrent != 0) {
            // Most Android devices report µA; normalize values exceeding 10,000 to mA.
            val magnitudeMa = if (abs(rawCurrent) > 10_000) {
                abs(rawCurrent) / 1000
            } else {
                abs(rawCurrent)
            }
            if (isCharging) magnitudeMa else -magnitudeMa
        } else {
            null
        }

        val powerMw = if (currentMa != null && voltageMv != null) {
            ((abs(currentMa).toLong() * voltageMv.toLong()) / 1000L).toInt()
        } else {
            null
        }

        return BatterySample(
            levelPercent = levelPercent,
            currentMa = currentMa,
            powerMw = powerMw,
            voltageMv = voltageMv,
            tempCelsius = tempCelsius,
            isCharging = isCharging
        )
    }

    private companion object {
        const val BYTES_PER_MB = 1024L * 1024L
    }
}
