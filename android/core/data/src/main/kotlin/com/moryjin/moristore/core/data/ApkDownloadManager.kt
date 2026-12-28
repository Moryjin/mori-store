package com.moryjin.moristore.core.data

import android.content.Context
import com.moryjin.moristore.core.model.ApkDownloadState
import com.moryjin.moristore.core.model.DownloadPhase
import com.moryjin.moristore.core.security.MoriSecurityPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Request
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

data class ByteSegment(val start: Long, val end: Long) {
    val length: Long get() = end - start + 1L
}

object SegmentedDownloadPlanner {
    private val CONTENT_RANGE_TOTAL_RE = Regex("^bytes\\s+\\d+-\\d+/(\\d+)$", RegexOption.IGNORE_CASE)

    const val MIN_MULTI_SEGMENT_BYTES: Long = 2L * 1024L * 1024L
    const val IO_BUFFER_BYTES: Int = 128 * 1024

    fun parseTotalLengthFromContentRange(header: String?): Long? {
        val m = CONTENT_RANGE_TOTAL_RE.matchEntire(header?.trim().orEmpty()) ?: return null
        return m.groupValues[1].toLongOrNull()?.takeIf { it > 0L }
    }

    fun chooseSegmentCount(totalBytes: Long): Int = when {
        totalBytes < MIN_MULTI_SEGMENT_BYTES -> 1
        totalBytes <= 12L * 1024L * 1024L -> 4
        else -> 6
    }

    fun buildSegments(totalBytes: Long, segmentCount: Int): List<ByteSegment> {
        if (totalBytes <= 0L) return emptyList()
        val count = segmentCount.coerceIn(1, 8)
        val chunkSize = (totalBytes + count - 1L) / count
        val out = ArrayList<ByteSegment>(count)
        var start = 0L
        while (start < totalBytes) {
            val end = minOf(totalBytes - 1L, start + chunkSize - 1L)
            out.add(ByteSegment(start, end))
            start = end + 1L
        }
        return out
    }
}

class ApkDownloadManager(context: Context) {
    private val apkDir = File(context.applicationContext.cacheDir, "apks").apply { mkdirs() }
    private val downloadHttp = MoriTrustedHttp.newDownloadClient(connectTimeoutSec = 20L, readTimeoutSec = 90L)
    private val activeCallsByApp = ConcurrentHashMap<String, MutableSet<Call>>()
    private val cancelledApps = ConcurrentHashMap<String, AtomicBoolean>()

    private val _downloads = MutableStateFlow<Map<String, ApkDownloadState>>(emptyMap())
    val downloads: StateFlow<Map<String, ApkDownloadState>> = _downloads.asStateFlow()

    fun cancel(appKey: String) {
        cancelledApps.computeIfAbsent(appKey) { AtomicBoolean(false) }.set(true)
        activeCallsByApp.remove(appKey)?.forEach { runCatching { it.cancel() } }
        _downloads.update {
            it + (appKey to ApkDownloadState(appKey, DownloadPhase.IDLE, error = "تم إلغاء التنزيل"))
        }
    }

    fun markInstalling(appKey: String) {
        _downloads.update { m ->
            val cur = m[appKey] ?: ApkDownloadState(appKey)
            m + (appKey to cur.copy(phase = DownloadPhase.INSTALLING, speedBytesPerSec = 0L, error = null))
        }
    }

    fun markIdle(appKey: String) {
        _downloads.update { it - appKey }
    }

    fun markError(appKey: String, message: String) {
        _downloads.update {
            it + (appKey to ApkDownloadState(appKey, DownloadPhase.FAILED, error = message))
        }
    }

