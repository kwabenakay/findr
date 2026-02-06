package com.kwabenakay.findr.foreground

import android.app.NotificationManager
import android.content.Intent
import androidx.core.content.ContextCompat
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReactContextBaseJavaModule
import com.facebook.react.bridge.ReactMethod
import com.facebook.react.bridge.ReadableMap
import com.kwabenakay.findr.R

class ForegroundServiceModule(private val reactContext: ReactApplicationContext) :
    ReactContextBaseJavaModule(reactContext) {

    override fun getName(): String = "FindrForegroundService"

    @ReactMethod
    fun start(options: ReadableMap?, promise: Promise) {
        try {
            val intent = Intent(reactContext, PersistentForegroundService::class.java)
            val defaultTitle = reactContext.getString(R.string.app_name)
            val defaultContent = reactContext.getString(R.string.app_name) + " is running"

            intent.putExtra(
                PersistentForegroundService.EXTRA_TITLE,
                options.getStringOrDefault("title", defaultTitle)
            )
            intent.putExtra(
                PersistentForegroundService.EXTRA_CONTENT,
                options.getStringOrDefault("message", defaultContent)
            )
            intent.putExtra(
                PersistentForegroundService.EXTRA_CHANNEL_ID,
                options.getStringOrDefault("channelId", DEFAULT_CHANNEL_ID)
            )
            intent.putExtra(
                PersistentForegroundService.EXTRA_CHANNEL_NAME,
                options.getStringOrDefault("channelName", DEFAULT_CHANNEL_NAME)
            )
            intent.putExtra(
                PersistentForegroundService.EXTRA_CHANNEL_DESCRIPTION,
                options.getStringOrDefault("channelDescription", DEFAULT_CHANNEL_DESCRIPTION)
            )
            intent.putExtra(
                PersistentForegroundService.EXTRA_IMPORTANCE,
                options.getImportance()
            )
            intent.putExtra(
                PersistentForegroundService.EXTRA_ONGOING,
                options.getBooleanOrDefault("ongoing", true)
            )

            ContextCompat.startForegroundService(reactContext, intent)
            promise.resolve(null)
        } catch (exception: Exception) {
            promise.reject("FOREGROUND_SERVICE_START_FAILED", exception)
        }
    }

    @ReactMethod
    fun stop(promise: Promise) {
        try {
            val stopped = reactContext.stopService(Intent(reactContext, PersistentForegroundService::class.java))
            promise.resolve(stopped)
        } catch (exception: Exception) {
            promise.reject("FOREGROUND_SERVICE_STOP_FAILED", exception)
        }
    }

    companion object {
        private const val DEFAULT_CHANNEL_ID = "findr.foreground.channel"
        private const val DEFAULT_CHANNEL_NAME = "Findr Background Activity"
        private const val DEFAULT_CHANNEL_DESCRIPTION = "Keeps Findr active while you explore."
    }
}

private fun ReadableMap?.getStringOrDefault(key: String, defaultValue: String): String {
    if (this == null || !hasKey(key) || isNull(key)) return defaultValue
    return getString(key) ?: defaultValue
}

private fun ReadableMap?.getBooleanOrDefault(key: String, defaultValue: Boolean): Boolean {
    if (this == null || !hasKey(key) || isNull(key)) return defaultValue
    return getBoolean(key)
}

private fun ReadableMap?.getImportance(): Int {
    val importanceValue = if (this == null || !hasKey("importance") || isNull("importance")) {
        null
    } else {
        getString("importance")
    }
    return when (importanceValue?.lowercase()) {
        "max" -> NotificationManager.IMPORTANCE_MAX
        "high" -> NotificationManager.IMPORTANCE_HIGH
        "default" -> NotificationManager.IMPORTANCE_DEFAULT
        "min" -> NotificationManager.IMPORTANCE_MIN
        else -> NotificationManager.IMPORTANCE_LOW
    }
}
