package com.example.domain

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

enum class AppUpdateStatus {
    IDLE,
    CHECKING,
    UP_TO_DATE,
    UPDATE_AVAILABLE,
    ERROR
}

data class AppUpdateReleaseInfo(
    val versionCode: Int?,
    val versionName: String,
    val tagName: String,
    val changelog: String,
    val apkDownloadUrl: String,
    val releasePageUrl: String,
    val publishedAt: String? = null,
    val apkSha256: String? = null,
    val buildType: String? = null
)

data class AppUpdateState(
    val currentVersionName: String = BuildConfig.VERSION_NAME,
    val currentVersionCode: Int = BuildConfig.VERSION_CODE,
    val status: AppUpdateStatus = AppUpdateStatus.IDLE,
    val latestRelease: AppUpdateReleaseInfo? = null,
    val apkDownloadUrl: String = AppUpdateCheckerEngine.DEFAULT_APK_DOWNLOAD_URL,
    val releasePageUrl: String = AppUpdateCheckerEngine.DEFAULT_RELEASE_PAGE_URL,
    val lastCheckedEpochMs: Long = 0L,
    val errorMessage: String? = null,
    val isBannerDismissed: Boolean = false
)

/**
 * Policy-compliant Over-The-Air (OTA) release checker backed by GitHub Releases.
 *
 * Security & Google Play Policy guarantees:
 * - Zero REQUEST_INSTALL_PACKAGES permission and zero in-app binary execution / DCL.
 * - Checks version metadata JSON over HTTPS on Dispatchers.IO (0 ms Main thread blocking).
 * - Delegates APK download to the device's system browser via standard Intent.ACTION_VIEW,
 *   so users can update over Wi-Fi/mobile data without USB debugging or ADB while preserving
 *   local Room/Settings data (same signing keystore).
 */
object AppUpdateCheckerEngine {

    const val DEFAULT_REPO_SLUG = "Xazaxc/Trade-Pulse"
    const val DEFAULT_APK_ASSET_NAME = "TradePulse-latest.apk"
    const val DEFAULT_MANIFEST_URL =
        "https://github.com/$DEFAULT_REPO_SLUG/releases/latest/download/latest-version.json"
    const val DEFAULT_GITHUB_API_URL =
        "https://api.github.com/repos/$DEFAULT_REPO_SLUG/releases/latest"
    const val DEFAULT_GITHUB_RELEASES_LIST_URL =
        "https://api.github.com/repos/$DEFAULT_REPO_SLUG/releases?per_page=1"
    const val DEFAULT_APK_DOWNLOAD_URL =
        "https://github.com/$DEFAULT_REPO_SLUG/releases/latest/download/$DEFAULT_APK_ASSET_NAME"
    const val DEFAULT_RELEASE_PAGE_URL =
        "https://github.com/$DEFAULT_REPO_SLUG/releases/latest"

    private const val AUTO_CHECK_COOLDOWN_MS = 30L * 60L * 1000L // 30 minutes

