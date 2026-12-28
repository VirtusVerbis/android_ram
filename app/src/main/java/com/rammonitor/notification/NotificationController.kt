package com.rammonitor.notification

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.rammonitor.R
import com.rammonitor.data.ram.RamSnapshot
import com.rammonitor.data.system.SystemMetricsSnapshot
import com.rammonitor.format.SystemMetricsFormatter
import com.rammonitor.ui.MainActivity

class NotificationController(private val context: Context) {

    private val manager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.notification_channel_desc)
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                enableVibration(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun buildForegroundNotification(
        snapshot: RamSnapshot?,
        system: SystemMetricsSnapshot? = null,
        useFahrenheit: Boolean = false,
    ): Notification {
        ensureChannel()
        val open = contentIntent()
        val text = when {
            snapshot == null -> context.getString(R.string.notification_title)
            else -> SystemMetricsFormatter.formatFgsCompact(snapshot, system, useFahrenheit)
        }

        return baseBuilder()
            .setContentTitle(context.getString(R.string.notification_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .build()
    }

    fun update(
        snapshot: RamSnapshot,
        system: SystemMetricsSnapshot?,
        useFahrenheit: Boolean,
    ) {
        manager.notify(
            NOTIFICATION_ID,
            buildForegroundNotification(snapshot, system, useFahrenheit),
        )
    }

    fun buildPausedNotification(): Notification {
        ensureChannel()
        val paused = context.getString(R.string.notification_paused)
        return baseBuilder()
            .setContentTitle(context.getString(R.string.notification_title))
            .setContentText(paused)
            .setStyle(NotificationCompat.BigTextStyle().bigText(paused))
            .setContentIntent(contentIntent())
            .build()
    }

    fun showPaused() {
        manager.notify(NOTIFICATION_ID, buildPausedNotification())
    }

    private fun contentIntent(): PendingIntent =
        PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun baseBuilder(): NotificationCompat.Builder =
        NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)

    companion object {
        /** New id so upgrades pick up lock-screen-friendly channel importance (channels are immutable). */
        const val CHANNEL_ID = "ram_monitor_live_v2"
        const val NOTIFICATION_ID = 1001
    }
}