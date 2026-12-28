package com.moryjin.moristore.install

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.moryjin.moristore.core.model.InstalledAppInfo
import com.moryjin.moristore.core.security.MoriSecurityPolicy
import java.io.File
import java.security.MessageDigest

data class InspectedApkArchive(
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val signingCertSha256: String,
)

class MoriPackageInstaller(private val context: Context) {
    private val pm: PackageManager = context.applicationContext.packageManager

    fun scanInstalledApps(packageNames: Collection<String>): Map<String, InstalledAppInfo> {
        val result = mutableMapOf<String, InstalledAppInfo>()
        for (pkg in packageNames) {
            if (pkg.isBlank()) continue
            getInstalledAppInfo(pkg)?.let { result[pkg] = it }
        }
        return result
    }

    @Suppress("DEPRECATION")
    fun getInstalledAppInfo(packageName: String): InstalledAppInfo? = runCatching {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val info: PackageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            pm.getPackageInfo(packageName, flags)
        }
        val vc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()
        InstalledAppInfo(
            packageName = packageName,
            versionName = info.versionName.orEmpty(),
            versionCode = vc,
            signingCertSha256 = extractFirstCertSha256(info),
        )
    }.getOrNull()

    @Suppress("DEPRECATION")
    fun inspectApkFile(apkFile: File): InspectedApkArchive? = runCatching {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
        } ?: return null
        val vc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()
        InspectedApkArchive(
            packageName = info.packageName.orEmpty(),
            versionName = info.versionName.orEmpty(),
            versionCode = vc,
            signingCertSha256 = extractFirstCertSha256(info),
        )
    }.getOrNull()

    fun canRequestPackageInstalls(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) pm.canRequestPackageInstalls() else true

    fun openInstallPermissionSettings(activityContext: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${activityContext.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            activityContext.startActivity(intent)
        }
    }

    /**
     * Inspects APK signature continuity and downgrade guard (safe to run on Dispatchers.IO).
     */
    fun verifyApkBeforeInstall(
        apkFile: File,
        expectedPackageName: String,
    ): Result<InspectedApkArchive> = runCatching {
        val inspected = inspectApkFile(apkFile)
            ?: error("تعذر قراءة بيانات ملف الـ APK (قد يكون الملف تالفاً).")
        if (expectedPackageName.isNotBlank() && inspected.packageName != expectedPackageName) {
            error("معرّف الحزمة داخل الملف (${inspected.packageName}) لا يطابق التطبيق المتوقع ($expectedPackageName).")
        }
        val installed = getInstalledAppInfo(inspected.packageName)
        if (installed != null) {
            if (!MoriSecurityPolicy.verifySigningContinuity(installed.signingCertSha256, inspected.signingCertSha256)) {
                error("توقيع هذه الحزمة يختلف عن توقيع النسخة المثبّتة حالياً! تم إيقاف التثبيت لحماية جهازك.")
            }
            if (inspected.versionCode > 0L && installed.versionCode > inspected.versionCode) {
                error("النسخة المثبّتة (${installed.versionName}) أحدث من هذه الحزمة (${inspected.versionName}). احذف النسخة الحالية يدوياً أولاً إن أردت الرجوع.")
            }
        }
        inspected
    }

    /**
     * Launches Android's system package installer Intent for an already-verified APK file.
     */
    fun openSystemInstaller(
        activityContext: Context,
        apkFile: File,
    ) {
        val uri = FileProvider.getUriForFile(activityContext, "${activityContext.packageName}.fileprovider", apkFile)
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        activityContext.startActivity(installIntent)
    }

    /**
     * Verifies signing-certificate continuity and downgrade guard before launching system APK installer.
     */
    fun launchVerifiedApkInstall(
        activityContext: Context,
        apkFile: File,
        expectedPackageName: String,
    ): Result<InspectedApkArchive> = verifyApkBeforeInstall(apkFile, expectedPackageName).mapCatching { inspected ->
        openSystemInstaller(activityContext, apkFile)
        inspected
    }

    fun launchInstalledApp(activityContext: Context, packageName: String): Boolean {
        val intent = pm.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        activityContext.startActivity(intent)
        return true
    }

    fun requestUninstall(activityContext: Context, packageName: String) {
        val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        activityContext.startActivity(intent)
    }

    @Suppress("DEPRECATION")
    private fun extractFirstCertSha256(info: PackageInfo): String {
        val bytes: ByteArray? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo
            val sigs = when {
                signingInfo == null -> null
                signingInfo.hasMultipleSigners() -> signingInfo.apkContentsSigners
                else -> signingInfo.signingCertificateHistory
            }
            sigs?.firstOrNull()?.toByteArray()
        } else {
            info.signatures?.firstOrNull()?.toByteArray()
        }
        if (bytes == null) return ""
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val hex = digest.joinToString("") { "%02X".format(it) }
        return MoriSecurityPolicy.normalizeFingerprint(hex)
    }
}
