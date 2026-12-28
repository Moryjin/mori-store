package com.moryjin.moristore.core.data

import com.moryjin.moristore.core.model.AlternateApkAsset
import com.moryjin.moristore.core.model.AntiFeature
import com.moryjin.moristore.core.model.AppReleaseInfo
import com.moryjin.moristore.core.model.StoreAppEntry
import com.moryjin.moristore.core.model.TrustTier
import com.moryjin.moristore.core.security.MoriSecurityPolicy
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.io.Reader
import java.io.StringReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class ParsedFDroidRepo(
    val name: String,
    val baseAddress: String,
    val apps: List<StoreAppEntry>,
)

data class StreamedFDroidSummary(
    val name: String,
    val baseAddress: String,
    val totalAppsParsed: Int,
)

/**
 * Zero-DOM streaming JSON pull-reader for massive F-Droid `index-v2.json` files (77–123+ MB).
 * Uses O(1) memory (< 3 MB RAM) by reading one package at a time and skipping unwanted bloat
 * (`usesPermission`, `usesFeature`, full descriptions, unused graphics) directly from the stream.
 */
internal class StreamingJsonReader(reader: Reader) {
    private val buf = CharArray(32 * 1024)
    private var pos = 0
    private var limit = 0
    private val input: Reader = reader

    private fun fill(): Boolean {
        pos = 0
        limit = input.read(buf, 0, buf.size)
        return limit > 0
    }

    private fun peekChar(): Int {
        if (pos >= limit && !fill()) return -1
        return buf[pos].code
    }

    private fun readChar(): Int {
        if (pos >= limit && !fill()) return -1
        return buf[pos++].code
    }

    private fun skipWhitespace(): Int {
        while (true) {
            val ch = peekChar()
            if (ch == -1) return -1
            if (ch == ' '.code || ch == '\n'.code || ch == '\r'.code || ch == '\t'.code || ch == 0xFEFF) {
                pos++
            } else {
                return ch
            }
        }
    }

    fun peekTokenChar(): Char? {
        val ch = skipWhitespace()
        return if (ch == -1) null else ch.toChar()
    }

    fun beginObject() {
        val ch = skipWhitespace()
        if (ch != '{'.code) throw IOException("Expected '{' but found '${if (ch == -1) "EOF" else ch.toChar()}'")
        pos++
    }

    fun hasNextInObject(): Boolean {
        var ch = skipWhitespace()
        if (ch == ','.code) {
            pos++
            ch = skipWhitespace()
        }
        return ch != '}'.code && ch != -1
    }

    fun endObject() {
        val ch = skipWhitespace()
        if (ch != '}'.code) throw IOException("Expected '}' but found '${if (ch == -1) "EOF" else ch.toChar()}'")
        pos++
    }

    fun beginArray() {
        val ch = skipWhitespace()
        if (ch != '['.code) throw IOException("Expected '[' but found '${if (ch == -1) "EOF" else ch.toChar()}'")
        pos++
    }

    fun hasNextInArray(): Boolean {
        var ch = skipWhitespace()
        if (ch == ','.code) {
            pos++
            ch = skipWhitespace()
        }
        return ch != ']'.code && ch != -1
    }

    fun endArray() {
        val ch = skipWhitespace()
        if (ch != ']'.code) throw IOException("Expected ']' but found '${if (ch == -1) "EOF" else ch.toChar()}'")
        pos++
    }

    fun nextName(): String {
        val name = nextString()
        val ch = skipWhitespace()
        if (ch != ':'.code) throw IOException("Expected ':' after property name '$name'")
        pos++
        return name
    }

