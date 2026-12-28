package com.moryjin.moristore.core.data

import com.moryjin.moristore.core.model.AntiFeature
import com.moryjin.moristore.core.model.MoriRepoDocument
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MoriDataUnitTest {
    private val testJson = Json { ignoreUnknownKeys = true }

    @Test
    fun trustedHttpClientDisablesSslRedirectsAndHasNetworkInterceptor() {
        val client = MoriTrustedHttp.newClient()
        assertFalse(client.followSslRedirects)
        assertTrue(client.networkInterceptors.isNotEmpty())
    }

    @Test
    fun gitHubReleaseParserPicksMatchingAbiAndExtractsDigest() {
        val sampleRelease = """
            {
              "tag_name": "v2.4.0",
              "published_at": "2026-12-20T10:00:00Z",
              "body": "## What's New\nFaster startup and lower RAM usage.",
              "assets": [
                {
                  "name": "app-x86_64.apk",
                  "size": 9000000,
                  "browser_download_url": "https://github.com/org/demo/releases/download/v2.4.0/app-x86_64.apk"
                },
                {
                  "name": "app-arm64-v8a.apk",
                  "size": 10000000,
                  "digest": "sha256:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
                  "browser_download_url": "https://github.com/org/demo/releases/download/v2.4.0/app-arm64-v8a.apk"
                }
              ]
            }
        """.trimIndent()

        val parsed = GitHubReleaseParser.parseLatestRelease(
            owner = "org",
            repo = "demo",
            rawReleaseJson = sampleRelease,
            supportedAbis = listOf("arm64-v8a", "armeabi-v7a"),
        )
        assertEquals("2.4.0", parsed.entry.latestRelease.versionName)
        assertTrue(parsed.entry.latestRelease.apkUrl.endsWith("app-arm64-v8a.apk"))
        assertEquals(
            "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
            parsed.entry.latestRelease.apkSha256,
        )
        assertTrue(parsed.entry.antiFeatures.isEmpty())
        assertEquals(2, parsed.entry.latestRelease.alternateApks.size)
    }

    @Test
    fun gitHubReleaseParserFlagsMissingChecksumAndParsesSha256Sums() {
        val sums = GitHubReleaseParser.parseSha256SumsText(
            "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa  demo-universal.apk\n",
        )
        assertEquals("a".repeat(64), sums["demo-universal.apk"])

        val noChecksumJson = """
            {
              "tag_name": "v1.0.0",
              "assets": [
                {
                  "name": "demo-universal.apk",
                  "size": 5000000,
                  "browser_download_url": "https://github.com/org/demo/releases/download/v1.0.0/demo-universal.apk"
                }
              ]
            }
        """.trimIndent()

        val withoutSums = GitHubReleaseParser.parseLatestRelease("org", "demo", noChecksumJson)
        assertTrue(AntiFeature.NO_CHECKSUM.name in withoutSums.entry.antiFeatures)

        val withSums = GitHubReleaseParser.parseLatestRelease("org", "demo", noChecksumJson, shaSumsMap = sums)
        assertTrue(withSums.entry.antiFeatures.isEmpty())
        assertEquals("a".repeat(64), withSums.entry.latestRelease.apkSha256)
    }

    @Test
    fun englishOnlyExternalMoriRepoFallsBackCleanly() {
        val raw = """
            {
              "schemaVersion": 1,
              "repoId": "community-en",
              "nameEn": "Community Repo",
              "apps": [
                {
                  "id": "notes",
                  "packageName": "org.example.notes",
                  "developer": "OpenDev",
                  "nameEn": "Simple Notes",
                  "taglineEn": "Lightweight offline notes",
                  "latestRelease": {
                    "versionName": "1.2.0",
                    "versionCode": 12,
                    "apkUrl": "https://example.com/notes-1.2.0.apk",
                    "apkSizeBytes": 2048000
                  }
                }
              ]
            }
        """.trimIndent()
        val doc = testJson.decodeFromString<MoriRepoDocument>(raw)
        assertEquals("Community Repo", doc.displayNameAr())
        assertEquals("Simple Notes", doc.apps.first().displayNameAr())
        assertEquals("Lightweight offline notes", doc.apps.first().displayTaglineAr())
    }
}
