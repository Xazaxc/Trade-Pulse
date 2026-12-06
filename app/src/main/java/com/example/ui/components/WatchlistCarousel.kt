package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AssetCategory
import com.example.data.MarketAssetSnapshot
import com.example.data.ResolvedAsset
import com.example.data.SymbolResolver
import com.example.data.WatchlistItem
import com.example.ui.theme.AppleGreen
import com.example.ui.theme.AppleRed
import com.example.ui.theme.ConcentricTokens
import com.example.ui.theme.TabularMonoTextStyle
import com.example.ui.theme.TradePulseTheme
import com.example.util.DisplayCurrency
import com.example.util.PriceFormatter
import com.example.util.rememberTactileHaptics

/**
 * Redesigned Apple iOS 26 Stocks Watchlist Section:
 * - Horizontal 3D carousel with magnetic snap fling & smooth depth perspective via graphicsLayer.
 * - Each card embeds a recessed 3D Sparkline Mini-Chart showing short-term trend at a glance
 *   (intraday sparkline closes or 14D daily candles fallback), current price, and % change badge.
 * - Includes an interactive quick-add Watchlist starter card when the watchlist is empty.
 */
@Composable
fun WatchlistCarouselSection(
    watchlist: List<WatchlistItem>,
    snapshots: Map<String, MarketAssetSnapshot>,
    currency: DisplayCurrency,
    usdToIdrRate: Double,
    isId: Boolean,
    onSelectAsset: (ResolvedAsset) -> Unit,
    onQuickAddWatchlist: ((ResolvedAsset) -> Unit)? = null,
    onReorderWatchlist: ((List<WatchlistItem>) -> Unit)? = null,
    onRemoveWatchlist: ((ResolvedAsset) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val tpColors = TradePulseTheme.colors
    val haptics = rememberTactileHaptics()
    var showPriorityList by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Section Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Watchlist",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = tpColors.textPrimary
                    )
                )
                Spacer(Modifier.width(7.dp))
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(tpColors.blueSoft)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "${watchlist.size}",
                        style = TabularMonoTextStyle.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = tpColors.blueOnSoft
                        )
                    )
                }
            }

            if (watchlist.isNotEmpty()) {
                LiquidGlassChromeSurface(
                    shape = CircleShape,
                    cornerRadius = 50.dp,
                    elevation = 4.dp,
                    tintColor = if (showPriorityList) tpColors.blueAccent else null,
                    onClick = {
                        haptics.tap()
                        showPriorityList = !showPriorityList
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("watchlist_priority_toggle")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SwapVert,
                            contentDescription = null,
                            tint = if (showPriorityList) tpColors.blueAccent else tpColors.textMuted,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (isId) "Prioritas" else "Prioritize",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (showPriorityList) tpColors.blueOnSoft else tpColors.textMuted
                            )
                        )
                        Icon(
                            imageVector = if (showPriorityList) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = if (showPriorityList) tpColors.blueAccent else tpColors.textMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            } else {
                Text(
                    text = if (isId) "Pantau cepat" else "Quick watch",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        color = tpColors.textMuted
                    )
                )
            }
        }

        if (watchlist.isEmpty()) {
            EmptyWatchlistStarterCard(
                isId = isId,
                onSelectAsset = onSelectAsset,
                onQuickAddWatchlist = onQuickAddWatchlist
            )
        } else {
            val rowState = rememberLazyListState()
            val flingBehavior = rememberSnapFlingBehavior(lazyListState = rowState)

            LazyRow(
                state = rowState,
                flingBehavior = flingBehavior,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("watchlist_sparkline_carousel"),
                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(
                    items = watchlist,
                    key = { _, item -> item.tvSymbol.ifBlank { item.id } }
                ) { index, item ->
                    val resolved = remember(item.tvSymbol, item.symbol) { item.toResolvedAsset() }
                    val snapshot = snapshots[resolved.tvSymbol] ?: snapshots[item.tvSymbol]

                    WatchlistSparklineCard(
                        item = item,
                        resolved = resolved,
                        snapshot = snapshot,
                        currency = currency,
                        usdToIdrRate = usdToIdrRate,
                        isId = isId,
                        onClick = {
                            haptics.tap()
                            onSelectAsset(resolved)
                        },
                        modifier = Modifier.iosCarouselItem3D(
                            listState = rowState,
                            itemIndex = index
                        )
                    )
                }
            }

            AnimatedVisibility(visible = showPriorityList) {
                WatchlistPriorityListCard(
                    watchlist = watchlist,
                    snapshots = snapshots,
                    currency = currency,
                    usdToIdrRate = usdToIdrRate,
                    isId = isId,
                    onSelectAsset = onSelectAsset,
                    onReorderCommitted = { ordered ->
                        onReorderWatchlist?.invoke(ordered)
                    },
                    onRemoveWatchlist = onRemoveWatchlist
                )
            }
        }
    }
}

