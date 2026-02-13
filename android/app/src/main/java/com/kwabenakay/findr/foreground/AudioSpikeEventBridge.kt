package com.kwabenakay.findr.foreground

import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.modules.core.DeviceEventManagerModule

internal object AudioSpikeEventBridge {
    @Volatile
    private var reactContext: ReactApplicationContext? = null

    fun attach(context: ReactApplicationContext) {
        reactContext = context
    }

    fun detach(context: ReactApplicationContext) {
        if (reactContext === context) {
            reactContext = null
        }
    }

    fun emitSpike(peak: Double) {
        val context = reactContext ?: return
        if (!context.hasActiveReactInstance()) return

        val payload = Arguments.createMap().apply {
            putDouble("peak", peak)
        }

        context
            .getJSModule(DeviceEventManagerModule.RCTDeviceEventEmitter::class.java)
            .emit(PersistentForegroundService.AUDIO_SPIKE_EVENT, payload)
    }
}
