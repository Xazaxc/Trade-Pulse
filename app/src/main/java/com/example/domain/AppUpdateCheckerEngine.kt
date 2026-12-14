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
    val isBannerDismissed: Boolean = false,
    val dismissedReleaseKey: String? = null
)

/**
 * Policy-compliant Over-The-Air (OTA) release checker backed by GitHub Releases.
 *
 * Security & Google Play Policy guarantees:
 * - Zero REQUEST_INSTALL_PACKAGES permission and zero in-app binary execution / DCL.
 * - Checks version metadata over HTTPS on Dispatchers.IO (0 ms Main thread blocking) using
 *   redundant GitHub channels (rate-limit-free /releases/latest redirect + tag-pinned manifest,
 *   releases.atom feed, and GitHub Releases REST API) so updates stay synced even under
 *   cellular CGNAT API rate limits or CDN cache lag.
 * - Delegates APK download to the device's system browser via standard Intent.ACTION_VIEW,
 *   preserving local Room/Settings data (same permanent signing keystore).
 */
object AppUpdateCheckerEngine {

    const val DEFAULT_REPO_SLUG = "Xazaxc/Trade-Pulse"
    const val DEFAULT_APK_ASSET_NAME = "TradePulse-latest.apk"
    const val DEFAULT_MANIFEST_URL =
        "https://github.com/$DEFAULT_REPO_SLUG/releases/latest/download/latest-version.json"
    const val DEFAULT_GITHUB_API_URL =
        "https://api.github.com/repos/$DEFAULT_REPO_SLUG/releases/latest"
    const val DEFAULT_GITHUB_RELEASES_LIST_URL =
        "https://api.github.com/repos/$DEFAULT_REPO_SLUG/releases?per_page=5"
    const val DEFAULT_RELEASES_ATOM_URL =
        "https://github.com/$DEFAULT_REPO_SLUG/releases.atom"
    const val DEFAULT_APK_DOWNLOAD_URL =
        "https://github.com/$DEFAULT_REPO_SLUG/releases/latest/download/$DEFAULT_APK_ASSET_NAME"
    const val DEFAULT_RELEASE_PAGE_URL =
        "https://github.com/$DEFAULT_REPO_SLUG/releases/latest"

    private const val AUTO_CHECK_COOLDOWN_MS = 2L * 60L * 1000L // 2 minutes for timely release sync

    private val checkInFlight = AtomicBoolean(false)

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(22, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private val noRedirectHttpClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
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
                val candidates = mutableListOf<AppUpdateReleaseInfo>()

                // 1. Rate-limit-free /releases/latest redirect -> exact tag-pinned latest-version.json (bypasses stale /latest CDN)
                val redirectTag = resolveLatestReleaseTagViaRedirect()
                val tagPinnedManifest = redirectTag?.let { fetchManifestForTag(it) }
                if (tagPinnedManifest != null) {
                    candidates.add(tagPinnedManifest)
                }

                // 2. Direct /releases/latest/download/latest-version.json
                val latestManifest = if (tagPinnedManifest == null) fetchFromManifestJson() else null
                if (latestManifest != null) {
                    candidates.add(latestManifest)
                }

                // 3. Rate-limit-free GitHub Releases Atom feed (works even when api.github.com returns 403 rate-limited on CGNAT)
                val atomRelease = fetchFromReleasesAtomFeed()
                if (atomRelease != null) {
                    candidates.add(atomRelease)
                    if (!atomRelease.tagName.equals(redirectTag, ignoreCase = true)) {
                        fetchManifestForTag(atomRelease.tagName)?.let { candidates.add(it) }
                    }
                }

                // 4. GitHub Releases REST API (latest + recent 5 non-draft releases)
                val apiRelease = fetchFromGitHubReleasesApi { code -> lastHttpCode = code }
                    ?: fetchFromGitHubReleasesListApi { code -> lastHttpCode = code }
                if (apiRelease != null) {
                    candidates.add(apiRelease)
                    if (!apiRelease.tagName.equals(redirectTag, ignoreCase = true) &&
                        !apiRelease.tagName.equals(atomRelease?.tagName, ignoreCase = true)
                    ) {
                        fetchManifestForTag(apiRelease.tagName)?.let { candidates.add(it) }
                    }
                }

                // 5. Fallback from resolved redirect tag if manifest/atom/api all failed
                if (candidates.isEmpty() && redirectTag != null) {
                    buildReleaseInfoFromTag(redirectTag)?.let { candidates.add(it) }
                }

                pickNewestRelease(candidates)
            }

