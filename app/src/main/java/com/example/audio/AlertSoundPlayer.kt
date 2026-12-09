package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.sin

enum class SirenTone {
    PUMP_UP,
    DUMP_DOWN,
    LIQUIDATION
}

/**
 * Pure Kotlin PCM sound synthesizer using Android AudioTrack (no external audio files).
 * Synthesizes distinct sirens for sharp upward pumps (ascending bright sweep),
 * sharp downward dumps (descending warning sweep), and liquidation flushes (dual pulse).
 */
class AlertSoundPlayer {

    suspend fun playSiren(tone: SirenTone) = withContext(Dispatchers.Default) {
        runCatching {
            val sampleRate = 44100
            val buffer = when (tone) {
                SirenTone.PUMP_UP -> buildAscendingPumpSiren(sampleRate)
                SirenTone.DUMP_DOWN -> buildDescendingDumpSiren(sampleRate)
                SirenTone.LIQUIDATION -> buildLiquidationAlarm(sampleRate)
            }

            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            val byteLen = maxOf(buffer.size * 2, minBuf)

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(byteLen)
                .build()

            try {
                track.write(buffer, 0, buffer.size)
                track.play()
                val durationMs = ((buffer.size.toDouble() / sampleRate) * 1000.0).toLong() + 60L
                delay(durationMs)
            } finally {
                runCatching { track.stop() }
                track.release()
            }
        }
    }

    suspend fun playLiquidationAlert() = playSiren(SirenTone.LIQUIDATION)

    private fun buildAscendingPumpSiren(sampleRate: Int): ShortArray {
        val seg = (sampleRate * 0.13).toInt()
        val gap = (sampleRate * 0.03).toInt()
        val buf = ShortArray(seg * 3 + gap * 2)
        fillSweep(buf, 0, seg, sampleRate, 620.0, 880.0, 0.45)
        fillSweep(buf, seg + gap, seg, sampleRate, 880.0, 1175.0, 0.48)
        fillSweep(buf, (seg + gap) * 2, seg, sampleRate, 1175.0, 1480.0, 0.50)
        return buf
    }

    private fun buildDescendingDumpSiren(sampleRate: Int): ShortArray {
        val seg = (sampleRate * 0.17).toInt()
        val gap = (sampleRate * 0.04).toInt()
        val buf = ShortArray(seg * 2 + gap)
        fillSweep(buf, 0, seg, sampleRate, 780.0, 440.0, 0.52)
        fillSweep(buf, seg + gap, seg, sampleRate, 540.0, 290.0, 0.54)
        return buf
    }

    private fun buildLiquidationAlarm(sampleRate: Int): ShortArray {
        val t1 = (sampleRate * 0.14).toInt()
        val gap = (sampleRate * 0.05).toInt()
        val t2 = (sampleRate * 0.22).toInt()
        val buf = ShortArray(t1 + gap + t2)
        fillSweep(buf, 0, t1, sampleRate, 880.0, 880.0, 0.45)
        fillSweep(buf, t1 + gap, t2, sampleRate, 1174.66, 1174.66, 0.50)
        return buf
    }

    private fun fillSweep(
        buffer: ShortArray,
        offset: Int,
        length: Int,
        sampleRate: Int,
        startFreqHz: Double,
        endFreqHz: Double,
        amplitude: Double
    ) {
        val attackSamples = (length * 0.08).toInt().coerceAtLeast(1)
        val releaseStart = (length * 0.65).toInt()
        var phase = 0.0
        for (i in 0 until length) {
            val progress = i.toDouble() / length.coerceAtLeast(1)
            val freq = startFreqHz + (endFreqHz - startFreqHz) * progress
            phase += 2.0 * PI * freq / sampleRate
            val envelope = when {
                i < attackSamples -> i.toDouble() / attackSamples
                i > releaseStart -> {
                    val rem = (length - i).toDouble() / (length - releaseStart).coerceAtLeast(1)
                    rem * rem
                }
                else -> 1.0
            }
            val wave = 0.78 * sin(phase) + 0.22 * sin(phase * 2.0)
            val sample = (wave * amplitude * envelope * Short.MAX_VALUE).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            buffer[offset + i] = sample.toShort()
        }
    }
}