    private val checkInFlight = AtomicBoolean(false)

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(7, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private val _stateFlow = MutableStateFlow(AppUpdateState())
    val stateFlow: StateFlow<AppUpdateState> = _stateFlow.asStateFlow()

    suspend fun checkForUpdates(
        force: Boolean = false,
        currentVersionCode: Int = BuildConfig.VERSION_CODE,
        currentVersionName: String = BuildConfig.VERSION_NAME
    ): AppUpdateState {
        val now = System.currentTimeMillis()
        val existing = _stateFlow.value
        if (!force &&
            existing.lastCheckedEpochMs > 0L &&
            (now - existing.lastCheckedEpochMs) < AUTO_CHECK_COOLDOWN_MS &&
            existing.status != AppUpdateStatus.ERROR
        ) {
            return existing
        }
        if (!checkInFlight.compareAndSet(false, true)) {
            return _stateFlow.value
        }

        _stateFlow.update {
            it.copy(
                currentVersionName = currentVersionName,
                currentVersionCode = currentVersionCode,
                status = AppUpdateStatus.CHECKING,
                errorMessage = null
            )
        }

        return try {
            var lastHttpCode = 0
            val releaseInfo = withContext(Dispatchers.IO) {
                fetchFromManifestJson()
                    ?: fetchFromGitHubReleasesApi { code -> lastHttpCode = code }
                    ?: fetchFromGitHubReleasesListApi { code -> lastHttpCode = code }
            }

            if (releaseInfo == null) {
                val friendlyError = if (lastHttpCode == 404) {
                    "Belum ada rilis APK di GitHub Releases (atau repo masih Private). Jalankan workflow Build & Auto-Release terlebih dahulu."
                } else {
                    "Gagal memeriksa rilis terbaru. Periksa koneksi internet Anda."
                }
                val errState = _stateFlow.value.copy(
                    status = AppUpdateStatus.ERROR,
                    lastCheckedEpochMs = System.currentTimeMillis(),
                    errorMessage = friendlyError
                )
                _stateFlow.value = errState
                errState
            } else {
                val newer = isRemoteNewer(
                    currentVersionCode = currentVersionCode,
                    currentVersionName = currentVersionName,
                    remoteVersionCode = releaseInfo.versionCode,
                    remoteVersionName = releaseInfo.versionName
                )
                val nextStatus = if (newer) AppUpdateStatus.UPDATE_AVAILABLE else AppUpdateStatus.UP_TO_DATE
                val nextState = _stateFlow.value.copy(
                    currentVersionName = currentVersionName,
                    currentVersionCode = currentVersionCode,
                    status = nextStatus,
                    latestRelease = releaseInfo,
                    apkDownloadUrl = releaseInfo.apkDownloadUrl.ifBlank { DEFAULT_APK_DOWNLOAD_URL },
                    releasePageUrl = releaseInfo.releasePageUrl.ifBlank { DEFAULT_RELEASE_PAGE_URL },
                    lastCheckedEpochMs = System.currentTimeMillis(),
                    errorMessage = null,
                    isBannerDismissed = if (force && newer) false else _stateFlow.value.isBannerDismissed
                )
                _stateFlow.value = nextState
                nextState
            }
        } catch (e: Exception) {
            val errState = _stateFlow.value.copy(
                status = AppUpdateStatus.ERROR,
                lastCheckedEpochMs = System.currentTimeMillis(),
                errorMessage = e.localizedMessage?.take(120)
                    ?: "Tidak dapat menjangkau server pembaruan."
            )
            _stateFlow.value = errState
            errState
        } finally {
            checkInFlight.set(false)
        }
    }

    fun dismissBanner() {
        _stateFlow.update { it.copy(isBannerDismissed = true) }
    }

    /**
     * Opens the official signed APK download URL or GitHub Release page in the system browser
     * using standard Intent.ACTION_VIEW (fully Google Play policy compliant — zero
     * REQUEST_INSTALL_PACKAGES permission and zero in-app DCL).
     */
    fun openUpdateUrlInBrowser(context: Context, url: String): Boolean {
        val safeUrl = url.trim().takeIf { it.startsWith("https://") } ?: DEFAULT_RELEASE_PAGE_URL
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun fetchFromManifestJson(): AppUpdateReleaseInfo? {
        return try {
            val req = Request.Builder()
                .url(DEFAULT_MANIFEST_URL)
                .header("Accept", "application/json")
                .header("User-Agent", "TradePulse-Android/${BuildConfig.VERSION_NAME}")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string()?.trim().orEmpty()
                if (body.isBlank() || !body.startsWith("{")) return null
                parseManifestJson(body)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchFromGitHubReleasesApi(onHttpCode: (Int) -> Unit = {}): AppUpdateReleaseInfo? {
        return try {
            val req = Request.Builder()
                .url(DEFAULT_GITHUB_API_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "TradePulse-Android/${BuildConfig.VERSION_NAME}")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                onHttpCode(resp.code)
                if (!resp.isSuccessful) return null
                val body = resp.body?.string()?.trim().orEmpty()
                if (body.isBlank() || !body.startsWith("{")) return null
                parseGitHubReleaseApiJson(body)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchFromGitHubReleasesListApi(onHttpCode: (Int) -> Unit = {}): AppUpdateReleaseInfo? {
        return try {
            val req = Request.Builder()
                .url(DEFAULT_GITHUB_RELEASES_LIST_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "TradePulse-Android/${BuildConfig.VERSION_NAME}")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                onHttpCode(resp.code)
                if (!resp.isSuccessful) return null
                val body = resp.body?.string()?.trim().orEmpty()
                if (body.isBlank() || !body.startsWith("[")) return null
                val arr = org.json.JSONArray(body)
                if (arr.length() == 0) return null
                val first = arr.optJSONObject(0) ?: return null
                parseGitHubReleaseApiJson(first.toString())
            }
        } catch (_: Exception) {
            null
        }
    }

    internal fun parseManifestJson(rawJson: String): AppUpdateReleaseInfo? {
        return try {
            val obj = JSONObject(rawJson)
            val versionName = obj.optString("versionName").trim()
                .ifBlank { obj.optString("tagName").trim().removePrefix("v").removePrefix("V") }
            if (versionName.isBlank()) return null
            val versionCode = obj.optInt("versionCode", -1).takeIf { it > 0 }
            val tagName = obj.optString("tagName").trim().ifBlank { "v$versionName" }
            val changelog = obj.optString("changelog").trim()
            val apkUrl = obj.optString("apkDownloadUrl").trim()
                .takeIf { it.startsWith("https://") } ?: DEFAULT_APK_DOWNLOAD_URL
            val releaseUrl = obj.optString("releaseUrl").trim()
                .takeIf { it.startsWith("https://") } ?: DEFAULT_RELEASE_PAGE_URL
            val publishedAt = obj.optString("publishedAt").trim().takeIf { it.isNotBlank() }
            val apkSha256 = obj.optString("apkSha256").trim()
                .takeIf { it.matches(Regex("^[a-fA-F0-9]{64}$")) }
            val buildType = obj.optString("buildType").trim().takeIf { it.isNotBlank() }

            AppUpdateReleaseInfo(
                versionCode = versionCode,
                versionName = versionName,
                tagName = tagName,
                changelog = changelog,
                apkDownloadUrl = apkUrl,
                releasePageUrl = releaseUrl,
                publishedAt = publishedAt,
                apkSha256 = apkSha256,
                buildType = buildType
            )
        } catch (_: Exception) {
            null
        }
    }

    internal fun parseGitHubReleaseApiJson(rawJson: String): AppUpdateReleaseInfo? {
        return try {
            val obj = JSONObject(rawJson)
            val tagName = obj.optString("tag_name").trim()
            val name = obj.optString("name").trim()
            val body = obj.optString("body").trim()
            val htmlUrl = obj.optString("html_url").trim()
                .takeIf { it.startsWith("https://") } ?: DEFAULT_RELEASE_PAGE_URL
            val publishedAt = obj.optString("published_at").trim().takeIf { it.isNotBlank() }

            val versionName = tagName.removePrefix("v").removePrefix("V").ifBlank {
                extractSemanticVersion(name).orEmpty()
            }
            if (versionName.isBlank()) return null

            val parsedCode = extractBuildCode(name) ?: extractBuildCode(body)

            var apkUrl = DEFAULT_APK_DOWNLOAD_URL
            val assets = obj.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val assetName = asset.optString("name")
                    val dlUrl = asset.optString("browser_download_url")
                    if (assetName.equals(DEFAULT_APK_ASSET_NAME, ignoreCase = true) && dlUrl.startsWith("https://")) {
                        apkUrl = dlUrl
                        break
                    }
                    if (assetName.endsWith(".apk", ignoreCase = true) && dlUrl.startsWith("https://")) {
                        apkUrl = dlUrl
                    }
                }
            }

            val cleanChangelog = body.lines()
                .map { it.trim() }
                .filter { it.isNotBlank() && !it.startsWith("####") }
                .take(4)
                .joinToString("\n")

            AppUpdateReleaseInfo(
                versionCode = parsedCode,
                versionName = versionName,
                tagName = tagName.ifBlank { "v$versionName" },
                changelog = cleanChangelog,
                apkDownloadUrl = apkUrl,
                releasePageUrl = htmlUrl,
                publishedAt = publishedAt
            )
        } catch (_: Exception) {
            null
        }
    }

    internal fun extractBuildCode(text: String): Int? {
        if (text.isBlank()) return null
        val buildRegex = Regex("""(?i)(?:Build\s*#|Version\s*Code[:\s`]*)\s*(\d{1,7})""")
        val match = buildRegex.find(text) ?: return null
        return match.groupValues.getOrNull(1)?.toIntOrNull()?.takeIf { it > 0 }
    }

    private fun extractSemanticVersion(text: String): String? {
        val regex = Regex("""v?(\d+\.\d+(?:\.\d+)?)""")
        return regex.find(text)?.groupValues?.getOrNull(1)
    }

    /**
     * Compares remote release version against the installed app build.
     * Prefers integer versionCode when available, and also falls back to semantic version tuples.
     */
    fun isRemoteNewer(
        currentVersionCode: Int,
        currentVersionName: String,
        remoteVersionCode: Int?,
        remoteVersionName: String
    ): Boolean {
        if (remoteVersionCode != null && remoteVersionCode > 0 && currentVersionCode > 0) {
            if (remoteVersionCode > currentVersionCode) return true
            if (remoteVersionCode < currentVersionCode) return false
        }
        return compareSemVer(remoteVersionName, currentVersionName) > 0
    }

    internal fun compareSemVer(a: String, b: String): Int {
        val partsA = a.trim().removePrefix("v").removePrefix("V")
            .split(".", "-", "+")
            .mapNotNull { it.toIntOrNull() }
        val partsB = b.trim().removePrefix("v").removePrefix("V")
            .split(".", "-", "+")
            .mapNotNull { it.toIntOrNull() }
        val maxLen = maxOf(partsA.size, partsB.size)
        for (i in 0 until maxLen) {
            val va = partsA.getOrElse(i) { 0 }
            val vb = partsB.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }

    /** Reset helper for unit tests only. */
    internal fun resetForTesting(state: AppUpdateState = AppUpdateState()) {
        _stateFlow.value = state
    }
}
