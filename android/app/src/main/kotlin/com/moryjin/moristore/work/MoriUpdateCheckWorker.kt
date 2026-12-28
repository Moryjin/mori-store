package com.moryjin.moristore.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.moryjin.moristore.MainActivity
import com.moryjin.moristore.core.data.MoriStoreRepository
import com.moryjin.moristore.core.database.MoriStorePreferences
import com.moryjin.moristore.core.model.UpdateComparisonResult
import com.moryjin.moristore.core.security.MoriSecurityPolicy
import com.moryjin.moristore.install.MoriPackageInstaller
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * Background update checker: syncs enabled sources using ETag caching and sends a local
 * notification when updates are found. Never downloads APKs silently in the background.
 */
class MoriUpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = MoriStorePreferences(applicationContext)
        val settings = prefs.settings.first()
        val repo = MoriStoreRepository(applicationContext)
        repo.syncAllSources(settings.githubToken)

        val apps = repo.apps.first()
        val installer = MoriPackageInstaller(applicationContext)
        val installed = installer.scanInstalledApps(apps.map { it.entry.packageName }.filter { it.isNotBlank() })
        val updates = apps.filter { app ->
            val inst = installed[app.entry.packageName]
            MoriSecurityPolicy.compareVersions(
                installed = inst,
                candidateVersionCode = app.entry.latestRelease.versionCode,
                candidateVersionName = app.entry.latestRelease.versionName,
            ) == UpdateComparisonResult.UPDATE_AVAILABLE
        }

        if (updates.isNotEmpty()) {
            notifyUpdates(updates.size, updates.first().entry.displayNameAr())
        }
        return Result.success()
    }

    private fun notifyUpdates(count: Int, firstAppName: String) {
        ensureChannel(applicationContext)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val openIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            applicationContext,
            5101,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val body = if (count == 1) {
            "يتوفر تحديث موثّق لتطبيق $firstAppName في موري ستور."
        } else {
            "تتوفر $count تحديثات جديدة ($firstAppName وغيرها) في موري ستور."
        }
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("تحديثات جديدة في موري ستور")
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(applicationContext).notify(5101, notification) }
    }

    companion object {
        private const val CHANNEL_ID = "mori-store-updates"
        private const val WORK_NAME = "mori_store_periodic_updates"

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                val ch = NotificationChannel(CHANNEL_ID, "إشعارات التحديثات", NotificationManager.IMPORTANCE_DEFAULT)
                mgr.createNotificationChannel(ch)
            }
        }

        fun syncSchedule(context: Context, intervalHours: Int, wifiOnly: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (intervalHours <= 0) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            ensureChannel(context)
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .build()
            val req = PeriodicWorkRequestBuilder<MoriUpdateCheckWorker>(
                intervalHours.coerceAtLeast(6).toLong(),
                TimeUnit.HOURS,
            ).setConstraints(constraints).build()
            wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, req)
        }
    }
}
