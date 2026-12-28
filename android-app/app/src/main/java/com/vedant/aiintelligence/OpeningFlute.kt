package com.vedant.aiintelligence

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.sin

/** Synthesizes a short, soft flute-like welcome motif locally; no audio file or network required. */
object OpeningFlute {
    @Volatile private var running = false
    @Volatile private var track: AudioTrack? = null
    @Volatile private var worker: Thread? = null

    @Synchronized
    fun play(context: Context) {
        stop()
        val manager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (manager.ringerMode != AudioManager.RINGER_MODE_NORMAL ||
            manager.getStreamVolume(AudioManager.STREAM_MUSIC) <= 0) return

        val rate = 22050
        val minBuffer = AudioTrack.getMinBufferSize(
            rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuffer <= 0) return

        val audio = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(rate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .build()
            )
            .setBufferSizeInBytes(maxOf(minBuffer, rate / 2))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        track = audio
        running = true
        audio.play()
        worker = Thread {
            val notes = doubleArrayOf(659.25, 587.33, 523.25, 587.33, 659.25, 783.99, 659.25)
            try {
                for (frequency in notes) {
                    if (!running) break
                    val count = (rate * 0.30).toInt()
                    val samples = ShortArray(count)
                    for (i in 0 until count) {
                        val t = i.toDouble() / rate
                        val attack = (i / (rate * 0.045)).coerceIn(0.0, 1.0)
                        val release = ((count - i) / (rate * 0.075)).coerceIn(0.0, 1.0)
                        val envelope = minOf(attack, release)
                        val fundamental = sin(2.0 * PI * frequency * t)
                        val airyHarmonic = 0.16 * sin(2.0 * PI * frequency * 2.0 * t)
                        samples[i] = ((fundamental + airyHarmonic) * envelope * 2100.0)
                            .toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                    }
                    var offset = 0
                    while (running && offset < samples.size) {
                        val written = audio.write(samples, offset, samples.size - offset, AudioTrack.WRITE_BLOCKING)
                        if (written <= 0) break
                        offset += written
                    }
                    try { Thread.sleep(55L) } catch (_: InterruptedException) { break }
                }
            } catch (_: IllegalStateException) {
                // stop() may release AudioTrack while a blocking write is in progress.
                // Treat that shutdown race as a normal stop, never as an app crash.
            } catch (_: Exception) {
                // Audio output is optional; an audio-device failure must not kill the app.
            } finally {
                synchronized(this) {
                    running = false
                    if (track === audio) {
                        try { audio.stop() } catch (_: IllegalStateException) {}
                        audio.release()
                        track = null
                    }
                }
            }
        }.apply { name = "VedantOpeningFlute"; start() }
    }

    @Synchronized
    fun stop() {
        running = false
        val current = track
        track = null
        if (current != null) {
            try { current.pause() } catch (_: IllegalStateException) {}
            try { current.flush() } catch (_: IllegalStateException) {}
            try { current.stop() } catch (_: IllegalStateException) {}
            current.release()
        }
        worker?.interrupt()
        worker = null
    }
}
