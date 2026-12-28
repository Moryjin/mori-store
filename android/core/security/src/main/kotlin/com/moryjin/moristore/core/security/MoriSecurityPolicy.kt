package com.moryjin.moristore.core.security

import com.moryjin.moristore.core.model.InstalledAppInfo
import com.moryjin.moristore.core.model.UpdateComparisonResult
import java.io.File
import java.net.URI
import java.security.MessageDigest
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Mori Store Core Security Policy:
 * - Strict HTTPS-only URLs (rejects http://, embedded userinfo, non-443 ports)
 * - GitHub repository slug parsing
 * - SHA-256 checksum & signing certificate continuity verification
 * - Version comparison with hard downgrade guard
 * - WCAG 2.1 AA contrast calculation
 */
object MoriSecurityPolicy {
    private val SHA256_HEX_RE = Regex("^[0-9a-fA-F]{64}$")
    private val GITHUB_SLUG_RE = Regex("^([A-Za-z0-9_.-]{1,64})/([A-Za-z0-9_.-]{1,100})$")
    private val GITHUB_URL_RE = Regex("^https://github\\.com/([A-Za-z0-9_.-]{1,64})/([A-Za-z0-9_.-]{1,100})(?:\\.git)?(?:/.*)?$", RegexOption.IGNORE_CASE)

    fun isSafeHttpsUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true)) return false
        return runCatching {
            val uri = URI(trimmed)
            val host = uri.host?.lowercase() ?: return false
            if (uri.userInfo != null) return false
            if (uri.port != -1 && uri.port != 443) return false
            uri.scheme.equals("https", ignoreCase = true) && host.contains('.') && !host.startsWith(".")
        }.getOrDefault(false)
    }

    /**
     * Parses `https://github.com/owner/repo` or `owner/repo` into `Pair(owner, repo)`.
     */
    fun parseGitHubRepoSlug(rawInput: String): Pair<String, String>? {
        val trimmed = rawInput.trim().removeSuffix("/")
        GITHUB_URL_RE.matchEntire(trimmed)?.let { m ->
            return m.groupValues[1] to m.groupValues[2].removeSuffix(".git")
        }
        GITHUB_SLUG_RE.matchEntire(trimmed)?.let { m ->
            return m.groupValues[1] to m.groupValues[2].removeSuffix(".git")
        }
        return null
    }

    /**
     * Parses `moristore://add-source?url=https%3A%2F%2F...` and validates the target URL.
     */
    fun parseAddSourceDeepLink(rawUri: String?): String? {
        val trimmed = rawUri?.trim().orEmpty()
        if (!trimmed.startsWith("moristore://add-source", ignoreCase = true)) return null
        val query = trimmed.substringAfter('?', "")
        if (query.isBlank()) return null
        val urlParam = query.split('&')
            .mapNotNull { part ->
                val idx = part.indexOf('=')
                if (idx <= 0) null else part.substring(0, idx) to part.substring(idx + 1)
            }
            .firstOrNull { it.first.equals("url", ignoreCase = true) }
            ?.second
            ?: return null
        val decoded = runCatching { java.net.URLDecoder.decode(urlParam, "UTF-8") }.getOrNull()?.trim().orEmpty()
        return decoded.takeIf { isSafeHttpsUrl(it) || parseGitHubRepoSlug(it) != null }
    }

    fun normalizeSha256Hex(raw: String): String =
        raw.trim().removePrefix("sha256:").removePrefix("SHA256:").replace(":", "").lowercase()

    fun isValidSha256Hex(raw: String): Boolean = SHA256_HEX_RE.matches(normalizeSha256Hex(raw))

    fun normalizeFingerprint(raw: String): String {
        val clean = normalizeSha256Hex(raw).uppercase()
        if (clean.length != 64) return ""
        return clean.chunked(2).joinToString(":")
    }

    fun computeFileSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered(128 * 1024).use { input ->
            val buf = ByteArray(128 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun verifySha256Hex(actualHex: String, expectedHex: String): Boolean {
        val a = normalizeSha256Hex(actualHex)
        val e = normalizeSha256Hex(expectedHex)
        return SHA256_HEX_RE.matches(a) && a == e
    }

    /**
     * Verifies signing certificate continuity before updating an already-installed app.
     * Returns true when certs match (case/colon-insensitive) or when app is not yet installed.
     */
    fun verifySigningContinuity(installedCertSha256: String?, candidateCertSha256: String?): Boolean {
        val inst = normalizeFingerprint(installedCertSha256.orEmpty())
        if (inst.isEmpty()) return true
        val cand = normalizeFingerprint(candidateCertSha256.orEmpty())
        if (cand.isEmpty()) return false
        return inst == cand
    }

    /**
     * Compares installed app version vs candidate release version with hard downgrade guard.
     * Uses `versionCode` when both are > 0, otherwise falls back to SemVer comparison.
     */
    fun compareVersions(
        installed: InstalledAppInfo?,
        candidateVersionCode: Long,
        candidateVersionName: String,
    ): UpdateComparisonResult {
        if (installed == null) return UpdateComparisonResult.NOT_INSTALLED
        if (installed.versionCode > 0L && candidateVersionCode > 0L) {
            return when {
                candidateVersionCode > installed.versionCode -> UpdateComparisonResult.UPDATE_AVAILABLE
                candidateVersionCode == installed.versionCode -> UpdateComparisonResult.UP_TO_DATE
                else -> UpdateComparisonResult.DOWNGRADE_BLOCKED
            }
        }
        val cmp = compareSemVer(candidateVersionName, installed.versionName)
        return when {
            cmp > 0 -> UpdateComparisonResult.UPDATE_AVAILABLE
            cmp == 0 -> UpdateComparisonResult.UP_TO_DATE
            else -> UpdateComparisonResult.DOWNGRADE_BLOCKED
        }
    }

    fun compareSemVer(aRaw: String, bRaw: String): Int {
        fun parse(v: String): Pair<List<Int>, Boolean> {
            val clean = v.trim().removePrefix("v").removePrefix("V")
            val hasPreRelease = clean.contains('-')
            val core = clean.substringBefore('-').substringBefore('+')
            val nums = core.split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
            return nums to hasPreRelease
        }
        val (aNums, aPre) = parse(aRaw)
        val (bNums, bPre) = parse(bRaw)
        val len = max(aNums.size, bNums.size)
        for (i in 0 until len) {
            val av = aNums.getOrElse(i) { 0 }
            val bv = bNums.getOrElse(i) { 0 }
            if (av != bv) return av.compareTo(bv)
        }
        return when {
            aPre && !bPre -> -1
            !aPre && bPre -> 1
            else -> 0
        }
    }

    fun contrastRatio(fgArgb: Long, bgArgb: Long): Double {
        val l1 = relativeLuminance(fgArgb)
        val l2 = relativeLuminance(bgArgb)
        return (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05)
    }

    private fun relativeLuminance(color: Long): Double {
        val r = linearize(((color shr 16) and 0xFF) / 255.0)
        val g = linearize(((color shr 8) and 0xFF) / 255.0)
        val b = linearize((color and 0xFF) / 255.0)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    private fun linearize(channel: Double): Double =
        if (channel <= 0.03928) channel / 12.92 else ((channel + 0.055) / 1.055).pow(2.4)
}
