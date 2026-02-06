package com.kwabenakay.findr.audio

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReactContextBaseJavaModule
import com.facebook.react.bridge.ReactMethod
import com.facebook.react.bridge.ReadableMap
import com.facebook.react.modules.core.DeviceEventManagerModule
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.max

class AudioSamplingModule(private val reactContext: ReactApplicationContext) :
    ReactContextBaseJavaModule(reactContext) {

    private val isRecording = AtomicBoolean(false)
    private var audioRecord: AudioRecord? = null
    private var audioThread: Thread? = null

    override fun getName(): String = "FindrAudioSampling"

    @ReactMethod
    fun start(options: ReadableMap?, promise: Promise) {
        if (isRecording.get()) {
            promise.resolve(true)
            return
        }

        val sampleRate = options?.getIntOrDefault("sampleRate", DEFAULT_SAMPLE_RATE) ?: DEFAULT_SAMPLE_RATE
        val threshold = options?.getDoubleOrDefault("threshold", DEFAULT_THRESHOLD) ?: DEFAULT_THRESHOLD
        val clampedThreshold = threshold.coerceIn(0.0, 1.0)
        val riseRatio = options?.getDoubleOrDefault("riseRatio", DEFAULT_RISE_RATIO) ?: DEFAULT_RISE_RATIO
        val decayRatio = options?.getDoubleOrDefault("decayRatio", DEFAULT_DECAY_RATIO) ?: DEFAULT_DECAY_RATIO
        val minDelta = options?.getDoubleOrDefault("minDelta", DEFAULT_MIN_DELTA) ?: DEFAULT_MIN_DELTA
        val decayWindowMs = options?.getIntOrDefault("decayWindowMs", DEFAULT_DECAY_WINDOW_MS)
            ?: DEFAULT_DECAY_WINDOW_MS
        val channelConfig = AudioFormat.CHANNEL_IN_MONO
        val encoding = AudioFormat.ENCODING_PCM_16BIT
        val minBufferSize = AudioRecord.getMinBufferSize(sampleRate, channelConfig, encoding)

        if (minBufferSize == AudioRecord.ERROR || minBufferSize == AudioRecord.ERROR_BAD_VALUE) {
            promise.reject("AUDIO_RECORD_INIT_FAILED", "Invalid audio buffer size")
            return
        }

        val bufferSize = max(minBufferSize, sampleRate / 10)
        val record = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            sampleRate,
            channelConfig,
            encoding,
            bufferSize
        )

        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            promise.reject("AUDIO_RECORD_INIT_FAILED", "AudioRecord failed to initialize")
            return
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
                    val riseOk = delta >= minDelta
                    val ratioOk = peak >= baseline * riseRatio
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
                    val decayOk = peak <= baseline * decayRatio
                    val elapsed = nowMs - spikeStartMs
                    if (decayOk && elapsed <= decayWindowMs) {
                        if (!emittedForSpike) {
                            emitSpike(spikePeak)
                            emittedForSpike = true
                        }
                        spikeArmed = false
                    } else if (elapsed > decayWindowMs) {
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

        promise.resolve(true)
    }

    @ReactMethod
    fun stop(promise: Promise) {
        stopInternal()
        promise.resolve(true)
    }

    @ReactMethod
    fun addListener(eventName: String) {
        // Required for RN event emitter.
    }

    @ReactMethod
    fun removeListeners(count: Int) {
        // Required for RN event emitter.
    }

    private fun stopInternal() {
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

    private fun emitSpike(peak: Double) {
        val payload = Arguments.createMap().apply {
            putDouble("peak", peak)
        }
        reactContext
            .getJSModule(DeviceEventManagerModule.RCTDeviceEventEmitter::class.java)
            .emit(EVENT_NAME, payload)
    }

    companion object {
        private const val EVENT_NAME = "FindrAudioSpike"
        private const val DEFAULT_SAMPLE_RATE = 16000
        private const val DEFAULT_THRESHOLD = 0.6
        private const val DEFAULT_RISE_RATIO = 2.0
        private const val DEFAULT_DECAY_RATIO = 1.2
        private const val DEFAULT_MIN_DELTA = 0.2
        private const val DEFAULT_DECAY_WINDOW_MS = 300
        private const val DEFAULT_BASELINE = 0.05
        private const val BASELINE_ALPHA = 0.08
        private const val BASELINE_GUARD_RATIO = 1.5
        private const val MAX_SAMPLE = 32768.0
    }
}

private fun ReadableMap?.getIntOrDefault(key: String, defaultValue: Int): Int? {
    if (this == null || !hasKey(key) || isNull(key)) return defaultValue
    return getInt(key)
}

private fun ReadableMap?.getDoubleOrDefault(key: String, defaultValue: Double): Double? {
    if (this == null || !hasKey(key) || isNull(key)) return defaultValue
    return getDouble(key)
}
