package com.kwabenakay.findr.foreground

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat

class PersistentForegroundService : Service() {
    private val sampler = AudioSpikeSampler()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val payload = NotificationPayload.fromIntent(this, intent)
        ForegroundNotificationManager.ensureChannel(this, payload)
        val notification = ForegroundNotificationManager.build(this, payload)
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        return try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                serviceType
            )
            when (intent?.action) {
                ACTION_START_SAMPLING -> startSampling(intent)
                ACTION_STOP_SAMPLING -> stopSampling()
            }
            START_STICKY
        } catch (error: Exception) {
            stopSelf()
            START_NOT_STICKY
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        sampler.stop()
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    private fun startSampling(intent: Intent) {
        val config = AudioSamplingConfig(
            sampleRate = intent.getIntExtra(EXTRA_SAMPLE_RATE, DEFAULT_SAMPLE_RATE),
            threshold = intent.getDoubleExtra(EXTRA_THRESHOLD, DEFAULT_THRESHOLD),
            riseRatio = intent.getDoubleExtra(EXTRA_RISE_RATIO, DEFAULT_RISE_RATIO),
            decayRatio = intent.getDoubleExtra(EXTRA_DECAY_RATIO, DEFAULT_DECAY_RATIO),
            minDelta = intent.getDoubleExtra(EXTRA_MIN_DELTA, DEFAULT_MIN_DELTA),
            decayWindowMs = intent.getIntExtra(EXTRA_DECAY_WINDOW_MS, DEFAULT_DECAY_WINDOW_MS)
        )
        sampler.start(config) { peak ->
            AudioSpikeEventBridge.emitSpike(peak)
        }
    }

    private fun stopSampling() {
        sampler.stop()
    }

    companion object {
        const val NOTIFICATION_ID = 2001
        const val ACTION_START_SAMPLING = "com.kwabenakay.findr.action.START_SAMPLING"
        const val ACTION_STOP_SAMPLING = "com.kwabenakay.findr.action.STOP_SAMPLING"
        const val EXTRA_TITLE = "notification_title"
        const val EXTRA_CONTENT = "notification_content"
        const val EXTRA_CHANNEL_ID = "notification_channel_id"
        const val EXTRA_CHANNEL_NAME = "notification_channel_name"
        const val EXTRA_CHANNEL_DESCRIPTION = "notification_channel_description"
        const val EXTRA_IMPORTANCE = "notification_importance"
        const val EXTRA_ONGOING = "notification_ongoing"
        const val EXTRA_SAMPLE_RATE = "sample_rate"
        const val EXTRA_THRESHOLD = "threshold"
        const val EXTRA_RISE_RATIO = "rise_ratio"
        const val EXTRA_DECAY_RATIO = "decay_ratio"
        const val EXTRA_MIN_DELTA = "min_delta"
        const val EXTRA_DECAY_WINDOW_MS = "decay_window_ms"

        const val AUDIO_SPIKE_EVENT = "FindrAudioSpike"

        private const val DEFAULT_SAMPLE_RATE = 16000
        private const val DEFAULT_THRESHOLD = 0.6
        private const val DEFAULT_RISE_RATIO = 2.0
        private const val DEFAULT_DECAY_RATIO = 1.2
        private const val DEFAULT_MIN_DELTA = 0.2
        private const val DEFAULT_DECAY_WINDOW_MS = 300
    }
}
