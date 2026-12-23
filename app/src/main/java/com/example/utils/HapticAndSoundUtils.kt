package com.example.utils

import android.content.Context
import android.media.AudioManager
import android.media.MediaActionSound
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log

class HapticAndSoundUtils(private val context: Context) {
    private var mediaActionSound: MediaActionSound? = null

    init {
        runCatching {
            mediaActionSound = MediaActionSound().apply {
                load(MediaActionSound.SHUTTER_CLICK)
                load(MediaActionSound.START_VIDEO_RECORDING)
                load(MediaActionSound.STOP_VIDEO_RECORDING)
                load(MediaActionSound.FOCUS_COMPLETE)
            }
        }.onFailure { Log.w(TAG, "MediaActionSound init skipped", it) }
    }

    private fun isRingerAudible(): Boolean {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return false
        return audioManager.ringerMode == AudioManager.RINGER_MODE_NORMAL
    }

    fun playShutter(soundEnabled: Boolean) {
        vibrateClick(strong = true)
        if (soundEnabled && isRingerAudible()) {
            runCatching { mediaActionSound?.play(MediaActionSound.SHUTTER_CLICK) }
        }
    }

    fun playVideoStart(soundEnabled: Boolean) {
        vibrateClick(strong = true)
        if (soundEnabled && isRingerAudible()) {
            runCatching { mediaActionSound?.play(MediaActionSound.START_VIDEO_RECORDING) }
        }
    }

    fun playVideoStop(soundEnabled: Boolean) {
        vibrateClick(strong = false)
        if (soundEnabled && isRingerAudible()) {
            runCatching { mediaActionSound?.play(MediaActionSound.STOP_VIDEO_RECORDING) }
        }
    }

    fun playFocusTick(soundEnabled: Boolean) {
        vibrateClick(strong = false)
        if (soundEnabled && isRingerAudible()) {
            runCatching { mediaActionSound?.play(MediaActionSound.FOCUS_COMPLETE) }
        }
    }

    @Suppress("DEPRECATION")
    fun vibrateClick(strong: Boolean = false) {
        runCatching {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator?.hasVibrator() == true) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val effect = if (strong) {
                        VibrationEffect.createOneShot(24, 180)
                    } else {
                        VibrationEffect.createOneShot(12, 95)
                    }
                    vibrator.vibrate(effect)
                } else {
                    vibrator.vibrate(if (strong) 22L else 10L)
                }
            }
        }
    }

    fun release() {
        runCatching { mediaActionSound?.release() }
        mediaActionSound = null
    }

    companion object {
        private const val TAG = "HapticAndSoundUtils"
    }
}
