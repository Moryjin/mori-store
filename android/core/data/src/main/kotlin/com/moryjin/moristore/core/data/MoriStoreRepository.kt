package com.moryjin.moristore.core.data

import android.content.Context
import android.os.Build
import com.moryjin.moristore.core.database.CachedAppEntity
import com.moryjin.moristore.core.database.MoriStoreDatabase
import com.moryjin.moristore.core.database.SourceEntity
import com.moryjin.moristore.core.model.ExportedSourceItem
import com.moryjin.moristore.core.model.ExportedSourcesBundle
import com.moryjin.moristore.core.model.MoriRepoDocument
import com.moryjin.moristore.core.model.ResolvedStoreApp
import com.moryjin.moristore.core.model.SourceKind
import com.moryjin.moristore.core.model.SourceRecord
import com.moryjin.moristore.core.model.StoreAppEntry
import com.moryjin.moristore.core.security.MoriSecurityPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Request
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.SSLException

class MoriStoreRepository(
    context: Context,
    private val db: MoriStoreDatabase = MoriStoreDatabase.getInstance(context),
) {
    private val appContext = context.applicationContext
    private val http = MoriTrustedHttp.newClient(connectTimeoutSec = 15L, readTimeoutSec = 90L)
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    // Decoded StoreAppEntry memoization cache keyed by compositeKey -> (updatedAtMs, entry)
    // Makes Room observeAll() updates O(newRows) instead of re-parsing 4,000+ rows on every batch.
    private val decodedEntryCache = ConcurrentHashMap<String, Pair<Long, StoreAppEntry>>()

    // Active per-source HTTP calls for instant cancellation & deduplication
    private val activeSyncCalls = ConcurrentHashMap<String, Call>()

    private val _syncingSources = MutableStateFlow<Map<String, String>>(emptyMap())
    val syncingSources: StateFlow<Map<String, String>> = _syncingSources.asStateFlow()

    val sources: Flow<List<SourceRecord>> = db.sourceDao().observeAll().map { rows ->
        rows.map { it.toRecord() }
    }.flowOn(Dispatchers.IO)

    val apps: Flow<List<ResolvedStoreApp>> = combine(
        db.sourceDao().observeAll(),
        db.cachedAppDao().observeAll(),
    ) { sourceRows, appRows ->
        val sourceById = sourceRows.associateBy { it.id }
        appRows.mapNotNull { row ->
            val src = sourceById[row.sourceId] ?: return@mapNotNull null
            if (!src.enabled) return@mapNotNull null
            val cached = decodedEntryCache[row.compositeKey]
            val entry = if (cached != null && cached.first == row.updatedAtMs) {
                cached.second
            } else {
                val parsed = runCatching { json.decodeFromString<StoreAppEntry>(row.payloadJson) }.getOrNull()
                    ?: return@mapNotNull null
                decodedEntryCache[row.compositeKey] = row.updatedAtMs to parsed
                parsed
            }
            val kind = runCatching { SourceKind.valueOf(src.kind) }.getOrDefault(SourceKind.MORI_REPO)
            val resolvedEntry = if (entry.packageName.isBlank() && src.resolvedPackageName.isNotBlank()) {
                entry.copy(packageName = src.resolvedPackageName)
            } else entry
            ResolvedStoreApp(
                sourceId = src.id,
                sourceName = src.displayName,
                sourceKind = kind,
                trustTier = resolvedEntry.resolvedTrustTier(kind),
                entry = resolvedEntry,
            )
        }
    }.flowOn(Dispatchers.IO)

    suspend fun ensureInitialized() = withContext(Dispatchers.IO) {
        val existing = db.sourceDao().getById(OFFICIAL_SOURCE_ID)
        if (existing == null) {
            db.sourceDao().upsert(
                SourceEntity(
                    id = OFFICIAL_SOURCE_ID,
                    kind = SourceKind.OFFICIAL.name,
                    url = OFFICIAL_REPO_URL,
                    displayName = "مصدر موري الرسمي",
                    enabled = true,
                    etag = "",
                    lastSyncedAtMs = 0L,
                    lastError = "",
                    resolvedPackageName = "",
                ),
            )
        }
        val cachedOfficial = db.cachedAppDao().getBySource(OFFICIAL_SOURCE_ID)
        if (cachedOfficial.isEmpty()) {
            seedBundledFallbackOfficialApps()
        }
    }

    private suspend fun seedBundledFallbackOfficialApps() {
        runCatching {
            val raw = appContext.assets.open("mori_repo_fallback.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
            val doc = json.decodeFromString<MoriRepoDocument>(raw)
            saveRepoApps(OFFICIAL_SOURCE_ID, SourceKind.OFFICIAL, doc.apps)
        }
    }

    suspend fun addSource(rawInput: String): Result<SourceRecord> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = rawInput.trim().removeSuffix("/")
            val ghSlug = MoriSecurityPolicy.parseGitHubRepoSlug(trimmed)
            val entity = if (ghSlug != null) {
                val (owner, repo) = ghSlug
                val canonicalUrl = "https://github.com/$owner/$repo"
                SourceEntity(
                    id = "gh_${stableIdHash(canonicalUrl.lowercase())}",
                    kind = SourceKind.GITHUB_REPO.name,
                    url = canonicalUrl,
                    displayName = "$owner/$repo",
                    enabled = true,
                    etag = "",
                    lastSyncedAtMs = 0L,
                    lastError = "",
                    resolvedPackageName = "",
                )
            } else {
                require(MoriSecurityPolicy.isSafeHttpsUrl(trimmed)) {
                    "أدخل رابط HTTPS صحيحًا (مستودع F-Droid، ملف mori-repo.json، أو مستودع GitHub مثل owner/repo)."
                }
                val detectedKind = if (FDroidRepoParser.looksLikeFDroidUrl(trimmed)) {
                    SourceKind.FDROID_REPO
                } else {
                    SourceKind.MORI_REPO
                }
                val hostLabel = runCatching { java.net.URI(trimmed).host.orEmpty() }.getOrDefault("مصدر خارجي")
                SourceEntity(
                    id = "repo_${stableIdHash(trimmed.lowercase())}",
                    kind = detectedKind.name,
                    url = trimmed,
                    displayName = hostLabel,
                    enabled = true,
                    etag = "",
                    lastSyncedAtMs = 0L,
                    lastError = "",
                    resolvedPackageName = "",
                )
            }
            db.sourceDao().upsert(entity)
            entity.toRecord()
        }
    }

    suspend fun removeSource(sourceId: String) = withContext(Dispatchers.IO) {
        if (sourceId == OFFICIAL_SOURCE_ID) return@withContext
        cancelSync(sourceId)
        db.cachedAppDao().deleteBySource(sourceId)
        db.sourceDao().deleteNonOfficial(sourceId)
        decodedEntryCache.keys.removeIf { it.startsWith("$sourceId::") }
    }

    suspend fun setSourceEnabled(sourceId: String, enabled: Boolean) = withContext(Dispatchers.IO) {
        if (sourceId == OFFICIAL_SOURCE_ID) return@withContext
        if (!enabled) cancelSync(sourceId)
        db.sourceDao().setEnabled(sourceId, enabled)
    }

    suspend fun bindResolvedPackageName(sourceId: String, packageName: String) = withContext(Dispatchers.IO) {
        if (packageName.isBlank()) return@withContext
        db.sourceDao().setResolvedPackageName(sourceId, packageName)
    }

    fun cancelSync(sourceId: String) {
        activeSyncCalls.remove(sourceId)?.cancel()
        _syncingSources.update { it - sourceId }
    }

    fun cancelAllSyncs() {
        val ids = activeSyncCalls.keys.toList()
        ids.forEach { activeSyncCalls.remove(it)?.cancel() }
        _syncingSources.value = emptyMap()
    }

    suspend fun syncSourceById(sourceId: String, githubToken: String = ""): Result<Unit> = withContext(Dispatchers.IO) {
        val src = db.sourceDao().getById(sourceId)
            ?: return@withContext Result.failure(IllegalArgumentException("المصدر غير موجود."))
        if (!src.enabled) return@withContext Result.success(Unit)
        syncSingleSource(src, githubToken)
    }

    suspend fun syncAllSources(githubToken: String = ""): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInitialized()
            val all = db.sourceDao().getAll().filter { it.enabled }
            coroutineScope {
                all.map { src ->
                    async(Dispatchers.IO) {
                        syncSingleSource(src, githubToken).isSuccess
                    }
                }.awaitAll().count { it }
            }
        }
    }

    suspend fun syncSingleSource(source: SourceEntity, githubToken: String = ""): Result<Unit> = withContext(Dispatchers.IO) {
        // Avoid duplicate overlapping syncs for the exact same source
        if (_syncingSources.value.containsKey(source.id)) return@withContext Result.success(Unit)
        setSyncStatus(source.id, "جارٍ الاتصال بالمصدر...")
        try {
            val kind = runCatching { SourceKind.valueOf(source.kind) }.getOrDefault(SourceKind.MORI_REPO)
            when (kind) {
                SourceKind.OFFICIAL -> syncMoriRepoSource(source, SourceKind.OFFICIAL)
                SourceKind.FDROID_REPO -> syncFDroidRepoSource(source)
                SourceKind.MORI_REPO -> syncExternalAutoDetectSource(source)
                SourceKind.GITHUB_REPO -> syncGitHubRepoSource(source, githubToken)
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            val latest = db.sourceDao().getById(source.id) ?: source
            if (latest.enabled) {
                db.sourceDao().upsert(latest.copy(lastError = formatFriendlySyncError(t)))
            }
            Result.failure(if (t is Exception) t else RuntimeException(t))
        } finally {
            activeSyncCalls.remove(source.id)
            _syncingSources.update { it - source.id }
        }
    }

    private fun setSyncStatus(sourceId: String, status: String) {
        _syncingSources.update { it + (sourceId to status) }
    }

    private suspend fun syncExternalAutoDetectSource(source: SourceEntity) {
        if (FDroidRepoParser.looksLikeFDroidUrl(source.url)) {
            syncFDroidRepoSource(source.copy(kind = SourceKind.FDROID_REPO.name))
            return
        }
        try {
            syncMoriRepoSource(source, SourceKind.MORI_REPO)
        } catch (moriErr: Exception) {
            val fdroidCandidate = source.copy(kind = SourceKind.FDROID_REPO.name, etag = "")
            val fdroidRes = runCatching { syncFDroidRepoSource(fdroidCandidate) }
            if (fdroidRes.isFailure) {
                throw moriErr
            }
        }
    }

    private suspend fun syncFDroidRepoSource(source: SourceEntity) {
        val indexUrl = FDroidRepoParser.resolveIndexV2Url(source.url)
        require(MoriSecurityPolicy.isSafeHttpsUrl(indexUrl)) { "رابط مستودع F-Droid غير صالح." }
        val reqBuilder = Request.Builder()
            .url(indexUrl)
            .header("Accept", "application/json")
            .header("User-Agent", "MoriStore/1.2 (Android)")
        if (source.etag.isNotBlank()) reqBuilder.header("If-None-Match", source.etag)

        val call = http.newCall(reqBuilder.build())
        activeSyncCalls[source.id] = call

        val syncStartedAt = System.currentTimeMillis()
        var currentSource = source.copy(kind = SourceKind.FDROID_REPO.name)

        call.execute().use { resp ->
            if (resp.code == 304) {
                val existingCount = db.cachedAppDao().getBySource(source.id).size
                if (existingCount > 0) {
                    db.sourceDao().upsert(
                        currentSource.copy(
                            lastSyncedAtMs = System.currentTimeMillis(),
                            lastError = "",
                        ),
                    )
                    return
                }
            }
            if (!resp.isSuccessful) error("فشل جلب فهرس F-Droid (HTTP ${resp.code})")
            val contentType = resp.header("Content-Type").orEmpty()
            if (contentType.contains("text/html", ignoreCase = true)) {
                error("الرابط أعاد صفحة HTML وليس فهرس F-Droid index-v2.json.")
            }
            val bodyStream = resp.body?.byteStream() ?: error("الاستجابة فارغة من الخادم.")
            val abis = runCatching { Build.SUPPORTED_ABIS.toList() }.getOrDefault(listOf("arm64-v8a", "armeabi-v7a"))

            setSyncStatus(source.id, "جارٍ قراءة الفهرس بشكل متدفق...")
            var seqIndex = 0L

            val summary = FDroidRepoParser.streamIndexV2(
                inputStream = bodyStream,
                fallbackBaseUrl = source.url,
                supportedAbis = abis,
                onRepoHeader = { repoName, _ ->
                    if (repoName.isNotBlank() && repoName != currentSource.displayName) {
                        currentSource = currentSource.copy(displayName = repoName, lastError = "")
                        db.sourceDao().upsert(currentSource)
                    }
                },
                onBatch = { batch, totalParsed ->
                    if (call.isCanceled()) throw CancellationException("Sync cancelled")
                    val rows = batch.map { entry ->
                        val ts = syncStartedAt + (seqIndex++)
                        val ck = "${source.id}::${entry.id}"
                        decodedEntryCache[ck] = ts to entry
                        CachedAppEntity(
                            compositeKey = ck,
                            sourceId = source.id,
                            appId = entry.id,
                            packageName = entry.packageName,
                            trustTier = entry.resolvedTrustTier(SourceKind.FDROID_REPO).name,
                            payloadJson = json.encodeToString(entry),
                            updatedAtMs = ts,
                        )
                    }
                    db.cachedAppDao().upsertAll(rows)
                    setSyncStatus(source.id, "جارٍ المزامنة... تم استلام $totalParsed تطبيق")
                },
            )

            require(summary.totalAppsParsed > 0) { "مستودع F-Droid لا يحتوي حزم APK صالحة." }
            db.cachedAppDao().deleteStaleForSource(source.id, syncStartedAt)
            db.sourceDao().upsert(
                currentSource.copy(
                    displayName = summary.name.ifBlank { currentSource.displayName },
                    etag = resp.header("ETag").orEmpty(),
                    lastSyncedAtMs = System.currentTimeMillis(),
                    lastError = "",
                ),
            )
        }
    }

    private suspend fun syncMoriRepoSource(source: SourceEntity, kind: SourceKind) {
        val urlsToTry = if (kind == SourceKind.OFFICIAL) {
            listOf(source.url, OFFICIAL_REPO_FALLBACK_URL)
        } else {
            listOf(source.url)
        }
        var lastErr: Exception? = null
        for (targetUrl in urlsToTry) {
            try {
                val reqBuilder = Request.Builder()
                    .url(targetUrl)
                    .header("Accept", "application/json")
                    .header("User-Agent", "MoriStore/1.2 (Android)")
                if (source.etag.isNotBlank()) reqBuilder.header("If-None-Match", source.etag)

                val call = http.newCall(reqBuilder.build())
                activeSyncCalls[source.id] = call

                call.execute().use { resp ->
                    if (resp.code == 304) {
                        db.sourceDao().upsert(source.copy(lastSyncedAtMs = System.currentTimeMillis(), lastError = ""))
                        return
                    }
                    if (!resp.isSuccessful) error("فشل الجلب برمز HTTP ${resp.code}")
                    val body = resp.body?.string().orEmpty().removePrefix("\uFEFF").trimStart()
                    if (body.startsWith("<")) {
                        error("هذا الرابط يفتح صفحة ويب HTML وليس ملف فهرس JSON.")
                    }
                    val doc = parseMoriRepoDocument(body)
                    val validApps = doc.apps.filter { app ->
                        MoriSecurityPolicy.isSafeHttpsUrl(app.latestRelease.apkUrl)
                    }
                    require(validApps.isNotEmpty()) { "المصدر لا يحتوي تطبيقات صالحة بروابط HTTPS." }
                    saveRepoApps(source.id, kind, validApps)
                    db.sourceDao().upsert(
                        source.copy(
                            displayName = doc.displayNameAr().ifBlank { source.displayName },
                            etag = resp.header("ETag").orEmpty(),
                            lastSyncedAtMs = System.currentTimeMillis(),
                            lastError = "",
                        ),
                    )
                    return
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                lastErr = e
            }
        }
        throw lastErr ?: IllegalStateException("تعذر الوصول إلى المصدر.")
    }

    private suspend fun syncGitHubRepoSource(source: SourceEntity, githubToken: String) {
        val slug = MoriSecurityPolicy.parseGitHubRepoSlug(source.url)
            ?: error("رابط GitHub غير صالح.")
        val (owner, repo) = slug
        val apiUrl = "https://api.github.com/repos/$owner/$repo/releases/latest"
        val reqBuilder = Request.Builder()
            .url(apiUrl)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "MoriStore/1.2 (Android)")
        if (source.etag.isNotBlank()) reqBuilder.header("If-None-Match", source.etag)
        if (githubToken.isNotBlank()) reqBuilder.header("Authorization", "Bearer ${githubToken.trim()}")

        val call = http.newCall(reqBuilder.build())
        activeSyncCalls[source.id] = call

        call.execute().use { resp ->
            if (resp.code == 304) {
                db.sourceDao().upsert(source.copy(lastSyncedAtMs = System.currentTimeMillis(), lastError = ""))
                return
            }
            if (resp.code == 403 || resp.code == 429) {
                error("تم الوصول لحد طلبات GitHub API المؤقت؛ أضف Token شخصيًا في الإعدادات أو حاول لاحقًا.")
            }
            if (!resp.isSuccessful) error("تعذر جلب إصدار GitHub (HTTP ${resp.code})")
            val rawJson = resp.body?.string().orEmpty()
            val abis = runCatching { Build.SUPPORTED_ABIS.toList() }.getOrDefault(listOf("arm64-v8a", "armeabi-v7a"))
            val firstPass = GitHubReleaseParser.parseLatestRelease(
                owner = owner,
                repo = repo,
                rawReleaseJson = rawJson,
                knownPackageName = source.resolvedPackageName,
                supportedAbis = abis,
            )
            val finalEntry = if (firstPass.entry.latestRelease.apkSha256.isBlank() && firstPass.checksumFileUrl != null) {
                val sumsRaw = runCatching {
                    http.newCall(Request.Builder().url(firstPass.checksumFileUrl).build()).execute().use { r ->
                        if (r.isSuccessful) r.body?.string().orEmpty() else ""
                    }
                }.getOrDefault("")
                if (sumsRaw.isNotBlank()) {
                    val sumsMap = GitHubReleaseParser.parseSha256SumsText(sumsRaw)
                    GitHubReleaseParser.parseLatestRelease(
                        owner = owner,
                        repo = repo,
                        rawReleaseJson = rawJson,
                        knownPackageName = source.resolvedPackageName,
                        supportedAbis = abis,
                        shaSumsMap = sumsMap,
                    ).entry
                } else firstPass.entry
            } else firstPass.entry

            saveRepoApps(source.id, SourceKind.GITHUB_REPO, listOf(finalEntry))
            db.sourceDao().upsert(
                source.copy(
                    etag = resp.header("ETag").orEmpty(),
                    lastSyncedAtMs = System.currentTimeMillis(),
                    lastError = "",
                ),
            )
        }
    }

    fun parseMoriRepoDocument(rawJson: String): MoriRepoDocument {
        val doc = json.decodeFromString<MoriRepoDocument>(rawJson)
        require(doc.schemaVersion == 1) { "إصدار مخطط Mori Repo غير مدعوم (${doc.schemaVersion})" }
        return doc
    }

    private suspend fun saveRepoApps(sourceId: String, kind: SourceKind, entries: List<StoreAppEntry>) {
        val now = System.currentTimeMillis()
        db.cachedAppDao().deleteBySource(sourceId)
        decodedEntryCache.keys.removeIf { it.startsWith("$sourceId::") }
        val rows = entries.mapIndexed { idx, entry ->
            val ts = now - idx.toLong()
            val ck = "$sourceId::${entry.id}"
            decodedEntryCache[ck] = ts to entry
            CachedAppEntity(
                compositeKey = ck,
                sourceId = sourceId,
                appId = entry.id,
                packageName = entry.packageName,
                trustTier = entry.resolvedTrustTier(kind).name,
                payloadJson = json.encodeToString(entry),
                updatedAtMs = ts,
            )
        }
        rows.chunked(400).forEach { batch ->
            db.cachedAppDao().upsertAll(batch)
        }
    }

    suspend fun exportUserSourcesJson(): String = withContext(Dispatchers.IO) {
        val items = db.sourceDao().getAll()
            .filter { it.kind != SourceKind.OFFICIAL.name }
            .map {
                ExportedSourceItem(
                    kind = runCatching { SourceKind.valueOf(it.kind) }.getOrDefault(SourceKind.MORI_REPO),
                    url = it.url,
                    displayName = it.displayName,
                    enabled = it.enabled,
                )
            }
        json.encodeToString(ExportedSourcesBundle(sources = items))
    }

    suspend fun importUserSourcesJson(rawJson: String): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val bundle = json.decodeFromString<ExportedSourcesBundle>(rawJson.trim())
            require(bundle.version in 1..5) { "إصدار ملف المصادر غير مدعوم" }
            var added = 0
            bundle.sources.forEach { item ->
                if (item.kind != SourceKind.OFFICIAL && (MoriSecurityPolicy.isSafeHttpsUrl(item.url) || MoriSecurityPolicy.parseGitHubRepoSlug(item.url) != null)) {
                    if (addSource(item.url).isSuccess) added++
                }
            }
            added
        }
    }

    private fun SourceEntity.toRecord() = SourceRecord(
        id = id,
        kind = runCatching { SourceKind.valueOf(kind) }.getOrDefault(SourceKind.MORI_REPO),
        url = url,
        displayName = displayName,
        enabled = enabled,
        etag = etag,
        lastSyncedAtMs = lastSyncedAtMs,
        lastError = lastError,
        resolvedPackageName = resolvedPackageName,
    )

    companion object {
        const val OFFICIAL_SOURCE_ID = "moryjin-official"
        const val OFFICIAL_REPO_URL = "https://moryjin.github.io/mori-store/registry/mori-repo.json"
        const val OFFICIAL_REPO_FALLBACK_URL = "https://raw.githubusercontent.com/Moryjin/mori-store/main/registry/mori-repo.json"

        fun stableIdHash(input: String): String =
            MessageDigest.getInstance("SHA-256")
                .digest(input.toByteArray(Charsets.UTF_8))
                .take(8)
                .joinToString("") { "%02x".format(it) }

        fun formatFriendlySyncError(err: Throwable): String {
            val msg = err.message.orEmpty()
            return when {
                err is OutOfMemoryError ->
                    "حجم هذا الفهرس كبير جدًا على ذاكرة الجهاز."
                err is UnknownHostException || msg.contains("Unable to resolve host", ignoreCase = true) ->
                    "تعذر العثور على النطاق؛ تأكد من صحة الرابط (مثال: github.com/owner/repo أو f-droid.org/repo)."
                err is SocketTimeoutException || msg.contains("timeout", ignoreCase = true) ->
                    "انتهت مهلة الاتصال بالخادم، أعد المحاولة لاحقًا."
                err is IOException && (msg.contains("Failed to connect", ignoreCase = true) || msg.contains("ECONNREFUSED", ignoreCase = true)) ->
                    "الخادم متوقف مؤقتًا أو رفض الاتصال؛ جرّب لاحقًا."
                err is SSLException ->
                    "فشل التحقق من شهادة الأمان HTTPS لهذا الرابط."
                msg.contains("<!DOCTYPE", ignoreCase = true) || msg.contains("<html", ignoreCase = true) || msg.contains("Unexpected JSON token", ignoreCase = true) ->
                    "الرابط لا يشير إلى ملف فهرس مدعوم (أضف رابط F-Droid repo أو mori-repo.json أو مستودع GitHub)."
                msg.isNotBlank() -> msg.take(160)
                else -> "تعذر مزامنة المصدر، تحقق من الرابط والاتصال."
            }
        }
    }
}
