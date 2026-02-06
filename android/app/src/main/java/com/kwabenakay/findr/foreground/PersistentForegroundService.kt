package com.kwabenakay.findr.foreground

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat

class PersistentForegroundService : Service() {
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val payload = NotificationPayload.fromIntent(this, intent)
        ForegroundNotificationManager.ensureChannel(this, payload)
        val notification = ForegroundNotificationManager.build(this, payload)
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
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
            START_STICKY
        } catch (error: Exception) {
            stopSelf()
            START_NOT_STICKY
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    companion object {
        const val NOTIFICATION_ID = 2001
        const val EXTRA_TITLE = "notification_title"
        const val EXTRA_CONTENT = "notification_content"
        const val EXTRA_CHANNEL_ID = "notification_channel_id"
        const val EXTRA_CHANNEL_NAME = "notification_channel_name"
        const val EXTRA_CHANNEL_DESCRIPTION = "notification_channel_description"
        const val EXTRA_IMPORTANCE = "notification_importance"
        const val EXTRA_ONGOING = "notification_ongoing"
    }
}
