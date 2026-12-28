package com.moryjin.moristore.core.data

import com.moryjin.moristore.core.model.AlternateApkAsset
import com.moryjin.moristore.core.model.AntiFeature
import com.moryjin.moristore.core.model.AppReleaseInfo
import com.moryjin.moristore.core.model.StoreAppEntry
import com.moryjin.moristore.core.model.TrustTier
import com.moryjin.moristore.core.security.MoriSecurityPolicy
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class ParsedFDroidRepo(
    val name: String,
    val baseAddress: String,
    val apps: List<StoreAppEntry>,
)

@Serializable
private data class FDroidIndexV2Dto(
    val repo: FDroidRepoMetaDto = FDroidRepoMetaDto(),
    val packages: Map<String, FDroidPackageV2Dto> = emptyMap(),
)

@Serializable
private data class FDroidRepoMetaDto(
    val name: Map<String, String> = emptyMap(),
    val address: String = "",
)

@Serializable
private data class FDroidPackageV2Dto(
    val metadata: FDroidPkgMetaDto = FDroidPkgMetaDto(),
    val versions: Map<String, FDroidVersionV2Dto> = emptyMap(),
)

@Serializable
private data class FDroidPkgMetaDto(
    val name: Map<String, String> = emptyMap(),
    val summary: Map<String, String> = emptyMap(),
    val description: Map<String, String> = emptyMap(),
    val categories: List<String> = emptyList(),
    val license: String = "",
    val sourceCode: String = "",
    val webSite: String = "",
    val authorName: String = "",
    val lastUpdated: Long = 0L,
    val preferredSigner: String = "",
    val icon: Map<String, FDroidFileRefDto> = emptyMap(),
    val screenshots: FDroidScreenshotsDto? = null,
)

@Serializable
private data class FDroidScreenshotsDto(
    val phone: Map<String, List<FDroidFileRefDto>> = emptyMap(),
)

@Serializable
private data class FDroidFileRefDto(
    val name: String = "",
    val sha256: String = "",
    val size: Long = 0L,
)

@Serializable
private data class FDroidVersionV2Dto(
    val added: Long = 0L,
    val file: FDroidFileRefDto = FDroidFileRefDto(),
    val manifest: FDroidManifestDto = FDroidManifestDto(),
    val whatsNew: Map<String, String> = emptyMap(),
    val antiFeatures: Map<String, Map<String, String>> = emptyMap(),
)

@Serializable
private data class FDroidManifestDto(
    val versionName: String = "",
    val versionCode: Long = 0L,
    val nativecode: List<String> = emptyList(),
    val usesSdk: FDroidUsesSdkDto? = null,
    val signer: FDroidSignerDto? = null,
)

@Serializable
private data class FDroidUsesSdkDto(
    val minSdkVersion: Int = 24,
)

@Serializable
private data class FDroidSignerDto(
    val sha256: List<String> = emptyList(),
)

object FDroidRepoParser {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    /**
     * Heuristic check for URLs that look like standard F-Droid repositories
     * (e.g. `https://apt.izzysoft.de/fdroid/repo`, `https://f-droid.org/repo`, `https://f-droid.org/archive`).
     */
    fun looksLikeFDroidUrl(rawUrl: String): Boolean {
        val lower = rawUrl.trim().lowercase(Locale.ROOT).removeSuffix("/")
        if (!lower.startsWith("https://")) return false
        return lower.endsWith("/index-v2.json") ||
            lower.endsWith("/fdroid/repo") ||
            lower.endsWith("/fdroid/archive") ||
            lower.contains("f-droid.org/") ||
            lower.contains("apt.izzysoft.de/")
    }

