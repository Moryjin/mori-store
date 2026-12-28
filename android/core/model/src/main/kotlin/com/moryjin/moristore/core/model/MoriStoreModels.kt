package com.moryjin.moristore.core.model

import kotlinx.serialization.Serializable
import java.util.Locale

@Serializable
enum class TrustTier(val arabicBadge: String) {
    OFFICIAL_MORYJIN("رسمي · موري"),
    COMMUNITY_VERIFIED("مجتمع موثّق"),
    FDROID_REPO("مستودع F-Droid"),
    EXTERNAL_REPO("مصدر مضاف"),
    GITHUB_DIRECT("GitHub مباشر"),
}

@Serializable
enum class SourceKind(val arabicLabel: String) {
    OFFICIAL("مصدر موري الرسمي"),
    MORI_REPO("مصدر Mori Repo JSON"),
    FDROID_REPO("مستودع F-Droid"),
    GITHUB_REPO("مستودع GitHub مباشر"),
}

@Serializable
enum class AntiFeature(val arabicLabel: String) {
    NON_FREE_NET("خدمات شبكية غير حرة"),
    NON_FREE_DEP("مكتبات غير حرة"),
    TRACKING("تحليلات أو تتبع"),
    ADS("إعلانات"),
    PROPRIETARY_ASSETS("أصول مغلقة"),
    NO_CHECKSUM("بلا بصمة SHA-256"),
}

@Serializable
enum class MoriThemeMode(val arabicLabel: String) {
    DARK("داكن"),
    LIGHT("نهاري"),
    AMOLED("AMOLED"),
}

@Serializable
data class DesktopAssetInfo(
    val platform: String,
    val labelAr: String = "",
    val labelEn: String = "",
    val fileName: String = "",
    val downloadUrl: String,
    val sizeBytes: Long = 0L,
    val sha256: String = "",
)

@Serializable
data class AppReleaseInfo(
    val versionName: String,
    val versionCode: Long = 0L,
    val publishedAt: String = "",
    val changelogAr: String = "",
    val changelogEn: String = "",
    val apkUrl: String,
    val apkSizeBytes: Long = 0L,
    val apkSha256: String = "",
    val signingCertSha256: String = "",
    val alternateApks: List<AlternateApkAsset> = emptyList(),
    val mirrorUrls: List<String> = emptyList(),
) {
    fun displayChangelogAr(): String =
        changelogAr.ifBlank { changelogEn.ifBlank { "إصدار $versionName" } }
}

@Serializable
data class AlternateApkAsset(
    val name: String,
    val downloadUrl: String,
    val sizeBytes: Long = 0L,
    val sha256: String = "",
)

@Serializable
data class StoreAppEntry(
    val id: String,
    val packageName: String = "",
    val developer: String = "",
    val trustTier: String = TrustTier.EXTERNAL_REPO.name,
    val nameAr: String = "",
    val nameEn: String = "",
    val taglineAr: String = "",
    val taglineEn: String = "",
    val category: String = "other",
    val accentHex: String = "#174E4F",
    val iconUrl: String = "",
    val bannerUrl: String = "",
    val screenshots: List<String> = emptyList(),
    val repoUrl: String = "",
    val websiteUrl: String = "",
    val license: String = "",
    val minSdk: Int = 24,
    val antiFeatures: List<String> = emptyList(),
    val highlightsAr: List<String> = emptyList(),
    val highlightsEn: List<String> = emptyList(),
    val latestRelease: AppReleaseInfo,
    val desktopAssets: List<DesktopAssetInfo> = emptyList(),
) {
    fun displayNameAr(): String = nameAr.ifBlank { nameEn.ifBlank { id } }
    fun displayTaglineAr(): String = taglineAr.ifBlank { taglineEn }
    fun displayHighlightsAr(): List<String> = highlightsAr.ifEmpty { highlightsEn }

    fun resolvedTrustTier(sourceKind: SourceKind): TrustTier = when (sourceKind) {
        SourceKind.OFFICIAL -> when (trustTier) {
            TrustTier.OFFICIAL_MORYJIN.name -> TrustTier.OFFICIAL_MORYJIN
            else -> TrustTier.COMMUNITY_VERIFIED
        }
        SourceKind.FDROID_REPO -> TrustTier.FDROID_REPO
        SourceKind.MORI_REPO -> TrustTier.EXTERNAL_REPO
        SourceKind.GITHUB_REPO -> TrustTier.GITHUB_DIRECT
    }
}

