package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class GitHubReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseTitle: String,
    val releaseNotes: String,
    val downloadUrl: String,
    val htmlUrl: String,
    val assetName: String,
    val assetSizeBytes: Long,
    val publishedAt: String
)

sealed interface UpdateCheckState {
    data object Idle : UpdateCheckState
    data object Checking : UpdateCheckState
    data class UpToDate(val currentVersion: String, val repoSlug: String) : UpdateCheckState
    data class UpdateAvailable(
        val release: GitHubReleaseInfo,
        val currentVersion: String,
        val repoSlug: String
    ) : UpdateCheckState
    data class NeedsRepoSetup(val currentVersion: String) : UpdateCheckState
    data class Error(val message: String) : UpdateCheckState
}

class GitHubUpdateChecker(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    fun currentVersionName(): String = BuildConfig.VERSION_NAME

    fun getConfiguredRepoSlug(): String {
        val saved = prefs.getString(KEY_REPO_SLUG, "").orEmpty().trim()
        if (saved.isNotBlank()) return saved
        return BuildConfig.GITHUB_REPO.trim()
    }

    fun saveRepoSlug(rawInput: String): Result<String> {
        val normalized = normalizeRepoSlug(rawInput)
            ?: return Result.failure(
                IllegalArgumentException("Format repositori harus owner/nama-repo atau URL GitHub yang valid")
            )
        prefs.edit().putString(KEY_REPO_SLUG, normalized).apply()
        return Result.success(normalized)
    }

    suspend fun checkLatestRelease(overrideSlug: String? = null): UpdateCheckState = withContext(Dispatchers.IO) {
        val currentVer = currentVersionName()
        val slug = normalizeRepoSlug(overrideSlug ?: getConfiguredRepoSlug())
            ?: return@withContext UpdateCheckState.NeedsRepoSetup(currentVer)

        val request = Request.Builder()
            .url("https://api.github.com/repos/$slug/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "KOKORO-Android/$currentVer")
            .build()

        try {
            client.newCall(request).execute().use { response ->
                when (response.code) {
                    404 -> return@withContext UpdateCheckState.Error(
                        "Belum ada rilis APK di GitHub ($slug) atau repositori bersifat privat."
                    )
                    403 -> return@withContext UpdateCheckState.Error(
                        "Batas permintaan GitHub API tercapai. Coba lagi beberapa saat."
                    )
                }
                if (!response.isSuccessful) {
                    return@withContext UpdateCheckState.Error(
                        "Gagal memeriksa pembaruan (HTTP ${response.code})."
                    )
                }
                val bodyStr = response.body?.string().orEmpty()
                if (bodyStr.isBlank()) {
                    return@withContext UpdateCheckState.Error("Respons GitHub kosong.")
                }
                val json = JSONObject(bodyStr)
                val tagName = json.optString("tag_name", "").trim()
                val remoteVersion = tagName.removePrefix("v").removePrefix("V").trim()
                if (remoteVersion.isBlank()) {
                    return@withContext UpdateCheckState.Error("Tag versi rilis tidak valid.")
                }

                val htmlUrl = json.optString("html_url", "https://github.com/$slug/releases")
                val releaseTitle = json.optString("name", tagName).ifBlank { tagName }
                val releaseNotes = json.optString("body", "").trim()
                    .ifBlank { "Peningkatan stabilitas panggilan WebRTC dan performa aplikasi." }
                val publishedAt = json.optString("published_at", "")

                var apkUrl = htmlUrl
                var apkName = "KOKORO-$tagName-release.apk"
                var apkSize = 0L

                val assets = json.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name", "")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = asset.optString("browser_download_url", htmlUrl)
                            apkName = name
                            apkSize = asset.optLong("size", 0L)
                            break
                        }
                    }
                }

                if (compareSemVer(remoteVersion, currentVer) > 0) {
                    UpdateCheckState.UpdateAvailable(
                        release = GitHubReleaseInfo(
                            tagName = tagName,
                            versionName = remoteVersion,
                            releaseTitle = releaseTitle,
                            releaseNotes = releaseNotes,
                            downloadUrl = apkUrl,
                            htmlUrl = htmlUrl,
                            assetName = apkName,
                            assetSizeBytes = apkSize,
                            publishedAt = publishedAt
                        ),
                        currentVersion = currentVer,
                        repoSlug = slug
                    )
                } else {
                    UpdateCheckState.UpToDate(
                        currentVersion = currentVer,
                        repoSlug = slug
                    )
                }
            }
        } catch (e: Exception) {
            UpdateCheckState.Error(e.localizedMessage ?: "Tidak dapat terhubung ke GitHub.")
        }
    }

    fun openReleaseDownload(url: String): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        private const val PREFS_NAME = "kokoro_updater_prefs"
        private const val KEY_REPO_SLUG = "github_repo_slug"
        private val SLUG_REGEX = Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$")

        fun normalizeRepoSlug(raw: String): String? {
            val cleaned = raw.trim()
                .removePrefix("https://github.com/")
                .removePrefix("http://github.com/")
                .removeSuffix(".git")
                .trim('/')
            return cleaned.takeIf { SLUG_REGEX.matches(it) }
        }

        fun compareSemVer(remote: String, local: String): Int {
            val remoteParts = remote.substringBefore("-").split(".").map { it.toIntOrNull() ?: 0 }
            val localParts = local.substringBefore("-").split(".").map { it.toIntOrNull() ?: 0 }
            val maxLen = maxOf(remoteParts.size, localParts.size)
            for (i in 0 until maxLen) {
                val r = remoteParts.getOrElse(i) { 0 }
                val l = localParts.getOrElse(i) { 0 }
                if (r != l) return r.compareTo(l)
            }
            return 0
        }

        fun formatFileSize(bytes: Long): String {
            if (bytes <= 0L) return "Release APK"
            val mb = bytes / (1024.0 * 1024.0)
            return String.format(java.util.Locale.US, "%.1f MB", mb)
        }
    }
}
