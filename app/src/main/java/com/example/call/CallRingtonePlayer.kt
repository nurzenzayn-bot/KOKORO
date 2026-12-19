package com.example.call

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.content.getSystemService

/**
 * BitChord-style call ringing: plays a ringtone and vibrates on incoming calls.
 * Safe to call multiple times; repeated calls reuse the same player.
 */
class CallRingtonePlayer(private val context: Context) {

    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private var vibrateRunning = false

    fun startIncomingRingtone() {
        stopRingtone()
        try {
            val audioManager = context.getSystemService<AudioManager>()
            audioManager?.let {
                if (it.ringerMode != AudioManager.RINGER_MODE_NORMAL) {
                    it.ringerMode = AudioManager.RINGER_MODE_NORMAL
                }
                it.isSpeakerphoneOn = false
            }

            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ringtone = RingtoneManager.getRingtone(context, uri).also {
                it?.play()
            }
        } catch (_: Exception) {
            // Silently ignore; ringtone is best-effort.
        }

        startVibration()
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
        vibrator = context.getSystemService<Vibrator>()
        if (vibrator == null || !vibrator!!.hasVibrator()) return
        vibrateRunning = true
        vibrator!!.let { v ->
            val pattern = longArrayOf(0, 600, 200, 600)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createWaveform(pattern, 0, 0, null))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(pattern, 0)
            }
        }
    }

    private fun stopVibration() {
        vibrator?.cancel()
        vibrator = null
        vibrateRunning = false
    }
}
