package com.example.util

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object HapticFeedbackManager {
    private const val PREFS_NAME = "qr_hub_settings"
    private const val KEY_HAPTIC_ENABLED = "haptic_feedback_enabled"

    private val _hapticEnabled = MutableStateFlow(true)
    val hapticEnabled: StateFlow<Boolean> = _hapticEnabled.asStateFlow()

    val batchDuplicatePattern = longArrayOf(0L, 18L, 38L, 18L)
    val batchDuplicateAmplitudes = intArrayOf(0, 95, 0, 95)

    val bulkCompletePattern = longArrayOf(0L, 35L, 50L, 50L)
    val bulkCompleteAmplitudes = intArrayOf(0, 175, 0, 225)

    fun init(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _hapticEnabled.value = prefs.getBoolean(KEY_HAPTIC_ENABLED, true)
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        _hapticEnabled.value = enabled
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_HAPTIC_ENABLED, enabled)
            .apply()
        if (enabled) {
            triggerGenerationSuccess(context)
        }
    }

    /**
     * Strong, crisp confirmation pulse when a QR code or barcode is successfully scanned.
     */
    fun triggerScanSuccess(context: Context) {
        if (!_hapticEnabled.value) return
        vibrateEffect(
            context = context,
            predefinedEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                VibrationEffect.EFFECT_HEAVY_CLICK
            } else -1,
            fallbackDurationMs = 50L,
            fallbackAmplitude = 220
        )
    }

    /**
     * Snappy tactile tick when an item is added to the batch scan queue.
     */
    fun triggerBatchAdded(context: Context) {
        if (!_hapticEnabled.value) return
        vibrateEffect(
            context = context,
            predefinedEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                VibrationEffect.EFFECT_CLICK
            } else -1,
            fallbackDurationMs = 32L,
            fallbackAmplitude = 175
        )
    }

    /**
     * Subtle double-tap nudge when scanning a duplicate code in batch mode.
     */
    fun triggerBatchDuplicate(context: Context) {
        if (!_hapticEnabled.value) return
        vibrateWaveform(
            context = context,
            timings = batchDuplicatePattern,
            amplitudes = batchDuplicateAmplitudes
        )
    }

    /**
     * Crisp tactile click when a QR code or barcode is generated.
     */
    fun triggerGenerationSuccess(context: Context) {
        if (!_hapticEnabled.value) return
        vibrateEffect(
            context = context,
            predefinedEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                VibrationEffect.EFFECT_CLICK
            } else -1,
            fallbackDurationMs = 36L,
            fallbackAmplitude = 185
        )
    }

    /**
     * Celebratory double-pulse when a bulk CSV generation job finishes.
     */
    fun triggerBulkGenerationComplete(context: Context) {
        if (!_hapticEnabled.value) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val vibrator = resolveVibrator(context) ?: return
            runCatching {
                val support = vibrator.areEffectsSupported(VibrationEffect.EFFECT_DOUBLE_CLICK)
                if (support.isNotEmpty() && support[0] == Vibrator.VIBRATION_EFFECT_SUPPORT_YES) {
                    vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_DOUBLE_CLICK))
                } else {
                    vibrator.vibrate(
                        VibrationEffect.createWaveform(bulkCompletePattern, bulkCompleteAmplitudes, -1)
                    )
                }
            }
        } else {
            vibrateWaveform(
                context = context,
                timings = bulkCompletePattern,
                amplitudes = bulkCompleteAmplitudes
            )
        }
    }

    private fun vibrateEffect(
        context: Context,
        predefinedEffect: Int,
        fallbackDurationMs: Long,
        fallbackAmplitude: Int
    ) {
        val vibrator = resolveVibrator(context) ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && predefinedEffect >= 0) {
                val support = vibrator.areEffectsSupported(predefinedEffect)
                if (support.isNotEmpty() && support[0] == Vibrator.VIBRATION_EFFECT_SUPPORT_YES) {
                    vibrator.vibrate(VibrationEffect.createPredefined(predefinedEffect))
                    return@runCatching
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val amp = if (vibrator.hasAmplitudeControl()) fallbackAmplitude else VibrationEffect.DEFAULT_AMPLITUDE
                vibrator.vibrate(VibrationEffect.createOneShot(fallbackDurationMs, amp))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(fallbackDurationMs)
            }
        }
    }

    private fun vibrateWaveform(
        context: Context,
        timings: LongArray,
        amplitudes: IntArray
    ) {
        val vibrator = resolveVibrator(context) ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (vibrator.hasAmplitudeControl()) {
                    vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
                } else {
                    vibrator.vibrate(VibrationEffect.createWaveform(timings, -1))
                }
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(timings, -1)
            }
        }
    }

    private fun resolveVibrator(context: Context): Vibrator? {
        val appContext = context.applicationContext
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = appContext.getSystemService(VibratorManager::class.java)
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        return if (vibrator?.hasVibrator() == true) vibrator else null
    }
}