    /**
     * Resolves the canonical `index-v2.json` endpoint from a user-supplied F-Droid repo URL.
     */
    fun resolveIndexV2Url(rawUrl: String): String {
        val clean = rawUrl.trim().substringBefore('?').removeSuffix("/")
        return when {
            clean.endsWith("/index-v2.json", ignoreCase = true) -> clean
            clean.endsWith("/index-v1.json", ignoreCase = true) -> clean.removeSuffix("/index-v1.json") + "/index-v2.json"
            clean.endsWith("/index-v1.jar", ignoreCase = true) -> clean.removeSuffix("/index-v1.jar") + "/index-v2.json"
            else -> "$clean/index-v2.json"
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    fun parseIndexV2Stream(
        inputStream: InputStream,
        fallbackBaseUrl: String,
        supportedAbis: List<String> = listOf("arm64-v8a", "armeabi-v7a"),
        maxApps: Int = 1500,
    ): ParsedFDroidRepo {
        val dto = json.decodeFromStream<FDroidIndexV2Dto>(inputStream)
        return convertDto(dto, fallbackBaseUrl, supportedAbis, maxApps)
    }

    fun parseIndexV2String(
        rawJson: String,
        fallbackBaseUrl: String,
        supportedAbis: List<String> = listOf("arm64-v8a", "armeabi-v7a"),
        maxApps: Int = 1500,
    ): ParsedFDroidRepo {
        val dto = json.decodeFromString<FDroidIndexV2Dto>(rawJson.removePrefix("\uFEFF"))
        return convertDto(dto, fallbackBaseUrl, supportedAbis, maxApps)
    }

    private fun convertDto(
        dto: FDroidIndexV2Dto,
        fallbackBaseUrl: String,
        supportedAbis: List<String>,
        maxApps: Int,
    ): ParsedFDroidRepo {
        val baseUrl = dto.repo.address.ifBlank {
            fallbackBaseUrl.trim().substringBefore('?').removeSuffix("/index-v2.json").removeSuffix("/")
        }.removeSuffix("/")
        require(MoriSecurityPolicy.isSafeHttpsUrl(baseUrl)) { "عنوان مستودع F-Droid غير مشفّر بـ HTTPS." }

        val repoName = pickLocalized(dto.repo.name).ifBlank {
            runCatching { java.net.URI(baseUrl).host.orEmpty() }.getOrDefault("مستودع F-Droid")
        }

        val entriesWithTime = ArrayList<Pair<Long, StoreAppEntry>>(minOf(dto.packages.size, maxApps))
        for ((pkgId, pkg) in dto.packages) {
            if (pkgId.isBlank() || pkg.versions.isEmpty()) continue
            val chosen = selectBestVersion(pkg.versions.values, pkg.metadata.preferredSigner, supportedAbis)
                ?: continue
            val apkPath = chosen.file.name.trim()
            if (apkPath.isBlank()) continue
            val apkUrl = joinRepoAssetUrl(baseUrl, apkPath)
            if (!MoriSecurityPolicy.isSafeHttpsUrl(apkUrl)) continue

            val meta = pkg.metadata
            val nameAr = meta.name["ar"] ?: meta.name["ar-SA"] ?: ""
            val nameEn = pickLocalized(meta.name).ifBlank { pkgId.substringAfterLast('.') }
            val summaryAr = meta.summary["ar"] ?: meta.summary["ar-SA"] ?: ""
            val summaryEn = pickLocalized(meta.summary).ifBlank {
                pickLocalized(meta.description).lineSequence().firstOrNull { it.isNotBlank() }?.take(140).orEmpty()
            }

            val iconRef = pickLocalizedFile(meta.icon)
            val iconUrl = iconRef?.name?.takeIf { it.isNotBlank() }?.let { joinRepoAssetUrl(baseUrl, it) }.orEmpty()
            val screenshots = meta.screenshots?.phone?.let { phoneMap ->
                val list = phoneMap["ar"] ?: phoneMap["en-US"] ?: phoneMap["en"] ?: phoneMap.values.firstOrNull().orEmpty()
                list.take(4).mapNotNull { ref ->
                    ref.name.takeIf { it.isNotBlank() }?.let { joinRepoAssetUrl(baseUrl, it) }
                        ?.takeIf { MoriSecurityPolicy.isSafeHttpsUrl(it) }
                }
            }.orEmpty()

            val signerHex = chosen.manifest.signer?.sha256?.firstOrNull().orEmpty()
                .ifBlank { meta.preferredSigner }
            val normalizedSigner = MoriSecurityPolicy.normalizeFingerprint(signerHex)
            val antiFeatures = mapAntiFeatures(chosen.antiFeatures.keys)

            // Collect alternate ABIs at the same versionCode if any
            val alts = pkg.versions.values
                .filter { it.manifest.versionCode == chosen.manifest.versionCode && it.file.name.isNotBlank() }
                .mapNotNull { v ->
                    val u = joinRepoAssetUrl(baseUrl, v.file.name)
                    if (!MoriSecurityPolicy.isSafeHttpsUrl(u)) null
                    else AlternateApkAsset(
                        name = v.file.name.substringAfterLast('/'),
                        downloadUrl = u,
                        sizeBytes = v.file.size,
                        sha256 = MoriSecurityPolicy.normalizeSha256Hex(v.file.sha256),
                    )
                }

            val entry = StoreAppEntry(
                id = pkgId,
                packageName = pkgId,
                developer = meta.authorName.ifBlank { repoName },
                trustTier = TrustTier.FDROID_REPO.name,
                nameAr = nameAr,
                nameEn = nameEn,
                taglineAr = summaryAr,
                taglineEn = summaryEn,
                category = mapFDroidCategory(meta.categories),
                iconUrl = iconUrl.takeIf { MoriSecurityPolicy.isSafeHttpsUrl(it) }.orEmpty(),
                screenshots = screenshots,
                repoUrl = meta.sourceCode.takeIf { MoriSecurityPolicy.isSafeHttpsUrl(it) }.orEmpty(),
                websiteUrl = meta.webSite.takeIf { MoriSecurityPolicy.isSafeHttpsUrl(it) }.orEmpty(),
                license = meta.license,
                minSdk = chosen.manifest.usesSdk?.minSdkVersion ?: 24,
                antiFeatures = antiFeatures,
                latestRelease = AppReleaseInfo(
                    versionName = chosen.manifest.versionName.ifBlank { chosen.manifest.versionCode.toString() },
                    versionCode = chosen.manifest.versionCode,
                    publishedAt = formatEpochIso(maxOf(chosen.added, meta.lastUpdated)),
                    changelogAr = chosen.whatsNew["ar"] ?: chosen.whatsNew["ar-SA"] ?: "",
                    changelogEn = pickLocalized(chosen.whatsNew),
                    apkUrl = apkUrl,
                    apkSizeBytes = chosen.file.size,
                    apkSha256 = MoriSecurityPolicy.normalizeSha256Hex(chosen.file.sha256),
                    signingCertSha256 = normalizedSigner,
                    alternateApks = if (alts.size > 1) alts else emptyList(),
                ),
            )
            entriesWithTime.add(maxOf(meta.lastUpdated, chosen.added) to entry)
        }

        // Keep the most recently updated packages first so huge repos (4,000+ apps) stay snappy.
        val sortedApps = entriesWithTime
            .sortedByDescending { it.first }
            .take(maxApps)
            .map { it.second }

        return ParsedFDroidRepo(
            name = repoName,
            baseAddress = baseUrl,
            apps = sortedApps,
        )
    }

    private fun selectBestVersion(
        versions: Collection<FDroidVersionV2Dto>,
        preferredSigner: String,
        supportedAbis: List<String>,
    ): FDroidVersionV2Dto? {
        val valid = versions.filter { it.file.name.endsWith(".apk", ignoreCase = true) }
        if (valid.isEmpty()) return null
        val normalizedPref = MoriSecurityPolicy.normalizeSha256Hex(preferredSigner)
        return valid.maxWithOrNull(
            compareBy<FDroidVersionV2Dto>(
                { v ->
                    val native = v.manifest.nativecode
                    when {
                        native.isEmpty() -> 2
                        native.any { it in supportedAbis } -> 3
                        else -> 0
                    }
                },
                { v ->
                    if (normalizedPref.isBlank()) 1
                    else if (v.manifest.signer?.sha256?.any { MoriSecurityPolicy.normalizeSha256Hex(it) == normalizedPref } == true) 2 else 0
                },
                { it.manifest.versionCode },
                { it.added },
            ),
        )
    }

    private fun joinRepoAssetUrl(baseUrl: String, relativePath: String): String {
        val cleanRel = relativePath.trim().removePrefix("/")
        return "$baseUrl/$cleanRel"
    }

    private fun pickLocalized(map: Map<String, String>): String =
        map["ar"] ?: map["ar-SA"] ?: map["en-US"] ?: map["en"] ?: map.values.firstOrNull { it.isNotBlank() }.orEmpty()

    private fun pickLocalizedFile(map: Map<String, FDroidFileRefDto>): FDroidFileRefDto? =
        map["ar"] ?: map["ar-SA"] ?: map["en-US"] ?: map["en"] ?: map.values.firstOrNull { it.name.isNotBlank() }

    private fun mapFDroidCategory(categories: List<String>): String {
        val joined = categories.joinToString(" ").lowercase(Locale.ROOT)
        return when {
            joined.contains("read") || joined.contains("science") || joined.contains("education") -> "knowledge"
            joined.contains("office") || joined.contains("writing") || joined.contains("time") || joined.contains("money") -> "productivity"
            joined.contains("phone") || joined.contains("sms") || joined.contains("chat") || joined.contains("messaging") -> "messaging"
            joined.contains("multimedia") || joined.contains("graphics") || joined.contains("music") -> "media"
            joined.contains("security") || joined.contains("privacy") -> "privacy"
            joined.contains("system") || joined.contains("development") || joined.contains("internet") || joined.contains("navigation") || joined.contains("connectivity") -> "tools"
            else -> "tools"
        }
    }

    private fun mapAntiFeatures(keys: Set<String>): List<String> = keys.mapNotNull { key ->
        when (key) {
            "Tracking" -> AntiFeature.TRACKING.name
            "Ads" -> AntiFeature.ADS.name
            "NonFreeNet" -> AntiFeature.NON_FREE_NET.name
            "NonFreeDep" -> AntiFeature.NON_FREE_DEP.name
            "NonFreeAssets" -> AntiFeature.PROPRIETARY_ASSETS.name
            else -> null
        }
    }

    private fun formatEpochIso(epochMs: Long): String {
        if (epochMs <= 0L) return ""
        return runCatching {
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }.format(Date(epochMs))
        }.getOrDefault("")
    }
}
