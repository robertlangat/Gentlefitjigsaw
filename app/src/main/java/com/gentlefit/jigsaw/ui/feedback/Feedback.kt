package com.gentlefit.jigsaw.ui.feedback

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** Optional sound and vibration cues. Both can be switched off in Settings. */
class Feedback(context: Context) {
    private val pool: SoundPool = SoundPool.Builder()
        .setMaxStreams(2)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    private val snapId: Int = runCatching { context.assets.openFd("sounds/snap.wav").use { pool.load(it, 1) } }.getOrDefault(0)
    private val completeId: Int = runCatching { context.assets.openFd("sounds/complete.wav").use { pool.load(it, 1) } }.getOrDefault(0)

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    fun snap(sound: Boolean, vibrate: Boolean) {
        if (sound && snapId != 0) pool.play(snapId, 0.7f, 0.7f, 1, 0, 1f)
        if (vibrate) buzz(25)
    }

    fun complete(sound: Boolean, vibrate: Boolean) {
        if (sound && completeId != 0) pool.play(completeId, 0.8f, 0.8f, 1, 0, 1f)
        if (vibrate) buzz(60)
    }

    private fun buzz(ms: Long) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
    }
}
