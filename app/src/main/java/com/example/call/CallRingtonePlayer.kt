package com.example.call

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.content.getSystemService

/**
 * Plays incoming call ringtone and vibration while respecting the user's ringer mode.
 * Safe to call multiple times; any previous playback is stopped first.
 */
class CallRingtonePlayer(private val context: Context) {

    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private var vibrateRunning = false

    fun startIncomingRingtone() {
        stopRingtone()
        val audioManager = context.getSystemService<AudioManager>()
        val ringerMode = audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL

        if (ringerMode == AudioManager.RINGER_MODE_NORMAL) {
            try {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ringtone = RingtoneManager.getRingtone(context, uri)?.also { rt ->
                    rt.audioAttributes = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        rt.isLooping = true
                    }
                    rt.play()
                }
            } catch (_: Exception) {
                // Ringtone playback is best-effort.
            }
        }

        if (ringerMode != AudioManager.RINGER_MODE_SILENT) {
            startVibration()
        }
    }

    fun stopRingtone() {
        try {
            ringtone?.stop()
        } catch (_: Exception) {
        }
        ringtone = null
        stopVibration()
    }

    private fun startVibration() {
        if (vibrateRunning) return
        val resolvedVibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService<VibratorManager>()?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService<Vibrator>()
        } ?: return

        if (!resolvedVibrator.hasVibrator()) return
        vibrator = resolvedVibrator
        vibrateRunning = true
        try {
            val pattern = longArrayOf(0, 600, 200, 600)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                resolvedVibrator.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                resolvedVibrator.vibrate(pattern, 0)
            }
        } catch (_: Exception) {
            vibrateRunning = false
        }
    }

    private fun stopVibration() {
        try {
            vibrator?.cancel()
        } catch (_: Exception) {
        }
        vibrator = null
        vibrateRunning = false
    }
}