            if (releaseInfo == null) {
                val friendlyError = when (lastHttpCode) {
                    404 -> "Belum ada rilis APK di GitHub Releases (atau repo masih Private). Jalankan workflow Build & Auto-Release terlebih dahulu."
                    403, 429 -> "Batas permintaan GitHub sementara penuh. Coba lagi sebentar lagi atau buka halaman Rilis GitHub."
                    else -> "Gagal memeriksa rilis terbaru dari GitHub. Periksa koneksi internet Anda."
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
                val releaseKey = releaseIdentityKey(releaseInfo)
                val prev = _stateFlow.value
                val shouldKeepDismissed = !force &&
                    newer &&
                    prev.isBannerDismissed &&
                    prev.dismissedReleaseKey == releaseKey
                val nextState = prev.copy(
                    currentVersionName = currentVersionName,
                    currentVersionCode = currentVersionCode,
                    status = nextStatus,
                    latestRelease = releaseInfo,
                    apkDownloadUrl = releaseInfo.apkDownloadUrl.ifBlank { DEFAULT_APK_DOWNLOAD_URL },
                    releasePageUrl = releaseInfo.releasePageUrl.ifBlank { DEFAULT_RELEASE_PAGE_URL },
                    lastCheckedEpochMs = System.currentTimeMillis(),
                    errorMessage = null,
                    isBannerDismissed = shouldKeepDismissed,
                    dismissedReleaseKey = if (shouldKeepDismissed) prev.dismissedReleaseKey else null
                )
                _stateFlow.value = nextState
                nextState
            }
        } catch (e: Exception) {
            val errState = _stateFlow.value.copy(
                status = AppUpdateStatus.ERROR,
                lastCheckedEpochMs = System.currentTimeMillis(),
                errorMessage = e.localizedMessage?.take(120)
                    ?: "Tidak dapat menjangkau server pembaruan GitHub."
            )
            _stateFlow.value = errState
            errState
        } finally {
            checkInFlight.set(false)
        }
    }

    fun dismissBanner() {
        _stateFlow.update { state ->
            state.copy(
                isBannerDismissed = true,
                dismissedReleaseKey = state.latestRelease?.let(::releaseIdentityKey) ?: state.dismissedReleaseKey
            )
        }
    }

    private fun releaseIdentityKey(info: AppUpdateReleaseInfo): String =
        "${info.versionCode ?: 0}:${info.tagName.lowercase()}"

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
    ): AppUpdateReleaseInfo? = pickNewestRelease(listOfNotNull(manifest, api))

    internal fun pickNewestRelease(
        candidates: List<AppUpdateReleaseInfo>
    ): AppUpdateReleaseInfo? {
        if (candidates.isEmpty()) return null
        var winner = candidates.first()
        for (i in 1 until candidates.size) {
            val candidate = candidates[i]
            val candidateNewer = isRemoteNewer(
                currentVersionCode = winner.versionCode ?: 0,
                currentVersionName = winner.versionName,
                remoteVersionCode = candidate.versionCode,
                remoteVersionName = candidate.versionName
            )
            val winnerNewer = isRemoteNewer(
                currentVersionCode = candidate.versionCode ?: 0,
                currentVersionName = candidate.versionName,
                remoteVersionCode = winner.versionCode,
                remoteVersionName = winner.versionName
            )
            winner = when {
                candidateNewer -> candidate
                !winnerNewer -> mergeSameReleaseInfo(primary = winner, secondary = candidate)
                else -> winner
            }
        }
        // Backfill rich metadata from any other candidate representing the exact same release tag or versionCode
        var enriched = winner
        candidates.forEach { other ->
            if (other !== winner && isSameRelease(enriched, other)) {
                enriched = mergeSameReleaseInfo(primary = enriched, secondary = other)
            }
        }
        return enriched
    }

    private fun isSameRelease(a: AppUpdateReleaseInfo, b: AppUpdateReleaseInfo): Boolean {
        if (a.versionCode != null && b.versionCode != null && a.versionCode == b.versionCode) return true
        return a.tagName.equals(b.tagName, ignoreCase = true) ||
            compareSemVer(a.versionName, b.versionName) == 0
    }

    private fun mergeSameReleaseInfo(
        primary: AppUpdateReleaseInfo,
        secondary: AppUpdateReleaseInfo
    ): AppUpdateReleaseInfo {
        val preferredDownloadUrl = when {
            primary.apkDownloadUrl.contains("/releases/download/") -> primary.apkDownloadUrl
            secondary.apkDownloadUrl.contains("/releases/download/") -> secondary.apkDownloadUrl
            else -> primary.apkDownloadUrl.ifBlank { secondary.apkDownloadUrl }
        }
        val preferredReleaseUrl = when {
            primary.releasePageUrl.contains("/releases/tag/") -> primary.releasePageUrl
            secondary.releasePageUrl.contains("/releases/tag/") -> secondary.releasePageUrl
            else -> primary.releasePageUrl.ifBlank { secondary.releasePageUrl }
        }
        return primary.copy(
            versionCode = primary.versionCode ?: secondary.versionCode,
            apkSha256 = primary.apkSha256 ?: secondary.apkSha256,
            signingSha1 = primary.signingSha1 ?: secondary.signingSha1,
            buildType = primary.buildType ?: secondary.buildType,
            publishedAt = primary.publishedAt ?: secondary.publishedAt,
            apkDownloadUrl = preferredDownloadUrl,
            releasePageUrl = preferredReleaseUrl,
            updatedItems = primary.updatedItems.ifEmpty { secondary.updatedItems },
            newItems = primary.newItems.ifEmpty { secondary.newItems },
            changelog = primary.changelog.ifBlank { secondary.changelog }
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

    private fun resolveLatestReleaseTagViaRedirect(): String? {
        return try {
            val req = Request.Builder()
                .url(DEFAULT_RELEASE_PAGE_URL)
                .cacheControl(CacheControl.FORCE_NETWORK)
                .header("User-Agent", "TradePulse-Android/${BuildConfig.VERSION_NAME}")
                .build()
            noRedirectHttpClient.newCall(req).execute().use { resp ->
                val location = resp.header("Location")?.trim().orEmpty()
                extractTagFromReleaseUrl(location)
            }
        } catch (_: Exception) {
            null
        }
    }

    internal fun extractTagFromReleaseUrl(rawUrl: String): String? {
        val marker = "/releases/tag/"
        val idx = rawUrl.indexOf(marker, ignoreCase = true)
        if (idx < 0) return null
        val tail = rawUrl.substring(idx + marker.length)
            .substringBefore('?')
            .substringBefore('#')
            .substringBefore('/')
            .trim()
        return tail.takeIf { it.isNotBlank() && it.matches(Regex("^[A-Za-z0-9._-]{1,48}$")) }
    }

    private fun buildReleaseInfoFromTag(tag: String): AppUpdateReleaseInfo? {
        val versionName = tag.removePrefix("v").removePrefix("V").trim()
        if (versionName.isBlank()) return null
        return AppUpdateReleaseInfo(
            versionCode = null,
            versionName = versionName,
            tagName = tag,
            changelog = "",
            apkDownloadUrl = "https://github.com/$DEFAULT_REPO_SLUG/releases/download/$tag/$DEFAULT_APK_ASSET_NAME",
            releasePageUrl = "https://github.com/$DEFAULT_REPO_SLUG/releases/tag/$tag"
        )
    }

    private fun fetchManifestForTag(tag: String): AppUpdateReleaseInfo? {
        if (!tag.matches(Regex("^[A-Za-z0-9._-]{1,48}$"))) return null
        val url = "https://github.com/$DEFAULT_REPO_SLUG/releases/download/$tag/latest-version.json"
        return fetchManifestFromUrl(url)
    }

    private fun fetchFromManifestJson(): AppUpdateReleaseInfo? =
        fetchManifestFromUrl(DEFAULT_MANIFEST_URL)

    private fun fetchManifestFromUrl(url: String): AppUpdateReleaseInfo? {
        return try {
            val req = Request.Builder()
                .url(url)
                .cacheControl(CacheControl.FORCE_NETWORK)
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

    private fun fetchFromReleasesAtomFeed(): AppUpdateReleaseInfo? {
        return try {
            val req = Request.Builder()
                .url(DEFAULT_RELEASES_ATOM_URL)
                .cacheControl(CacheControl.FORCE_NETWORK)
                .header("Accept", "application/atom+xml, application/xml, text/xml")
                .header("User-Agent", "TradePulse-Android/${BuildConfig.VERSION_NAME}")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string()?.trim().orEmpty()
                if (body.isBlank() || !body.contains("<entry", ignoreCase = true)) return null
                parseReleasesAtomXml(body)
            }
        } catch (_: Exception) {
            null
        }
    }

    internal fun parseReleasesAtomXml(rawXml: String): AppUpdateReleaseInfo? {
        val entryRegex = Regex("""(?is)<entry\b[^>]*>(.*?)</entry>""")
        val candidates = mutableListOf<AppUpdateReleaseInfo>()
        for (match in entryRegex.findAll(rawXml).take(6)) {
            val entry = match.groupValues[1]
            val linkHref = Regex("""(?is)<link[^>]*\bhref\s*=\s*["']([^"']+)["']""")
                .find(entry)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            val tag = extractTagFromReleaseUrl(linkHref)
                ?: Regex("""(?is)<id>[^<]*/([^/<]+)</id>""").find(entry)?.groupValues?.getOrNull(1)?.trim()
                ?: continue
            val title = decodeXmlEntities(
                Regex("""(?is)<title[^>]*>(.*?)</title>""").find(entry)?.groupValues?.getOrNull(1).orEmpty()
            ).trim()
            val updated = Regex("""(?is)<updated[^>]*>(.*?)</updated>""")
                .find(entry)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
            val rawContent = Regex("""(?is)<content[^>]*>(.*?)</content>""")
                .find(entry)?.groupValues?.getOrNull(1).orEmpty()
            val plainContent = stripHtmlToLines(decodeXmlEntities(rawContent))

            val versionName = tag.removePrefix("v").removePrefix("V").ifBlank {
                extractSemanticVersion(title).orEmpty()
            }
            if (versionName.isBlank()) continue
            val parsedCode = extractBuildCode(title) ?: extractBuildCode(plainContent)
            val parsedSha1 = extractSigningSha1(plainContent)
            val (parsedUpdated, parsedNew) = parseReleaseNotesBullets(plainContent)
            val releaseUrl = linkHref.takeIf { isTrustedGitHubReleaseUrl(it) }
                ?: "https://github.com/$DEFAULT_REPO_SLUG/releases/tag/$tag"
            val apkUrl = "https://github.com/$DEFAULT_REPO_SLUG/releases/download/$tag/$DEFAULT_APK_ASSET_NAME"
            val cleanChangelog = plainContent.lines()
                .map { it.trim() }
                .filter { it.isNotBlank() && !it.startsWith("#") }
                .take(4)
                .joinToString("\n")

            candidates.add(
                AppUpdateReleaseInfo(
                    versionCode = parsedCode,
                    versionName = versionName,
                    tagName = tag,
                    changelog = cleanChangelog,
                    apkDownloadUrl = apkUrl,
                    releasePageUrl = releaseUrl,
                    publishedAt = updated,
                    signingSha1 = parsedSha1,
                    updatedItems = parsedUpdated,
                    newItems = parsedNew
                )
            )
        }
        return pickNewestRelease(candidates)
    }

    private fun decodeXmlEntities(input: String): String = input
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")

    private fun stripHtmlToLines(html: String): String {
        if (html.isBlank()) return ""
        return html
            .replace(Regex("""(?i)<h[1-6][^>]*>"""), "\n#### ")
            .replace(Regex("""(?i)</h[1-6]>"""), "\n")
            .replace(Regex("""(?i)<li[^>]*>"""), "\n- ")
            .replace(Regex("""(?i)<(?:br|/p|/div|/li)\b[^>]*>"""), "\n")
            .replace(Regex("""<[^>]+>"""), "")
            .replace("\r\n", "\n")
            .lines()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .joinToString("\n")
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
                val parsed = mutableListOf<AppUpdateReleaseInfo>()
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    if (item.optBoolean("draft", false)) continue
                    parseGitHubReleaseApiJson(item.toString())?.let { parsed.add(it) }
                }
                pickNewestRelease(parsed)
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
        val buildRegex = Regex("""(?i)(?:Build\s*#|Version\s*Code[:\s`*]*)\s*(\d{1,7})""")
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
