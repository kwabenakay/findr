package com.kwabenakay.findr.foreground

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.kwabenakay.findr.MainActivity
import com.kwabenakay.findr.R

private const val DEFAULT_CHANNEL_ID = "findr.foreground.channel"
private const val DEFAULT_CHANNEL_NAME = "Findr Background Activity"
private const val DEFAULT_CHANNEL_DESCRIPTION = "Keeps Findr active while a foreground service is running."

internal data class NotificationPayload(
    val title: String,
    val content: String,
    val channelId: String,
    val channelName: String,
    val channelDescription: String,
    val importance: Int,
    val ongoing: Boolean
) {
    companion object {
        fun fromIntent(context: Context, intent: Intent?): NotificationPayload {
            val resources = context.resources
            val title = intent?.getStringExtra(PersistentForegroundService.EXTRA_TITLE)
                ?: resources.getString(R.string.app_name)
            val content = intent?.getStringExtra(PersistentForegroundService.EXTRA_CONTENT)
                ?: resources.getString(R.string.app_name) + " is running"
            val channelId = intent?.getStringExtra(PersistentForegroundService.EXTRA_CHANNEL_ID)
                ?: DEFAULT_CHANNEL_ID
            val channelName = intent?.getStringExtra(PersistentForegroundService.EXTRA_CHANNEL_NAME)
                ?: DEFAULT_CHANNEL_NAME
            val channelDescription = intent?.getStringExtra(PersistentForegroundService.EXTRA_CHANNEL_DESCRIPTION)
                ?: DEFAULT_CHANNEL_DESCRIPTION
            val importance = intent?.getIntExtra(
                PersistentForegroundService.EXTRA_IMPORTANCE,
                NotificationManager.IMPORTANCE_LOW
            ) ?: NotificationManager.IMPORTANCE_LOW
            val ongoing = intent?.getBooleanExtra(PersistentForegroundService.EXTRA_ONGOING, true) ?: true
            return NotificationPayload(
                title = title,
                content = content,
                channelId = channelId,
                channelName = channelName,
                channelDescription = channelDescription,
                importance = importance,
                ongoing = ongoing
            )
        }
    }
}

internal object ForegroundNotificationManager {
    fun ensureChannel(context: Context, payload: NotificationPayload) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val existing = manager.getNotificationChannel(payload.channelId)
        if (existing == null) {
            val channel = NotificationChannel(payload.channelId, payload.channelName, payload.importance)
            channel.description = payload.channelDescription
            channel.setShowBadge(false)
            manager.createNotificationChannel(channel)
        }
    }

    fun build(context: Context, payload: NotificationPayload): Notification {
        val contentIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val pendingIntent = PendingIntent.getActivity(context, 1001, contentIntent, pendingFlags)

        return NotificationCompat.Builder(context, payload.channelId)
            .setContentTitle(payload.title)
            .setContentText(payload.content)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentIntent(pendingIntent)
            .setOngoing(payload.ongoing)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()
    }
}
