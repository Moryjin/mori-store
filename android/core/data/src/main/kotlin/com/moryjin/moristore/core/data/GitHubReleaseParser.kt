package com.moryjin.moristore.core.data

import com.moryjin.moristore.core.model.AlternateApkAsset
import com.moryjin.moristore.core.model.AntiFeature
import com.moryjin.moristore.core.model.AppReleaseInfo
import com.moryjin.moristore.core.model.StoreAppEntry
import com.moryjin.moristore.core.model.TrustTier
import com.moryjin.moristore.core.security.MoriSecurityPolicy
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Parses a GitHub Releases API JSON payload (`GET /repos/{owner}/{repo}/releases/latest`)
 * into a [StoreAppEntry], picking the best ABI-compatible APK and extracting SHA-256 checksums
 * from GitHub's native `asset.digest` field or a companion `SHA256SUMS.txt`.
 */
object GitHubReleaseParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val HTML_RE = Regex("<[^>]+>")
    private val SHA_LINE_RE = Regex("""^([0-9a-fA-F]{64})\s+\*?(.+)$""")

    data class ParsedGitHubRelease(
        val entry: StoreAppEntry,
        val checksumFileUrl: String?,
    )

    fun parseSha256SumsText(rawText: String): Map<String, String> {
        val result = mutableMapOf<String, String>()
        rawText.lines().forEach { line ->
            val m = SHA_LINE_RE.matchEntire(line.trim()) ?: return@forEach
            val hash = m.groupValues[1].lowercase()
            val fileName = m.groupValues[2].trim().substringAfterLast('/')
            if (fileName.isNotBlank()) result[fileName] = hash
        }
        return result
    }

    fun selectBestApkIndex(assetNames: List<String>, supportedAbis: List<String>): Int {
        if (assetNames.size <= 1) return 0
        val lower = assetNames.map { it.lowercase() }
        // 1) Prefer explicit universal APK
        lower.indexOfFirst { it.contains("universal") || it.contains("all-abi") }.takeIf { it >= 0 }?.let { return it }
        // 2) Match device's preferred ABIs in order
        for (abi in supportedAbis) {
            val token = abi.lowercase()
            lower.indexOfFirst { it.contains(token) }.takeIf { it >= 0 }?.let { return it }
        }
        // 3) Avoid obvious mismatched architectures (x86/x86_64/armeabi-v7a when arm64 is preferred)
        val nonArchSpecific = lower.indexOfFirst { name ->
            !name.contains("x86") && !name.contains("armeabi") && !name.contains("arm64")
        }
        return if (nonArchSpecific >= 0) nonArchSpecific else 0
    }

    fun parseLatestRelease(
        owner: String,
        repo: String,
        rawReleaseJson: String,
        knownPackageName: String = "",
        supportedAbis: List<String> = listOf("arm64-v8a", "armeabi-v7a"),
        shaSumsMap: Map<String, String> = emptyMap(),
    ): ParsedGitHubRelease {
        val root = json.parseToJsonElement(rawReleaseJson).jsonObject
        val tagName = root["tag_name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val versionName = tagName.removePrefix("v").removePrefix("V").ifBlank { "latest" }
        val publishedAt = root["published_at"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val rawBody = root["body"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val cleanChangelog = HTML_RE.replace(rawBody, " ")
            .lines()
            .map { it.trim(' ', '-', '#', '*', '>') }
            .firstOrNull { it.length >= 10 && !it.startsWith("|") && !it.startsWith("http") }
            ?.take(240)
            ?: "إصدار $versionName من GitHub"

        val assets = root["assets"]?.jsonArray.orEmpty().mapNotNull { it.jsonObject }
        val checksumAssetUrl = assets.firstOrNull { a ->
            val name = a["name"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase()
            name == "sha256sums.txt" || name == "checksums.txt" || name.endsWith(".sha256")
        }?.get("browser_download_url")?.jsonPrimitive?.contentOrNull?.takeIf { MoriSecurityPolicy.isSafeHttpsUrl(it) }

        val apkAssets = assets.mapNotNull { a ->
            val name = a["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val dlUrl = a["browser_download_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (!name.lowercase().endsWith(".apk") || !MoriSecurityPolicy.isSafeHttpsUrl(dlUrl)) return@mapNotNull null
            val size = a["size"]?.jsonPrimitive?.longOrNull ?: 0L
            val rawDigest = a["digest"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val normalizedDigest = MoriSecurityPolicy.normalizeSha256Hex(rawDigest)
                .takeIf { MoriSecurityPolicy.isValidSha256Hex(it) }
                ?: shaSumsMap[name].orEmpty()
            AlternateApkAsset(
                name = name,
                downloadUrl = dlUrl,
                sizeBytes = size,
                sha256 = normalizedDigest,
            )
        }
        require(apkAssets.isNotEmpty()) { "لم يُعثر على ملف APK داخل أحدث إصدار في $owner/$repo" }

        val bestIdx = selectBestApkIndex(apkAssets.map { it.name }, supportedAbis)
        val primary = apkAssets[bestIdx]
        val antiFeatures = if (primary.sha256.isBlank()) listOf(AntiFeature.NO_CHECKSUM.name) else emptyList()

        val entry = StoreAppEntry(
            id = "${owner.lowercase()}-${repo.lowercase()}",
            packageName = knownPackageName,
            developer = owner,
            trustTier = TrustTier.GITHUB_DIRECT.name,
            nameAr = repo,
            nameEn = repo,
            taglineAr = "مستودع GitHub مباشر ($owner/$repo)",
            taglineEn = "Direct GitHub Releases ($owner/$repo)",
            category = "tools",
            accentHex = "#38BDF8",
            iconUrl = "https://github.com/$owner.png?size=160",
            repoUrl = "https://github.com/$owner/$repo",
            websiteUrl = "https://github.com/$owner/$repo/releases",
            license = "Open Source",
            minSdk = 24,
            antiFeatures = antiFeatures,
            highlightsAr = listOf(
                "متابعة مباشرة لأحدث ملف APK من GitHub Releases",
                if (primary.sha256.isNotBlank()) "بصمة SHA-256 متوفرة للتحقق الآلي" else "تحذير: لا توجد بصمة SHA-256 منشورة في هذا الإصدار",
            ),
            latestRelease = AppReleaseInfo(
                versionName = versionName,
                versionCode = 0L,
                publishedAt = publishedAt,
                changelogAr = cleanChangelog,
                changelogEn = cleanChangelog,
                apkUrl = primary.downloadUrl,
                apkSizeBytes = primary.sizeBytes,
                apkSha256 = primary.sha256,
                alternateApks = apkAssets,
            ),
        )
        return ParsedGitHubRelease(entry = entry, checksumFileUrl = checksumAssetUrl)
    }
}