    suspend fun downloadAndVerifyApk(
        appKey: String,
        apkUrl: String,
        expectedSha256: String,
        mirrorUrls: List<String> = emptyList(),
    ): Result<File> = withContext(Dispatchers.IO) {
        val candidateUrls = buildList {
            if (MoriSecurityPolicy.isSafeHttpsUrl(apkUrl)) add(apkUrl)
            mirrorUrls.filter { MoriSecurityPolicy.isSafeHttpsUrl(it) && it != apkUrl }.forEach { add(it) }
        }
        if (candidateUrls.isEmpty()) {
            val msg = "رابط تنزيل APK غير آمن (يلزم HTTPS)."
            markError(appKey, msg)
            return@withContext Result.failure(IllegalArgumentException(msg))
        }

        // Cancel any previous run for the same app key and reset cancellation flag.
        activeCallsByApp.remove(appKey)?.forEach { runCatching { it.cancel() } }
        val cancelFlag = AtomicBoolean(false)
        cancelledApps[appKey] = cancelFlag
        val callBag = Collections.newSetFromMap(ConcurrentHashMap<Call, Boolean>())
        activeCallsByApp[appKey] = callBag

        val cacheKey = MoriStoreRepository.stableIdHash("${appKey}_${expectedSha256.ifBlank { apkUrl }}")
        val safeName = "mori_$cacheKey.apk"
        val targetFile = File(apkDir, safeName)
        val tempFile = File(apkDir, "$safeName.part")

        try {
            // Instant 0-second verified cache hit when the exact APK is already downloaded.
            if (expectedSha256.isNotBlank() && targetFile.isFile && targetFile.length() >= 10_240L) {
                _downloads.update {
                    it + (appKey to ApkDownloadState(appKey, DownloadPhase.VERIFYING, 0.96f, targetFile.length(), targetFile.length()))
                }
                val cachedSha = MoriSecurityPolicy.computeFileSha256(targetFile)
                if (MoriSecurityPolicy.verifySha256Hex(cachedSha, expectedSha256)) {
                    _downloads.update {
                        it + (
                            appKey to ApkDownloadState(
                                appKey = appKey,
                                phase = DownloadPhase.READY_TO_INSTALL,
                                progress = 1f,
                                bytesDownloaded = targetFile.length(),
                                totalBytes = targetFile.length(),
                                localApkPath = targetFile.absolutePath,
                            )
                        )
                    }
                    return@withContext Result.success(targetFile)
                }
                runCatching { targetFile.delete() }
            }

            pruneOldApks(keepFileName = safeName)
            runCatching { tempFile.delete() }

            _downloads.update {
                it + (appKey to ApkDownloadState(appKey, DownloadPhase.DOWNLOADING, progress = 0f, activeConnections = 1))
            }

            var lastFailure: Exception? = null
            for (url in candidateUrls) {
                if (cancelFlag.get()) throw CancellationException("Cancelled by user")
                try {
                    val inlineSha = executeSmartDownload(
                        appKey = appKey,
                        url = url,
                        tempFile = tempFile,
                        callBag = callBag,
                        cancelFlag = cancelFlag,
                    )

                    if (tempFile.length() < 10_240L) {
                        tempFile.delete()
                        error("ملف APK المنزّل غير مكتمل (${tempFile.length()} بايت).")
                    }

                    _downloads.update {
                        it + (
                            appKey to ApkDownloadState(
                                appKey = appKey,
                                phase = DownloadPhase.VERIFYING,
                                progress = 0.98f,
                                bytesDownloaded = tempFile.length(),
                                totalBytes = tempFile.length(),
                            )
                        )
                    }

                    if (expectedSha256.isNotBlank()) {
                        val actual = inlineSha ?: MoriSecurityPolicy.computeFileSha256(tempFile)
                        if (!MoriSecurityPolicy.verifySha256Hex(actual, expectedSha256)) {
                            tempFile.delete()
                            error("فشل التحقق من بصمة SHA-256! تم حذف الملف لحماية جهازك.")
                        }
                    }

                    runCatching { targetFile.delete() }
                    if (!tempFile.renameTo(targetFile)) {
                        tempFile.copyTo(targetFile, overwrite = true)
                        tempFile.delete()
                    }

                    _downloads.update {
                        it + (
                            appKey to ApkDownloadState(
                                appKey = appKey,
                                phase = DownloadPhase.READY_TO_INSTALL,
                                progress = 1f,
                                bytesDownloaded = targetFile.length(),
                                totalBytes = targetFile.length(),
                                localApkPath = targetFile.absolutePath,
                            )
                        )
                    }
                    return@withContext Result.success(targetFile)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    lastFailure = e
                    runCatching { tempFile.delete() }
                }
            }

            throw lastFailure ?: IOException("تعذر تنزيل الملف.")
        } catch (e: Exception) {
            runCatching { tempFile.delete() }
            val wasCancelled = cancelFlag.get() || e is CancellationException
            val msg = if (wasCancelled) "تم إلغاء التنزيل." else (e.message ?: "تعذر تنزيل الملف.")
            if (wasCancelled) {
                _downloads.update {
                    it + (appKey to ApkDownloadState(appKey, DownloadPhase.IDLE, error = msg))
                }
            } else {
                markError(appKey, msg)
            }
            Result.failure(e)
        } finally {
            activeCallsByApp.remove(appKey)
            cancelledApps.remove(appKey)
        }
    }

