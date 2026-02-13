package com.kwabenakay.findr.foreground

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.max

internal data class AudioSamplingConfig(
    val sampleRate: Int = 16000,
    val threshold: Double = 0.6,
    val riseRatio: Double = 2.0,
    val decayRatio: Double = 1.2,
    val minDelta: Double = 0.2,
    val decayWindowMs: Int = 300
)

internal class AudioSpikeSampler {
    private val isRecording = AtomicBoolean(false)
    private var audioRecord: AudioRecord? = null
    private var audioThread: Thread? = null

    fun start(config: AudioSamplingConfig, onSpike: (Double) -> Unit): Boolean {
        if (isRecording.get()) {
            return true
        }

        val clampedThreshold = config.threshold.coerceIn(0.0, 1.0)
        val channelConfig = AudioFormat.CHANNEL_IN_MONO
        val encoding = AudioFormat.ENCODING_PCM_16BIT
        val minBufferSize = AudioRecord.getMinBufferSize(config.sampleRate, channelConfig, encoding)

        if (minBufferSize == AudioRecord.ERROR || minBufferSize == AudioRecord.ERROR_BAD_VALUE) {
            return false
        }

        val bufferSize = max(minBufferSize, config.sampleRate / 10)
        val record = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            config.sampleRate,
            channelConfig,
            encoding,
            bufferSize
        )

        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            return false
        }

        audioRecord = record
        isRecording.set(true)

        audioThread = Thread {
            val buffer = ShortArray(bufferSize / 2)
            record.startRecording()
            var baseline = DEFAULT_BASELINE
            var lastPeak = 0.0
            var spikeArmed = false
            var spikeStartMs = 0L
            var spikePeak = 0.0
            var emittedForSpike = false

            while (isRecording.get()) {
                val readCount = record.read(buffer, 0, buffer.size)
                if (readCount <= 0) {
                    continue
                }

                var peak = 0.0
                for (i in 0 until readCount) {
                    val sample = abs(buffer[i].toInt())
                    val normalized = sample / MAX_SAMPLE
                    if (normalized > peak) {
                        peak = normalized
                    }
                }

                val nowMs = System.currentTimeMillis()
                val delta = peak - lastPeak

                if (!spikeArmed) {
                    val riseOk = delta >= config.minDelta
                    val ratioOk = peak >= baseline * config.riseRatio
                    val thresholdOk = peak >= clampedThreshold
                    if (riseOk && ratioOk && thresholdOk) {
                        spikeArmed = true
                        spikeStartMs = nowMs
                        spikePeak = peak
                        emittedForSpike = false
                    }
                } else {
                    if (peak > spikePeak) {
                        spikePeak = peak
                    }
                    val decayOk = peak <= baseline * config.decayRatio
                    val elapsed = nowMs - spikeStartMs
                    if (decayOk && elapsed <= config.decayWindowMs) {
                        if (!emittedForSpike) {
                            onSpike(spikePeak)
                            emittedForSpike = true
                        }
                        spikeArmed = false
                    } else if (elapsed > config.decayWindowMs) {
                        spikeArmed = false
                        emittedForSpike = false
                    }
                }

                val baselineSafe = !spikeArmed && peak <= baseline * BASELINE_GUARD_RATIO
                if (baselineSafe) {
                    baseline = baseline * (1 - BASELINE_ALPHA) + peak * BASELINE_ALPHA
                }
                lastPeak = peak
            }
        }.also { it.start() }

        return true
    }

    fun stop() {
        if (!isRecording.getAndSet(false)) {
            return
        }
        try {
            audioRecord?.stop()
        } catch (_: IllegalStateException) {
        }
        audioRecord?.release()
        audioRecord = null
        audioThread?.interrupt()
        audioThread = null
    }

    fun isRunning(): Boolean = isRecording.get()

    companion object {
        private const val DEFAULT_BASELINE = 0.05
        private const val BASELINE_ALPHA = 0.08
        private const val BASELINE_GUARD_RATIO = 1.5
        private const val MAX_SAMPLE = 32768.0
    }
}