    fun nextString(maxChars: Int = Int.MAX_VALUE): String {
        val first = skipWhitespace()
        if (first != '"'.code) {
            // Gracefully coerce non-string primitive if a repo has unexpected null/number
            val raw = readPrimitiveToken()
            return if (raw == "null") "" else raw.take(maxChars)
        }
        pos++
        val sb = StringBuilder(32)
        while (true) {
            val ch = readChar()
            if (ch == -1) throw IOException("Unterminated JSON string")
            if (ch == '"'.code) return sb.toString()
            if (ch == '\\'.code) {
                val esc = readChar()
                if (esc == -1) throw IOException("Unterminated JSON escape")
                val decoded = when (esc.toChar()) {
                    '"' -> '"'
                    '\\' -> '\\'
                    '/' -> '/'
                    'b' -> '\b'
                    'f' -> '\u000C'
                    'n' -> '\n'
                    'r' -> '\r'
                    't' -> '\t'
                    'u' -> {
                        var code = 0
                        for (i in 0 until 4) {
                            val h = readChar()
                            if (h == -1) throw IOException("Invalid unicode escape")
                            val d = Character.digit(h, 16)
                            if (d < 0) throw IOException("Invalid hex digit in unicode escape")
                            code = (code shl 4) or d
                        }
                        code.toChar()
                    }
                    else -> esc.toChar()
                }
                if (sb.length < maxChars) sb.append(decoded)
            } else {
                if (sb.length < maxChars) sb.append(ch.toChar())
            }
        }
    }

    fun nextLongOrZero(): Long {
        val tok = readPrimitiveToken()
        return tok.toLongOrNull() ?: tok.toDoubleOrNull()?.toLong() ?: 0L
    }

    fun nextIntOrDefault(defaultVal: Int): Int {
        val tok = readPrimitiveToken()
        return tok.toIntOrNull() ?: tok.toDoubleOrNull()?.toInt() ?: defaultVal
    }

    private fun readPrimitiveToken(): String {
        val first = skipWhitespace()
        if (first == '"'.code) return nextString()
        if (first == '{'.code || first == '['.code) {
            skipValue()
            return ""
        }
        val sb = StringBuilder(16)
        while (true) {
            val ch = peekChar()
            if (ch == -1) break
            val c = ch.toChar()
            if (c == ',' || c == '}' || c == ']' || c == ' ' || c == '\n' || c == '\r' || c == '\t') break
            pos++
            sb.append(c)
        }
        return sb.toString()
    }

    fun skipValue() {
        val ch = skipWhitespace()
        when (ch) {
            '{'.code -> {
                pos++
                var depth = 1
                while (depth > 0) {
                    val c = readChar()
                    if (c == -1) return
                    when (c) {
                        '"'.code -> skipRestOfString()
                        '{'.code -> depth++
                        '}'.code -> depth--
                    }
                }
            }
            '['.code -> {
                pos++
                var depth = 1
                while (depth > 0) {
                    val c = readChar()
                    if (c == -1) return
                    when (c) {
                        '"'.code -> skipRestOfString()
                        '['.code -> depth++
                        ']'.code -> depth--
                    }
                }
            }
            '"'.code -> {
                pos++
                skipRestOfString()
            }
            else -> readPrimitiveToken()
        }
    }

    private fun skipRestOfString() {
        while (true) {
            val c = readChar()
            if (c == -1 || c == '"'.code) return
            if (c == '\\'.code) readChar()
        }
    }
}

private data class StreamedVersion(
    val added: Long,
    val fileName: String,
    val sha256: String,
    val size: Long,
    val versionName: String,
    val versionCode: Long,
    val nativeCode: List<String>,
    val minSdk: Int,
    val signerSha256: String,
    val whatsNewAr: String,
    val whatsNewEn: String,
    val antiFeatures: Set<String>,
)

object FDroidRepoParser {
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

    fun resolveIndexV2Url(rawUrl: String): String {
        val clean = rawUrl.trim().substringBefore('?').removeSuffix("/")
        return when {
            clean.endsWith("/index-v2.json", ignoreCase = true) -> clean
            clean.endsWith("/index-v1.json", ignoreCase = true) -> clean.removeSuffix("/index-v1.json") + "/index-v2.json"
            clean.endsWith("/index-v1.jar", ignoreCase = true) -> clean.removeSuffix("/index-v1.jar") + "/index-v2.json"
            else -> "$clean/index-v2.json"
        }
    }