    /**
     * Sends a single `Range: bytes=0-0` probe to resolve CDN redirects (e.g. GitHub -> Azure Blob)
     * and detect Range support without wasting a round-trip:
     * - If server replies `206 Partial Content` and size >= 2 MB -> downloads using 4..6 parallel HTTP/1.1 sockets.
     * - If server replies `200 OK` (ignores Range) -> streams the already-open response immediately with inline SHA-256.
     */
    private suspend fun executeSmartDownload(
        appKey: String,
        url: String,
        tempFile: File,
        callBag: MutableSet<Call>,
        cancelFlag: AtomicBoolean,
    ): String? {
        val probeCall = downloadHttp.newCall(
            Request.Builder()
                .url(url)
                .header("User-Agent", "MoriStore/1.0 (Android)")
                .header("Accept-Encoding", "identity")
                .header("Range", "bytes=0-0")
                .build(),
        )
        callBag.add(probeCall)

        var resolvedUrl = url
        var totalBytes = -1L
        var supportsParallelRange = false

        try {
            probeCall.execute().use { resp ->
                if (cancelFlag.get()) throw CancellationException("Cancelled")
                resolvedUrl = resp.request.url.toString()

                if (resp.code == 206) {
                    totalBytes = SegmentedDownloadPlanner.parseTotalLengthFromContentRange(resp.header("Content-Range"))
                        ?: -1L
                    supportsParallelRange = totalBytes >= SegmentedDownloadPlanner.MIN_MULTI_SEGMENT_BYTES &&
                        MoriSecurityPolicy.isSafeHttpsUrl(resolvedUrl)
                    // Drain tiny 1-byte body so the HTTP/1.1 connection returns cleanly to the pool.
                    resp.body?.bytes()
                } else if (resp.isSuccessful) {
                    // Server ignored Range and already gave us the full 200 OK stream — consume it directly!
                    val body = resp.body ?: error("الاستجابة فارغة من الخادم.")
                    return streamSingleResponse(
                        appKey = appKey,
                        body = body,
                        tempFile = tempFile,
                        cancelFlag = cancelFlag,
                    )
                } else if (resp.code == 416) {
                    supportsParallelRange = false
                } else {
                    error("فشل تنزيل الحزمة (HTTP ${resp.code})")
                }
            }
        } finally {
            callBag.remove(probeCall)
        }

        if (supportsParallelRange) {
            val segCount = SegmentedDownloadPlanner.chooseSegmentCount(totalBytes)
            try {
                downloadInParallelSegments(
                    appKey = appKey,
                    resolvedUrl = resolvedUrl,
                    totalBytes = totalBytes,
                    segmentCount = segCount,
                    tempFile = tempFile,
                    callBag = callBag,
                    cancelFlag = cancelFlag,
                )
                return null // SHA-256 will be computed once cleanly after parallel assembly
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                if (cancelFlag.get()) throw CancellationException("Cancelled")
                // Graceful fallback to single-stream download if a strict host throttles concurrent sockets
                runCatching { tempFile.delete() }
            }
        }

        return downloadSingleStream(
            appKey = appKey,
            url = resolvedUrl,
            tempFile = tempFile,
            callBag = callBag,
            cancelFlag = cancelFlag,
        )
    }

