package com.amothecreator.wifibandscanner.feedback

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Lightweight audio + haptic pulse generator used by the EMF Geiger alert
 * and the Wi-Fi Signal Finder proximity radar.
 */
class FeedbackEngine(context: Context) {

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.applicationContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.applicationContext.getSystemService(Vibrator::class.java)
    }

    private var toneGenerator: ToneGenerator? = null

    /**
     * Emits a short click/beep and/or haptic tick scaled by [intensity] in [0f, 1f].
     */
    fun pulse(intensity: Float, sound: Boolean, haptic: Boolean) {
        val clamped = intensity.coerceIn(0f, 1f)
        if (sound) {
            try {
                val tg = toneGenerator ?: ToneGenerator(AudioManager.STREAM_MUSIC, 65).also {
                    toneGenerator = it
                }
                val tone = when {
                    clamped >= 0.75f -> ToneGenerator.TONE_PROP_BEEP2
                    clamped >= 0.4f -> ToneGenerator.TONE_PROP_BEEP
                    else -> ToneGenerator.TONE_PROP_ACK
                }
                val durationMs = (28 + (clamped * 40)).toInt()
                tg.startTone(tone, durationMs)
            } catch (_: RuntimeException) {
                // Ignore audio focus/device errors on headless/muted devices.
            }
        }
        if (haptic) {
            try {
                val vib = vibrator ?: return
                if (!vib.hasVibrator()) return
                val durationMs = (14 + (clamped * 32)).toLong()
                val amplitude = (60 + (clamped * 195)).toInt().coerceIn(1, 255)
                vib.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
            } catch (_: SecurityException) {
                // Ignore if vibration is restricted by system settings.
            }
        }
    }

    fun release() {
        toneGenerator?.release()
        toneGenerator = null
    }
}
