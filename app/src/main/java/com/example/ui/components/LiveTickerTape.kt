package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AssetCategory
import com.example.data.MarketAssetSnapshot
import com.example.data.ResolvedAsset
import com.example.ui.theme.TabularMonoTextStyle
import com.example.ui.theme.TradePulseTheme
import com.example.ui.theme.rememberPrefersReducedMotion
import com.example.util.DisplayCurrency
import com.example.util.DisplayRefreshRateController
import com.example.util.PriceFormatter
import com.example.util.rememberTactileHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@Composable
fun LiveTickerTape(
    assets: List<ResolvedAsset>,
    snapshots: Map<String, MarketAssetSnapshot>,
    currency: DisplayCurrency,
    usdToIdrRate: Double,
    onSelectAsset: (ResolvedAsset) -> Unit,
    modifier: Modifier = Modifier,
    isParentScrolling: Boolean = false
) {
    val listState = rememberLazyListState()
    val haptics = rememberTactileHaptics()
    val tpColors = TradePulseTheme.colors
    val prefersReducedMotion = rememberPrefersReducedMotion()

    val density = LocalDensity.current
    val speedPxPerSec = remember(density) { with(density) { 26.dp.toPx() } }

    val loopItems = remember(assets) {
        if (assets.isNotEmpty()) assets + assets else emptyList()
    }

    // Refresh-rate-adaptive marquee pacing using LazyRow virtualization so Frame 1 composes
    // only the visible pills instead of eagerly inflating dozens of AsyncImage painters.
    LaunchedEffect(listState, assets.size, prefersReducedMotion, isParentScrolling, speedPxPerSec) {
        if (prefersReducedMotion || isParentScrolling || assets.isEmpty()) return@LaunchedEffect
        // Delay start slightly so Frame 1 settles before starting marquee ticks
        delay(220L)
        var lastTickNs = System.nanoTime()
        var fractionalPx = 0f
        while (isActive) {
            val activeHz = DisplayRefreshRateController.state.value.activeRefreshRateInt
            val frameDelayMs = (1000L / activeHz).coerceIn(7L, 16L)
            delay(frameDelayMs)
            val nowNs = System.nanoTime()
            if (!listState.isScrollInProgress) {
                val dtSec = ((nowNs - lastTickNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                fractionalPx += dtSec * speedPxPerSec
                val wholePx = fractionalPx.toInt()
                if (wholePx >= 1) {
                    fractionalPx -= wholePx
                    val consumed = listState.dispatchRawDelta(wholePx.toFloat())
                    val firstIdx = listState.firstVisibleItemIndex
                    if (firstIdx >= assets.size || (!listState.canScrollForward && consumed < 0.5f)) {
                        val wrappedIdx = (firstIdx - assets.size).coerceIn(0, (assets.size - 1).coerceAtLeast(0))
                        listState.scrollToItem(wrappedIdx, listState.firstVisibleItemScrollOffset)
                    }
                }
            }
            lastTickNs = nowNs
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
    ) {
        LazyRow(
            state = listState,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = TradePulseTheme.adaptive.horizontalPaddingDp.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            itemsIndexed(
                items = loopItems,
                key = { idx, asset -> "${asset.tvSymbol}_$idx" }
            ) { idx, asset ->
                val snap = snapshots[asset.tvSymbol]
                val lastPrice = snap?.lastPrice
                val pct = snap?.changePercent ?: 0.0
                val isPositive = pct >= 0.0

                val priceText = remember(lastPrice, asset.category, asset.symbol, currency, usdToIdrRate) {
                    if (lastPrice != null) {
                        PriceFormatter.formatPriceDisplay(
                            price = lastPrice,
                            isIdxStock = asset.category == AssetCategory.IDX_STOCK,
                            isIndex = asset.category == AssetCategory.INDEX,
                            isUsdIdr = asset.symbol == "USDIDR",
                            currency = currency,
                            usdToIdrRate = usdToIdrRate,
                            compact = true
                        )
                    } else null
                }
                val pctText = remember(pct) {
                    PriceFormatter.formatPercent(pct)
                }

                Surface(
                    shape = CircleShape,
                    color = if (tpColors.isDark) tpColors.cardBg.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.94f),
                    border = BorderStroke(
                        width = 0.75.dp,
                        color = if (tpColors.isDark) Color.White.copy(alpha = 0.14f) else tpColors.cardBorder
                    ),
                    shadowElevation = if (tpColors.isDark) 0.dp else 2.dp,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("ticker_item_${asset.symbol}_$idx")
                        .clip(CircleShape)
                        .clickable {
                            haptics.tap()
                            onSelectAsset(asset)
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AssetLogoAvatar(
                            asset = asset,
                            size = 24.dp
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = when (asset.symbol) {
                                "USDIDR" -> "USD/IDR"
                                "XAUUSD" -> "EMAS"
                                else -> asset.symbol
                            },
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = tpColors.textPrimary
                            ),
                            maxLines = 1
                        )
                        Spacer(Modifier.width(6.dp))
                        if (priceText != null) {
                            Text(
                                text = priceText,
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tpColors.textPrimary
                                ),
                                maxLines = 1
                            )
                        } else {
                            AppleSkeletonBlock(
                                modifier = Modifier
                                    .width(42.dp)
                                    .height(12.dp),
                                cornerRadius = 6.dp
                            )
                        }
                        if (snap != null) {
                            Spacer(Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (isPositive) tpColors.greenSoft else tpColors.redSoft)
                                    .padding(horizontal = 8.dp, vertical = 2.5.dp)
                            ) {
                                Text(
                                    text = pctText,
                                    style = TabularMonoTextStyle.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isPositive) tpColors.greenText else tpColors.redText
                                    ),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
