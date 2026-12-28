package com.moryjin.moristore

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.moryjin.moristore.core.data.ApkDownloadManager
import com.moryjin.moristore.core.data.MoriStoreRepository
import com.moryjin.moristore.core.database.MoriStorePreferences
import com.moryjin.moristore.core.model.AlternateApkAsset
import com.moryjin.moristore.core.model.ApkDownloadState
import com.moryjin.moristore.core.model.DownloadPhase
import com.moryjin.moristore.core.model.InstalledAppInfo
import com.moryjin.moristore.core.model.MoriThemeMode
import com.moryjin.moristore.core.model.ResolvedStoreApp
import com.moryjin.moristore.core.model.SourceKind
import com.moryjin.moristore.core.model.SourceRecord
import com.moryjin.moristore.core.model.StoreSettings
import com.moryjin.moristore.core.model.TrustTier
import com.moryjin.moristore.core.model.UpdateComparisonResult
import com.moryjin.moristore.core.model.formatByteSizeAr
import com.moryjin.moristore.core.model.formatSpeedAr
import com.moryjin.moristore.core.security.MoriSecurityPolicy
import com.moryjin.moristore.install.ApkDownloadForegroundService
import com.moryjin.moristore.install.MoriPackageInstaller
import com.moryjin.moristore.work.MoriUpdateCheckWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MoriStoreViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    val prefs = MoriStorePreferences(appContext)
    val repo = MoriStoreRepository(appContext)
    val downloadManager = ApkDownloadManager(appContext)
    val installer = MoriPackageInstaller(appContext)

    val settings: StateFlow<StoreSettings> = prefs.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = StoreSettings(),
    )

    val sources: StateFlow<List<SourceRecord>> = repo.sources.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = emptyList(),
    )

    val apps: StateFlow<List<ResolvedStoreApp>> = repo.apps.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = emptyList(),
    )

    val sourceAppCounts: StateFlow<Map<String, Int>> = apps.combine(sources) { allApps, _ ->
        allApps.groupingBy { it.sourceId }.eachCount()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val syncingSources: StateFlow<Map<String, String>> = repo.syncingSources

    val isSyncing: StateFlow<Boolean> = repo.syncingSources
        .map { it.isNotEmpty() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val downloads: StateFlow<Map<String, ApkDownloadState>> = downloadManager.downloads

    private val _installedApps = MutableStateFlow<Map<String, InstalledAppInfo>>(emptyMap())
    val installedApps: StateFlow<Map<String, InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    val availableUpdates: StateFlow<List<ResolvedStoreApp>> = combine(apps, installedApps) { allApps, installed ->
        MoriStoreDomainLogic.prioritizeByPackage(allApps).filter { app ->
            val inst = installed[app.entry.packageName]
            MoriSecurityPolicy.compareVersions(
                installed = inst,
                candidateVersionCode = app.entry.latestRelease.versionCode,
                candidateVersionName = app.entry.latestRelease.versionName,
            ) == UpdateComparisonResult.UPDATE_AVAILABLE
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        viewModelScope.launch {
            repo.ensureInitialized()
            refreshInstalledApps()
            syncAllSources()
            MoriUpdateCheckWorker.syncSchedule(
                appContext,
                settings.value.autoCheckIntervalHours,
                settings.value.wifiOnlyDownloads,
            )
        }
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun refreshInstalledApps() {
        viewModelScope.launch {
            val pkgs = apps.value.map { it.entry.packageName }.filter { it.isNotBlank() }.toSet()
            val scanned = withContext(Dispatchers.IO) { installer.scanInstalledApps(pkgs) }
            _installedApps.value = scanned
        }
    }

    fun syncAllSources() {
        viewModelScope.launch {
            repo.syncAllSources(settings.value.githubToken)
                .onSuccess { refreshInstalledApps() }
                .onFailure { _bannerMessage.value = it.message ?: "تعذر تحديث المصادر" }
        }
    }

    fun syncSource(sourceId: String) {
        viewModelScope.launch {
            repo.syncSourceById(sourceId, settings.value.githubToken)
                .onSuccess { refreshInstalledApps() }
        }
    }

    fun cancelSync(sourceId: String) {
        repo.cancelSync(sourceId)
    }

    fun cancelAllSyncs() {
        repo.cancelAllSyncs()
    }

    fun addSource(rawInput: String, onDone: (Result<SourceRecord>) -> Unit = {}) {
        viewModelScope.launch {
            val res = repo.addSource(rawInput)
            res.onSuccess { added ->
                _bannerMessage.value = "تمت إضافة المصدر: ${added.displayName} — جارٍ المزامنة..."
                syncSource(added.id)
            }.onFailure {
                _bannerMessage.value = it.message ?: "تعذر إضافة المصدر"
            }
            onDone(res)
        }
    }

    fun removeSource(sourceId: String) {
        viewModelScope.launch {
            repo.removeSource(sourceId)
            refreshInstalledApps()
        }
    }

    fun toggleSource(sourceId: String, enabled: Boolean) {
        viewModelScope.launch {
            repo.setSourceEnabled(sourceId, enabled)
            if (enabled) {
                val curCount = sourceAppCounts.value[sourceId] ?: 0
                val curErr = sources.value.firstOrNull { it.id == sourceId }?.lastError.orEmpty()
                if (curCount == 0 || curErr.isNotBlank()) {
                    syncSource(sourceId)
                }
            }
            refreshInstalledApps()
        }
    }

    fun downloadAndInstall(
        activityContext: Context,
        app: ResolvedStoreApp,
        overrideApk: AlternateApkAsset? = null,
    ) {
        if (!installer.canRequestPackageInstalls()) {
            _bannerMessage.value = "يرجى تفعيل إذن «تثبيت التطبيقات غير المعروفة» لموري ستور أولاً."
            installer.openInstallPermissionSettings(activityContext)
            return
        }
        val apkUrl = overrideApk?.downloadUrl ?: app.entry.latestRelease.apkUrl
        val expectedSha = overrideApk?.sha256 ?: app.entry.latestRelease.apkSha256
        val mirrors = if (overrideApk == null) app.entry.latestRelease.mirrorUrls else emptyList()
        val appTitle = app.entry.displayNameAr()

        viewModelScope.launch {
            ApkDownloadForegroundService.start(appContext, appTitle)
            val progressObserver = launch {
                var lastNotifMs = 0L
                downloadManager.downloads.collect { map ->
                    val st = map[app.compositeKey] ?: return@collect
                    val now = System.currentTimeMillis()
                    if (now - lastNotifMs >= 500L) {
                        lastNotifMs = now
                        val pct = (st.progress * 100).toInt()
                        val detail = buildDownloadStatusLabel(st)
                        ApkDownloadForegroundService.updateProgress(appContext, appTitle, pct, detail)
                    }
                }
            }
            try {
                val dlResult = downloadManager.downloadAndVerifyApk(
                    appKey = app.compositeKey,
                    apkUrl = apkUrl,
                    expectedSha256 = expectedSha,
                    mirrorUrls = mirrors,
                )
                dlResult.onSuccess { file ->
                    downloadManager.markInstalling(app.compositeKey)
                    val verifyResult = withContext(Dispatchers.IO) {
                        installer.verifyApkBeforeInstall(file, app.entry.packageName)
                    }
                    verifyResult.onSuccess { inspected ->
                        runCatching { installer.openSystemInstaller(activityContext, file) }
                            .onSuccess {
                                if (app.sourceKind == SourceKind.GITHUB_REPO && app.entry.packageName.isBlank()) {
                                    repo.bindResolvedPackageName(app.sourceId, inspected.packageName)
                                }
                                downloadManager.markIdle(app.compositeKey)
                            }
                            .onFailure { err ->
                                downloadManager.markError(app.compositeKey, err.message ?: "تعذر فتح مثبّت النظام")
                            }
                    }.onFailure { err ->
                        downloadManager.markError(app.compositeKey, err.message ?: "فشل التحقق قبل التثبيت")
                    }
                }
            } finally {
                progressObserver.cancel()
                ApkDownloadForegroundService.stop(appContext)
            }
        }
    }

    fun cancelDownload(appKey: String) {
        downloadManager.cancel(appKey)
        ApkDownloadForegroundService.stop(appContext)
    }

    fun setThemeMode(mode: MoriThemeMode) {
        viewModelScope.launch { prefs.update { it.copy(themeMode = mode) } }
    }

    fun setAutoCheckInterval(hours: Int) {
        viewModelScope.launch {
            prefs.update { it.copy(autoCheckIntervalHours = hours) }
            MoriUpdateCheckWorker.syncSchedule(appContext, hours, settings.value.wifiOnlyDownloads)
        }
    }

    fun setWifiOnly(enabled: Boolean) {
        viewModelScope.launch {
            prefs.update { it.copy(wifiOnlyDownloads = enabled) }
            MoriUpdateCheckWorker.syncSchedule(appContext, settings.value.autoCheckIntervalHours, enabled)
        }
    }

    fun setGitHubToken(token: String) {
        viewModelScope.launch { prefs.update { it.copy(githubToken = token.trim()) } }
    }
}

object MoriStoreDomainLogic {
    /**
     * When multiple sources provide the same `packageName`, prioritize OFFICIAL_MORYJIN > COMMUNITY_VERIFIED > FDROID_REPO > EXTERNAL_REPO > GITHUB_DIRECT.
     */
    fun prioritizeByPackage(apps: List<ResolvedStoreApp>): List<ResolvedStoreApp> {
        val grouped = linkedMapOf<String, ResolvedStoreApp>()
        for (app in apps) {
            val key = app.entry.packageName.ifBlank { app.compositeKey }
            val current = grouped[key]
            if (current == null || trustPriority(app.trustTier) < trustPriority(current.trustTier)) {
                grouped[key] = app
            }
        }
        return grouped.values.toList()
    }

    fun filterApps(
        apps: List<ResolvedStoreApp>,
        query: String,
        category: String,
        sourceId: String = "ALL",
    ): List<ResolvedStoreApp> {
        val q = query.trim()
        return apps.filter { app ->
            val srcOk = sourceId == "ALL" || app.sourceId == sourceId
            val catOk = when (category) {
                "ALL" -> true
                "EXTERNAL" -> app.sourceKind != SourceKind.OFFICIAL
                else -> app.entry.category.equals(category, ignoreCase = true)
            }
            val qOk = q.isEmpty() ||
                app.entry.displayNameAr().contains(q, ignoreCase = true) ||
                app.entry.nameEn.contains(q, ignoreCase = true) ||
                app.entry.displayTaglineAr().contains(q, ignoreCase = true) ||
                app.entry.developer.contains(q, ignoreCase = true) ||
                app.entry.packageName.contains(q, ignoreCase = true)
            srcOk && catOk && qOk
        }
    }

    private fun trustPriority(tier: TrustTier): Int = when (tier) {
        TrustTier.OFFICIAL_MORYJIN -> 0
        TrustTier.COMMUNITY_VERIFIED -> 1
        TrustTier.FDROID_REPO -> 2
        TrustTier.EXTERNAL_REPO -> 3
        TrustTier.GITHUB_DIRECT -> 4
    }
}

fun buildDownloadStatusLabel(state: ApkDownloadState): String = when (state.phase) {
    DownloadPhase.VERIFYING -> "جارٍ التحقق من بصمة SHA-256..."
    DownloadPhase.INSTALLING -> "جارٍ التحقق من التوقيع وفتح المثبّت..."
    DownloadPhase.DOWNLOADING -> {
        if (state.bytesDownloaded <= 0L) {
            "جارٍ الاتصال بالخادم..."
        } else {
            val pct = (state.progress * 100).toInt().coerceIn(1, 99)
            val connTag = if (state.activeConnections > 1) " (×${state.activeConnections})" else ""
            val sizePart = if (state.totalBytes > 0L) {
                "${formatByteSizeAr(state.bytesDownloaded)} / ${formatByteSizeAr(state.totalBytes)}"
            } else {
                formatByteSizeAr(state.bytesDownloaded)
            }
            val speedPart = formatSpeedAr(state.speedBytesPerSec)
            buildString {
                append("جارٍ التنزيل$connTag $pct% · $sizePart")
                if (speedPart.isNotEmpty()) append(" · $speedPart")
            }
        }
    }
    else -> ""
}
