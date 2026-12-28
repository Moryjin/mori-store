package com.moryjin.moristore.core.data

import android.content.Context
import com.moryjin.moristore.core.model.ApkDownloadState
import com.moryjin.moristore.core.model.DownloadPhase
import com.moryjin.moristore.core.security.MoriSecurityPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap

class ApkDownloadManager(context: Context) {
    private val apkDir = File(context.applicationContext.cacheDir, "apks").apply { mkdirs() }
    private val http = MoriTrustedHttp.newClient(connectTimeoutSec = 25L, readTimeoutSec = 180L)
    private val activeCalls = ConcurrentHashMap<String, Call>()

    private val _downloads = MutableStateFlow<Map<String, ApkDownloadState>>(emptyMap())
    val downloads: StateFlow<Map<String, ApkDownloadState>> = _downloads.asStateFlow()

    fun cancel(appKey: String) {
        activeCalls.remove(appKey)?.cancel()
        _downloads.update { it + (appKey to ApkDownloadState(appKey, DownloadPhase.IDLE, error = "تم إلغاء التنزيل")) }
    }

    fun markInstalling(appKey: String) {
        _downloads.update { m ->
            val cur = m[appKey] ?: ApkDownloadState(appKey)
            m + (appKey to cur.copy(phase = DownloadPhase.INSTALLING, error = null))
        }
    }

    fun markIdle(appKey: String) {
        _downloads.update { it - appKey }
    }

    fun markError(appKey: String, message: String) {
        _downloads.update { it + (appKey to ApkDownloadState(appKey, DownloadPhase.FAILED, error = message)) }
    }

    suspend fun downloadAndVerifyApk(
        appKey: String,
        apkUrl: String,
        expectedSha256: String,
    ): Result<File> = withContext(Dispatchers.IO) {
        if (!MoriSecurityPolicy.isSafeHttpsUrl(apkUrl)) {
            val msg = "رابط تنزيل APK غير آمن (يلزم HTTPS)."
            markError(appKey, msg)
            return@withContext Result.failure(IllegalArgumentException(msg))
        }

        pruneOldApks()
        activeCalls.remove(appKey)?.cancel()
        val safeName = "mori_${MoriStoreRepository.stableIdHash(appKey)}.apk"
        val targetFile = File(apkDir, safeName)
        val tempFile = File(apkDir, "$safeName.part")
        runCatching { tempFile.delete() }
        runCatching { targetFile.delete() }

        _downloads.update {
            it + (appKey to ApkDownloadState(appKey, DownloadPhase.DOWNLOADING, progress = 0.02f))
        }

        val call = http.newCall(
            Request.Builder()
                .url(apkUrl)
                .header("User-Agent", "MoriStore/1.0 (Android)")
                .build(),
        )
        activeCalls[appKey] = call

        try {
            call.execute().use { resp ->
                if (!resp.isSuccessful) error("فشل تنزيل الحزمة (HTTP ${resp.code})")
                val body = resp.body ?: error("الاستجابة فارغة من الخادم.")
                val total = body.contentLength()
                var written = 0L
                var lastEmitMs = 0L

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            written += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmitMs >= 150L) {
                                lastEmitMs = now
                                val ratio = if (total > 0L) (written.toFloat() / total.toFloat()).coerceIn(0.02f, 0.96f) else 0.5f
                                _downloads.update {
                                    it + (appKey to ApkDownloadState(appKey, DownloadPhase.DOWNLOADING, ratio, written, total))
                                }
                            }
                        }
                    }
                }

                if (written < 10_240L) {
                    tempFile.delete()
                    error("ملف APK المنزّل غير مكتمل ($written بايت).")
                }

                _downloads.update {
                    it + (appKey to ApkDownloadState(appKey, DownloadPhase.VERIFYING, 0.98f, written, total))
                }

                if (expectedSha256.isNotBlank()) {
                    val actual = MoriSecurityPolicy.computeFileSha256(tempFile)
                    if (!MoriSecurityPolicy.verifySha256Hex(actual, expectedSha256)) {
                        tempFile.delete()
                        error("فشل التحقق من بصمة SHA-256! تم حذف الملف لحماية جهازك.")
                    }
                }

                if (!tempFile.renameTo(targetFile)) {
                    tempFile.copyTo(targetFile, overwrite = true)
                    tempFile.delete()
                }

                _downloads.update {
                    it + (appKey to ApkDownloadState(appKey, DownloadPhase.READY_TO_INSTALL, 1f, targetFile.length(), targetFile.length(), targetFile.absolutePath))
                }
                Result.success(targetFile)
            }
        } catch (e: Exception) {
            runCatching { tempFile.delete() }
            val msg = if (call.isCanceled()) "تم إلغاء التنزيل." else (e.message ?: "تعذر تنزيل الملف.")
            markError(appKey, msg)
            Result.failure(e)
        } finally {
            activeCalls.remove(appKey)
        }
    }

    private fun pruneOldApks() {
        val files = apkDir.listFiles { f -> f.isFile && f.name.endsWith(".apk") }
            ?.sortedByDescending { it.lastModified() }
            ?: return
        files.drop(4).forEach { runCatching { it.delete() } }
    }
}
