package com.lyrically.player.player

import androidx.compose.runtime.mutableStateOf
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer

/**
 * Beat bus: the audio tap ([BeatTapProcessor]) bumps [beatState] on every
 * detected onset so UI effects can pulse in time with the music. Plain
 * Compose state — the lyric draw loop reads it with no extra collectors and
 * no idle animation clocks.
 */
object BeatBus {
    val beatState = mutableStateOf(0L)

    internal fun onBeat() {
        beatState.value = beatState.value + 1
    }
}

/**
 * Pass-through audio processor that watches the PCM stream on its way to the
 * speaker, tracks a rolling energy average, and flags onsets (beats). The
 * audio itself is copied through unchanged — zero latency, zero coloration.
 */
@UnstableApi
class BeatTapProcessor : BaseAudioProcessor() {

    private var sampleRate = 44100
    private var ema = 0.0
    private var framesInWindow = 0
    private var windowEnergy = 0.0
    private var totalFrames = 0L
    private var lastBeatSec = -1.0

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        sampleRate = inputAudioFormat.sampleRate
        // Return the input format unchanged: active for analysis, same format out.
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        analyze(inputBuffer.duplicate())
        val out = replaceOutputBuffer(inputBuffer.remaining())
        out.put(inputBuffer)
        out.flip()
    }

    override fun onFlush() {
        ema = 0.0
        framesInWindow = 0
        windowEnergy = 0.0
        totalFrames = 0L
        lastBeatSec = -1.0
    }

    private fun analyze(b: ByteBuffer) {
        val ch = inputAudioFormat.channelCount.coerceAtLeast(1)
        when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT -> {
                while (b.remaining() >= 2 * ch) {
                    val s = b.short / 32768f
                    for (c in 1 until ch) b.short
                    windowEnergy += (s * s).toDouble()
                    framesInWindow++
                    totalFrames++
                }
            }
            C.ENCODING_PCM_FLOAT -> {
                while (b.remaining() >= 4 * ch) {
                    val s = b.float
                    for (c in 1 until ch) b.float
                    windowEnergy += (s * s).toDouble()
                    framesInWindow++
                    totalFrames++
                }
            }
            else -> return // unknown encoding: pass through untouched
        }
        if (framesInWindow >= 1024) {
            val e = windowEnergy / framesInWindow
            framesInWindow = 0
            windowEnergy = 0.0
            val now = totalFrames.toDouble() / sampleRate
            val gap = now - lastBeatSec
            if (e > 0.004 && e > ema * 1.5 && (lastBeatSec < 0 || gap > 0.22)) {
                lastBeatSec = now
                BeatBus.onBeat()
            }
            // fast attack / slow release keeps the reference energy musical
            ema += (e - ema) * (if (e > ema) 0.30 else 0.08)
        }
    }
}
