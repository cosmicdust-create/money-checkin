package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.model.UpdateInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

sealed interface ApkDownloadResult {
    data class Downloaded(val file: File) : ApkDownloadResult
    data class NotAnApk(val url: String) : ApkDownloadResult
}

enum class InstallLaunchResult {
    INSTALLER_LAUNCHED,
    NEEDS_UNKNOWN_SOURCES_PERMISSION
}

enum class UpdateFeedErrorCode {
    REPO_NOT_FOUND_OR_PRIVATE,
    NO_RELEASES_YET
}

class UpdateFeedException(
    val code: UpdateFeedErrorCode,
    message: String
) : IllegalStateException(message)

object UpdateChecker {

    fun extractGitHubOwnerRepo(raw: String): String? {
        val trimmed = raw.trim().removeSuffix("/")
        if (trimmed.isEmpty()) return null
        val shorthand = Regex("^([a-zA-Z0-9_.-]+/[a-zA-Z0-9_.-]+)$").find(trimmed)
        if (shorthand != null) return shorthand.groupValues[1]
        val ghWeb = Regex("^https?://github\\.com/([a-zA-Z0-9_.-]+/[a-zA-Z0-9_.-]+)(?:/.*)?$").find(trimmed)
        if (ghWeb != null) return ghWeb.groupValues[1]
        val ghApi = Regex("^https?://api\\.github\\.com/repos/([a-zA-Z0-9_.-]+/[a-zA-Z0-9_.-]+)(?:/.*)?$").find(trimmed)
        if (ghApi != null) return ghApi.groupValues[1]
        return null
    }