@Composable
private fun WatchlistSparklineCard(
    item: WatchlistItem,
    resolved: ResolvedAsset,
    snapshot: MarketAssetSnapshot?,
    currency: DisplayCurrency,
    usdToIdrRate: Double,
    isId: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tpColors = TradePulseTheme.colors
    val isDark = tpColors.isDark

    // Prefer multi-point intraday sparkline closes; fall back to recent daily closes if intraday is thin (< 4 pts)
    val sparkPrices = remember(snapshot?.sparklineCloses, snapshot?.dailyCandles, snapshot?.lastPrice) {
        snapshot?.effectiveSparklinePrices().orEmpty()
    }

    val pct = snapshot?.changePercent ?: 0.0
    val hasLivePrice = snapshot != null && snapshot.lastPrice > 0.0
    val isUp = pct >= 0.0
    val trendColor = when {
        !hasLivePrice -> tpColors.blueAccent
        isUp -> AppleGreen
        else -> AppleRed
    }

    val tickFlash = rememberLivePriceTickFlash(
        price = snapshot?.lastPrice,
        symbolKey = resolved.tvSymbol
    )

    val priceDisplay = snapshot?.takeIf { it.lastPrice > 0.0 }?.let { snap ->
        PriceFormatter.formatPriceDisplay(
            price = snap.lastPrice,
            isIdxStock = resolved.category == AssetCategory.IDX_STOCK,
            isIndex = resolved.category == AssetCategory.INDEX,
            isUsdIdr = resolved.symbol == "USDIDR",
            currency = currency,
            usdToIdrRate = usdToIdrRate,
            compact = true,
            priceScale = snap.priceScale,
            isGoldSpot = resolved.symbol == "XAUUSD"
        )
    } ?: "—"

    val displaySymbol = when (resolved.symbol) {
        "USDIDR" -> "USD/IDR"
        "EURUSD" -> "EUR/USD"
        "XAUUSD" -> "XAU/USD"
        "XAGUSD" -> "XAG/USD"
        else -> item.symbol.ifBlank { resolved.symbol }
    }

    Ios3DCard(
        modifier = modifier
            .width(184.dp)
            .testTag("watchlist_card_${resolved.symbol}"),
        cornerRadius = ConcentricTokens.CardRadius,
        elevation = 8.dp,
        accentGlowColor = if (hasLivePrice) trendColor else tpColors.blueAccent,
        onClick = onClick
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            // Top Row: Asset HD Logo + Symbol/Exchange + % Change Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AssetLogoAvatar(
                        asset = resolved,
                        size = 36.dp
                    )
                    Spacer(Modifier.width(7.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = displaySymbol,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                color = tpColors.textPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = item.exchange.ifBlank { resolved.exchange },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = tpColors.textSubtle
                            ),
                            maxLines = 1
                        )
                    }
                }

                Spacer(Modifier.width(4.dp))

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            when {
                                !hasLivePrice -> tpColors.pillBg
                                isUp -> tpColors.greenSoft
                                else -> tpColors.redSoft
                            }
                        )
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = if (hasLivePrice) PriceFormatter.formatPercent(pct) else "•••",
                        style = TabularMonoTextStyle.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                !hasLivePrice -> tpColors.textMuted
                                isUp -> tpColors.greenText
                                else -> tpColors.redText
                            }
                        ),
                        maxLines = 1
                    )
                }
            }

            // Middle: Concentric Recessed Sparkline Well
            val wellBg = if (isDark) {
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF07080B),
                        Color(0xFF10131A)
                    )
                )
            } else {
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFF3F4F8),
                        Color(0xFFFAFAFC)
                    )
                )
            }

            val wellRadius = ConcentricTokens.innerCorner(ConcentricTokens.CardRadius, 14.dp)
            if (!hasLivePrice && sparkPrices.isEmpty()) {
                AppleSkeletonBlock(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    cornerRadius = wellRadius
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .clip(RoundedCornerShape(wellRadius))
                        .background(wellBg)
                        .padding(horizontal = 8.dp, vertical = 7.dp)
                ) {
                    WatchlistSparkline3D(
                        prices = sparkPrices,
                        previousClose = snapshot?.previousClose,
                        lineColor = trendColor,
                        dotCenterColor = if (isDark) Color(0xFF0C0C0E) else Color.White,
                        tickFlash = tickFlash,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            // Bottom Row: Live Price + Truncated Company Name
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = priceDisplay,
                        style = TabularMonoTextStyle.copy(
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = tpColors.textPrimary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = item.displayName.ifBlank { resolved.displayName },
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 10.5.sp,
                            color = tpColors.textMuted
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(tpColors.subtleSurface),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bookmark,
                        contentDescription = if (isId) "Dalam watchlist" else "In watchlist",
                        tint = tpColors.blueAccent,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

/**
 * Smooth Cubic-Bezier 3D Glowing Mini Sparkline for Watchlist cards.
 */
@Composable
fun WatchlistSparkline3D(
    prices: List<Double>,
    previousClose: Double?,
    lineColor: Color,
    dotCenterColor: Color,
    modifier: Modifier = Modifier,
    tickFlash: LiveTickFlashState = LiveTickFlashState()
) {
    val tpColors = TradePulseTheme.colors
    val baselineColor = if (tpColors.isDark) Color(0xFF3F3F46) else Color(0xFFCBD5E1)
    val refLineColor = if (tpColors.isDark) Color(0xFF52525B) else Color(0xFF94A3B8)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val padY = 4.dp.toPx()
        val padRight = 5.dp.toPx()
        val drawW = (w - padRight).coerceAtLeast(1f)

        if (prices.size < 2) {
            drawLine(
                color = baselineColor,
                start = Offset(0f, h / 2f),
                end = Offset(w, h / 2f),
                strokeWidth = 1.2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
            )
            return@Canvas
        }

        val allValues = if (previousClose != null && previousClose > 0.0) {
            prices + previousClose
        } else prices

        val minVal = allValues.minOrNull() ?: return@Canvas
        val maxVal = allValues.maxOrNull() ?: return@Canvas
        val rawRange = maxVal - minVal

        fun mapY(v: Double): Float {
            if (rawRange <= 1e-12) return h / 2f
            val norm = ((v - minVal) / rawRange).toFloat().coerceIn(0f, 1f)
            return h - padY - norm * (h - padY * 2f)
        }

        // Previous close dashed reference
        if (previousClose != null && previousClose > 0.0) {
            val refY = mapY(previousClose)
            drawLine(
                color = refLineColor.copy(alpha = 0.65f),
                start = Offset(0f, refY),
                end = Offset(drawW, refY),
                strokeWidth = 0.9.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f), 0f)
            )
        }

        val stepX = drawW / (prices.size - 1).coerceAtLeast(1).toFloat()
        val pts = prices.mapIndexed { idx, value ->
            Offset(idx * stepX, mapY(value))
        }

        val linePath = Path()
        val fillPath = Path()
        pts.forEachIndexed { idx, pt ->
            if (idx == 0) {
                linePath.moveTo(pt.x, pt.y)
                fillPath.moveTo(pt.x, h)
                fillPath.lineTo(pt.x, pt.y)
            } else {
                val prev = pts[idx - 1]
                val midX = (prev.x + pt.x) / 2f
                linePath.cubicTo(midX, prev.y, midX, pt.y, pt.x, pt.y)
                fillPath.cubicTo(midX, prev.y, midX, pt.y, pt.x, pt.y)
            }
        }
        fillPath.lineTo(pts.last().x, h)
        fillPath.close()

        // Vertical gradient fill under curve
        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    lineColor.copy(alpha = if (tpColors.isDark) 0.30f else 0.22f),
                    lineColor.copy(alpha = 0.0f)
                ),
                startY = padY,
                endY = h
            )
        )

        // Subtle soft 3D halo under-stroke
        drawPath(
            path = linePath,
            color = lineColor.copy(alpha = 0.22f),
            style = Stroke(
                width = 4.2.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )

        // Crisp foreground curve
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(
                width = 2.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )

        // Glowing live terminal dot (steady color, subtle chart pulse on update)
        val lastPt = pts.last()
        if (tickFlash.isActive) {
            val expand = 1f - tickFlash.intensity
            drawCircle(
                color = lineColor.copy(alpha = (0.38f * tickFlash.intensity).coerceIn(0f, 1f)),
                radius = (4.5f + expand * 5.2f).dp.toPx(),
                center = lastPt
            )
        }
        drawCircle(
            color = lineColor.copy(alpha = 0.28f),
            radius = 5.5.dp.toPx(),
            center = lastPt
        )
        drawCircle(
            color = lineColor,
            radius = 3.dp.toPx(),
            center = lastPt
        )
        drawCircle(
            color = dotCenterColor,
            radius = 1.2.dp.toPx(),
            center = lastPt
        )
    }
}

