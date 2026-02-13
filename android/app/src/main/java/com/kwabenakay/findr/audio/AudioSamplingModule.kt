package com.kwabenakay.findr.audio

import android.content.Intent
import androidx.core.content.ContextCompat
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReactContextBaseJavaModule
import com.facebook.react.bridge.ReactMethod
import com.facebook.react.bridge.ReadableMap
import com.kwabenakay.findr.foreground.AudioSpikeEventBridge
import com.kwabenakay.findr.foreground.PersistentForegroundService

class AudioSamplingModule(private val reactContext: ReactApplicationContext) :
    ReactContextBaseJavaModule(reactContext) {

    init {
        AudioSpikeEventBridge.attach(reactContext)
    }

    override fun getName(): String = "FindrAudioSampling"

    @ReactMethod
    fun start(options: ReadableMap?, promise: Promise) {
        try {
            val intent = Intent(reactContext, PersistentForegroundService::class.java).apply {
                action = PersistentForegroundService.ACTION_START_SAMPLING
                putExtra(
                    PersistentForegroundService.EXTRA_SAMPLE_RATE,
                    options?.getIntOrDefault("sampleRate", DEFAULT_SAMPLE_RATE) ?: DEFAULT_SAMPLE_RATE
                )
                putExtra(
                    PersistentForegroundService.EXTRA_THRESHOLD,
                    options?.getDoubleOrDefault("threshold", DEFAULT_THRESHOLD) ?: DEFAULT_THRESHOLD
                )
                putExtra(
                    PersistentForegroundService.EXTRA_RISE_RATIO,
                    options?.getDoubleOrDefault("riseRatio", DEFAULT_RISE_RATIO) ?: DEFAULT_RISE_RATIO
                )
                putExtra(
                    PersistentForegroundService.EXTRA_DECAY_RATIO,
                    options?.getDoubleOrDefault("decayRatio", DEFAULT_DECAY_RATIO) ?: DEFAULT_DECAY_RATIO
                )
                putExtra(
                    PersistentForegroundService.EXTRA_MIN_DELTA,
                    options?.getDoubleOrDefault("minDelta", DEFAULT_MIN_DELTA) ?: DEFAULT_MIN_DELTA
                )
                putExtra(
                    PersistentForegroundService.EXTRA_DECAY_WINDOW_MS,
                    options?.getIntOrDefault("decayWindowMs", DEFAULT_DECAY_WINDOW_MS)
                        ?: DEFAULT_DECAY_WINDOW_MS
                )
            }
            ContextCompat.startForegroundService(reactContext, intent)
            promise.resolve(true)
        } catch (exception: Exception) {
            promise.reject("AUDIO_RECORD_INIT_FAILED", exception)
        }
    }

    @ReactMethod
    fun stop(promise: Promise) {
        try {
            val intent = Intent(reactContext, PersistentForegroundService::class.java).apply {
                action = PersistentForegroundService.ACTION_STOP_SAMPLING
            }
            reactContext.startService(intent)
            promise.resolve(true)
        } catch (exception: Exception) {
            promise.reject("AUDIO_RECORD_STOP_FAILED", exception)
        }
    }

    @ReactMethod
    fun addListener(eventName: String) {
        AudioSpikeEventBridge.attach(reactContext)
        // Required for RN event emitter.
    }

    @ReactMethod
    fun removeListeners(count: Int) {
        // Required for RN event emitter.
    }

    override fun invalidate() {
        AudioSpikeEventBridge.detach(reactContext)
        super.invalidate()
    }

    companion object {
        private const val DEFAULT_SAMPLE_RATE = 16000
        private const val DEFAULT_THRESHOLD = 0.6
        private const val DEFAULT_RISE_RATIO = 2.0
        private const val DEFAULT_DECAY_RATIO = 1.2
        private const val DEFAULT_MIN_DELTA = 0.2
        private const val DEFAULT_DECAY_WINDOW_MS = 300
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