@Serializable
data class MoriRepoDocument(
    val schemaVersion: Int = 1,
    val repoId: String,
    val nameAr: String = "",
    val nameEn: String = "",
    val descriptionAr: String = "",
    val descriptionEn: String = "",
    val maintainer: String = "",
    val website: String = "",
    val updatedAt: String = "",
    val apps: List<StoreAppEntry> = emptyList(),
) {
    fun displayNameAr(): String = nameAr.ifBlank { nameEn.ifBlank { repoId } }
}

@Serializable
data class SourceRecord(
    val id: String,
    val kind: SourceKind,
    val url: String,
    val displayName: String,
    val enabled: Boolean = true,
    val etag: String = "",
    val lastSyncedAtMs: Long = 0L,
    val lastError: String = "",
    val resolvedPackageName: String = "",
)

data class ResolvedStoreApp(
    val sourceId: String,
    val sourceName: String,
    val sourceKind: SourceKind,
    val trustTier: TrustTier,
    val entry: StoreAppEntry,
) {
    val compositeKey: String get() = "$sourceId::${entry.id}"
}

data class InstalledAppInfo(
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val signingCertSha256: String,
)

enum class UpdateComparisonResult {
    NOT_INSTALLED,
    UPDATE_AVAILABLE,
    UP_TO_DATE,
    DOWNGRADE_BLOCKED,
}

enum class DownloadPhase {
    IDLE,
    DOWNLOADING,
    VERIFYING,
    READY_TO_INSTALL,
    INSTALLING,
    FAILED,
}

data class ApkDownloadState(
    val appKey: String,
    val phase: DownloadPhase = DownloadPhase.IDLE,
    val progress: Float = 0f,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val activeConnections: Int = 1,
    val localApkPath: String? = null,
    val error: String? = null,
)

@Serializable
data class StoreSettings(
    val themeMode: MoriThemeMode = MoriThemeMode.DARK,
    val autoCheckIntervalHours: Int = 12,
    val wifiOnlyDownloads: Boolean = false,
    val githubToken: String = "",
)

@Serializable
data class ExportedSourcesBundle(
    val version: Int = 1,
    val exportedAtMs: Long = System.currentTimeMillis(),
    val sources: List<ExportedSourceItem> = emptyList(),
)

@Serializable
data class ExportedSourceItem(
    val kind: SourceKind,
    val url: String,
    val displayName: String,
    val enabled: Boolean = true,
)

fun formatByteSizeAr(bytes: Long): String {
    if (bytes <= 0L) return "غير محدد"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    return when {
        mb >= 1.0 -> String.format(Locale.US, "%.2f MB", mb)
        kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
        else -> "$bytes B"
    }
}

fun formatSpeedAr(bytesPerSec: Long): String {
    if (bytesPerSec <= 0L) return ""
    val kb = bytesPerSec / 1024.0
    val mb = kb / 1024.0
    return when {
        mb >= 1.0 -> String.format(Locale.US, "%.2f MB/s", mb)
        kb >= 1.0 -> String.format(Locale.US, "%.0f KB/s", kb)
        else -> "$bytesPerSec B/s"
    }
}

fun categoryArabicLabel(category: String): String = when (category.lowercase()) {
    "knowledge" -> "المعرفة"
    "productivity" -> "الإنتاجية"
    "messaging" -> "المراسلة"
    "tools" -> "الأدوات"
    "media" -> "الوسائط"
    "privacy" -> "الخصوصية"
    else -> "أخرى"
}
