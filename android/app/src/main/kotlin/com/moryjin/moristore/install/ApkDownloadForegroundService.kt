package com.moryjin.moristore.install

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat

/**
 * Lightweight dataSync Foreground Service keeping active user-initiated APK downloads
 * alive on Android 14/15 (`targetSdk = 35`) when the user switches apps mid-download.
 */
class ApkDownloadForegroundService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        ensureChannel(this)
        val appTitle = intent?.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "حزمة تطبيق" }
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("موري ستور · جارٍ التنزيل")
            .setContentText("تنزيل والتحقق من $appTitle")
            .setOngoing(true)
            .setSilent(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIF_ID, notification)
        }
        return START_NOT_STICKY
    }

    companion object {
        private const val CHANNEL_ID = "mori-store-downloads"
        private const val NOTIF_ID = 4101
        private const val ACTION_START = "com.moryjin.moristore.START_DL"
        private const val ACTION_STOP = "com.moryjin.moristore.STOP_DL"
        private const val EXTRA_TITLE = "title"

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                val ch = NotificationChannel(CHANNEL_ID, "تنزيلات موري ستور", NotificationManager.IMPORTANCE_LOW)
                mgr.createNotificationChannel(ch)
            }
        }

        fun start(context: Context, title: String) {
            runCatching {
                val intent = Intent(context, ApkDownloadForegroundService::class.java).apply {
                    action = ACTION_START
                    putExtra(EXTRA_TITLE, title)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun updateProgress(context: Context, title: String, percent: Int, detail: String) {
            runCatching {
                ensureChannel(context)
                val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                val clamped = percent.coerceIn(0, 100)
                val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.stat_sys_download)
                    .setContentTitle("موري ستور · $title")
                    .setContentText(detail)
                    .setProgress(100, clamped, clamped == 0)
                    .setOngoing(true)
                    .setOnlyAlertOnce(true)
                    .setSilent(true)
                    .build()
                mgr.notify(NOTIF_ID, notification)
            }
        }

        fun stop(context: Context) {
            runCatching {
                val intent = Intent(context, ApkDownloadForegroundService::class.java).apply {
                    action = ACTION_STOP
                }
                context.startService(intent)
            }
        }
    }
}
