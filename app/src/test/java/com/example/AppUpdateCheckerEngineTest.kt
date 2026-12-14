package com.example

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import com.example.domain.AppUpdateCheckerEngine
import com.example.domain.AppUpdateReleaseInfo
import com.example.domain.AppUpdateState
import com.example.domain.AppUpdateStatus
import com.example.domain.SigningCompatibility
import com.example.ui.components.OtaUpdateFloatingBanner
import com.example.ui.components.SettingsAppUpdateCard
import com.example.ui.components.SettingsAppUpdateSection
import com.example.ui.theme.TradePulseTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppUpdateCheckerEngineTest {

    @get:Rule
    val composeRule = createComposeRule()

    @After
    fun tearDown() {
        AppUpdateCheckerEngine.resetForTesting()
    }

    @Test
    fun parseManifestJson_parsesValidManifestCompletely() {
        val json = """
            {
              "versionCode": 42,
              "versionName": "1.2.15",
              "tagName": "v1.2.15",
              "buildType": "release",
              "apkSha256": "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
              "changelog": "Perbaikan UI iOS Portofolio & OTA Update",
              "apkDownloadUrl": "https://github.com/Xazaxc/Trade-Pulse/releases/download/v1.2.15/TradePulse-latest.apk",
              "releaseUrl": "https://github.com/Xazaxc/Trade-Pulse/releases/tag/v1.2.15",
              "publishedAt": "2026-12-06T12:00:00Z"
            }
        """.trimIndent()

        val parsed = AppUpdateCheckerEngine.parseManifestJson(json)
        assertNotNull(parsed)
        assertEquals(42, parsed?.versionCode)
        assertEquals("1.2.15", parsed?.versionName)
        assertEquals("v1.2.15", parsed?.tagName)
        assertEquals("release", parsed?.buildType)
        assertEquals(
            "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
            parsed?.apkSha256
        )
        assertEquals("Perbaikan UI iOS Portofolio & OTA Update", parsed?.changelog)
        assertEquals(
            "https://github.com/Xazaxc/Trade-Pulse/releases/download/v1.2.15/TradePulse-latest.apk",
            parsed?.apkDownloadUrl
        )
        assertEquals("https://github.com/Xazaxc/Trade-Pulse/releases/tag/v1.2.15", parsed?.releasePageUrl)
        assertEquals("2026-12-06T12:00:00Z", parsed?.publishedAt)
    }

    @Test
    fun parseManifestJson_sanitizesNonHttpsUrlsAndRejectsInvalidJson() {
        val insecureJson = """
            {
              "versionCode": 10,
              "versionName": "1.1.9",
              "apkDownloadUrl": "http://insecure.example.com/app.apk",
              "releaseUrl": "javascript:alert(1)"
            }
        """.trimIndent()

        val parsed = AppUpdateCheckerEngine.parseManifestJson(insecureJson)
        assertNotNull(parsed)
        assertEquals(AppUpdateCheckerEngine.DEFAULT_APK_DOWNLOAD_URL, parsed?.apkDownloadUrl)
        assertEquals(AppUpdateCheckerEngine.DEFAULT_RELEASE_PAGE_URL, parsed?.releasePageUrl)
        assertNull(AppUpdateCheckerEngine.parseManifestJson("not-json"))
        assertNull(AppUpdateCheckerEngine.parseManifestJson("""{"versionCode": 10}"""))

        // Reject untrusted HTTPS domains and embedded credentials for APK downloads
        assertFalse(AppUpdateCheckerEngine.isTrustedGitHubReleaseUrl("https://evil.example.com/TradePulse-latest.apk"))
        assertFalse(AppUpdateCheckerEngine.isTrustedGitHubReleaseUrl("https://github.com/other/repo/releases/latest/download/app.apk"))
        assertFalse(AppUpdateCheckerEngine.isTrustedGitHubReleaseUrl("https://user:pass@github.com/Xazaxc/Trade-Pulse/releases/latest"))
        assertTrue(AppUpdateCheckerEngine.isTrustedGitHubReleaseUrl("https://github.com/Xazaxc/Trade-Pulse/releases/download/v2.0.1/TradePulse-latest.apk"))
        assertTrue(AppUpdateCheckerEngine.isTrustedGitHubReleaseUrl("https://objects.githubusercontent.com/github-production-release-asset/app.apk"))

        // Safe external HTTPS URL checks block non-HTTPS, credentials, and private/loopback hosts
        assertTrue(AppUpdateCheckerEngine.isSafeExternalHttpsUrl("https://www.reuters.com/markets/stocks"))
        assertFalse(AppUpdateCheckerEngine.isSafeExternalHttpsUrl("http://www.reuters.com/markets"))
        assertFalse(AppUpdateCheckerEngine.isSafeExternalHttpsUrl("javascript:alert(1)"))
        assertFalse(AppUpdateCheckerEngine.isSafeExternalHttpsUrl("file:///etc/passwd"))
        assertFalse(AppUpdateCheckerEngine.isSafeExternalHttpsUrl("https://127.0.0.1/admin"))
        assertFalse(AppUpdateCheckerEngine.isSafeExternalHttpsUrl("https://192.168.1.1/router"))

        // Reconciling stale manifest vs newer GitHub API picks the newer build
        val staleManifest = AppUpdateReleaseInfo(
            versionCode = 120,
            versionName = "1.1.40",
            tagName = "v1.1.40",
            changelog = "Old",
            apkDownloadUrl = AppUpdateCheckerEngine.DEFAULT_APK_DOWNLOAD_URL,
            releasePageUrl = AppUpdateCheckerEngine.DEFAULT_RELEASE_PAGE_URL
        )
        val newerApi = AppUpdateReleaseInfo(
            versionCode = 205,
            versionName = "2.0.5",
            tagName = "v2.0.5",
            changelog = "New Release",
            apkDownloadUrl = "https://github.com/Xazaxc/Trade-Pulse/releases/download/v2.0.5/TradePulse-latest.apk",
            releasePageUrl = "https://github.com/Xazaxc/Trade-Pulse/releases/tag/v2.0.5"
        )
        assertEquals(205, AppUpdateCheckerEngine.pickNewestRelease(staleManifest, newerApi)?.versionCode)
    }

    @Test
    fun parseGitHubReleaseApiJson_extractsBuildCodeApkAssetAndChangelog() {
        val githubJson = """
            {
              "tag_name": "v1.1.48",
              "name": "Trade Pulse v1.1.48 (Build #77)",
              "html_url": "https://github.com/Xazaxc/Trade-Pulse/releases/tag/v1.1.48",
              "published_at": "2026-12-06T10:30:00Z",
              "body": "#### Highlights\n- Peningkatan kecepatan chart\n- Kalibrasi algoritma kuantitatif",
              "assets": [
                {
                  "name": "latest-version.json",
                  "browser_download_url": "https://github.com/Xazaxc/Trade-Pulse/releases/download/v1.1.48/latest-version.json"
                },
                {
                  "name": "TradePulse-latest.apk",
                  "browser_download_url": "https://github.com/Xazaxc/Trade-Pulse/releases/download/v1.1.48/TradePulse-latest.apk"
                }
              ]
            }
        """.trimIndent()

        val parsed = AppUpdateCheckerEngine.parseGitHubReleaseApiJson(githubJson)
        assertNotNull(parsed)
        assertEquals(77, parsed?.versionCode)
        assertEquals("1.1.48", parsed?.versionName)
        assertEquals("v1.1.48", parsed?.tagName)
        assertEquals(
            "https://github.com/Xazaxc/Trade-Pulse/releases/download/v1.1.48/TradePulse-latest.apk",
            parsed?.apkDownloadUrl
        )
        assertTrue(parsed?.changelog.orEmpty().contains("Kalibrasi algoritma kuantitatif"))
        assertFalse(parsed?.changelog.orEmpty().contains("####"))
    }

    @Test
    fun isRemoteNewer_andCompareSemVer_handleVersionCodeAndSemVerCorrectly() {
        assertTrue(
            AppUpdateCheckerEngine.isRemoteNewer(
                currentVersionCode = 10,
                currentVersionName = "1.1.10",
                remoteVersionCode = 11,
                remoteVersionName = "1.1.10"
            )
        )
        assertFalse(
            AppUpdateCheckerEngine.isRemoteNewer(
                currentVersionCode = 12,
                currentVersionName = "1.1.12",
                remoteVersionCode = 11,
                remoteVersionName = "1.2.0"
            )
        )
        assertTrue(
            AppUpdateCheckerEngine.isRemoteNewer(
                currentVersionCode = 10,
                currentVersionName = "1.1.9",
                remoteVersionCode = null,
                remoteVersionName = "1.1.10"
            )
        )
        assertFalse(
            AppUpdateCheckerEngine.isRemoteNewer(
                currentVersionCode = 10,
                currentVersionName = "1.1.10",
                remoteVersionCode = 10,
                remoteVersionName = "1.1.10"
            )
        )
        assertTrue(AppUpdateCheckerEngine.compareSemVer("1.2.0", "1.1.99") > 0)
        assertEquals(0, AppUpdateCheckerEngine.compareSemVer("v1.1.0", "1.1"))
    }

    @Test
    fun extractBuildCode_andDismissBanner_behaveAsExpected() {
        assertEquals(105, AppUpdateCheckerEngine.extractBuildCode("Trade Pulse v1.1.50 (Build #105)"))
        assertEquals(98, AppUpdateCheckerEngine.extractBuildCode("Version Code: `98`"))
        assertNull(AppUpdateCheckerEngine.extractBuildCode("No build number here"))

        AppUpdateCheckerEngine.resetForTesting(
            AppUpdateState(
                status = AppUpdateStatus.UPDATE_AVAILABLE,
                latestRelease = AppUpdateReleaseInfo(
                    versionCode = 99,
                    versionName = "1.9.0",
                    tagName = "v1.9.0",
                    changelog = "Test",
                    apkDownloadUrl = AppUpdateCheckerEngine.DEFAULT_APK_DOWNLOAD_URL,
                    releasePageUrl = AppUpdateCheckerEngine.DEFAULT_RELEASE_PAGE_URL
                ),
                isBannerDismissed = false
            )
        )
        assertFalse(AppUpdateCheckerEngine.stateFlow.value.isBannerDismissed)
        AppUpdateCheckerEngine.dismissBanner()
        assertTrue(AppUpdateCheckerEngine.stateFlow.value.isBannerDismissed)
    }

    @Test
    fun settingsAppUpdateSection_andBanner_explainUpdateScopeWithoutUsbCopy() {
        AppUpdateCheckerEngine.resetForTesting(
            AppUpdateState(
                currentVersionName = "1.1.40",
                currentVersionCode = 40,
                status = AppUpdateStatus.UPDATE_AVAILABLE,
                latestRelease = AppUpdateReleaseInfo(
                    versionCode = 45,
                    versionName = "1.1.45",
                    tagName = "v1.1.45",
                    changelog = "Peningkatan UI portofolio & kalibrasi algoritma",
                    apkDownloadUrl = AppUpdateCheckerEngine.DEFAULT_APK_DOWNLOAD_URL,
                    releasePageUrl = AppUpdateCheckerEngine.DEFAULT_RELEASE_PAGE_URL
                ),
                isBannerDismissed = false
            )
        )

        composeRule.setContent {
            TradePulseTheme(darkTheme = false) {
                androidx.compose.foundation.layout.Column(
                    modifier = androidx.compose.ui.Modifier.verticalScroll(rememberScrollState())
                ) {
                    SettingsAppUpdateSection(
                        updateStateFlow = AppUpdateCheckerEngine.stateFlow,
                        isId = true,
                        onCheckForUpdates = {}
                    )
                    OtaUpdateFloatingBanner(
                        state = AppUpdateCheckerEngine.stateFlow.value,
                        isId = true,
                        onDismiss = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_ota_update_card").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_ota_check_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Check Update").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_ota_whats_updated_panel").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Auto Update via GitHub").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Apa yang Diperbarui:").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Yang Diperbarui").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Yang Baru").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("ota_update_floating_banner").performScrollTo().assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithText("USB", substring = true, ignoreCase = true)
                .fetchSemanticsNodes()
                .isEmpty()
        )
    }

    @Test
    fun parseManifestJson_parsesUpdatedAndNewBulletItems() {
        val json = """
            {
              "versionCode": 212,
              "versionName": "2.0.12",
              "tagName": "v2.0.12",
              "changelog": "Pembaruan UI & Sinkronisasi Asisten Makro",
              "updatedItems": ["Tema hitam AMOLED & biru klasik", "Sinkronisasi Asisten Makro"],
              "newItems": ["Tombol Check Update rapi", "Tanpa popup awal"]
            }
        """.trimIndent()
        val parsed = AppUpdateCheckerEngine.parseManifestJson(json)
        assertNotNull(parsed)
        assertEquals(2, parsed?.updatedItems?.size)
        assertEquals(2, parsed?.newItems?.size)
        assertTrue(parsed?.updatedItems?.first()?.contains("AMOLED") == true)
        assertTrue(parsed?.newItems?.first()?.contains("Check Update") == true)
    }

    @Test
    fun signingSha1_parsingAndCompatibilityEvaluation_handleMatchMismatchAndUnknown() {
        val permanentSha1 = "c1dee7a91f8f1b28d13f3682e13f0d2b403be033"
        val colonSha1 = "C1:DE:E7:A9:1F:8F:1B:28:D1:3F:36:82:E1:3F:0D:2B:40:3B:E0:33"
        val otherSha1 = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"

        assertEquals(permanentSha1, AppUpdateCheckerEngine.normalizeSha1Fingerprint(colonSha1))
        assertNull(AppUpdateCheckerEngine.normalizeSha1Fingerprint("invalid-sha1"))

        assertEquals(
            SigningCompatibility.COMPATIBLE,
            AppUpdateCheckerEngine.evaluateSigningCompatibility(permanentSha1, colonSha1)
        )
        assertEquals(
            SigningCompatibility.MISMATCH_MIGRATION_NEEDED,
            AppUpdateCheckerEngine.evaluateSigningCompatibility(permanentSha1, otherSha1)
        )
        assertEquals(
            SigningCompatibility.UNKNOWN,
            AppUpdateCheckerEngine.evaluateSigningCompatibility(permanentSha1, null)
        )

        val manifestWithSha1 = """
            {
              "versionCode": 310,
              "versionName": "2.1.20",
              "tagName": "v2.1.20",
              "signingSha1": "$colonSha1",
              "changelog": "Consistent signing release"
            }
        """.trimIndent()
        val parsedManifest = AppUpdateCheckerEngine.parseManifestJson(manifestWithSha1)
        assertEquals(permanentSha1, parsedManifest?.signingSha1)

        val releaseBodyWithSha1 = """
            {
              "tag_name": "v2.1.20",
              "name": "Trade Pulse v2.1.20 (Build #310)",
              "body": "- **Signing SHA-1:** `$colonSha1`\n#### Yang Baru\n- In-place update aman"
            }
        """.trimIndent()
        val parsedApi = AppUpdateCheckerEngine.parseGitHubReleaseApiJson(releaseBodyWithSha1)
        assertEquals(permanentSha1, parsedApi?.signingSha1)
    }

    @Test
    fun settingsAppUpdateCard_showsDirectUpdateSafeBadgeWhenSigningMatches() {
        val permanentSha1 = "c1dee7a91f8f1b28d13f3682e13f0d2b403be033"
        val state = AppUpdateState(
            currentVersionName = "2.1.10",
            currentVersionCode = 300,
            status = AppUpdateStatus.UPDATE_AVAILABLE,
            latestRelease = AppUpdateReleaseInfo(
                versionCode = 310,
                versionName = "2.1.20",
                tagName = "v2.1.20",
                changelog = "Perbaikan signing & Cloud Backup",
                apkDownloadUrl = AppUpdateCheckerEngine.DEFAULT_APK_DOWNLOAD_URL,
                releasePageUrl = AppUpdateCheckerEngine.DEFAULT_RELEASE_PAGE_URL,
                signingSha1 = permanentSha1
            )
        )

        composeRule.setContent {
            TradePulseTheme(darkTheme = true) {
                androidx.compose.foundation.layout.Column(
                    modifier = androidx.compose.ui.Modifier.verticalScroll(rememberScrollState())
                ) {
                    SettingsAppUpdateCard(
                        state = state,
                        isId = true,
                        onCheckForUpdates = {},
                        installedSigningSha1Override = permanentSha1
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_ota_signing_badge").assertIsDisplayed()
        composeRule.onNodeWithText("Update Langsung (Data Aman)").assertIsDisplayed()
    }

    @Test
    fun parseReleasesAtomXml_andRedirectTagExtraction_workWithoutGitHubApiRateLimit() {
        val permanentSha1 = "c1dee7a91f8f1b28d13f3682e13f0d2b403be033"
        val colonSha1 = "C1:DE:E7:A9:1F:8F:1B:28:D1:3F:36:82:E1:3F:0D:2B:40:3B:E0:33"

        assertEquals(
            "v2.1.42",
            AppUpdateCheckerEngine.extractTagFromReleaseUrl(
                "https://github.com/Xazaxc/Trade-Pulse/releases/tag/v2.1.42?ref=latest"
            )
        )
        assertNull(AppUpdateCheckerEngine.extractTagFromReleaseUrl("https://github.com/Xazaxc/Trade-Pulse/releases"))
        assertEquals(355, AppUpdateCheckerEngine.extractBuildCode("- **Version Code:** `355`"))

        val atomXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <entry>
                <id>tag:github.com,2008:Repository/123/v2.1.41</id>
                <updated>2026-12-12T10:00:00Z</updated>
                <link rel="alternate" type="text/html" href="https://github.com/Xazaxc/Trade-Pulse/releases/tag/v2.1.41"/>
                <title>Trade Pulse v2.1.41 (Build #340)</title>
                <content type="html">&lt;p&gt;Older release&lt;/p&gt;</content>
              </entry>
              <entry>
                <id>tag:github.com,2008:Repository/123/v2.1.42</id>
                <updated>2026-12-13T16:15:00Z</updated>
                <link rel="alternate" type="text/html" href="https://github.com/Xazaxc/Trade-Pulse/releases/tag/v2.1.42"/>
                <title>Trade Pulse v2.1.42 (Build #355)</title>
                <content type="html">&lt;ul&gt;&lt;li&gt;&lt;strong&gt;Version Code:&lt;/strong&gt; &lt;code&gt;355&lt;/code&gt;&lt;/li&gt;&lt;li&gt;&lt;strong&gt;Signing SHA-1:&lt;/strong&gt; &lt;code&gt;$colonSha1&lt;/code&gt;&lt;/li&gt;&lt;/ul&gt;&lt;h4&gt;Yang Diperbarui&lt;/h4&gt;&lt;ul&gt;&lt;li&gt;Sinkronisasi GitHub multi-jalur&lt;/li&gt;&lt;/ul&gt;&lt;h4&gt;Yang Baru&lt;/h4&gt;&lt;ul&gt;&lt;li&gt;Deteksi update otomatis saat kembali ke aplikasi&lt;/li&gt;&lt;/ul&gt;</content>
              </entry>
            </feed>
        """.trimIndent()

        val parsedAtom = AppUpdateCheckerEngine.parseReleasesAtomXml(atomXml)
        assertNotNull(parsedAtom)
        assertEquals(355, parsedAtom?.versionCode)
        assertEquals("2.1.42", parsedAtom?.versionName)
        assertEquals("v2.1.42", parsedAtom?.tagName)
        assertEquals(permanentSha1, parsedAtom?.signingSha1)
        assertEquals(
            "https://github.com/Xazaxc/Trade-Pulse/releases/download/v2.1.42/TradePulse-latest.apk",
            parsedAtom?.apkDownloadUrl
        )
        assertTrue(parsedAtom?.updatedItems?.firstOrNull()?.contains("multi-jalur") == true)
        assertTrue(parsedAtom?.newItems?.firstOrNull()?.contains("otomatis") == true)

        // Multi-candidate merge keeps newest version AND merges sha256 from matching manifest
        val staleLatest = AppUpdateReleaseInfo(
            versionCode = 340,
            versionName = "2.1.41",
            tagName = "v2.1.41",
            changelog = "Stale",
            apkDownloadUrl = AppUpdateCheckerEngine.DEFAULT_APK_DOWNLOAD_URL,
            releasePageUrl = AppUpdateCheckerEngine.DEFAULT_RELEASE_PAGE_URL
        )
        val matchingManifest = AppUpdateReleaseInfo(
            versionCode = 355,
            versionName = "2.1.42",
            tagName = "v2.1.42",
            changelog = "",
            apkDownloadUrl = "https://github.com/Xazaxc/Trade-Pulse/releases/download/v2.1.42/TradePulse-latest.apk",
            releasePageUrl = "https://github.com/Xazaxc/Trade-Pulse/releases/tag/v2.1.42",
            apkSha256 = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
        )
        val merged = AppUpdateCheckerEngine.pickNewestRelease(listOf(staleLatest, parsedAtom!!, matchingManifest))
        assertEquals(355, merged?.versionCode)
        assertEquals(permanentSha1, merged?.signingSha1)
        assertEquals("0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef", merged?.apkSha256)
    }
}