@Composable
private fun EmptyWatchlistStarterCard(
    isId: Boolean,
    onSelectAsset: (ResolvedAsset) -> Unit,
    onQuickAddWatchlist: ((ResolvedAsset) -> Unit)?
) {
    val tpColors = TradePulseTheme.colors
    val haptics = rememberTactileHaptics()
    val starterAssets = remember {
        listOf("NVDA", "BTC", "XAUUSD", "BBCA").mapNotNull { sym ->
            SymbolResolver.POPULAR_ASSETS_INDEX.firstOrNull { it.symbol == sym }
        }
    }

    Ios3DCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("watchlist_empty_card"),
        cornerRadius = ConcentricTokens.HeroRadius,
        elevation = 8.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(tpColors.blueSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ShowChart,
                        contentDescription = null,
                        tint = tpColors.blueAccent,
                        modifier = Modifier.size(21.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isId) "Pantau Tren Mini Aset Favorit" else "Track Mini Trends at a Glance",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = tpColors.textPrimary
                        )
                    )
                    Text(
                        text = if (isId) {
                            "Tambahkan aset ke Watchlist untuk melihat grafik sparkline real-time di sini."
                        } else {
                            "Bookmark assets to see live sparkline mini-charts right here."
                        },
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 11.5.sp,
                            color = tpColors.textMuted
                        )
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                starterAssets.forEach { asset ->
                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("watchlist_quick_add_${asset.symbol}")
                            .clip(CircleShape)
                            .background(tpColors.subtleSurface)
                            .clickable {
                                haptics.tap()
                                if (onQuickAddWatchlist != null) {
                                    onQuickAddWatchlist(asset)
                                } else {
                                    onSelectAsset(asset)
                                }
                            }
                            .padding(horizontal = 13.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AssetLogoAvatar(asset = asset, size = 25.dp)
                        Text(
                            text = if (asset.symbol == "XAUUSD") "GOLD" else asset.symbol,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = tpColors.textPrimary
                            )
                        )
                        Icon(
                            imageVector = Icons.Rounded.BookmarkAdd,
                            contentDescription = if (isId) "Tambah ${asset.symbol}" else "Watch ${asset.symbol}",
                            tint = tpColors.blueAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
