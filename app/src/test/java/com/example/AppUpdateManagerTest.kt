package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.update.AppUpdateManager
import com.example.update.UpdateReleaseInfo
import com.example.update.UpdateSeverity
import com.example.update.UpdateUiState
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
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

    @Test
    fun checkLatestReleaseSucceedsAndMapsHttpErrorsUsingControlledServer() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val expectedHash = "b".repeat(64)
        var mode = "OK"
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/repos/$repo/releases/latest") { exchange ->
            when (mode) {
                "OK" -> {
                    val body = """
                        {
                          "tag_name": "v2.1.0",
                          "published_at": "2026-12-27T15:00:00Z",
                          "prerelease": false,
                          "draft": false,
                          "html_url": "https://github.com/$repo/releases/tag/v2.1.0",
                          "body": "Deterministic release fixture.\n<!-- AIOR_UPDATE_META {\"versionName\":\"2.1.0\",\"androidVersionCode\":5,\"severity\":\"IMPORTANT\",\"signed\":true,\"sha256\":\"$expectedHash\"} -->",
                          "assets": [
                            {
                              "name": "all-in-one-remote-release.apk",
                              "size": 1024,
                              "browser_download_url": "https://github.com/$repo/releases/download/v2.1.0/all-in-one-remote-release.apk"
                            }
                          ]
                        }
                    """.trimIndent().toByteArray(Charsets.UTF_8)
                    exchange.sendResponseHeaders(200, body.size.toLong())
                    exchange.responseBody.use { it.write(body) }
                }
                "UNAVAILABLE" -> {
                    val body = "Service Unavailable".toByteArray(Charsets.UTF_8)
                    exchange.sendResponseHeaders(503, body.size.toLong())
                    exchange.responseBody.use { it.write(body) }
                }
                "INVALID_JSON" -> {
                    val body = "{not-valid-json".toByteArray(Charsets.UTF_8)
                    exchange.sendResponseHeaders(200, body.size.toLong())
                    exchange.responseBody.use { it.write(body) }
                }
                "TIMEOUT" -> {
                    Thread.sleep(500)
                    val body = "{}".toByteArray(Charsets.UTF_8)
                    exchange.sendResponseHeaders(200, body.size.toLong())
                    exchange.responseBody.use { it.write(body) }
                }
            }
        }
        server.start()
        try {
            val shortClient = OkHttpClient.Builder()
                .connectTimeout(1, TimeUnit.SECONDS)
                .readTimeout(150, TimeUnit.MILLISECONDS)
                .build()
            val mgr = AppUpdateManager(
                context = context,
                repoOverride = repo,
                apiBaseUrl = "http://127.0.0.1:${server.address.port}",
                httpClient = shortClient
            )

            mode = "OK"
            val okState = mgr.checkLatestRelease()
            assertTrue("Expected UpdateAvailable but got $okState", okState is UpdateUiState.UpdateAvailable)
            val available = okState as UpdateUiState.UpdateAvailable
            assertEquals("2.1.0", available.release.versionName)
            assertEquals(expectedHash, available.release.expectedSha256)

            mode = "UNAVAILABLE"
            val unavailableState = mgr.checkLatestRelease()
            assertTrue(unavailableState is UpdateUiState.Error)
            assertTrue((unavailableState as UpdateUiState.Error).message.contains("503"))

            mode = "INVALID_JSON"
            val invalidState = mgr.checkLatestRelease()
            assertTrue(invalidState is UpdateUiState.Error)

            mode = "TIMEOUT"
            val timeoutState = mgr.checkLatestRelease()
            assertTrue("Expected timeout Error state", timeoutState is UpdateUiState.Error)
            assertTrue((timeoutState as UpdateUiState.Error).message.contains("Could not reach", ignoreCase = true))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun downloadAndVerifyApkRejectsChecksumMismatchAndDeletesCorruptFile() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val payload = "corrupt-apk-payload".toByteArray(Charsets.UTF_8)
        val wrongHash = "0".repeat(64)
        val actualHash = MessageDigest.getInstance("SHA-256")
            .digest(payload).joinToString("") { "%02x".format(it) }
        assertFalse(wrongHash == actualHash)

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/download/test.apk") { exchange ->
            exchange.sendResponseHeaders(200, payload.size.toLong())
            exchange.responseBody.use { it.write(payload) }
        }
        server.start()
        try {
            val base = "http://127.0.0.1:${server.address.port}"
            val mgr = AppUpdateManager(
                context = context,
                repoOverride = repo,
                apiBaseUrl = base,
                httpClient = AppUpdateManager.defaultHttpClient(),
                requireTrustedHosts = false
            )
            val release = UpdateReleaseInfo(
                versionName = "2.1.0",
                versionCode = 5,
                releaseDate = "2026-12-27",
                releaseNotes = "Fixture",
                apkAssetUrl = "$base/download/test.apk",
                apkFileName = "test.apk",
                apkSizeBytes = payload.size.toLong(),
                expectedSha256 = wrongHash,
                severity = UpdateSeverity.IMPORTANT,
                isSigned = true,
                isPrerelease = false,
                htmlUrl = ""
            )
            val result = mgr.downloadAndVerifyApk(release) { _, _, _ -> }
            assertTrue("Expected checksum mismatch error", result is UpdateUiState.Error)
            assertTrue((result as UpdateUiState.Error).message.contains("SHA-256", ignoreCase = true))
            val downloaded = File(File(context.cacheDir, "updates"), "test.apk")
            assertFalse("Corrupt APK must be deleted", downloaded.exists())
        } finally {
            server.stop(0)
        }
    }
}
