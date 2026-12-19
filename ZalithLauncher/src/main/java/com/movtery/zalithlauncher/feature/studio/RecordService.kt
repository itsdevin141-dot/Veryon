package com.movtery.zalithlauncher.feature.studio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder

/** Android 10+ only hands out a MediaProjection while a foreground service of this type runs. */
class RecordService : Service() {
    companion object {
        var onReady: (() -> Unit)? = null
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("veryon_rec", "Veryon Recording", NotificationManager.IMPORTANCE_LOW))
        val notification = Notification.Builder(this, "veryon_rec")
            .setSmallIcon(android.R.drawable.presence_video_online)
            .setContentTitle("Veryon Studio")
            .setContentText("Recording")
            .build()
        if (Build.VERSION.SDK_INT >= 29)
            startForeground(7311, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        else startForeground(7311, notification)
        onReady?.invoke()
        onReady = null
        return START_NOT_STICKY
    }
}
