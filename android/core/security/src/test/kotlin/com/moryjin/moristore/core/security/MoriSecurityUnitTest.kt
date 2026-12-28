package com.moryjin.moristore.core.security

import com.moryjin.moristore.core.model.InstalledAppInfo
import com.moryjin.moristore.core.model.UpdateComparisonResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoriSecurityUnitTest {

    @Test
    fun enforcesStrictHttpsUrls() {
        assertTrue(MoriSecurityPolicy.isSafeHttpsUrl("https://moryjin.github.io/mori-store/registry/mori-repo.json"))
        assertTrue(MoriSecurityPolicy.isSafeHttpsUrl("https://github.com:443/Moryjin/Vaelith"))
        assertFalse(MoriSecurityPolicy.isSafeHttpsUrl("http://moryjin.github.io/mori-repo.json"))
        assertFalse(MoriSecurityPolicy.isSafeHttpsUrl("https://user:pass@github.com/Moryjin/Zill"))
        assertFalse(MoriSecurityPolicy.isSafeHttpsUrl("https://github.com:8443/Moryjin/Zill"))
        assertFalse(MoriSecurityPolicy.isSafeHttpsUrl("javascript:alert(1)"))
    }

    @Test
    fun parsesGitHubSlugsAndDeepLinksSafely() {
        assertEquals("Moryjin" to "Vaelith", MoriSecurityPolicy.parseGitHubRepoSlug("https://github.com/Moryjin/Vaelith"))
        assertEquals("Moryjin" to "Zill", MoriSecurityPolicy.parseGitHubRepoSlug("Moryjin/Zill"))
        assertNull(MoriSecurityPolicy.parseGitHubRepoSlug("https://gitlab.com/foo/bar"))

        assertEquals(
            "https://example.com/mori-repo.json",
            MoriSecurityPolicy.parseAddSourceDeepLink("moristore://add-source?url=https%3A%2F%2Fexample.com%2Fmori-repo.json"),
        )
        assertNull(MoriSecurityPolicy.parseAddSourceDeepLink("moristore://add-source?url=http%3A%2F%2Fevil.com%2Frepo.json"))
    }

    @Test
    fun verifiesSha256AndSigningContinuity() {
        val certA = "09:98:54:CA:88:D1:4E:4B:BD:14:5C:3C:C6:17:33:24:C7:CF:A4:31:CD:89:6A:DD:CA:04:18:85:08:ED:C8:2F"
        val certARaw = certA.replace(":", "").lowercase()
        val certB = "AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99:AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99"

        assertTrue(MoriSecurityPolicy.verifySha256Hex(certARaw, "sha256:$certARaw"))
        assertTrue(MoriSecurityPolicy.verifySigningContinuity(certA, certARaw))
        assertFalse(MoriSecurityPolicy.verifySigningContinuity(certA, certB))
        assertFalse(MoriSecurityPolicy.verifySigningContinuity(certA, ""))
        assertTrue(MoriSecurityPolicy.verifySigningContinuity(null, certA))
    }

    @Test
    fun comparesVersionCodesAndSemVerWithDowngradeGuard() {
        val installed = InstalledAppInfo("com.app.sakinah", "4.1.0", 40100L, "")
        assertEquals(UpdateComparisonResult.NOT_INSTALLED, MoriSecurityPolicy.compareVersions(null, 40100L, "4.1.0"))
        assertEquals(UpdateComparisonResult.UP_TO_DATE, MoriSecurityPolicy.compareVersions(installed, 40100L, "4.1.0"))
        assertEquals(UpdateComparisonResult.UPDATE_AVAILABLE, MoriSecurityPolicy.compareVersions(installed, 40200L, "4.2.0"))
        assertEquals(UpdateComparisonResult.DOWNGRADE_BLOCKED, MoriSecurityPolicy.compareVersions(installed, 40000L, "4.0.0"))

        val ghInstalled = InstalledAppInfo("org.example.app", "4.1.0-beta.1", 0L, "")
        assertEquals(UpdateComparisonResult.UPDATE_AVAILABLE, MoriSecurityPolicy.compareVersions(ghInstalled, 0L, "v4.1.0"))
        assertEquals(UpdateComparisonResult.UPDATE_AVAILABLE, MoriSecurityPolicy.compareVersions(InstalledAppInfo("x", "2.0.0", 0L, ""), 0L, "v10.0.0"))
        assertEquals(UpdateComparisonResult.DOWNGRADE_BLOCKED, MoriSecurityPolicy.compareVersions(InstalledAppInfo("x", "5.0.0", 0L, ""), 0L, "v4.9.9"))
    }
}
