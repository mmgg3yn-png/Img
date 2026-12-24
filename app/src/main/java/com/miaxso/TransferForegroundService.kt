package com.miaxso

import android.app.Notification
import android.app.NotificationChannel
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder

class TransferForegroundService : Service() {
    companion object {
        const val ACTION_START = "com.miaxso.action.START_TRANSFER"
        const val ACTION_STOP = "com.miaxso.action.STOP_TRANSFER"
        private const val CHANNEL_ID = "miaxso_transfer"
        private const val NOTIFICATION_ID = 4102
    }
    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL_ID, "نقل الملفات", android.app.NotificationManager.IMPORTANCE_LOW)
            channel.description = "استمرار استقبال الملفات في الخلفية"
            getSystemService(android.app.NotificationManager::class.java).createNotificationChannel(channel)
        }
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL_ID) else Notification.Builder(this)
        val notification = builder.setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setContentTitle("Miax_so يعمل")
            .setContentText("الاستقبال جاهز — يمكنك إبقاء التطبيق في الخلفية")
            .setOngoing(true).setCategory(Notification.CATEGORY_SERVICE).build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIFICATION_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else startForeground(NOTIFICATION_ID, notification)
        return START_STICKY
    }
    override fun onBind(intent: Intent?): IBinder? = null
}