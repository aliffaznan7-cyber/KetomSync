package com.example.data.util

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

class HapticFeedbackHelper(context: Context) {
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        manager?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    // Cache hardware capabilities once so keystrokes never pay synchronous Binder IPC queries
    private val hasVibratorCached: Boolean = runCatching { vibrator?.hasVibrator() == true }.getOrDefault(false)
    private val hasAmplitudeControlCached: Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && hasVibratorCached) {
        runCatching { vibrator?.hasAmplitudeControl() == true }.getOrDefault(false)
    } else {
        false
    }

    private data class PendingPulse(
        val durationMs: Long,
        val amplitude: Int
    )

    private val pendingPulse = AtomicReference<PendingPulse?>(null)
    private val drainScheduled = AtomicBoolean(false)

    private val drainRunnable = Runnable {
        try {
            while (true) {
                val next = pendingPulse.getAndSet(null)
                if (next == null) {
                    drainScheduled.set(false)
                    if (pendingPulse.get() != null && drainScheduled.compareAndSet(false, true)) {
                        continue
                    }
                    break
                }
                dispatchToHardware(next.durationMs, next.amplitude)
            }
        } catch (_: Throwable) {
            drainScheduled.set(false)
        }
    }

    fun pulse(enabled: Boolean, strength: Float, durationMs: Int, multiplier: Float = 1.0f) {
        if (!enabled || !hasVibratorCached || strength <= 0f || multiplier <= 0f) return
        val safeDuration = durationMs.coerceIn(1, 50).toLong()
        val rawAmplitude = (strength * multiplier * 255f).toInt().coerceIn(1, 255)
        pendingPulse.set(PendingPulse(safeDuration, rawAmplitude))
        if (drainScheduled.compareAndSet(false, true)) {
            hapticExecutor.execute(drainRunnable)
        }
    }

    private fun dispatchToHardware(durationMs: Long, rawAmplitude: Int) {
        val vib = vibrator ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val amplitude = if (hasAmplitudeControlCached) rawAmplitude else VibrationEffect.DEFAULT_AMPLITUDE
                vib.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(durationMs)
            }
        } catch (_: SecurityException) {
            // Vibrate permission guard
        }
    }

    private companion object {
        val hapticExecutor: ExecutorService = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "KetomHapticThread").apply {
                isDaemon = true
                priority = Thread.MAX_PRIORITY
            }
        }
    }
}