    /**
     * Progressively streams an F-Droid `index-v2.json` input stream with constant O(1) memory,
     * invoking [onBatch] as apps are parsed so UI renders apps within seconds even on slow mobile links.
     */
    suspend fun streamIndexV2(
        inputStream: InputStream,
        fallbackBaseUrl: String,
        supportedAbis: List<String> = listOf("arm64-v8a", "armeabi-v7a"),
        onRepoHeader: suspend (repoName: String, baseAddress: String) -> Unit = { _, _ -> },
        onBatch: suspend (batch: List<StoreAppEntry>, totalParsed: Int) -> Unit,
    ): StreamedFDroidSummary {
        val reader = StreamingJsonReader(BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8), 32 * 1024))
        return streamWithReader(reader, fallbackBaseUrl, supportedAbis, onRepoHeader, onBatch)
    }

    fun parseIndexV2String(
        rawJson: String,
        fallbackBaseUrl: String,
        supportedAbis: List<String> = listOf("arm64-v8a", "armeabi-v7a"),
    ): ParsedFDroidRepo {
        val collected = ArrayList<StoreAppEntry>()
        val reader = StreamingJsonReader(StringReader(rawJson.removePrefix("\uFEFF")))
        val summary = kotlinx.coroutines.runBlocking {
            streamWithReader(reader, fallbackBaseUrl, supportedAbis, { _, _ -> }) { batch, _ ->
                collected.addAll(batch)
            }
        }
        return ParsedFDroidRepo(
            name = summary.name,
            baseAddress = summary.baseAddress,
            apps = collected,
        )
    }

    private suspend fun streamWithReader(
        reader: StreamingJsonReader,
        fallbackBaseUrl: String,
        supportedAbis: List<String>,
        onRepoHeader: suspend (repoName: String, baseAddress: String) -> Unit,
        onBatch: suspend (batch: List<StoreAppEntry>, totalParsed: Int) -> Unit,
    ): StreamedFDroidSummary {
        val fallbackClean = fallbackBaseUrl.trim().substringBefore('?').removeSuffix("/index-v2.json").removeSuffix("/")
        var repoName = runCatching { java.net.URI(fallbackClean).host.orEmpty() }.getOrDefault("مستودع F-Droid")
        var baseUrl = fallbackClean
        var totalParsed = 0
        var firstFlushDone = false
        val batch = ArrayList<StoreAppEntry>(250)

        reader.beginObject()
        while (reader.hasNextInObject()) {
            when (reader.nextName()) {
                "repo" -> {
                    val (parsedName, parsedAddr) = readRepoMeta(reader)
                    if (parsedName.isNotBlank()) repoName = parsedName
                    if (parsedAddr.isNotBlank() && MoriSecurityPolicy.isSafeHttpsUrl(parsedAddr)) {
                        baseUrl = parsedAddr.removeSuffix("/")
                    }
                    onRepoHeader(repoName, baseUrl)
                }
                "packages" -> {
                    require(MoriSecurityPolicy.isSafeHttpsUrl(baseUrl)) { "عنوان مستودع F-Droid غير مشفّر بـ HTTPS." }
                    reader.beginObject()
                    while (reader.hasNextInObject()) {
                        val pkgId = reader.nextName()
                        val entry = runCatching {
                            readSinglePackage(reader, pkgId, baseUrl, repoName, supportedAbis)
                        }.getOrNull()
                        if (entry != null) {
                            batch.add(entry)
                            totalParsed++
                            val flushThreshold = if (!firstFlushDone) 40 else 250
                            if (batch.size >= flushThreshold) {
                                onBatch(ArrayList(batch), totalParsed)
                                batch.clear()
                                firstFlushDone = true
                            }
                        }
                    }
                    reader.endObject()
                }
                else -> reader.skipValue()
            }
        }
        reader.endObject()

        if (batch.isNotEmpty()) {
            onBatch(ArrayList(batch), totalParsed)
            batch.clear()
        }

        return StreamedFDroidSummary(
            name = repoName,
            baseAddress = baseUrl,
            totalAppsParsed = totalParsed,
        )
    }

    private fun readRepoMeta(reader: StreamingJsonReader): Pair<String, String> {
        var name = ""
        var address = ""
        if (reader.peekTokenChar() != '{') {
            reader.skipValue()
            return name to address
        }
        reader.beginObject()
        while (reader.hasNextInObject()) {
            when (reader.nextName()) {
                "name" -> name = readLocalizedString(reader).second
                "address" -> address = reader.nextString(512)
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        return name to address
    }

    private fun readSinglePackage(
        reader: StreamingJsonReader,
        pkgId: String,
        baseUrl: String,
        repoName: String,
        supportedAbis: List<String>,
    ): StoreAppEntry? {
        if (reader.peekTokenChar() != '{') {
            reader.skipValue()
            return null
        }
        var nameAr = ""
        var nameEn = ""
        var summaryAr = ""
        var summaryEn = ""
        var descFallback = ""
        val categories = ArrayList<String>(4)
        var license = ""
        var sourceCode = ""
        var webSite = ""
        var authorName = ""
        var lastUpdated = 0L
        var preferredSigner = ""
        var iconRel = ""
        val screenshotRels = ArrayList<String>(4)
        val versions = ArrayList<StreamedVersion>(4)

        reader.beginObject()
        while (reader.hasNextInObject()) {
            when (reader.nextName()) {
                "metadata" -> {
                    if (reader.peekTokenChar() != '{') {
                        reader.skipValue()
                    } else {
                        reader.beginObject()
                        while (reader.hasNextInObject()) {
                            when (reader.nextName()) {
                                "name" -> {
                                    val (ar, best) = readLocalizedString(reader, maxChars = 120)
                                    nameAr = ar
                                    nameEn = best
                                }
                                "summary" -> {
                                    val (ar, best) = readLocalizedString(reader, maxChars = 220)
                                    summaryAr = ar
                                    summaryEn = best
                                }
                                "description" -> {
                                    val (_, best) = readLocalizedString(reader, maxChars = 180)
                                    descFallback = best.lineSequence().firstOrNull { it.isNotBlank() }?.take(140).orEmpty()
                                }
                                "categories" -> readStringArray(reader, categories, maxItems = 6)
                                "license" -> license = reader.nextString(64)
                                "sourceCode" -> sourceCode = reader.nextString(512)
                                "webSite" -> webSite = reader.nextString(512)
                                "authorName" -> authorName = reader.nextString(120)
                                "lastUpdated" -> lastUpdated = reader.nextLongOrZero()
                                "preferredSigner" -> preferredSigner = reader.nextString(128)
                                "icon" -> iconRel = readLocalizedFileName(reader)
                                "screenshots" -> readPhoneScreenshots(reader, screenshotRels, maxCount = 4)
                                else -> reader.skipValue()
                            }
                        }
                        reader.endObject()
                    }
                }
                "versions" -> {
                    if (reader.peekTokenChar() != '{') {
                        reader.skipValue()
                    } else {
                        reader.beginObject()
                        while (reader.hasNextInObject()) {
                            reader.nextName() // version hash key
                            readVersionObject(reader)?.let { versions.add(it) }
                        }
                        reader.endObject()
                    }
                }
                else -> reader.skipValue()
            }
        }
        reader.endObject()

        if (pkgId.isBlank() || versions.isEmpty()) return null
        val chosen = selectBestVersion(versions, preferredSigner, supportedAbis) ?: return null
        val apkUrl = joinRepoAssetUrl(baseUrl, chosen.fileName)
        if (!MoriSecurityPolicy.isSafeHttpsUrl(apkUrl)) return null

        val iconUrl = iconRel.takeIf { it.isNotBlank() }?.let { joinRepoAssetUrl(baseUrl, it) }
            ?.takeIf { MoriSecurityPolicy.isSafeHttpsUrl(it) }.orEmpty()
        val screenshots = screenshotRels.mapNotNull { rel ->
            joinRepoAssetUrl(baseUrl, rel).takeIf { MoriSecurityPolicy.isSafeHttpsUrl(it) }
        }
        val signerHex = chosen.signerSha256.ifBlank { preferredSigner }
        val normalizedSigner = MoriSecurityPolicy.normalizeFingerprint(signerHex)

        val alts = versions
            .filter { it.versionCode == chosen.versionCode && it.fileName.isNotBlank() }
            .mapNotNull { v ->
                val u = joinRepoAssetUrl(baseUrl, v.fileName)
                if (!MoriSecurityPolicy.isSafeHttpsUrl(u)) null
                else AlternateApkAsset(
                    name = v.fileName.substringAfterLast('/'),
                    downloadUrl = u,
                    sizeBytes = v.size,
                    sha256 = MoriSecurityPolicy.normalizeSha256Hex(v.sha256),
                )
            }

        return StoreAppEntry(
            id = pkgId,
            packageName = pkgId,
            developer = authorName.ifBlank { repoName },
            trustTier = TrustTier.FDROID_REPO.name,
            nameAr = nameAr,
            nameEn = nameEn.ifBlank { pkgId.substringAfterLast('.') },
            taglineAr = summaryAr,
            taglineEn = summaryEn.ifBlank { descFallback },
            category = mapFDroidCategory(categories),
            iconUrl = iconUrl,
            screenshots = screenshots,
            repoUrl = sourceCode.takeIf { MoriSecurityPolicy.isSafeHttpsUrl(it) }.orEmpty(),
            websiteUrl = webSite.takeIf { MoriSecurityPolicy.isSafeHttpsUrl(it) }.orEmpty(),
            license = license,
            minSdk = chosen.minSdk,
            antiFeatures = mapAntiFeatures(chosen.antiFeatures),
            latestRelease = AppReleaseInfo(
                versionName = chosen.versionName.ifBlank { chosen.versionCode.toString() },
                versionCode = chosen.versionCode,
                publishedAt = formatEpochIso(maxOf(chosen.added, lastUpdated)),
                changelogAr = chosen.whatsNewAr,
                changelogEn = chosen.whatsNewEn,
                apkUrl = apkUrl,
                apkSizeBytes = chosen.size,
                apkSha256 = MoriSecurityPolicy.normalizeSha256Hex(chosen.sha256),
                signingCertSha256 = normalizedSigner,
                alternateApks = if (alts.size > 1) alts else emptyList(),
            ),
        )
    }

    private fun readVersionObject(reader: StreamingJsonReader): StreamedVersion? {
        if (reader.peekTokenChar() != '{') {
            reader.skipValue()
            return null
        }
        var added = 0L
        var fileName = ""
        var sha256 = ""
        var size = 0L
        var versionName = ""
        var versionCode = 0L
        val nativeCode = ArrayList<String>(4)
        var minSdk = 24
        var signerSha256 = ""
        var whatsNewAr = ""
        var whatsNewEn = ""
        val antiFeatures = LinkedHashSet<String>()

        reader.beginObject()
        while (reader.hasNextInObject()) {
            when (reader.nextName()) {
                "added" -> added = reader.nextLongOrZero()
                "file" -> {
                    if (reader.peekTokenChar() != '{') {
                        reader.skipValue()
                    } else {
                        reader.beginObject()
                        while (reader.hasNextInObject()) {
                            when (reader.nextName()) {
                                "name" -> fileName = reader.nextString(512)
                                "sha256" -> sha256 = reader.nextString(128)
                                "size" -> size = reader.nextLongOrZero()
                                else -> reader.skipValue()
                            }
                        }
                        reader.endObject()
                    }
                }
                "manifest" -> {
                    if (reader.peekTokenChar() != '{') {
                        reader.skipValue()
                    } else {
                        reader.beginObject()
                        while (reader.hasNextInObject()) {
                            when (reader.nextName()) {
                                "versionName" -> versionName = reader.nextString(64)
                                "versionCode" -> versionCode = reader.nextLongOrZero()
                                "nativecode" -> readStringArray(reader, nativeCode, maxItems = 8)
                                "usesSdk" -> {
                                    if (reader.peekTokenChar() != '{') {
                                        reader.skipValue()
                                    } else {
                                        reader.beginObject()
                                        while (reader.hasNextInObject()) {
                                            when (reader.nextName()) {
                                                "minSdkVersion" -> minSdk = reader.nextIntOrDefault(24)
                                                else -> reader.skipValue()
                                            }
                                        }
                                        reader.endObject()
                                    }
                                }
                                "signer" -> {
                                    if (reader.peekTokenChar() != '{') {
                                        reader.skipValue()
                                    } else {
                                        reader.beginObject()
                                        while (reader.hasNextInObject()) {
                                            when (reader.nextName()) {
                                                "sha256" -> {
                                                    val signers = ArrayList<String>(2)
                                                    readStringArray(reader, signers, maxItems = 2)
                                                    if (signers.isNotEmpty()) signerSha256 = signers.first()
                                                }
                                                else -> reader.skipValue()
                                            }
                                        }
                                        reader.endObject()
                                    }
                                }
                                else -> reader.skipValue()
                            }
                        }
                        reader.endObject()
                    }
                }
                "whatsNew" -> {
                    val (ar, best) = readLocalizedString(reader, maxChars = 400)
                    whatsNewAr = ar
                    whatsNewEn = best
                }
                "antiFeatures" -> {
                    if (reader.peekTokenChar() != '{') {
                        reader.skipValue()
                    } else {
                        reader.beginObject()
                        while (reader.hasNextInObject()) {
                            antiFeatures.add(reader.nextName())
                            reader.skipValue()
                        }
                        reader.endObject()
                    }
                }
                else -> reader.skipValue()
            }
        }
        reader.endObject()

        if (!fileName.endsWith(".apk", ignoreCase = true)) return null
        return StreamedVersion(
            added = added,
            fileName = fileName,
            sha256 = sha256,
            size = size,
            versionName = versionName,
            versionCode = versionCode,
            nativeCode = nativeCode,
            minSdk = minSdk,
            signerSha256 = signerSha256,
            whatsNewAr = whatsNewAr,
            whatsNewEn = whatsNewEn,
            antiFeatures = antiFeatures,
        )
    }

    /** Returns Pair(arabicValue, bestFallbackValue). */
    private fun readLocalizedString(reader: StreamingJsonReader, maxChars: Int = 300): Pair<String, String> {
        if (reader.peekTokenChar() != '{') {
            val s = reader.nextString(maxChars)
            return "" to s
        }
        var ar = ""
        var enUs = ""
        var en = ""
        var first = ""
        reader.beginObject()
        while (reader.hasNextInObject()) {
            val lang = reader.nextName()
            val value = if (lang == "ar" || lang == "ar-SA" || lang == "en-US" || lang == "en" || first.isEmpty()) {
                reader.nextString(maxChars)
            } else {
                reader.skipValue()
                ""
            }
            if (value.isNotBlank()) {
                when (lang) {
                    "ar" -> ar = value
                    "ar-SA" -> if (ar.isEmpty()) ar = value
                    "en-US" -> enUs = value
                    "en" -> en = value
                }
                if (first.isEmpty()) first = value
            }
        }
        reader.endObject()
        val best = ar.ifBlank { enUs.ifBlank { en.ifBlank { first } } }
        return ar to best
    }

    private fun readLocalizedFileName(reader: StreamingJsonReader): String {
        if (reader.peekTokenChar() != '{') {
            reader.skipValue()
            return ""
        }
        var ar = ""
        var enUs = ""
        var en = ""
        var first = ""
        reader.beginObject()
        while (reader.hasNextInObject()) {
            val lang = reader.nextName()
            val want = lang == "ar" || lang == "ar-SA" || lang == "en-US" || lang == "en" || first.isEmpty()
            val fileName = if (want) readFileRefName(reader) else {
                reader.skipValue()
                ""
            }
            if (fileName.isNotBlank()) {
                when (lang) {
                    "ar" -> ar = fileName
                    "ar-SA" -> if (ar.isEmpty()) ar = fileName
                    "en-US" -> enUs = fileName
                    "en" -> en = fileName
                }
                if (first.isEmpty()) first = fileName
            }
        }
        reader.endObject()
        return ar.ifBlank { enUs.ifBlank { en.ifBlank { first } } }
    }

    private fun readFileRefName(reader: StreamingJsonReader): String {
        if (reader.peekTokenChar() != '{') {
            reader.skipValue()
            return ""
        }
        var name = ""
        reader.beginObject()
        while (reader.hasNextInObject()) {
            when (reader.nextName()) {
                "name" -> name = reader.nextString(512)
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        return name
    }

    private fun readPhoneScreenshots(reader: StreamingJsonReader, out: MutableList<String>, maxCount: Int) {
        if (reader.peekTokenChar() != '{') {
            reader.skipValue()
            return
        }
        reader.beginObject()
        while (reader.hasNextInObject()) {
            when (reader.nextName()) {
                "phone" -> {
                    if (reader.peekTokenChar() != '{') {
                        reader.skipValue()
                    } else {
                        var captured = false
                        reader.beginObject()
                        while (reader.hasNextInObject()) {
                            val lang = reader.nextName()
                            if (!captured && (lang == "ar" || lang == "en-US" || lang == "en" || out.isEmpty())) {
                                if (reader.peekTokenChar() != '[') {
                                    reader.skipValue()
                                } else {
                                    val temp = ArrayList<String>(maxCount)
                                    reader.beginArray()
                                    while (reader.hasNextInArray()) {
                                        if (temp.size < maxCount) {
                                            val f = readFileRefName(reader)
                                            if (f.isNotBlank()) temp.add(f)
                                        } else {
                                            reader.skipValue()
                                        }
                                    }
                                    reader.endArray()
                                    if (temp.isNotEmpty()) {
                                        out.clear()
                                        out.addAll(temp)
                                        if (lang == "ar" || lang == "en-US") captured = true
                                    }
                                }
                            } else {
                                reader.skipValue()
                            }
                        }
                        reader.endObject()
                    }
                }
                else -> reader.skipValue()
            }
        }
        reader.endObject()
    }

    private fun readStringArray(reader: StreamingJsonReader, out: MutableList<String>, maxItems: Int) {
        if (reader.peekTokenChar() != '[') {
            reader.skipValue()
            return
        }
        reader.beginArray()
        while (reader.hasNextInArray()) {
            if (out.size < maxItems) {
                val s = reader.nextString(128)
                if (s.isNotBlank()) out.add(s)
            } else {
                reader.skipValue()
            }
        }
        reader.endArray()
    }

    private fun selectBestVersion(
        versions: Collection<StreamedVersion>,
        preferredSigner: String,
        supportedAbis: List<String>,
    ): StreamedVersion? {
        if (versions.isEmpty()) return null
        val normalizedPref = MoriSecurityPolicy.normalizeSha256Hex(preferredSigner)
        return versions.maxWithOrNull(
            compareBy<StreamedVersion>(
                { v ->
                    when {
                        v.nativeCode.isEmpty() -> 2
                        v.nativeCode.any { it in supportedAbis } -> 3
                        else -> 0
                    }
                },
                { v ->
                    if (normalizedPref.isBlank()) 1
                    else if (MoriSecurityPolicy.normalizeSha256Hex(v.signerSha256) == normalizedPref) 2 else 0
                },
                { it.versionCode },
                { it.added },
            ),
        )
    }

    private fun joinRepoAssetUrl(baseUrl: String, relativePath: String): String =
        "$baseUrl/${relativePath.trim().removePrefix("/")}"

    private fun mapFDroidCategory(categories: List<String>): String {
        val joined = categories.joinToString(" ").lowercase(Locale.ROOT)
        return when {
            joined.contains("read") || joined.contains("science") || joined.contains("education") -> "knowledge"
            joined.contains("office") || joined.contains("writing") || joined.contains("time") || joined.contains("money") -> "productivity"
            joined.contains("phone") || joined.contains("sms") || joined.contains("chat") || joined.contains("messaging") -> "messaging"
            joined.contains("multimedia") || joined.contains("graphics") || joined.contains("music") -> "media"
            joined.contains("security") || joined.contains("privacy") -> "privacy"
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
