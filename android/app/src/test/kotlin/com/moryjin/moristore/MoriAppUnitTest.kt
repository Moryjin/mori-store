package com.moryjin.moristore

import com.moryjin.moristore.core.model.AppReleaseInfo
import com.moryjin.moristore.core.model.ResolvedStoreApp
import com.moryjin.moristore.core.model.SourceKind
import com.moryjin.moristore.core.model.StoreAppEntry
import com.moryjin.moristore.core.model.TrustTier
import org.junit.Assert.assertEquals
import org.junit.Test

class MoriAppUnitTest {

    private fun sampleApp(sourceId: String, kind: SourceKind, tier: TrustTier, pkg: String, name: String) =
        ResolvedStoreApp(
            sourceId = sourceId,
            sourceName = sourceId,
            sourceKind = kind,
            trustTier = tier,
            entry = StoreAppEntry(
                id = name.lowercase(),
                packageName = pkg,
                developer = "Moryjin",
                trustTier = tier.name,
                nameAr = name,
                category = "knowledge",
                latestRelease = AppReleaseInfo(
                    versionName = "4.1.0",
                    versionCode = 40100L,
                    apkUrl = "https://github.com/Moryjin/sakinah-islamic-library/releases/download/v4.1.0/sakinah.apk",
                ),
            ),
        )

    @Test
    fun officialSourceAlwaysWinsOverExternalDuplicatePackage() {
        val external = sampleApp("ext1", SourceKind.MORI_REPO, TrustTier.EXTERNAL_REPO, "com.app.sakinah", "سَكينة خارجي")
        val official = sampleApp("moryjin-official", SourceKind.OFFICIAL, TrustTier.OFFICIAL_MORYJIN, "com.app.sakinah", "سَكينة")

        val prioritized = MoriStoreDomainLogic.prioritizeByPackage(listOf(external, official))
        assertEquals(1, prioritized.size)
        assertEquals(TrustTier.OFFICIAL_MORYJIN, prioritized.first().trustTier)
        assertEquals("moryjin-official", prioritized.first().sourceId)
    }

    @Test
    fun filterAppsMatchesSearchAndExternalCategory() {
        val official = sampleApp("moryjin-official", SourceKind.OFFICIAL, TrustTier.OFFICIAL_MORYJIN, "com.app.sakinah", "سَكينة")
        val github = sampleApp("gh1", SourceKind.GITHUB_REPO, TrustTier.GITHUB_DIRECT, "org.demo.tool", "أداة مفتوحة")

        assertEquals(2, MoriStoreDomainLogic.filterApps(listOf(official, github), "", "ALL").size)
        assertEquals(1, MoriStoreDomainLogic.filterApps(listOf(official, github), "", "EXTERNAL").size)
        assertEquals(1, MoriStoreDomainLogic.filterApps(listOf(official, github), "سَكينة", "ALL").size)
    }
}
