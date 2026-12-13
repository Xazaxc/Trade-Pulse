package com.example.domain

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

enum class AppUpdateStatus {
    IDLE,
    CHECKING,
    UP_TO_DATE,
    UPDATE_AVAILABLE,
    ERROR
}

enum class SigningCompatibility {
    COMPATIBLE,
    MISMATCH_MIGRATION_NEEDED,
    UNKNOWN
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
    val signingSha1: String? = null,
    val buildType: String? = null,
    val updatedItems: List<String> = emptyList(),
    val newItems: List<String> = emptyList()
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
                val manifestRelease = fetchFromManifestJson()
                val apiRelease = fetchFromGitHubReleasesApi { code -> lastHttpCode = code }
                    ?: fetchFromGitHubReleasesListApi { code -> lastHttpCode = code }
                pickNewestRelease(manifestRelease, apiRelease)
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

    private val TRUSTED_RELEASE_DOWNLOAD_HOSTS = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "github-releases.githubusercontent.com"
    )

    internal fun isTrustedGitHubReleaseUrl(rawUrl: String): Boolean {
        val parsed = rawUrl.trim().toHttpUrlOrNull() ?: return false
        if (!parsed.isHttps) return false
        if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) return false
        val host = parsed.host.lowercase()
        if (host !in TRUSTED_RELEASE_DOWNLOAD_HOSTS) return false
        if (host == "github.com") {
            val expectedPrefix = "/$DEFAULT_REPO_SLUG/releases/".lowercase()
            if (!parsed.encodedPath.lowercase().startsWith(expectedPrefix)) return false
        }
        return true
    }

    internal fun isSafeExternalHttpsUrl(rawUrl: String): Boolean {
        val parsed = rawUrl.trim().toHttpUrlOrNull() ?: return false
        if (!parsed.isHttps) return false
        if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) return false
        val host = parsed.host.lowercase()
        if (host.isBlank() || host == "localhost" || host.endsWith(".local")) return false
        if (host == "127.0.0.1" || host == "::1" || host == "0.0.0.0") return false
        if (host.startsWith("10.") || host.startsWith("192.168.") || host.startsWith("169.254.")) return false
        if (host.startsWith("172.")) {
            val secondOctet = host.removePrefix("172.").substringBefore('.').toIntOrNull()
            if (secondOctet != null && secondOctet in 16..31) return false
        }
        return true
    }

    /**
     * Opens an untrusted external article/reference URL safely in the system browser,
     * strictly allowing HTTPS URLs on public hosts and blocking javascript:, file:,
     * intent:, http:, and private/loopback network addresses.
     */
    fun openSafeExternalHttpsUrl(context: Context, rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (!isSafeExternalHttpsUrl(trimmed)) return false
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(trimmed)).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Opens the official signed APK download URL or GitHub Release page in the system browser
     * using standard Intent.ACTION_VIEW (fully Google Play policy compliant — zero
     * REQUEST_INSTALL_PACKAGES permission and zero in-app DCL).
     */
    fun openUpdateUrlInBrowser(context: Context, url: String): Boolean {
        val trimmed = url.trim()
        val safeUrl = if (isTrustedGitHubReleaseUrl(trimmed)) trimmed else DEFAULT_RELEASE_PAGE_URL
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    internal fun pickNewestRelease(
        manifest: AppUpdateReleaseInfo?,
        api: AppUpdateReleaseInfo?
    ): AppUpdateReleaseInfo? {
        if (manifest == null) return api
        if (api == null) return manifest
        val apiNewer = isRemoteNewer(
            currentVersionCode = manifest.versionCode ?: 0,
            currentVersionName = manifest.versionName,
            remoteVersionCode = api.versionCode,
            remoteVersionName = api.versionName
        )
        if (apiNewer) {
            return api
        }
        // Same or newer manifest: preserve manifest SHA-256 / signingSha1 / structured bullets and backfill from API if needed
        return manifest.copy(
            signingSha1 = manifest.signingSha1 ?: api.signingSha1,
            updatedItems = manifest.updatedItems.ifEmpty { api.updatedItems },
            newItems = manifest.newItems.ifEmpty { api.newItems },
            changelog = manifest.changelog.ifBlank { api.changelog }
        )
    }

    internal fun normalizeSha1Fingerprint(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim().replace(":", "").replace(" ", "").lowercase()
        return cleaned.takeIf { it.matches(Regex("^[a-f0-9]{40}$")) }
    }

    fun evaluateSigningCompatibility(
        installedSha1: String?,
        remoteSha1: String?
    ): SigningCompatibility {
        val local = normalizeSha1Fingerprint(installedSha1) ?: return SigningCompatibility.UNKNOWN
        val remote = normalizeSha1Fingerprint(remoteSha1) ?: return SigningCompatibility.UNKNOWN
        return if (local == remote) {
            SigningCompatibility.COMPATIBLE
        } else {
            SigningCompatibility.MISMATCH_MIGRATION_NEEDED
        }
    }

    fun getInstalledSigningSha1(context: Context): String? {
        return try {
            val pm = context.packageManager
            val pkgName = context.packageName
            val certBytes: ByteArray? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val pkgInfo = pm.getPackageInfo(pkgName, PackageManager.GET_SIGNING_CERTIFICATES)
                val signingInfo = pkgInfo.signingInfo
                val sigs = if (signingInfo?.hasMultipleSigners() == true) {
                    signingInfo.apkContentsSigners
                } else {
                    signingInfo?.signingCertificateHistory ?: signingInfo?.apkContentsSigners
                }
                sigs?.firstOrNull()?.toByteArray()
            } else {
                @Suppress("DEPRECATION")
                val pkgInfo = pm.getPackageInfo(pkgName, PackageManager.GET_SIGNATURES)
                @Suppress("DEPRECATION")
                pkgInfo.signatures?.firstOrNull()?.toByteArray()
            }
            if (certBytes == null || certBytes.isEmpty()) return null
            val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
            digest.joinToString(separator = "") { byte -> "%02x".format(byte) }
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchFromManifestJson(): AppUpdateReleaseInfo? {
        return try {
            val cacheBustedUrl = "$DEFAULT_MANIFEST_URL?t=${System.currentTimeMillis() / 1000L}"
            val req = Request.Builder()
                .url(cacheBustedUrl)
                .cacheControl(CacheControl.FORCE_NETWORK)
                .header("Cache-Control", "no-cache, no-store")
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
                .cacheControl(CacheControl.FORCE_NETWORK)
                .header("Cache-Control", "no-cache")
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
                .cacheControl(CacheControl.FORCE_NETWORK)
                .header("Cache-Control", "no-cache")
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
                .takeIf { isTrustedGitHubReleaseUrl(it) } ?: DEFAULT_APK_DOWNLOAD_URL
            val releaseUrl = obj.optString("releaseUrl").trim()
                .takeIf { isTrustedGitHubReleaseUrl(it) } ?: DEFAULT_RELEASE_PAGE_URL
            val publishedAt = obj.optString("publishedAt").trim().takeIf { it.isNotBlank() }
            val apkSha256 = obj.optString("apkSha256").trim()
                .takeIf { it.matches(Regex("^[a-fA-F0-9]{64}$")) }
            val signingSha1 = normalizeSha1Fingerprint(obj.optString("signingSha1"))
            val buildType = obj.optString("buildType").trim().takeIf { it.isNotBlank() }
            val updatedItems = parseStringList(obj.optJSONArray("updatedItems"))
            val newItems = parseStringList(obj.optJSONArray("newItems"))

            AppUpdateReleaseInfo(
                versionCode = versionCode,
                versionName = versionName,
                tagName = tagName,
                changelog = changelog,
                apkDownloadUrl = apkUrl,
                releasePageUrl = releaseUrl,
                publishedAt = publishedAt,
                apkSha256 = apkSha256,
                signingSha1 = signingSha1,
                buildType = buildType,
                updatedItems = updatedItems,
                newItems = newItems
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
                .takeIf { isTrustedGitHubReleaseUrl(it) } ?: DEFAULT_RELEASE_PAGE_URL
            val publishedAt = obj.optString("published_at").trim().takeIf { it.isNotBlank() }

            val versionName = tagName.removePrefix("v").removePrefix("V").ifBlank {
                extractSemanticVersion(name).orEmpty()
            }
            if (versionName.isBlank()) return null

            val parsedCode = extractBuildCode(name) ?: extractBuildCode(body)
            val parsedSigningSha1 = extractSigningSha1(body)

            var apkUrl = DEFAULT_APK_DOWNLOAD_URL
            val assets = obj.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val assetName = asset.optString("name")
                    val dlUrl = asset.optString("browser_download_url")
                    if (assetName.equals(DEFAULT_APK_ASSET_NAME, ignoreCase = true) && isTrustedGitHubReleaseUrl(dlUrl)) {
                        apkUrl = dlUrl
                        break
                    }
                    if (assetName.endsWith(".apk", ignoreCase = true) && isTrustedGitHubReleaseUrl(dlUrl)) {
                        apkUrl = dlUrl
                    }
                }
            }

            val cleanChangelog = body.lines()
                .map { it.trim() }
                .filter { it.isNotBlank() && !it.startsWith("####") }
                .take(4)
                .joinToString("\n")
            val (parsedUpdated, parsedNew) = parseReleaseNotesBullets(body)

            AppUpdateReleaseInfo(
                versionCode = parsedCode,
                versionName = versionName,
                tagName = tagName.ifBlank { "v$versionName" },
                changelog = cleanChangelog,
                apkDownloadUrl = apkUrl,
                releasePageUrl = htmlUrl,
                publishedAt = publishedAt,
                signingSha1 = parsedSigningSha1,
                updatedItems = parsedUpdated,
                newItems = parsedNew
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun parseStringList(arr: org.json.JSONArray?): List<String> {
        if (arr == null || arr.length() == 0) return emptyList()
        return buildList {
            for (i in 0 until minOf(arr.length(), 8)) {
                val item = arr.optString(i).trim()
                if (item.isNotBlank()) add(item.take(180))
            }
        }
    }

    private fun parseReleaseNotesBullets(body: String): Pair<List<String>, List<String>> {
        if (body.isBlank()) return emptyList<String>() to emptyList()
        val updated = mutableListOf<String>()
        val newItems = mutableListOf<String>()
        var mode = 0 // 1 = updated, 2 = new
        for (rawLine in body.lines()) {
            val line = rawLine.trim()
            if (line.isBlank()) continue
            val lower = line.lowercase()
            if (line.startsWith("#")) {
                mode = when {
                    lower.contains("yang baru") || lower.contains("what's new") || lower.contains("fitur baru") -> 2
                    lower.contains("diperbarui") || lower.contains("updated") || lower.contains("highlights") -> 1
                    else -> 0
                }
                continue
            }
            if (mode != 0 && (line.startsWith("- ") || line.startsWith("* ") || line.startsWith("• "))) {
                val cleaned = line.drop(2).replace("**", "").trim()
                if (cleaned.isNotBlank()) {
                    if (mode == 1 && updated.size < 6) updated.add(cleaned.take(180))
                    else if (mode == 2 && newItems.size < 6) newItems.add(cleaned.take(180))
                }
            }
        }
        return updated to newItems
    }

    internal fun extractBuildCode(text: String): Int? {
        if (text.isBlank()) return null
        val buildRegex = Regex("""(?i)(?:Build\s*#|Version\s*Code[:\s`]*)\s*(\d{1,7})""")
        val match = buildRegex.find(text) ?: return null
        return match.groupValues.getOrNull(1)?.toIntOrNull()?.takeIf { it > 0 }
    }

    internal fun extractSigningSha1(text: String): String? {
        if (text.isBlank()) return null
        val shaRegex = Regex("""(?i)Signing\s*SHA-?1[:\s`*]*([0-9a-fA-F:]{40,59})""")
        val match = shaRegex.find(text) ?: return null
        return normalizeSha1Fingerprint(match.groupValues.getOrNull(1))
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
