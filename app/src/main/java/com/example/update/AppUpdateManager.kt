package com.example.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.URI
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

class AppUpdateManager(
    private val context: Context,
    private val repoOverride: String? = null,
    private val apiBaseUrl: String = GITHUB_API_BASE_URL,
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val requireTrustedHosts: Boolean = true
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun configuredRepository(): String {
        val raw = repoOverride ?: context.getString(R.string.github_update_repository)
        return raw.trim()
    }

    fun installedVersionName(): String {
        return try {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            info.versionName ?: "1.0"
        } catch (_: Exception) {
            "1.0"
        }
    }

    fun installedVersionCode(): Int {
        return try {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            PackageInfoCompat.getLongVersionCode(info).toInt()
        } catch (_: Exception) {
            1
        }
    }

    fun lastCheckedAtMillis(): Long = prefs.getLong(KEY_LAST_CHECKED_AT, 0L)

    fun loadHistory(): List<UpdateHistoryItem> {
        val raw = prefs.getString(KEY_HISTORY_JSON, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        UpdateHistoryItem(
                            versionName = obj.optString("versionName", "0.0.0"),
                            versionCode = obj.optInt("versionCode", 0),
                            releaseDate = obj.optString("releaseDate", ""),
                            severity = UpdateSeverity.fromRaw(obj.optString("severity")),
                            isSigned = obj.optBoolean("isSigned", false),
                            checkedAtMillis = obj.optLong("checkedAtMillis", 0L),
                            notesPreview = obj.optString("notesPreview", "")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun shouldAutoCheck(autoEnabled: Boolean, frequencyHours: Int, nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (!autoEnabled || frequencyHours <= 0) return false
        val last = lastCheckedAtMillis()
        if (last <= 0L) return true
        return (nowMillis - last) >= frequencyHours * 3_600_000L
    }

    suspend fun checkLatestRelease(): UpdateUiState = withContext(Dispatchers.IO) {
        val repo = configuredRepository()
        if (repo.isEmpty()) {
            return@withContext UpdateUiState.NotConfigured(
                "No official GitHub repository configured yet. Set github_update_repository (owner/repo) in res/values/strings.xml after creating your GitHub repository."
            )
        }
        if (!isValidRepoSlug(repo)) {
            return@withContext UpdateUiState.Error(
                "Invalid GitHub repository slug '$repo'. Expected format: owner/repository.",
                canRetry = false
            )
        }

        val cleanBase = apiBaseUrl.trimEnd('/')
        val url = "$cleanBase/repos/$repo/releases/latest"
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "AllInOneRemote-Android/${installedVersionName()}")
            .build()

        try {
            httpClient.newCall(request).execute().use { response ->
                val now = System.currentTimeMillis()
                if (response.code == 404) {
                    return@withContext UpdateUiState.UpToDate(installedVersionName(), now).also {
                        prefs.edit().putLong(KEY_LAST_CHECKED_AT, now).apply()
                    }
                }
                if (!response.isSuccessful) {
                    return@withContext UpdateUiState.Error(
                        "GitHub returned HTTP ${response.code} while checking updates."
                    )
                }
                val body = response.body?.string().orEmpty()
                val release = parseGitHubReleaseJson(body, repo)
                    ?: return@withContext UpdateUiState.Error(
                        "Latest GitHub release did not contain a valid main-app APK asset from $repo."
                    )

                prefs.edit()
                    .putLong(KEY_LAST_CHECKED_AT, now)
                    .putString(KEY_LAST_RELEASE_JSON, body)
                    .apply()
                appendHistory(release, now)

                val currentName = installedVersionName()
                val currentCode = installedVersionCode()
                val hasNewerVersion = release.versionCode > currentCode ||
                    compareSemVer(currentName, release.versionName) < 0

                if (hasNewerVersion) {
                    UpdateUiState.UpdateAvailable(release, currentName, currentCode)
                } else {
                    UpdateUiState.UpToDate(currentName, now)
                }
            }
        } catch (e: Exception) {
            UpdateUiState.Error(
                "Could not reach GitHub Releases (${e.localizedMessage ?: "network error"}). Offline remote control remains available."
            )
        }
    }

    suspend fun downloadAndVerifyApk(
        release: UpdateReleaseInfo,
        onProgress: (progressPercent: Int, bytesRead: Long, totalBytes: Long) -> Unit
    ): UpdateUiState = withContext(Dispatchers.IO) {
        val repo = configuredRepository()
        if (!isValidRepoSlug(repo) || (requireTrustedHosts && !isTrustedGitHubAssetUrl(release.apkAssetUrl, repo))) {
            return@withContext UpdateUiState.Error(
                "Blocked untrusted APK download URL. Only official HTTPS releases from github.com/$repo are permitted.",
                canRetry = false
            )
        }

        val updatesDir = File(context.cacheDir, UPDATES_DIR).apply { mkdirs() }
        // Clean stale update files before downloading a fresh APK
        updatesDir.listFiles()?.forEach { old -> if (old.isFile) old.delete() }

        val safeName = sanitizeApkFileName(release.apkFileName)
        val partFile = File(updatesDir, "$safeName.part")
        val finalFile = File(updatesDir, safeName)

        try {
            val request = Request.Builder()
                .url(release.apkAssetUrl)
                .header("Accept", "application/octet-stream")
                .header("User-Agent", "AllInOneRemote-Android/${installedVersionName()}")
                .build()

            httpClient.newCall(request).execute().use { response ->
                val finalUrl = response.request.url
                if (requireTrustedHosts && (!finalUrl.isHttps || !isTrustedDownloadHost(finalUrl.host))) {
                    return@withContext UpdateUiState.Error(
                        "Blocked unsafe redirect host (${finalUrl.host}). Update cancelled.",
                        canRetry = false
                    )
                }
                if (!response.isSuccessful) {
                    return@withContext UpdateUiState.Error("Download failed (HTTP ${response.code}).")
                }
                val body = response.body ?: return@withContext UpdateUiState.Error("Empty APK download response.")
                val total = if (body.contentLength() > 0L) body.contentLength() else release.apkSizeBytes
                if (total > MAX_APK_BYTES) {
                    return@withContext UpdateUiState.Error("APK exceeds maximum permitted size limit.", canRetry = false)
                }

                var bytesRead = 0L
                val buffer = ByteArray(8192)
                var lastPct = -1

                body.byteStream().use { input ->
                    FileOutputStream(partFile).use { output ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            bytesRead += read
                            if (bytesRead > MAX_APK_BYTES) {
                                partFile.delete()
                                return@withContext UpdateUiState.Error(
                                    "Downloaded APK exceeded safety size limit and was deleted.",
                                    canRetry = false
                                )
                            }
                            output.write(buffer, 0, read)
                            val pct = if (total > 0L) ((bytesRead * 100L) / total).toInt().coerceIn(0, 100) else 0
                            if (pct != lastPct) {
                                lastPct = pct
                                onProgress(pct, bytesRead, total)
                            }
                        }
                    }
                }
            }

            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }

            val actualSha = sha256File(finalFile)
            val expected = release.expectedSha256?.trim()?.lowercase()
            if (!expected.isNullOrEmpty() && !actualSha.equals(expected, ignoreCase = true)) {
                finalFile.delete()
                return@withContext UpdateUiState.Error(
                    "SHA-256 integrity mismatch! The downloaded APK was deleted for your safety."
                )
            }

            val archiveVerification = verifyApkArchive(finalFile, release.isSigned)
            if (archiveVerification.errorMessage != null) {
                finalFile.delete()
                return@withContext UpdateUiState.Error(archiveVerification.errorMessage, canRetry = false)
            }

            UpdateUiState.VerifiedReadyToInstall(
                release = release,
                apkFilePath = finalFile.absolutePath,
                verifiedSha256 = actualSha,
                packageVerified = archiveVerification.packageMatched,
                signatureVerified = archiveVerification.signatureMatched
            )
        } catch (e: Exception) {
            partFile.delete()
            finalFile.delete()
            UpdateUiState.Error("Update download failed: ${e.localizedMessage ?: "I/O error"}.")
        }
    }

    fun canRequestPackageInstalls(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun buildInstallPermissionIntent(): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun buildInstallIntent(apkFile: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.updateprovider",
            apkFile
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private data class ArchiveCheckResult(
        val packageMatched: Boolean = false,
        val signatureMatched: Boolean = false,
        val errorMessage: String? = null
    )

    @Suppress("DEPRECATION")
    private fun verifyApkArchive(apkFile: File, releaseClaimsSigned: Boolean): ArchiveCheckResult {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val archiveInfo: PackageInfo = pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
            ?: return ArchiveCheckResult(errorMessage = "Downloaded file is not a valid Android APK package.")

        if (archiveInfo.packageName != context.packageName) {
            return ArchiveCheckResult(
                errorMessage = "Package identity mismatch (${archiveInfo.packageName}). Refusing to install."
            )
        }

        val archiveVersionCode = PackageInfoCompat.getLongVersionCode(archiveInfo).toInt()
        val currentVersionCode = installedVersionCode()
        if (archiveVersionCode <= currentVersionCode) {
            return ArchiveCheckResult(
                errorMessage = "Downloaded APK version ($archiveVersionCode) is not newer than installed ($currentVersionCode)."
            )
        }

        val installedCerts = getCertSha256Set(pm.getPackageInfo(context.packageName, flags))
        val archiveCerts = getCertSha256Set(archiveInfo)

        if (!releaseClaimsSigned || archiveCerts.isEmpty()) {
            return ArchiveCheckResult(
                packageMatched = true,
                signatureMatched = false,
                errorMessage = "APK is unsigned or missing a valid signing certificate. Android blocks unsigned installs."
            )
        }

        val certsCompatible = installedCerts.isNotEmpty() && archiveCerts.any { it in installedCerts }
        if (!certsCompatible) {
            return ArchiveCheckResult(
                packageMatched = true,
                signatureMatched = false,
                errorMessage = "Signing certificate mismatch with the installed app. Refusing to install an incompatible build."
            )
        }

        return ArchiveCheckResult(packageMatched = true, signatureMatched = true)
    }

    @Suppress("DEPRECATION")
    private fun getCertSha256Set(info: PackageInfo): Set<String> {
        val sigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners
        } else {
            info.signatures
        } ?: return emptySet()

        return sigs.mapNotNull { sig ->
            runCatching {
                val md = MessageDigest.getInstance("SHA-256")
                md.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
            }.getOrNull()
        }.toSet()
    }

    private fun appendHistory(release: UpdateReleaseInfo, checkedAtMillis: Long) {
        val existing = loadHistory().filterNot { it.versionName == release.versionName && it.versionCode == release.versionCode }
        val updated = listOf(
            UpdateHistoryItem(
                versionName = release.versionName,
                versionCode = release.versionCode,
                releaseDate = release.releaseDate,
                severity = release.severity,
                isSigned = release.isSigned,
                checkedAtMillis = checkedAtMillis,
                notesPreview = release.releaseNotes.lineSequence().firstOrNull { it.isNotBlank() }?.take(140).orEmpty()
            )
        ) + existing.take(MAX_HISTORY_ITEMS - 1)

        val arr = JSONArray()
        updated.forEach { item ->
            arr.put(
                JSONObject()
                    .put("versionName", item.versionName)
                    .put("versionCode", item.versionCode)
                    .put("releaseDate", item.releaseDate)
                    .put("severity", item.severity.name)
                    .put("isSigned", item.isSigned)
                    .put("checkedAtMillis", item.checkedAtMillis)
                    .put("notesPreview", item.notesPreview)
            )
        }
        prefs.edit().putString(KEY_HISTORY_JSON, arr.toString()).apply()
    }

    companion object {
        private const val GITHUB_API_BASE_URL = "https://api.github.com"
        private const val PREFS_NAME = "app_update_cache"
        private const val KEY_LAST_CHECKED_AT = "last_checked_at"
        private const val KEY_LAST_RELEASE_JSON = "last_release_json"
        private const val KEY_HISTORY_JSON = "history_json"
        private const val UPDATES_DIR = "updates"
        private const val MAX_HISTORY_ITEMS = 12
        private const val MAX_APK_BYTES = 200L * 1024L * 1024L

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(false)
            .build()

        private val REPO_SLUG_REGEX = Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$")
        private val META_COMMENT_REGEX = Regex("<!--\\s*AIOR_UPDATE_META\\s*(\\{.*?\\})\\s*-->", RegexOption.DOT_MATCHES_ALL)
        private val SHA256_REGEX = Regex("\\b([A-Fa-f0-9]{64})\\b")

        private val TRUSTED_DOWNLOAD_HOSTS = setOf(
            "github.com",
            "objects.githubusercontent.com",
            "release-assets.githubusercontent.com"
        )

        fun isValidRepoSlug(repo: String): Boolean {
            val trimmed = repo.trim()
            if (trimmed.isEmpty() || trimmed.contains("..")) return false
            return REPO_SLUG_REGEX.matches(trimmed)
        }

        fun isTrustedDownloadHost(host: String?): Boolean {
            if (host.isNullOrBlank()) return false
            return host.lowercase() in TRUSTED_DOWNLOAD_HOSTS
        }

        fun isTrustedGitHubAssetUrl(url: String, repo: String): Boolean {
            val trimmedRepo = repo.trim()
            if (!isValidRepoSlug(trimmedRepo)) return false
            val lowered = url.lowercase()
            if (lowered.contains("..") || lowered.contains("\\") || lowered.contains("%2e") || lowered.contains("%2f") || lowered.contains("%5c")) {
                return false
            }
            return try {
                val uri = URI(url)
                if (!"https".equals(uri.scheme, ignoreCase = true)) return false
                if (!"github.com".equals(uri.host, ignoreCase = true)) return false
                if (uri.userInfo != null) return false
                val path = uri.rawPath ?: return false
                val expectedPrefix = "/$trimmedRepo/releases/download/".lowercase()
                path.lowercase().startsWith(expectedPrefix) && path.lowercase().endsWith(".apk")
            } catch (_: Exception) {
                false
            }
        }

        fun isTrustedGitHubReleasePageUrl(url: String, repo: String): Boolean {
            val trimmedRepo = repo.trim()
            if (!isValidRepoSlug(trimmedRepo)) return false
            return try {
                val uri = URI(url)
                "https".equals(uri.scheme, ignoreCase = true) &&
                    "github.com".equals(uri.host, ignoreCase = true) &&
                    uri.userInfo == null &&
                    (uri.rawPath ?: "").lowercase().startsWith("/$trimmedRepo/releases/")
            } catch (_: Exception) {
                false
            }
        }

        fun sanitizeApkFileName(name: String): String {
            val cleaned = name.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val finalName = if (cleaned.lowercase().endsWith(".apk")) cleaned else "$cleaned.apk"
            return finalName.take(96).ifBlank { "update.apk" }
        }

        fun compareSemVer(installed: String, latest: String): Int {
            fun splitCore(v: String): Pair<List<Int>, Boolean> {
                val noPrefix = v.trim().removePrefix("v").removePrefix("V")
                val corePart = noPrefix.substringBefore('-').substringBefore('+')
                val isPre = noPrefix.contains('-')
                val nums = corePart.split('.').map { it.toIntOrNull() ?: 0 }
                return nums to isPre
            }
            val (aNums, aPre) = splitCore(installed)
            val (bNums, bPre) = splitCore(latest)
            val maxLen = maxOf(aNums.size, bNums.size, 3)
            for (i in 0 until maxLen) {
                val a = aNums.getOrElse(i) { 0 }
                val b = bNums.getOrElse(i) { 0 }
                if (a != b) return a.compareTo(b)
            }
            return when {
                aPre && !bPre -> -1
                !aPre && bPre -> 1
                else -> 0
            }
        }

        fun sha256File(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { input ->
                val buf = ByteArray(8192)
                while (true) {
                    val read = input.read(buf)
                    if (read == -1) break
                    digest.update(buf, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

        fun parseGitHubReleaseJson(json: String, repo: String): UpdateReleaseInfo? {
            if (!isValidRepoSlug(repo)) return null
            return runCatching {
                val root = JSONObject(json)
                if (root.optBoolean("draft", false)) return@runCatching null

                val tagName = root.optString("tag_name").trim()
                if (tagName.isEmpty()) return@runCatching null

                val body = root.optString("body").orEmpty()
                val publishedAt = root.optString("published_at").take(10)
                val isPrerelease = root.optBoolean("prerelease", false)
                val rawHtmlUrl = root.optString("html_url").orEmpty()
                val safeHtmlUrl = if (isTrustedGitHubReleasePageUrl(rawHtmlUrl, repo)) rawHtmlUrl else ""

                val metaJson = META_COMMENT_REGEX.find(body)?.groupValues?.getOrNull(1)?.let {
                    runCatching { JSONObject(it) }.getOrNull()
                }

                val versionName = metaJson?.optString("versionName")?.takeIf { it.isNotBlank() }
                    ?: tagName.removePrefix("v").removePrefix("V")
                val versionCode = metaJson?.optInt("androidVersionCode", 0) ?: 0
                val severity = UpdateSeverity.fromRaw(metaJson?.optString("severity"))
                val metaSigned = metaJson?.optBoolean("signed", true) ?: true

                val assets = root.optJSONArray("assets") ?: JSONArray()
                data class Candidate(
                    val name: String,
                    val url: String,
                    val size: Long,
                    val score: Int,
                    val isSigned: Boolean
                )

                val candidates = mutableListOf<Candidate>()
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    val name = asset.optString("name").trim()
                    val url = asset.optString("browser_download_url").trim()
                    val size = asset.optLong("size", 0L)
                    if (!name.lowercase().endsWith(".apk")) continue
                    if (!isTrustedGitHubAssetUrl(url, repo)) continue

                    val lower = name.lowercase()
                    val isCompanion = lower.contains("companion")
                    val isUnsigned = lower.contains("unsigned")
                    val isMain = lower.contains("main") || lower.contains("all-in-one") || !isCompanion
                    var score = 0
                    if (isMain && !isCompanion) score += 100
                    if (!isUnsigned) score += 50
                    if (lower.contains("release")) score += 20
                    if (isCompanion) score -= 200
                    candidates.add(Candidate(name, url, size, score, isSigned = metaSigned && !isUnsigned))
                }

                val best = candidates.maxByOrNull { it.score } ?: return@runCatching null
                val expectedSha = metaJson?.optString("sha256")?.takeIf { SHA256_REGEX.matches(it.trim()) }?.trim()?.lowercase()
                    ?: extractSha256ForAsset(body, best.name)

                val cleanNotes = META_COMMENT_REGEX.replace(body, "").trim()
                    .ifBlank { "Bug fixes, security updates, and improvements." }

                UpdateReleaseInfo(
                    versionName = versionName,
                    versionCode = versionCode,
                    releaseDate = publishedAt,
                    releaseNotes = cleanNotes,
                    apkAssetUrl = best.url,
                    apkFileName = best.name,
                    apkSizeBytes = best.size,
                    expectedSha256 = expectedSha,
                    severity = severity,
                    isSigned = best.isSigned,
                    isPrerelease = isPrerelease,
                    htmlUrl = safeHtmlUrl
                )
            }.getOrNull()
        }

        private fun extractSha256ForAsset(body: String, assetName: String): String? {
            body.lineSequence().forEach { line ->
                if (line.contains(assetName, ignoreCase = true)) {
                    val match = SHA256_REGEX.find(line)
                    if (match != null) return match.groupValues[1].lowercase()
                }
            }
            return null
        }
    }
}