    private suspend fun downloadInParallelSegments(
        appKey: String,
        resolvedUrl: String,
        totalBytes: Long,
        segmentCount: Int,
        tempFile: File,
        callBag: MutableSet<Call>,
        cancelFlag: AtomicBoolean,
    ) = coroutineScope {
        val segments = SegmentedDownloadPlanner.buildSegments(totalBytes, segmentCount)
        RandomAccessFile(tempFile, "rw").use { raf ->
            raf.setLength(totalBytes)
        }

        val downloaded = AtomicLong(0L)
        val startMs = System.currentTimeMillis()
        var lastSampleMs = startMs
        var lastSampleBytes = 0L
        var emaSpeed = 0.0

        _downloads.update {
            it + (
                appKey to ApkDownloadState(
                    appKey = appKey,
                    phase = DownloadPhase.DOWNLOADING,
                    progress = 0.01f,
                    bytesDownloaded = 0L,
                    totalBytes = totalBytes,
                    speedBytesPerSec = 0L,
                    activeConnections = segments.size,
                )
            )
        }

        val progressTicker = launch(Dispatchers.Default) {
            while (isActive && !cancelFlag.get()) {
                delay(150L)
                val now = System.currentTimeMillis()
                val cur = downloaded.get()
                val dtMs = (now - lastSampleMs).coerceAtLeast(1L)
                val instantSpeed = ((cur - lastSampleBytes) * 1000.0) / dtMs
                emaSpeed = if (emaSpeed == 0.0) instantSpeed else (emaSpeed * 0.65 + instantSpeed * 0.35)
                lastSampleMs = now
                lastSampleBytes = cur
                val ratio = (cur.toFloat() / totalBytes.toFloat()).coerceIn(0.01f, 0.96f)
                _downloads.update {
                    it + (
                        appKey to ApkDownloadState(
                            appKey = appKey,
                            phase = DownloadPhase.DOWNLOADING,
                            progress = ratio,
                            bytesDownloaded = cur,
                            totalBytes = totalBytes,
                            speedBytesPerSec = emaSpeed.toLong().coerceAtLeast(0L),
                            activeConnections = segments.size,
                        )
                    )
                }
            }
        }

        try {
            val jobs = segments.map { seg ->
                async(Dispatchers.IO) {
                    downloadSegmentWithRetry(
                        url = resolvedUrl,
                        segment = seg,
                        tempFile = tempFile,
                        downloadedCounter = downloaded,
                        callBag = callBag,
                        cancelFlag = cancelFlag,
                    )
                }
            }
            jobs.awaitAll()
        } finally {
            progressTicker.cancel()
        }

        if (downloaded.get() != totalBytes) {
            throw IOException("عدم تطابق حجم الأجزاء المنزّلة (${downloaded.get()} / $totalBytes).")
        }
    }

