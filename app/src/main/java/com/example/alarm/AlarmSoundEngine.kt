package com.example.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import com.example.database.AlarmSoundType
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.sin

class AlarmSoundEngine(private val context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var audioTrack: AudioTrack? = null
    @Volatile
    private var playing = false
    private var playbackThread: Thread? = null
    private var focusRequest: AudioFocusRequest? = null
    private var previousAlarmVolume: Int? = null

    fun startAlarmTone(soundType: AlarmSoundType, volumePercent: Int) {
        stopAlarmTone()
        playing = true

        // Request alarm audio focus and scale stream alarm volume
        val maxAlarmVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        previousAlarmVolume = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
        val targetVol = ((maxAlarmVol * volumePercent.coerceIn(20, 100)) / 100f).toInt().coerceAtLeast(1)
        try {
            audioManager.setStreamVolume(AudioManager.STREAM_ALARM, targetVol, 0)
        } catch (_: SecurityException) {
            // Device policy / DND may restrict volume adjustments
        }

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(attrs)
                .build()
            focusRequest = req
            audioManager.requestAudioFocus(req)
        }

        val sampleRate = 22050
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(2048)

        val track = AudioTrack.Builder()
            .setAudioAttributes(attrs)
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        audioTrack = track
        track.play()

        playbackThread = thread(start = true, name = "AntiTheftAlarmAudio") {
            val buffer = ShortArray(1024)
            var phase = 0.0
            var sampleIndex = 0L
            val gain = (volumePercent.coerceIn(20, 100) / 100.0) * 0.9

            while (playing) {
                for (i in buffer.indices) {
                    val t = sampleIndex.toDouble() / sampleRate
                    val freq = when (soundType) {
                        AlarmSoundType.SIREN -> {
                            val sweep = (sin(2.0 * PI * 1.4 * t) + 1.0) * 0.5
                            680.0 + sweep * 880.0
                        }
                        AlarmSoundType.POLICE -> {
                            if (((t * 3.0).toInt() % 2) == 0) 920.0 else 1320.0
                        }
                        AlarmSoundType.HIGH_PITCH -> {
                            val pulse = ((t * 5.0) % 1.0) < 0.72
                            if (pulse) 2450.0 else 0.0
                        }
                        AlarmSoundType.CHIME_ALERT -> {
                            val step = (t * 2.5).toInt() % 4
                            when (step) {
                                0 -> 880.0
                                1 -> 1174.66
                                2 -> 1318.51
                                else -> 1046.50
                            }
                        }
                    }

                    val sampleValue = if (freq <= 0.0) {
                        0.0
                    } else {
                        phase += 2.0 * PI * freq / sampleRate
                        if (phase > 2.0 * PI) phase -= 2.0 * PI
                        val raw = if (soundType == AlarmSoundType.CHIME_ALERT) {
                            sin(phase) * 0.8 + sin(phase * 2.0) * 0.2
                        } else {
                            // Slightly bright harmonic siren wave for clear audibility
                            (sin(phase) * 0.78 + sin(phase * 3.0) * 0.22)
                        }
                        raw * gain
                    }

                    buffer[i] = (sampleValue * Short.MAX_VALUE).toInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        .toShort()
                    sampleIndex++
                }
                if (!playing) break
                try {
                    track.write(buffer, 0, buffer.size)
                } catch (_: Exception) {
                    break
                }
            }
        }
    }

    fun stopAlarmTone() {
        playing = false
        try {
            playbackThread?.join(250)
        } catch (_: InterruptedException) {
        }
        playbackThread = null

        try {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.stop()
            audioTrack?.release()
        } catch (_: Exception) {
        }
        audioTrack = null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let {
                try {
                    audioManager.abandonAudioFocusRequest(it)
                } catch (_: Exception) {
                }
            }
        }
        focusRequest = null

        previousAlarmVolume?.let { prev ->
            try {
                audioManager.setStreamVolume(AudioManager.STREAM_ALARM, prev, 0)
            } catch (_: SecurityException) {
            }
        }
        previousAlarmVolume = null
    }
}
