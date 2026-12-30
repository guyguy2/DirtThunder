package com.happypuppy.dirtthunder

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

class AndroidHapticDriver(context: Context) : HapticDriver {
    private val vibrator: Vibrator? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val mgr = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            mgr?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    } catch (_: Exception) {
        null
    }

    override fun lightTap() {
        pulse(durationMs = 14L, amplitude = 70)
    }

    override fun impact(intensity: Float) {
        val amp = (60 + (intensity.coerceIn(0f, 1f) * 165f).toInt()).coerceIn(40, 235)
        val ms = (18L + (intensity.coerceIn(0f, 1f) * 28f).toLong())
        pulse(durationMs = ms, amplitude = amp)
    }

    override fun boostPulse() {
        pulse(durationMs = 34L, amplitude = 160)
    }

    private fun pulse(durationMs: Long, amplitude: Int) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        try {
            v.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
        } catch (_: Exception) {
            // Ignore devices without vibration permission or hardware
        }
    }
}