    private fun downloadSegmentWithRetry(
        url: String,
        segment: ByteSegment,
        tempFile: File,
        downloadedCounter: AtomicLong,
        callBag: MutableSet<Call>,
        cancelFlag: AtomicBoolean,
    ) {
        var currentOffset = segment.start
        var attempts = 0
        val maxAttempts = 3

        while (currentOffset <= segment.end) {
            if (cancelFlag.get()) throw CancellationException("Cancelled")
            attempts++
            val call = downloadHttp.newCall(
                Request.Builder()
                    .url(url)
                    .header("User-Agent", "MoriStore/1.0 (Android)")
                    .header("Accept-Encoding", "identity")
                    .header("Range", "bytes=$currentOffset-${segment.end}")
                    .build(),
            )
            callBag.add(call)
            try {
                call.execute().use { resp ->
                    if (resp.code != 206) {
                        throw IOException("الخادم رفض طلب النطاق الجزئي (HTTP ${resp.code})")
                    }
                    val body = resp.body ?: throw IOException("استجابة فارغة للجزء.")
                    body.byteStream().use { input ->
                        RandomAccessFile(tempFile, "rw").use { raf ->
                            raf.seek(currentOffset)
                            val buffer = ByteArray(SegmentedDownloadPlanner.IO_BUFFER_BYTES)
                            while (currentOffset <= segment.end) {
                                if (cancelFlag.get()) throw CancellationException("Cancelled")
                                val remaining = (segment.end - currentOffset + 1L).coerceAtMost(buffer.size.toLong()).toInt()
                                val read = input.read(buffer, 0, remaining)
                                if (read <= 0) break
                                raf.write(buffer, 0, read)
                                currentOffset += read
                                downloadedCounter.addAndGet(read.toLong())
                            }
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                if (cancelFlag.get()) throw CancellationException("Cancelled")
                if (attempts >= maxAttempts) throw e
                Thread.sleep(250L * attempts)
            } finally {
                callBag.remove(call)
            }
        }
    }

    private fun downloadSingleStream(
        appKey: String,
        url: String,
        tempFile: File,
        callBag: MutableSet<Call>,
        cancelFlag: AtomicBoolean,
    ): String {
        val call = downloadHttp.newCall(
            Request.Builder()
                .url(url)
                .header("User-Agent", "MoriStore/1.0 (Android)")
                .header("Accept-Encoding", "identity")
                .build(),
        )
        callBag.add(call)
        try {
            call.execute().use { resp ->
                if (!resp.isSuccessful) error("فشل تنزيل الحزمة (HTTP ${resp.code})")
                val body = resp.body ?: error("الاستجابة فارغة من الخادم.")
                return streamSingleResponse(appKey, body, tempFile, cancelFlag)
            }
        } finally {
            callBag.remove(call)
        }
    }

    private fun streamSingleResponse(
        appKey: String,
        body: okhttp3.ResponseBody,
        tempFile: File,
        cancelFlag: AtomicBoolean,
    ): String {
        val total = body.contentLength()
        var written = 0L
        var lastEmitMs = System.currentTimeMillis()
        var lastEmitBytes = 0L
        var emaSpeed = 0.0
        val digest = MessageDigest.getInstance("SHA-256")

        body.byteStream().use { input ->
            BufferedOutputStream(FileOutputStream(tempFile), SegmentedDownloadPlanner.IO_BUFFER_BYTES).use { output ->
                val buffer = ByteArray(SegmentedDownloadPlanner.IO_BUFFER_BYTES)
                while (true) {
                    if (cancelFlag.get()) throw CancellationException("Cancelled")
                    val read = input.read(buffer)
                    if (read <= 0) break
                    output.write(buffer, 0, read)
                    digest.update(buffer, 0, read)
                    written += read
                    val now = System.currentTimeMillis()
                    if (now - lastEmitMs >= 150L) {
                        val dtMs = (now - lastEmitMs).coerceAtLeast(1L)
                        val instantSpeed = ((written - lastEmitBytes) * 1000.0) / dtMs
                        emaSpeed = if (emaSpeed == 0.0) instantSpeed else (emaSpeed * 0.65 + instantSpeed * 0.35)
                        lastEmitMs = now
                        lastEmitBytes = written
                        val ratio = if (total > 0L) (written.toFloat() / total.toFloat()).coerceIn(0.01f, 0.96f) else 0.5f
                        _downloads.update {
                            it + (
                                appKey to ApkDownloadState(
                                    appKey = appKey,
                                    phase = DownloadPhase.DOWNLOADING,
                                    progress = ratio,
                                    bytesDownloaded = written,
                                    totalBytes = total,
                                    speedBytesPerSec = emaSpeed.toLong().coerceAtLeast(0L),
                                    activeConnections = 1,
                                )
                            )
                        }
                    }
                }
                output.flush()
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun pruneOldApks(keepFileName: String? = null) {
        val files = apkDir.listFiles { f -> f.isFile && f.name.endsWith(".apk") && f.name != keepFileName }
            ?.sortedByDescending { it.lastModified() }
            ?: return
        files.drop(4).forEach { runCatching { it.delete() } }
    }
}