    fun normalizeFeedUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val ownerRepo = extractGitHubOwnerRepo(trimmed)
        if (ownerRepo != null && !trimmed.endsWith(".json", ignoreCase = true) && !trimmed.contains("/releases/")) {
            return "https://api.github.com/repos/$ownerRepo/releases/latest"
        }
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed
        }
        return "https://$trimmed"
    }

    private fun httpGetString(endpoint: String): Pair<Int, String?> {
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 8_000
            setRequestProperty("Accept", "application/vnd.github+json, application/json")
            setRequestProperty("User-Agent", "MoneyCheckIn-Android/${BuildConfig.VERSION_NAME}")
        }
        return try {
            val code = conn.responseCode
            val body = if (code in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else null
            code to body
        } finally {
            conn.disconnect()
        }
    }

    suspend fun fetchLatestUpdate(rawFeedUrl: String): Result<UpdateInfo> = withContext(Dispatchers.IO) {
        try {
            val ownerRepo = extractGitHubOwnerRepo(rawFeedUrl)
            val endpoint = normalizeFeedUrl(rawFeedUrl)
            require(endpoint.isNotBlank()) { "Update feed URL is empty" }

            // 1. Primary request
            val (code, body) = httpGetString(endpoint)
            if (code in 200..299 && body != null) {
                val json = JSONObject(body)
                return@withContext Result.success(parseUpdateJson(json, endpoint))
            }

            // 2. Resilient fallbacks for GitHub repos when /releases/latest returns 404
            if (ownerRepo != null && code == HttpURLConnection.HTTP_NOT_FOUND) {
                // 2a. Check releases list (covers pre-releases or single release cases)
                val (relCode, relBody) = httpGetString("https://api.github.com/repos/$ownerRepo/releases?per_page=1")
                if (relCode in 200..299 && relBody != null) {
                    val arr = JSONArray(relBody)
                    if (arr.length() > 0) {
                        val firstRelease = arr.getJSONObject(0)
                        return@withContext Result.success(parseUpdateJson(firstRelease, endpoint))
                    }
                }

                // 2b. Fallback to raw version.json in main or master branch
                for (branch in listOf("main", "master")) {
                    val rawJsonUrl = "https://raw.githubusercontent.com/$ownerRepo/$branch/version.json"
                    val (rawCode, rawBody) = httpGetString(rawJsonUrl)
                    if (rawCode in 200..299 && rawBody != null) {
                        val json = JSONObject(rawBody)
                        return@withContext Result.success(parseUpdateJson(json, rawJsonUrl))
                    }
                }

                // 2c. Distinguish repo-exists-without-releases vs repo-404 (private / not pushed)
                val (repoCode, _) = httpGetString("https://api.github.com/repos/$ownerRepo")
                return@withContext if (repoCode in 200..299) {
                    Result.failure(
                        UpdateFeedException(
                            UpdateFeedErrorCode.NO_RELEASES_YET,
                            "No GitHub Releases published yet for $ownerRepo"
                        )
                    )
                } else {
                    Result.failure(
                        UpdateFeedException(
                            UpdateFeedErrorCode.REPO_NOT_FOUND_OR_PRIVATE,
                            "GitHub repository $ownerRepo returned HTTP 404 (not pushed or private)"
                        )
                    )
                }
            }

            Result.failure(IllegalStateException("HTTP $code"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseUpdateJson(json: JSONObject, sourceEndpoint: String): UpdateInfo {
        val currentCode = BuildConfig.VERSION_CODE
        val currentName = BuildConfig.VERSION_NAME

        // Format A: GitHub Releases API JSON
        if (json.has("tag_name")) {
            val tag = json.optString("tag_name", "").trim()
            val cleanRemoteName = tag.removePrefix("v").removePrefix("V")
            val releaseNotes = json.optString("body", "").take(600)
            var downloadUrl = json.optString("html_url", sourceEndpoint)
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name", "")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        downloadUrl = asset.optString("browser_download_url", downloadUrl)
                        break
                    }
                }
            }
            val newer = isVersionNewer(cleanRemoteName, currentName)
            return UpdateInfo(
                latestVersionName = tag.ifBlank { cleanRemoteName },
                latestVersionCode = null,
                releaseNotes = releaseNotes,
                downloadUrl = downloadUrl,
                isUpdateAvailable = newer
            )
        }

        // Format B: Custom manifest JSON { versionCode, versionName, releaseNotes, downloadUrl / apkUrl }
        val remoteCode = if (json.has("versionCode")) json.optInt("versionCode", -1).takeIf { it > 0 } else null
        val remoteName = json.optString("versionName", json.optString("version", currentName)).trim()
        val notes = json.optString("releaseNotes", json.optString("notes", "")).take(600)
        val url = json.optString(
            "apkUrl",
            json.optString("downloadUrl", json.optString("url", sourceEndpoint))
        ).trim()

        val newer = when {
            remoteCode != null -> remoteCode > currentCode
            else -> isVersionNewer(remoteName.removePrefix("v").removePrefix("V"), currentName)
        }

        return UpdateInfo(
            latestVersionName = remoteName,
            latestVersionCode = remoteCode,
            releaseNotes = notes,
            downloadUrl = url.ifBlank { sourceEndpoint },
            isUpdateAvailable = newer
        )
    }

    internal fun isVersionNewer(remote: String, local: String): Boolean {
        val rParts = remote.split(Regex("[^0-9]+")).filter { it.isNotEmpty() }.mapNotNull { it.toIntOrNull() }
        val lParts = local.split(Regex("[^0-9]+")).filter { it.isNotEmpty() }.mapNotNull { it.toIntOrNull() }
        val maxLen = maxOf(rParts.size, lParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val l = lParts.getOrElse(i) { 0 }
            if (r > l) return true
            if (r < l) return false
        }
        return false
    }

    suspend fun downloadApk(
        context: Context,
        rawUrl: String,
        versionLabel: String,
        onProgress: (Float?) -> Unit
    ): Result<ApkDownloadResult> = withContext(Dispatchers.IO) {
        try {
            var currentUrl = rawUrl.trim()
            require(currentUrl.startsWith("http://") || currentUrl.startsWith("https://")) {
                "Invalid download URL"
            }

            var conn: HttpURLConnection? = null
            var redirects = 0
            while (redirects < 6) {
                val attempt = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = false
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    setRequestProperty("User-Agent", "MoneyCheckIn-Android/${BuildConfig.VERSION_NAME}")
                }
                val code = attempt.responseCode
                if (code in listOf(
                        HttpURLConnection.HTTP_MOVED_PERM,
                        HttpURLConnection.HTTP_MOVED_TEMP,
                        HttpURLConnection.HTTP_SEE_OTHER,
                        307,
                        308
                    )
                ) {
                    val location = attempt.getHeaderField("Location")
                    attempt.disconnect()
                    if (location.isNullOrBlank()) break
                    currentUrl = URL(URL(currentUrl), location).toString()
                    redirects++
                } else {
                    conn = attempt
                    break
                }
            }

            val finalConn = conn ?: return@withContext Result.failure(IllegalStateException("Too many redirects"))
            try {
                val status = finalConn.responseCode
                if (status !in 200..299) {
                    return@withContext Result.failure(IllegalStateException("HTTP $status"))
                }

                val contentType = finalConn.contentType.orEmpty().lowercase()
                if (contentType.contains("text/html") && !currentUrl.endsWith(".apk", ignoreCase = true)) {
                    return@withContext Result.success(ApkDownloadResult.NotAnApk(rawUrl))
                }

                val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
                updatesDir.listFiles()?.forEach { old -> if (old.isFile) old.delete() }
                val sanitizedVer = versionLabel.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val outFile = File(updatesDir, "money_checkin_$sanitizedVer.apk")

                val totalBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    finalConn.contentLengthLong
                } else {
                    finalConn.contentLength.toLong()
                }

                finalConn.inputStream.use { input ->
                    FileOutputStream(outFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var downloaded = 0L
                        var lastReported = -1
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0) {
                                val pct = ((downloaded * 100) / totalBytes).toInt().coerceIn(0, 100)
                                if (pct != lastReported) {
                                    lastReported = pct
                                    onProgress(downloaded.toFloat() / totalBytes.toFloat())
                                }
                            } else if (lastReported == -1) {
                                lastReported = 0
                                onProgress(null)
                            }
                        }
                        output.flush()
                    }
                }

                val isZipApk = FileInputStream(outFile).use { fis ->
                    val magic = ByteArray(4)
                    val n = fis.read(magic)
                    n == 4 &&
                        magic[0] == 0x50.toByte() &&
                        magic[1] == 0x4B.toByte() &&
                        magic[2] == 0x03.toByte() &&
                        magic[3] == 0x04.toByte()
                }
                if (!isZipApk) {
                    outFile.delete()
                    return@withContext Result.success(ApkDownloadResult.NotAnApk(rawUrl))
                }

                Result.success(ApkDownloadResult.Downloaded(outFile))
            } finally {
                finalConn.disconnect()
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun installApk(context: Context, apkFile: File): InstallLaunchResult {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(permIntent)
            return InstallLaunchResult.NEEDS_UNKNOWN_SOURCES_PERMISSION
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
        return InstallLaunchResult.INSTALLER_LAUNCHED
    }

    fun openUpdateInBrowser(context: Context, url: String) {
        val safeUrl = url.trim().takeIf { it.startsWith("http://") || it.startsWith("https://") } ?: return
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
