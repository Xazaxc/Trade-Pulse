package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToKeyAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicReference

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class MainActivityCrashReproTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun launchMainActivity_exerciseSettingsLogsSelfHealTabsAndDetail_doesNotCrash() {
        val uncaughtRef = AtomicReference<Throwable?>(null)
        val prevHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, throwable ->
            uncaughtRef.compareAndSet(null, throwable)
        }

        try {
            composeRule.waitForIdle()
            Thread.sleep(600)
            composeRule.waitForIdle()

            // 0. Verify mandatory First-Launch Pop-Up blocks entry & Back press, supports Next/Prev re-read, and closes via Skip
            if (composeRule.onAllNodesWithTag("first_launch_mandatory_popup_overlay").fetchSemanticsNodes().isNotEmpty()) {
                composeRule.onNodeWithTag("first_launch_mandatory_popup_overlay").assertIsDisplayed()
                // System Back must be intercepted while mandatory pop-up is shown
                composeRule.runOnUiThread {
                    composeRule.activity.onBackPressedDispatcher.onBackPressed()
                }
                composeRule.waitForIdle()
                composeRule.onNodeWithTag("first_launch_mandatory_popup_overlay").assertIsDisplayed()

                // Exercise Next -> Previous (re-read) -> Skip
                composeRule.onNodeWithTag("onboarding_carousel_next_button").performClick()
                composeRule.waitForIdle()
                composeRule.onNodeWithTag("onboarding_carousel_prev_button").performClick()
                composeRule.waitForIdle()
                composeRule.onNodeWithTag("onboarding_skip_button").performClick()
                composeRule.waitForIdle()
                composeRule.onNodeWithTag("first_launch_mandatory_popup_overlay").assertDoesNotExist()
            }

            // 1. Open Settings & Diagnostics sheet unconditionally using real tag
            composeRule.onNodeWithTag("header_preferences_button").assertIsDisplayed().performClick()
            composeRule.waitForIdle()

            listOf(
                "settings_logs_disclosure_row",
                "settings_run_fault_test_btn",
                "settings_run_self_heal_btn",
                "settings_train_audit_btn",
                "settings_filter_fix_chip",
                "settings_filter_error_chip"
            ).forEach { tag ->
                if (composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()) {
                    composeRule.onNodeWithTag(tag).performScrollTo().performClick()
                    composeRule.waitForIdle()
                }
            }

            // Dismiss Settings sheet
            composeRule.runOnUiThread {
                composeRule.activity.onBackPressedDispatcher.onBackPressed()
            }
            composeRule.waitForIdle()

            // 2. Switch primary bottom/rail tabs unconditionally
            composeRule.onNodeWithTag("tab_portfolio").assertIsDisplayed().performClick()
            composeRule.waitForIdle()
            if (composeRule.onAllNodesWithTag("portfolio_compartment_tab_1").fetchSemanticsNodes().isNotEmpty()) {
                composeRule.onNodeWithTag("portfolio_compartment_tab_1").performScrollTo().performClick()
                composeRule.waitForIdle()
            }
            if (composeRule.onAllNodesWithTag("portfolio_compartment_tab_0").fetchSemanticsNodes().isNotEmpty()) {
                composeRule.onNodeWithTag("portfolio_compartment_tab_0").performScrollTo().performClick()
                composeRule.waitForIdle()
            }

            composeRule.onNodeWithTag("tab_calculator").assertIsDisplayed().performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("tab_markets").assertIsDisplayed().performClick()
            composeRule.waitForIdle()

            // 3. Exercise Markets minimal-scroll sub-tabs (News & Global Markets/Assets) and category filters
            val preScrollNodes = composeRule.onAllNodes(hasScrollToKeyAction()).fetchSemanticsNodes()
            for (idx in preScrollNodes.indices) {
                val scrolled = runCatching {
                    composeRule.onAllNodes(hasScrollToKeyAction())[idx].performScrollToKey("markets_section_subtabs")
                }.isSuccess
                if (scrolled) {
                    composeRule.waitForIdle()
                    break
                }
            }
            if (composeRule.onAllNodesWithTag("markets_subtab_news").fetchSemanticsNodes().isNotEmpty()) {
                composeRule.onNodeWithTag("markets_subtab_news").performScrollTo().performClick()
                composeRule.waitForIdle()
            }
            if (composeRule.onAllNodesWithTag("markets_subtab_assets").fetchSemanticsNodes().isNotEmpty()) {
                composeRule.onNodeWithTag("markets_subtab_assets").performScrollTo().performClick()
                composeRule.waitForIdle()
            }

            val lazyListNodes = composeRule.onAllNodes(hasScrollToKeyAction()).fetchSemanticsNodes()
            for (idx in lazyListNodes.indices) {
                val scrolled = runCatching {
                    composeRule.onAllNodes(hasScrollToKeyAction())[idx].performScrollToKey("markets_header")
                }.isSuccess
                if (scrolled) {
                    composeRule.waitForIdle()
                    break
                }
            }

            composeRule.onNodeWithTag("filter_CRYPTO").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("filter_ALL").performScrollTo().performClick()
            composeRule.waitForIdle()

            // 4. Scroll to and open AssetDetailScreen if a market card rendered
            if (lazyListNodes.isNotEmpty()) {
                runCatching {
                    composeRule.onAllNodes(hasScrollToKeyAction()).onFirst()
                        .performScrollToNode(hasTestTag("market_card_BTC"))
                }
                composeRule.waitForIdle()
            }
            val btcNodes = composeRule.onAllNodesWithTag("market_card_BTC").fetchSemanticsNodes()
            val nvdaNodes = composeRule.onAllNodesWithTag("market_card_NVDA").fetchSemanticsNodes()
            val targetTag = when {
                btcNodes.isNotEmpty() -> "market_card_BTC"
                nvdaNodes.isNotEmpty() -> "market_card_NVDA"
                else -> null
            }
            if (targetTag != null) {
                composeRule.onAllNodesWithTag(targetTag).onFirst().performScrollTo().performClick()
                composeRule.waitForIdle()
                Thread.sleep(400)
                composeRule.waitForIdle()

                listOf(
                    "detail_tab_news",
                    "detail_tab_plan",
                    "detail_tab_technical",
                    "technical_gauge_subtab_1",
                    "mode_per_second",
                    "candlestick_details_toggle",
                    "technical_part_tab_1"
                ).forEach { tag ->
                    if (composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()) {
                        composeRule.onNodeWithTag(tag).performScrollTo().performClick()
                        composeRule.waitForIdle()
                    }
                }
            }

            assertNull("Uncaught exception detected: ${uncaughtRef.get()?.stackTraceToString()}", uncaughtRef.get())
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(prevHandler)
        }
    }

    @Test
    @Config(sdk = [36], qualifiers = "w892dp-h412dp-land-xxhdpi")
    fun launchMainActivity_landscapePhone_doesNotForceClose() {
        val uncaughtRef = AtomicReference<Throwable?>(null)
        val prevHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, throwable ->
            uncaughtRef.compareAndSet(null, throwable)
        }
        try {
            composeRule.waitForIdle()
            if (composeRule.onAllNodesWithTag("onboarding_skip_button").fetchSemanticsNodes().isNotEmpty()) {
                composeRule.onNodeWithTag("onboarding_skip_button").performClick()
                composeRule.waitForIdle()
            }
            composeRule.onNodeWithTag("persistent_holdings_summary_widget").assertExists()
            composeRule.onNodeWithTag("dashboard_major_indices_card").assertExists()
            composeRule.onNodeWithTag("tab_portfolio").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("tab_calculator").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("tab_markets").performClick()
            composeRule.waitForIdle()
            assertNull("Uncaught landscape phone exception: ${uncaughtRef.get()?.stackTraceToString()}", uncaughtRef.get())
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(prevHandler)
        }
    }

    @Test
    @Config(sdk = [36], qualifiers = "sw600dp-w1024dp-h720dp-land-xhdpi")
    fun launchMainActivity_landscapeTablet_doesNotForceClose() {
        val uncaughtRef = AtomicReference<Throwable?>(null)
        val prevHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, throwable ->
            uncaughtRef.compareAndSet(null, throwable)
        }
        try {
            composeRule.waitForIdle()
            if (composeRule.onAllNodesWithTag("onboarding_skip_button").fetchSemanticsNodes().isNotEmpty()) {
                composeRule.onNodeWithTag("onboarding_skip_button").performClick()
                composeRule.waitForIdle()
            }
            composeRule.onNodeWithTag("persistent_holdings_summary_widget").assertExists()
            composeRule.onNodeWithTag("dashboard_major_indices_card").assertExists()
            composeRule.onNodeWithTag("dashboard_sentiment_card").assertExists()
            composeRule.onNodeWithTag("dashboard_global_commodities_card").assertExists()
            assertNull("Uncaught landscape tablet exception: ${uncaughtRef.get()?.stackTraceToString()}", uncaughtRef.get())
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(prevHandler)
        }
    }
}
