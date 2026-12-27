package com.enoch02.resources

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
// Notification constants
const val BACKUP_NOTIFICATION_ID = 1001
const val RESTORE_NOTIFICATION_ID = 1002
const val FILE_SCAN_NOTIFICATION_ID = 1003
const val COVER_SCAN_NOTIFICATION_ID = 1004
const val PERIODIC_FILE_SCAN_NOTIFICATION_ID = 1005
const val CBR_CONVERSION_NOTIFICATION_ID = 1006

// Name of Notification Channel for completion notifications of background work
val COMPLETION_NOTIFICATION_CHANNEL_NAME: CharSequence = "Background Task Completion"
const val COMPLETION_NOTIFICATION_CHANNEL_DESCRIPTION =
    "Shows notifications for LiteraryLinc background tasks"
val NOTIFICATION_TITLE: CharSequence = "LiteraryLinc"
const val CHANNEL_ID = "APP_NOTIFICATIONS"

// For progress notifications
val PROGRESS_NOTIFICATION_CHANNEL_NAME: CharSequence = "Background Task Progress"
const val PROGRESS_NOTIFICATION_CHANNEL_DESCRIPTION =
    "Shows notifications for LiteraryLinc background tasks"
const val PROGRESS_CHANNEL_ID = "PROGRESS_NOTIFICATION"

fun makeStatusNotification(message: String, context: Context, id: Int) {
    // Make a channel if necessary
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val name = COMPLETION_NOTIFICATION_CHANNEL_NAME
        val description = COMPLETION_NOTIFICATION_CHANNEL_DESCRIPTION
        val importance = NotificationManager.IMPORTANCE_HIGH
        val channel = NotificationChannel(CHANNEL_ID, name, importance)
        channel.description = description
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager?

        notificationManager?.createNotificationChannel(channel)
    }

    val builder = NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.drawable.app_icon_svg)
        .setContentTitle(NOTIFICATION_TITLE)
        .setContentText(message)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setVibrate(LongArray(0))

    if (ActivityCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) != PackageManager.PERMISSION_GRANTED
    ) {
        Toast.makeText(
            context,
            "Allow notification permission in settings to get notified when the scan completes",
            Toast.LENGTH_SHORT
        ).show()
        return
    }
    NotificationManagerCompat.from(context).notify(id, builder.build())
}

fun createIndeterminateProgressNotification(
    context: Context,
    title: String,
    message: String = "Please wait...",
    id: Int
) {
    createProgressNotification(
        context = context,
        title = title,
        message = message,
        progress = null,
        id = id
    )
}

fun createProgressNotification(
    context: Context,
    title: String,
    progress: Int?,
    id: Int,
    message: String? = null
) {
    val clampedProgress = progress?.coerceIn(0, 100)
    val builder = NotificationCompat.Builder(context, PROGRESS_CHANNEL_ID)
        .setContentTitle(title)
        .setContentText(
            message ?: if (clampedProgress != null) {
                "Progress: $clampedProgress%"
            } else {
                "Please wait..."
            }
        )
        .setSmallIcon(R.drawable.app_icon_svg)
        .setOngoing(true)

    if (clampedProgress != null) {
        builder.setProgress(100, clampedProgress, false)
    } else {
        builder.setProgress(0, 0, true)
    }

    if (ActivityCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) != PackageManager.PERMISSION_GRANTED
    ) {
        return
    }

    NotificationManagerCompat.from(context).notify(id, builder.build())
}

fun createProgressNotificationChannel(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val channelId = PROGRESS_CHANNEL_ID
        val channelName = PROGRESS_NOTIFICATION_CHANNEL_NAME
        val importance = NotificationManager.IMPORTANCE_LOW
        val channel = NotificationChannel(channelId, channelName, importance).apply {
            description = PROGRESS_NOTIFICATION_CHANNEL_DESCRIPTION
        }

        val notificationManager = context.getSystemService(NotificationManager::class.java)
        notificationManager?.createNotificationChannel(channel)
    }
}
