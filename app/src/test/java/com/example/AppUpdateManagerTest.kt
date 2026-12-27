package com.example

import com.example.update.AppUpdateManager
import com.example.update.UpdateSeverity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
class AppUpdateManagerTest {

    private val repo = "owner/all-in-one-remote"

    @Test
    fun validAndInvalidRepoSlugs() {
        assertTrue(AppUpdateManager.isValidRepoSlug("owner/all-in-one-remote"))
        assertTrue(AppUpdateManager.isValidRepoSlug("my_org/repo.v2"))
        assertFalse(AppUpdateManager.isValidRepoSlug(""))
        assertFalse(AppUpdateManager.isValidRepoSlug("https://github.com/owner/repo"))
        assertFalse(AppUpdateManager.isValidRepoSlug("owner/../other"))
        assertFalse(AppUpdateManager.isValidRepoSlug("onlyone"))
        assertFalse(AppUpdateManager.isValidRepoSlug("owner/repo with space"))
    }

    @Test
    fun trustedGitHubAssetUrlBlocksSpoofingAndHttp() {
        assertTrue(
            AppUpdateManager.isTrustedGitHubAssetUrl(
                "https://github.com/owner/all-in-one-remote/releases/download/v1.1.0/app-release.apk",
                repo
            )
        )
        assertFalse(
            AppUpdateManager.isTrustedGitHubAssetUrl(
                "http://github.com/owner/all-in-one-remote/releases/download/v1.1.0/app-release.apk",
                repo
            )
        )
        assertFalse(
            AppUpdateManager.isTrustedGitHubAssetUrl(
                "https://evil-github.com/owner/all-in-one-remote/releases/download/v1.1.0/app-release.apk",
                repo
            )
        )
        assertFalse(
            AppUpdateManager.isTrustedGitHubAssetUrl(
                "https://github.com/attacker/other/releases/download/v1.1.0/app-release.apk",
                repo
            )
        )
        assertFalse(
            AppUpdateManager.isTrustedGitHubAssetUrl(
                "https://github.com/owner/all-in-one-remote/releases/download/v1.1.0/../evil.apk",
                repo
            )
        )
        assertFalse(
            AppUpdateManager.isTrustedGitHubAssetUrl(
                "https://github.com/owner/all-in-one-remote/releases/download/v1.1.0/archive.zip",
                repo
            )
        )
    }

    @Test
    fun compareSemVerHandlesMajorMinorPatchAndPrerelease() {
        assertEquals(0, AppUpdateManager.compareSemVer("1.0", "1.0.0"))
        assertTrue(AppUpdateManager.compareSemVer("1.0.0", "1.0.1") < 0)
        assertTrue(AppUpdateManager.compareSemVer("1.9.9", "2.0.0") < 0)
        assertTrue(AppUpdateManager.compareSemVer("v1.2.0", "1.1.9") > 0)
        assertTrue(AppUpdateManager.compareSemVer("1.2.0-beta.1", "1.2.0") < 0)
    }

    @Test
    fun parseReleasePrefersSignedMainApkAndReadsMetaComment() {
        val expectedHash = "a".repeat(64)
        val json = """
            {
              "tag_name": "v1.2.0",
              "published_at": "2026-12-27T12:00:00Z",
              "prerelease": false,
              "draft": false,
              "html_url": "https://github.com/$repo/releases/tag/v1.2.0",
              "body": "Security fixes and redesigned dashboard.\n<!-- AIOR_UPDATE_META {\"versionName\":\"1.2.0\",\"androidVersionCode\":3,\"severity\":\"CRITICAL_SECURITY\",\"signed\":true,\"sha256\":\"$expectedHash\"} -->",
              "assets": [
                {
                  "name": "all-in-one-remote-companion-release.apk",
                  "size": 9000000,
                  "browser_download_url": "https://github.com/$repo/releases/download/v1.2.0/all-in-one-remote-companion-release.apk"
                },
                {
                  "name": "all-in-one-remote-main-UNSIGNED.apk",
                  "size": 24000000,
                  "browser_download_url": "https://github.com/$repo/releases/download/v1.2.0/all-in-one-remote-main-UNSIGNED.apk"
                },
                {
                  "name": "all-in-one-remote-main-release.apk",
                  "size": 24500000,
                  "browser_download_url": "https://github.com/$repo/releases/download/v1.2.0/all-in-one-remote-main-release.apk"
                }
              ]
            }
        """.trimIndent()

        val parsed = AppUpdateManager.parseGitHubReleaseJson(json, repo)
        assertNotNull(parsed)
        parsed!!
        assertEquals("1.2.0", parsed.versionName)
        assertEquals(3, parsed.versionCode)
        assertEquals("2026-12-27", parsed.releaseDate)
        assertEquals(UpdateSeverity.CRITICAL_SECURITY, parsed.severity)
        assertEquals("all-in-one-remote-main-release.apk", parsed.apkFileName)
        assertTrue(parsed.isSigned)
        assertEquals(expectedHash, parsed.expectedSha256)
        assertFalse(parsed.releaseNotes.contains("AIOR_UPDATE_META"))
    }

    @Test
    fun parseReleaseRejectsDraftAndUntrustedAssets() {
        val draftJson = """
            {"tag_name":"v2.0.0","draft":true,"assets":[{"name":"app.apk","browser_download_url":"https://github.com/$repo/releases/download/v2.0.0/app.apk"}]}
        """.trimIndent()
        assertNull(AppUpdateManager.parseGitHubReleaseJson(draftJson, repo))

        val evilAssetJson = """
            {"tag_name":"v2.0.0","draft":false,"assets":[{"name":"app.apk","browser_download_url":"https://evil.example/app.apk"}]}
        """.trimIndent()
        assertNull(AppUpdateManager.parseGitHubReleaseJson(evilAssetJson, repo))
    }

    @Test
    fun sha256FileDetectsExactDigestAndMutation() {
        val temp: File = Files.createTempFile("aior-update-test-", ".apk").toFile()
        try {
            temp.writeText("hello-world")
            val digest1 = AppUpdateManager.sha256File(temp)
            assertEquals("afa27b44d43b02a9fea41d13cedc2e4016cfcf87c5dbf990e593669aa8ce286d", digest1)
            temp.writeText("tampered-bytes")
            val digest2 = AppUpdateManager.sha256File(temp)
            assertFalse(digest1 == digest2)
        } finally {
            temp.delete()
        }
    }
}
