package de.emergencyrescue.app

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlin.math.PI
import kotlin.math.sin

/**
 * Spielt Countdown-Pieptöne und die Sirene auf dem Alarm-Audiokanal.
 * Setzt die Alarm-Lautstärke auf Maximum und schaltet "Nicht stören" vorübergehend ab
 * (wenn die App Zugriff auf "Nicht stören" hat). Beim Stoppen wird alles zurückgesetzt.
 */
class AlarmSound(context: Context) {
    private val am = context.getSystemService(AudioManager::class.java)
    private val nm = context.getSystemService(NotificationManager::class.java)
    private val vibrator: Vibrator =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }

    private val alarmAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private var savedVolume = -1
    private var savedFilter = -1
    private var track: AudioTrack? = null
    private var tone: ToneGenerator? = null

    /** "Nicht stören" aus, Alarm-Lautstärke auf Maximum. Kann wiederholt aufgerufen werden. */
    fun enforceLoud() {
        try {
            if (nm.isNotificationPolicyAccessGranted) {
                val current = nm.currentInterruptionFilter
                if (current != NotificationManager.INTERRUPTION_FILTER_ALL) {
                    if (savedFilter == -1) savedFilter = current
                    nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
                }
            }
        } catch (_: SecurityException) {
        }
        try {
            if (savedVolume == -1) savedVolume = am.getStreamVolume(AudioManager.STREAM_ALARM)
            val max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            if (am.getStreamVolume(AudioManager.STREAM_ALARM) < max) {
                am.setStreamVolume(AudioManager.STREAM_ALARM, max, 0)
            }
        } catch (_: SecurityException) {
        }
    }

    fun beep() {
        if (tone == null) {
            tone = try {
                ToneGenerator(AudioManager.STREAM_ALARM, 60)
            } catch (_: RuntimeException) {
                null
            }
        }
        tone?.startTone(ToneGenerator.TONE_PROP_BEEP2, 300)
        vibrate(VibrationEffect.createOneShot(300, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    fun startSiren() {
        if (track != null) return
        enforceLoud()
        tone?.release()
        tone = null

        val rate = 44100
        val samples = rate * 2 // 2 s: 1 s steigend, 1 s fallend
        val buffer = ShortArray(samples)
        var phase = 0.0
        for (i in 0 until samples) {
            val t = i.toDouble() / samples
            val sweep = if (t < 0.5) t * 2 else (1 - t) * 2
            val freq = 650.0 + 950.0 * sweep
            phase += 2 * PI * freq / rate
            if (phase > 2 * PI) phase -= 2 * PI
            buffer[i] = (sin(phase) * Short.MAX_VALUE * 0.95).toInt().toShort()
        }
        val format = AudioFormat.Builder()
            .setSampleRate(rate)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        val t = AudioTrack(
            alarmAttributes, format, samples * 2,
            AudioTrack.MODE_STATIC, AudioManager.AUDIO_SESSION_ID_GENERATE,
        )
        t.write(buffer, 0, samples)
        t.setLoopPoints(0, samples, -1)
        t.play()
        track = t

        vibrate(VibrationEffect.createWaveform(longArrayOf(0, 800, 400), 0))
    }

    @Suppress("DEPRECATION")
    private fun vibrate(effect: VibrationEffect) {
        try {
            vibrator.vibrate(effect, alarmAttributes)
        } catch (_: Exception) {
        }
    }

    fun stop() {
        track?.let {
            try {
                it.stop()
            } catch (_: IllegalStateException) {
            }
            it.release()
        }
        track = null
        tone?.release()
        tone = null
        vibrator.cancel()
        try {
            if (savedVolume >= 0) am.setStreamVolume(AudioManager.STREAM_ALARM, savedVolume, 0)
        } catch (_: SecurityException) {
        }
        try {
            if (savedFilter != -1 && nm.isNotificationPolicyAccessGranted) {
                nm.setInterruptionFilter(savedFilter)
            }
        } catch (_: SecurityException) {
        }
        savedVolume = -1
        savedFilter = -1
    }
}
