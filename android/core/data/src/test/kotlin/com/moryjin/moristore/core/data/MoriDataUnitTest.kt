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

        val dlClient = MoriTrustedHttp.newDownloadClient()
        assertFalse(dlClient.followSslRedirects)
        assertTrue(dlClient.networkInterceptors.isNotEmpty())
        assertEquals(8, dlClient.dispatcher.maxRequestsPerHost)
        assertEquals(listOf(okhttp3.Protocol.HTTP_1_1), dlClient.protocols)
    }

    @Test
    fun segmentedDownloadPlannerSplitsRangesContiguouslyAndParsesContentRange() {
        assertEquals(5157628L, SegmentedDownloadPlanner.parseTotalLengthFromContentRange("bytes 0-0/5157628"))
        assertEquals(null, SegmentedDownloadPlanner.parseTotalLengthFromContentRange("bytes 0-0/*"))
        assertEquals(1, SegmentedDownloadPlanner.chooseSegmentCount(1_500_000L))
        assertEquals(4, SegmentedDownloadPlanner.chooseSegmentCount(5_157_628L))
        assertEquals(6, SegmentedDownloadPlanner.chooseSegmentCount(34_051_029L))

        val total = 5_157_628L
        val segments = SegmentedDownloadPlanner.buildSegments(total, 4)
        assertEquals(4, segments.size)
        assertEquals(0L, segments.first().start)
        assertEquals(total - 1L, segments.last().end)
        assertEquals(total, segments.sumOf { it.length })
        for (i in 1 until segments.size) {
            assertEquals(segments[i - 1].end + 1L, segments[i].start)
        }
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

    @Test
    fun fdroidIndexV2ParserExtractsAppsIconsChecksumsAndSigner() {
        assertTrue(FDroidRepoParser.looksLikeFDroidUrl("https://apt.izzysoft.de/fdroid/repo"))
        assertTrue(FDroidRepoParser.looksLikeFDroidUrl("https://f-droid.org/repo"))
        assertTrue(FDroidRepoParser.looksLikeFDroidUrl("https://f-droid.org/archive"))
        assertEquals(
            "https://apt.izzysoft.de/fdroid/repo/index-v2.json",
            FDroidRepoParser.resolveIndexV2Url("https://apt.izzysoft.de/fdroid/repo/"),
        )

        val sampleV2 = """
            {
              "repo": {
                "name": {"en-US": "IzzyOnDroid F-Droid Repo"},
                "address": "https://apt.izzysoft.de/fdroid/repo"
              },
              "packages": {
                "org.demo.reader": {
                  "metadata": {
                    "name": {"en-US": "Demo Reader", "ar": "قارئ تجريبي"},
                    "summary": {"en-US": "Fast offline reader"},
                    "categories": ["Reading"],
                    "license": "GPL-3.0-only",
                    "authorName": "DemoDev",
                    "lastUpdated": 1735000000000,
                    "icon": {"en-US": {"name": "/org.demo.reader/en-US/icon.png"}}
                  },
                  "versions": {
                    "hash1": {
                      "added": 1735000000000,
                      "file": {
                        "name": "/org.demo.reader_42.apk",
                        "sha256": "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb",
                        "size": 6500000
                      },
                      "manifest": {
                        "versionName": "4.2.0",
                        "versionCode": 42,
                        "nativecode": ["arm64-v8a"],
                        "usesSdk": {"minSdkVersion": 24},
                        "signer": {"sha256": ["cccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccc"]}
                      }
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val parsed = FDroidRepoParser.parseIndexV2String(sampleV2, "https://apt.izzysoft.de/fdroid/repo")
        assertEquals("IzzyOnDroid F-Droid Repo", parsed.name)
        assertEquals(1, parsed.apps.size)
        val app = parsed.apps.first()
        assertEquals("org.demo.reader", app.packageName)
        assertEquals("قارئ تجريبي", app.displayNameAr())
        assertEquals("knowledge", app.category)
        assertEquals("https://apt.izzysoft.de/fdroid/repo/org.demo.reader_42.apk", app.latestRelease.apkUrl)
        assertEquals("https://apt.izzysoft.de/fdroid/repo/org.demo.reader/en-US/icon.png", app.iconUrl)
        assertEquals("b".repeat(64), app.latestRelease.apkSha256)
        assertEquals(42L, app.latestRelease.versionCode)
    }

    @Test
    fun fdroidStreamingParserHandlesNullsUnknownBlobsAndBatchesIncrementally() = kotlinx.coroutines.runBlocking {
        val messyV2 = """
            {
              "repo": {
                "name": {"en-US": "F-Droid", "ar": "إف-درويد"},
                "address": "https://f-droid.org/repo",
                "mirrors": [{"url": "https://mirror.example.com"}],
                "timestamp": 1735000000000
              },
              "packages": {
                "com.example.one": {
                  "metadata": {
                    "name": {"en-US": "Alpha \"Quoted\" App", "ar": "\u0623\u0644\u0641\u0627"},
                    "summary": {"en-US": "First app"},
                    "license": null,
                    "authorName": "DevOne",
                    "categories": ["System"],
                    "extraNested": {"a": [1, 2, {"b": "escaped \\\"quote\\\""}]}
                  },
                  "versions": {
                    "v1": {
                      "added": 1735000000000,
                      "file": {"name": "/alpha_10.apk", "sha256": "${"d".repeat(64)}", "size": 3145728},
                      "manifest": {
                        "versionName": "1.0",
                        "versionCode": 10,
                        "usesPermission": [{"name": "android.permission.INTERNET"}],
                        "signer": {"sha256": ["${"e".repeat(64)}"]}
                      },
                      "antiFeatures": {"Tracking": {"en-US": "Tracks usage"}}
                    }
                  }
                }
              }
            }
        """.trimIndent()

        var seenHeader = ""
        val batches = mutableListOf<Int>()
        val summary = FDroidRepoParser.streamIndexV2(
            inputStream = messyV2.byteInputStream(Charsets.UTF_8),
            fallbackBaseUrl = "https://f-droid.org/repo",
            onRepoHeader = { name, _ -> seenHeader = name },
            onBatch = { batch, _ -> batches.add(batch.size) },
        )
        assertEquals("إف-درويد", seenHeader)
        assertEquals(1, summary.totalAppsParsed)
        assertEquals(listOf(1), batches)
    }

    @Test
    fun friendlySyncErrorHidesRawHtmlAndDnsExceptions() {
        val htmlErr = MoriStoreRepository.formatFriendlySyncError(IllegalStateException("Unexpected JSON token ... <!DOCTYPE HTML"))
        assertFalse(htmlErr.contains("DOCTYPE"))
        val dnsErr = MoriStoreRepository.formatFriendlySyncError(java.net.UnknownHostException("githubusercontent.com"))
        assertFalse(dnsErr.contains("UnknownHostException"))
    }
}
