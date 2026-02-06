package com.kwabenakay.findr.alert

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReactContextBaseJavaModule
import com.facebook.react.bridge.ReactMethod
import com.facebook.react.bridge.ReadableMap
import java.util.concurrent.atomic.AtomicBoolean

class AlarmStrobeModule(private val reactContext: ReactApplicationContext) :
    ReactContextBaseJavaModule(reactContext) {

    private val strobeRunning = AtomicBoolean(false)
    private var strobeThread: Thread? = null
    private var torchCameraId: String? = null

    override fun getName(): String = "FindrAlarmStrobe"

    @ReactMethod
    fun ensureAlarmAudible(promise: Promise) {
        try {
            val audioManager = reactContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            audioManager.setStreamVolume(
                AudioManager.STREAM_ALARM,
                max,
                AudioManager.FLAG_PLAY_SOUND
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val notificationManager =
                    reactContext.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
                if (notificationManager.isNotificationPolicyAccessGranted) {
                    notificationManager.setInterruptionFilter(android.app.NotificationManager.INTERRUPTION_FILTER_ALL)
                }
            }
            promise.resolve(true)
        } catch (error: Exception) {
            promise.reject("ALARM_VOLUME_FAILED", error)
        }
    }

    @ReactMethod
    fun hasNotificationPolicyAccess(promise: Promise) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            promise.resolve(true)
            return
        }
        val notificationManager =
            reactContext.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        promise.resolve(notificationManager.isNotificationPolicyAccessGranted)
    }

    @ReactMethod
    fun requestNotificationPolicyAccess(promise: Promise) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            promise.resolve(false)
            return
        }
        val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        try {
            val currentActivity = reactContext.currentActivity
            if (currentActivity != null) {
                currentActivity.startActivity(intent)
            } else {
                reactContext.startActivity(intent)
            }
            promise.resolve(true)
        } catch (error: Exception) {
            promise.reject("NOTIFICATION_POLICY_INTENT_FAILED", error)
        }
    }

    @ReactMethod
    fun startStrobe(options: ReadableMap?, promise: Promise) {
        if (strobeRunning.get()) {
            promise.resolve(true)
            return
        }
        val intervalMs = options?.getIntOrDefault("intervalMs", DEFAULT_INTERVAL_MS) ?: DEFAULT_INTERVAL_MS
        val durationMs = options?.getIntOrDefault("durationMs", DEFAULT_DURATION_MS) ?: DEFAULT_DURATION_MS

        val cameraManager = reactContext.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val cameraId = torchCameraId ?: findTorchCameraId(cameraManager).also { torchCameraId = it }

        if (cameraId == null) {
            promise.reject("TORCH_UNAVAILABLE", "No camera with torch found")
            return
        }

        strobeRunning.set(true)
        strobeThread = Thread {
            val startTime = System.currentTimeMillis()
            var torchOn = false
            while (strobeRunning.get()) {
                val elapsed = System.currentTimeMillis() - startTime
                if (durationMs > 0 && elapsed > durationMs) {
                    break
                }
                try {
                    torchOn = !torchOn
                    cameraManager.setTorchMode(cameraId, torchOn)
                } catch (_: Exception) {
                }
                try {
                    Thread.sleep(intervalMs.toLong())
                } catch (_: InterruptedException) {
                    break
                }
            }
            try {
                cameraManager.setTorchMode(cameraId, false)
            } catch (_: Exception) {
            }
            strobeRunning.set(false)
        }.also { it.start() }

        promise.resolve(true)
    }

    @ReactMethod
    fun stopStrobe(promise: Promise) {
        stopStrobeInternal()
        promise.resolve(true)
    }

    private fun stopStrobeInternal() {
        if (!strobeRunning.getAndSet(false)) {
            return
        }
        strobeThread?.interrupt()
        strobeThread = null
        val cameraManager = reactContext.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val cameraId = torchCameraId ?: return
        try {
            cameraManager.setTorchMode(cameraId, false)
        } catch (_: Exception) {
        }
    }

    private fun findTorchCameraId(cameraManager: CameraManager): String? {
        for (cameraId in cameraManager.cameraIdList) {
            val characteristics = cameraManager.getCameraCharacteristics(cameraId)
            val hasFlash = characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) ?: false
            val lensFacing = characteristics.get(CameraCharacteristics.LENS_FACING)
            if (hasFlash && lensFacing == CameraCharacteristics.LENS_FACING_BACK) {
                return cameraId
            }
        }
        return null
    }

    companion object {
        private const val DEFAULT_INTERVAL_MS = 100
        private const val DEFAULT_DURATION_MS = 4000
    }
}

private fun ReadableMap?.getIntOrDefault(key: String, defaultValue: Int): Int? {
    if (this == null || !hasKey(key) || isNull(key)) return defaultValue
    return getInt(key)
}
