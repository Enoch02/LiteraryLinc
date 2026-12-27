package com.enoch02.resources.workers.file_scan

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import com.enoch02.resources.PROGRESS_CHANNEL_ID
import com.enoch02.resources.R
import com.enoch02.resources.createProgressNotificationChannel

private const val TAG = "FileScanForeground"

internal suspend fun CoroutineWorker.enterScanForeground(
    notificationId: Int,
    title: String,
    message: String = "Please wait..."
) {
    try {
        setForeground(
            createScanForegroundInfo(
                context = applicationContext,
                notificationId = notificationId,
                title = title,
                message = message
            )
        )
    } catch (error: IllegalStateException) {
        Log.w(TAG, "Could not start foreground execution for $title", error)
    } catch (error: SecurityException) {
        Log.w(TAG, "Missing permission to run $title in foreground", error)
    }
}

internal fun createScanForegroundInfo(
    context: Context,
    notificationId: Int,
    title: String,
    message: String
): ForegroundInfo {
    createProgressNotificationChannel(context)
    val notification = NotificationCompat.Builder(context, PROGRESS_CHANNEL_ID)
        .setContentTitle(title)
        .setContentText(message)
        .setSmallIcon(R.drawable.app_icon_svg)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setProgress(0, 0, true)
        .build()
    val foregroundServiceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
    } else {
        0
    }
    return ForegroundInfo(notificationId, notification, foregroundServiceType)
}
