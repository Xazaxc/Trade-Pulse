package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AssetCategory
import com.example.data.MarketAssetSnapshot
import com.example.data.PortfolioHolding
import com.example.data.ResolvedAsset
import com.example.data.WatchlistItem
import com.example.domain.HeatmapColorMode
import com.example.domain.HeatmapTimeframe
import com.example.domain.HeatmapTileInput
import com.example.domain.WatchlistHeatmapEngine
import com.example.ui.theme.ConcentricTokens
import com.example.ui.theme.TabularMonoTextStyle
import com.example.ui.theme.TradePulseTheme
import com.example.ui.theme.rememberPrefersReducedMotion
import com.example.util.PriceFormatter
import com.example.util.rememberTactileHaptics
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
private fun heatmapFixedSp(dpValue: Float): TextUnit = with(LocalDensity.current) { dpValue.dp.toSp() }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WatchlistHeatmapCard(
    watchlist: List<WatchlistItem>,
    holdings: List<PortfolioHolding>,
    snapshots: Map<String, MarketAssetSnapshot>,
    usdToIdrRate: Double,
    isId: Boolean,
    onSelectAsset: (ResolvedAsset) -> Unit,
    modifier: Modifier = Modifier,
    rebalanceTargets: Map<String, Double> = emptyMap(),
    onSaveRebalanceTargets: (Map<String, Double>) -> Unit = {},
    onQuickAddToPortfolio: ((ResolvedAsset) -> Unit)? = null
) {
    if (watchlist.isEmpty()) return

    val tpColors = TradePulseTheme.colors
    val adaptive = TradePulseTheme.adaptive
    val haptics = rememberTactileHaptics()
    val prefersReducedMotion = rememberPrefersReducedMotion()
    var colorMode by remember { mutableStateOf(HeatmapColorMode.RELATIVE_TO_PORTFOLIO) }
    var timeframe by remember { mutableStateOf(HeatmapTimeframe.D1) }
    var useSectorClusters by remember { mutableStateOf(true) }
    var selectedTvSymbol by remember { mutableStateOf<String?>(null) }
    var quickRebalanceTile by remember { mutableStateOf<HeatmapTileInput?>(null) }

    // Pinch-to-zoom + pan state
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    val animatedZoom by animateFloatAsState(
        targetValue = zoomScale,
        animationSpec = if (prefersReducedMotion) tween(0) else spring(stiffness = Spring.StiffnessMediumLow),
        label = "heatmap_zoom"
    )

    val model = remember(watchlist, holdings, snapshots, usdToIdrRate, colorMode, timeframe) {
        WatchlistHeatmapEngine.buildHeatmapModel(
            watchlist = watchlist,
            holdings = holdings,
            snapshots = snapshots,
            usdToIdrRate = usdToIdrRate,
            colorMode = colorMode,
            timeframe = timeframe
        )
    }

    if (model.tiles.isEmpty()) return
    val selectedTile = remember(model.tiles, selectedTvSymbol) {
        model.tiles.firstOrNull { it.asset.tvSymbol == selectedTvSymbol }
    }
    val hasMultipleClusters = remember(model.tiles) {
        model.tiles.map { it.sectorCluster }.distinct().size >= 2
    }

    val benchmarkTitle = when {
        colorMode == HeatmapColorMode.ABSOLUTE_CHANGE -> {
            if (isId) "Perubahan ${timeframe.label} Absolut" else "Absolute ${timeframe.label} Change"
        }
        model.isPortfolioBenchmark -> if (isId) {
            "Relatif ${timeframe.label} vs Portofolio (${PriceFormatter.formatPercent(model.benchmarkChangePct)})"
        } else {
            "${timeframe.label} vs Portfolio (${PriceFormatter.formatPercent(model.benchmarkChangePct)})"
        }
        else -> if (isId) {
            "Relatif ${timeframe.label} vs Watchlist (${PriceFormatter.formatPercent(model.benchmarkChangePct)})"
        } else {
            "${timeframe.label} vs Watchlist (${PriceFormatter.formatPercent(model.benchmarkChangePct)})"
        }
    }

    Ios3DCard(
        cornerRadius = ConcentricTokens.HeroRadius,
        elevation = 9.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("watchlist_heatmap_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Header + Relative/Absolute Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(tpColors.blueSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GridView,
                            contentDescription = null,
                            tint = tpColors.blueAccent,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isId) "Heatmap 3D Watchlist" else "3D Watchlist Heatmap",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = tpColors.textPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = benchmarkTitle,
                            style = TabularMonoTextStyle.copy(
                                fontSize = 11.sp,
                                color = tpColors.textMuted
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(Modifier.width(8.dp))

                LiquidGlassChromeSurface(
                    shape = CircleShape,
                    cornerRadius = 50.dp,
                    elevation = 4.dp,
                    tintColor = tpColors.blueAccent,
                    contentAlignment = Alignment.Center,
                    onClick = {
                        haptics.tap()
                        colorMode = if (colorMode == HeatmapColorMode.RELATIVE_TO_PORTFOLIO) {
                            HeatmapColorMode.ABSOLUTE_CHANGE
                        } else {
                            HeatmapColorMode.RELATIVE_TO_PORTFOLIO
                        }
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("heatmap_mode_toggle")
                ) {
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (colorMode == HeatmapColorMode.RELATIVE_TO_PORTFOLIO) {
                                if (isId) "vs Portofolio" else "vs Portfolio"
                            } else {
                                if (isId) "Absolut" else "Absolute"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = tpColors.blueOnSoft,
                                fontWeight = FontWeight.Bold
                            ),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // 2. Detached Floating Liquid Glass Timeframe Pills (1D / 1W / 1M / YTD) + Sector Cluster & Zoom Controls
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HeatmapTimeframe.entries.forEach { tf ->
                        val active = timeframe == tf
                        val activeBlueBrush = Brush.verticalGradient(
                            colors = listOf(
                                lerp(tpColors.blueAccent, Color.White, 0.20f),
                                tpColors.blueAccent,
                                lerp(tpColors.blueAccent, Color.Black, 0.12f)
                            )
                        )
                        LiquidGlassChromeSurface(
                            shape = CircleShape,
                            cornerRadius = 50.dp,
                            elevation = if (active) 6.dp else 3.dp,
                            tintColor = if (active) tpColors.blueAccent else null,
                            contentAlignment = Alignment.Center,
                            onClick = {
                                if (!active) {
                                    haptics.selectionTick()
                                    timeframe = tf
                                }
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("heatmap_tf_${tf.label}")
                        ) {
                            Box(
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                    .then(
                                        if (active) Modifier.background(activeBlueBrush)
                                        else Modifier
                                    )
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = tf.label,
                                    style = TabularMonoTextStyle.copy(
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (active) Color.White else tpColors.textSecondary
                                    ),
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (zoomScale > 1.03f) {
                        LiquidGlassChromeSurface(
                            shape = CircleShape,
                            cornerRadius = 50.dp,
                            elevation = 4.dp,
                            tintColor = tpColors.amberAccent,
                            contentAlignment = Alignment.Center,
                            onClick = {
                                haptics.selectionTick()
                                zoomScale = 1f
                                panOffset = Offset.Zero
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("heatmap_zoom_reset")
                        ) {
                            Row(
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .background(tpColors.amberSoft.copy(alpha = 0.72f))
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ZoomOutMap,
                                    contentDescription = if (isId) "Reset zoom" else "Reset zoom",
                                    tint = tpColors.amberAccent,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "${String.format(Locale.US, "%.1f", zoomScale)}×",
                                    style = TabularMonoTextStyle.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = tpColors.amberAccent
                                    ),
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    if (hasMultipleClusters) {
                        LiquidGlassChromeSurface(
                            shape = CircleShape,
                            cornerRadius = 50.dp,
                            elevation = if (useSectorClusters) 5.dp else 3.dp,
                            tintColor = if (useSectorClusters) tpColors.blueAccent else null,
                            contentAlignment = Alignment.Center,
                            onClick = {
                                haptics.selectionTick()
                                useSectorClusters = !useSectorClusters
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("heatmap_cluster_toggle")
                        ) {
                            Row(
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .background(
                                        if (useSectorClusters) tpColors.blueSoft.copy(alpha = 0.72f)
                                        else Color.Transparent
                                    )
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Layers,
                                    contentDescription = null,
                                    tint = if (useSectorClusters) tpColors.blueAccent else tpColors.textMuted,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = if (useSectorClusters) {
                                        if (isId) "Sektor" else "Sectors"
                                    } else {
                                        if (isId) "Rata" else "Flat"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (useSectorClusters) tpColors.blueAccent else tpColors.textSecondary
                                    ),
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            // 3. Outperform / Underperform Count & Bright Diverging Color Legend
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(tpColors.greenSoft)
                            .padding(horizontal = 9.dp, vertical = 3.5.dp)
                    ) {
                        Text(
                            text = if (isId) "Unggul: ${model.outperformCount}" else "Outperform: ${model.outperformCount}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                color = tpColors.greenText,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(tpColors.redSoft)
                            .padding(horizontal = 9.dp, vertical = 3.5.dp)
                    ) {
                        Text(
                            text = if (isId) "Tertinggal: ${model.underperformCount}" else "Lagging: ${model.underperformCount}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                color = tpColors.redText,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                    }
                }

                // Fresh Bright Diverging Coral-Red <-> Neutral <-> Emerald-Green Color Scale
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "-${String.format(Locale.US, "%.1f", model.maxAbsSpreadPct)}%",
                        style = TabularMonoTextStyle.copy(fontSize = 9.5.sp, color = tpColors.redText, fontWeight = FontWeight.SemiBold),
                        maxLines = 1
                    )
                    Box(
                        modifier = Modifier
                            .width(56.dp)
                            .height(7.dp)
                            .clip(RoundedCornerShape(50))
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color(0xFFEF4444),
                                        if (tpColors.isDark) Color(0xFF334155) else Color(0xFFE2E8F0),
                                        Color(0xFF22C55E)
                                    )
                                )
                            )
                    )
                    Text(
                        text = "+${String.format(Locale.US, "%.1f", model.maxAbsSpreadPct)}%",
                        style = TabularMonoTextStyle.copy(fontSize = 9.5.sp, color = tpColors.greenText, fontWeight = FontWeight.SemiBold),
                        maxLines = 1
                    )
                }
            }

            // Portfolio Concentration Correlation Indicator Pill
            if (model.highCorrelationCount > 0 && model.topHoldingSymbol.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(tpColors.amberSoft.copy(alpha = 0.72f))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Link,
                        contentDescription = null,
                        tint = tpColors.amberText,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (isId) {
                            "${model.highCorrelationCount} aset berkorelasi tinggi (r≥0.65) dgn ${model.topHoldingSymbol} • perhatikan risiko konsentrasi"
                        } else {
                            "${model.highCorrelationCount} asset(s) highly correlated (r≥0.65) w/ ${model.topHoldingSymbol} • concentration glow"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = tpColors.amberText
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // 4. 3D Tactile Squarified Treemap Container with Multi-Touch Pinch-to-Zoom (never blocks 1-finger vertical scroll)
            val isCompactVertical = adaptive.screenHeightDp < 650f || adaptive.effectiveCapacityDp < 340f
            val treemapHeight = when {
                model.tiles.size <= 2 -> if (isCompactVertical) 148.dp else 166.dp
                model.tiles.size <= 4 -> if (isCompactVertical) 198.dp else 236.dp
                model.tiles.size <= 8 -> if (isCompactVertical) 244.dp else 300.dp
                else -> if (isCompactVertical) 272.dp else 348.dp
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(treemapHeight)
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = if (tpColors.isDark) {
                                listOf(Color(0xFF0A0A0C), Color(0xFF000000))
                            } else {
                                listOf(Color(0xFFEFEFF4), Color(0xFFE5E5EA))
                            }
                        )
                    )
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            var wasZoomed = zoomScale > 1.03f
                            do {
                                val event = awaitPointerEvent()
                                val pressedCount = event.changes.count { it.pressed }
                                // Strictly multi-touch (2+ fingers) so 1-finger vertical scrolling over the heatmap never stalls
                                if (pressedCount >= 2) {
                                    val zoomChange = event.calculateZoom()
                                    val panChange = event.calculatePan()
                                    val nextZoom = (zoomScale * zoomChange).coerceIn(1f, 1.85f)
                                    if ((nextZoom > 1.05f && !wasZoomed) || (nextZoom <= 1.02f && wasZoomed)) {
                                        haptics.selectionTick()
                                        wasZoomed = nextZoom > 1.05f
                                    }
                                    zoomScale = if (nextZoom < 1.03f) 1f else nextZoom
                                    if (zoomScale <= 1.03f) {
                                        panOffset = Offset.Zero
                                    } else {
                                        val maxPanX = size.width * (zoomScale - 1f) * 0.5f
                                        val maxPanY = size.height * (zoomScale - 1f) * 0.5f
                                        panOffset = Offset(
                                            x = (panOffset.x + panChange.x).coerceIn(-maxPanX, maxPanX),
                                            y = (panOffset.y + panChange.y).coerceIn(-maxPanY, maxPanY)
                                        )
                                    }
                                    event.changes.forEach { it.consume() }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    }
                    .padding(5.dp)
            ) {
                val widthDp = maxWidth.value.coerceAtLeast(1f)
                val heightDp = maxHeight.value.coerceAtLeast(1f)
                val showClustered = useSectorClusters && hasMultipleClusters

                val clusterGroups = remember(model.tiles, widthDp, heightDp, showClustered, colorMode) {
                    if (showClustered) {
                        WatchlistHeatmapEngine.computeClusteredLayout(
                            items = model.tiles,
                            width = widthDp,
                            height = heightDp,
                            colorMode = colorMode
                        )
                    } else emptyList()
                }
                val flatRects = remember(model.tiles, widthDp, heightDp, showClustered) {
                    if (!showClustered) {
                        WatchlistHeatmapEngine.computeSquarifiedLayout(
                            items = model.tiles,
                            width = widthDp,
                            height = heightDp
                        )
                    } else emptyList()
                }

                val activeTileRects = if (showClustered) {
                    clusterGroups.flatMap { it.tiles }
                } else {
                    flatRects
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = animatedZoom
                            scaleY = animatedZoom
                            translationX = panOffset.x
                            translationY = panOffset.y
                        }
                ) {
                    // Thin glass sector cluster frames & aggregate performance headers
                    if (showClustered) {
                        clusterGroups.forEach { group ->
                            key(group.cluster.name) {
                                val gx by animateDpAsState(group.x.dp, tween(340), label = "cx")
                                val gy by animateDpAsState(group.y.dp, tween(340), label = "cy")
                                val gw by animateDpAsState(group.width.dp, tween(340), label = "cw")
                                val gh by animateDpAsState(group.height.dp, tween(340), label = "ch")
                                val aggPos = group.aggregateChangePct >= 0.0

                                Box(
                                    modifier = Modifier
                                        .offset(x = gx, y = gy)
                                        .size(width = gw, height = gh)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            if (tpColors.isDark) Color.White.copy(alpha = 0.04f)
                                            else Color.White.copy(alpha = 0.42f)
                                        )
                                        .border(
                                            width = 0.75.dp,
                                            color = if (tpColors.isDark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.85f),
                                            shape = RoundedCornerShape(14.dp)
                                        )
                                ) {
                                    if (group.height >= 54f && group.width >= 64f) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(22.dp)
                                                .padding(horizontal = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = if (isId) group.cluster.labelId else group.cluster.labelEn,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = heatmapFixedSp(9.2f),
                                                    fontWeight = FontWeight.Bold,
                                                    color = tpColors.textSecondary
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = PriceFormatter.formatPercent(group.aggregateChangePct),
                                                style = TabularMonoTextStyle.copy(
                                                    fontSize = heatmapFixedSp(9.2f),
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = if (aggPos) tpColors.greenText else tpColors.redText
                                                ),
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 3D Extruded Tiles with animated timeframe morphing + long-press quick rebalance
                    activeTileRects.forEach { rect ->
                        val tile = rect.item
                        key(tile.asset.tvSymbol) {
                            val gutter = if (rect.width >= 20f && rect.height >= 20f) 2.dp else 0.75.dp
                            val animX by animateDpAsState(rect.x.dp + gutter, tween(340), label = "tx")
                            val animY by animateDpAsState(rect.y.dp + gutter, tween(340), label = "ty")
                            val animW by animateDpAsState((rect.width.dp - gutter * 2).coerceAtLeast(4.dp), tween(340), label = "tw")
                            val animH by animateDpAsState((rect.height.dp - gutter * 2).coerceAtLeast(4.dp), tween(340), label = "th")
                            val isSelected = selectedTvSymbol == tile.asset.tvSymbol

                            HeatmapTreemapTile(
                                tile = tile,
                                colorMode = colorMode,
                                maxAbsSpreadPct = model.maxAbsSpreadPct,
                                isPortfolioBenchmark = model.isPortfolioBenchmark,
                                isSelected = isSelected,
                                onClick = {
                                    haptics.selectionTick()
                                    if (isSelected) {
                                        onSelectAsset(tile.asset)
                                    } else {
                                        selectedTvSymbol = tile.asset.tvSymbol
                                    }
                                },
                                onLongClick = {
                                    haptics.confirm()
                                    selectedTvSymbol = tile.asset.tvSymbol
                                    quickRebalanceTile = tile
                                },
                                modifier = Modifier
                                    .offset(x = animX, y = animY)
                                    .size(width = animW, height = animH)
                                    .testTag("heatmap_tile_${tile.asset.symbol}")
                            )
                        }
                    }
                }
            }

            // 5. Interactive Frosted-Glass Tooltip Overlay for Tapped Tile
            AnimatedVisibility(
                visible = selectedTile != null,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                selectedTile?.let { tile ->
                    HeatmapFrostedTooltip(
                        tile = tile,
                        isPortfolioBenchmark = model.isPortfolioBenchmark,
                        isId = isId,
                        onOpenDetail = {
                            haptics.tap()
                            onSelectAsset(tile.asset)
                        },
                        onQuickRebalance = {
                            haptics.tap()
                            quickRebalanceTile = tile
                        },
                        onDismiss = { selectedTvSymbol = null }
                    )
                }
            }

            if (selectedTile == null) {
                Text(
                    text = if (isId) {
                        "Ketuk untuk detail • Tahan blok untuk quick rebalance • Cubit 2 jari untuk zoom."
                    } else {
                        "Tap for detail • Long-press block for quick rebalance • Pinch with 2 fingers to zoom."
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        color = tpColors.textSubtle
                    )
                )
            }
        }
    }

    // Long-Press Quick Rebalance Dialog
    quickRebalanceTile?.let { tile ->
        HeatmapQuickRebalanceDialog(
            tile = tile,
            holdings = holdings,
            snapshots = snapshots,
            usdToIdrRate = usdToIdrRate,
            rebalanceTargets = rebalanceTargets,
            isId = isId,
            onSaveTargets = { updated ->
                haptics.confirm()
                onSaveRebalanceTargets(updated)
                quickRebalanceTile = null
            },
            onAddToPortfolio = onQuickAddToPortfolio?.let { addFn ->
                {
                    quickRebalanceTile = null
                    addFn(tile.asset)
                }
            },
            onOpenDetail = {
                quickRebalanceTile = null
                onSelectAsset(tile.asset)
            },
            onDismiss = { quickRebalanceTile = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeatmapFrostedTooltip(
    tile: HeatmapTileInput,
    isPortfolioBenchmark: Boolean,
    isId: Boolean,
    onOpenDetail: () -> Unit,
    onQuickRebalance: () -> Unit,
    onDismiss: () -> Unit
) {
    val tpColors = TradePulseTheme.colors
    val relPositive = tile.relativeChangePct >= 0.0
    val relColor = if (relPositive) tpColors.greenText else tpColors.redText
    val relBg = if (relPositive) tpColors.greenSoft else tpColors.redSoft
    val benchName = if (isPortfolioBenchmark) {
        if (isId) "vs Portofolio" else "vs Portfolio"
    } else {
        "vs Watchlist"
    }

    LiquidGlassChromeSurface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("heatmap_frosted_tooltip"),
        shape = RoundedCornerShape(22.dp),
        cornerRadius = 22.dp,
        elevation = 10.dp,
        tintColor = if (tile.isHighCorrelation) tpColors.amberAccent else null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Row 1: Asset title + Close button (no crowding on Large display scale)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AssetLogoAvatar(asset = tile.asset, size = 38.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tile.asset.symbol,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                color = tpColors.textPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = tile.asset.displayName,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = tpColors.textMuted
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(Modifier.width(8.dp))

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(tpColors.pillBg)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = if (isId) "Tutup info" else "Close tooltip",
                        tint = tpColors.textMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Row 2: Metric pills in FlowRow so Large fonts wrap cleanly without overlapping
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(relBg)
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "$benchName ${PriceFormatter.formatPercent(tile.relativeChangePct)}",
                        style = TabularMonoTextStyle.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = relColor
                        ),
                        maxLines = 1
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(tpColors.subtleSurface)
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "${tile.timeframe.label} ${PriceFormatter.formatPercent(tile.rawChangePct)}",
                        style = TabularMonoTextStyle.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = tpColors.textSecondary
                        ),
                        maxLines = 1
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(tpColors.blueSoft)
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Vol ${String.format(Locale.US, "%.1f", tile.volatilityPct)}%",
                        style = TabularMonoTextStyle.copy(
                            fontSize = 11.sp,
                            color = tpColors.blueOnSoft,
                            fontWeight = FontWeight.SemiBold
                        ),
                        maxLines = 1
                    )
                }
            }

            // Row 3: High correlation risk note (if applicable)
            if (tile.isHighCorrelation && tile.topHoldingSymbol.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(tpColors.amberSoft.copy(alpha = 0.72f))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Link,
                        contentDescription = null,
                        tint = tpColors.amberText,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (isId) {
                            "Korelasi tinggi dgn posisi utama ${tile.topHoldingSymbol} (r = ${String.format(Locale.US, "%.2f", tile.correlationWithTopHolding)}) — risiko konsentrasi tinggi."
                        } else {
                            "High correlation with top holding ${tile.topHoldingSymbol} (r = ${String.format(Locale.US, "%.2f", tile.correlationWithTopHolding)}) — elevated concentration risk."
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = tpColors.amberText
                        )
                    )
                }
            }

            // Row 4: Full-width spacious action buttons (zero stacking on Large fonts)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("heatmap_tooltip_rebalance")
                        .clip(RoundedCornerShape(14.dp))
                        .background(tpColors.amberSoft)
                        .clickable(onClick = onQuickRebalance)
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Balance,
                        contentDescription = null,
                        tint = tpColors.amberText,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isId) "Rebalance" else "Rebalance",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = tpColors.amberText
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("heatmap_tooltip_open_detail")
                        .clip(RoundedCornerShape(14.dp))
                        .background(tpColors.blueAccent)
                        .clickable(onClick = onOpenDetail)
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = if (isId) "Buka Detail" else "Open Detail",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.width(5.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HeatmapTreemapTile(
    tile: HeatmapTileInput,
    colorMode: HeatmapColorMode,
    maxAbsSpreadPct: Double,
    isPortfolioBenchmark: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tpColors = TradePulseTheme.colors
    val isDark = tpColors.isDark
    val prefersReducedMotion = rememberPrefersReducedMotion()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && !prefersReducedMotion) 0.965f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "tile_press_scale"
    )

    val activeDelta = if (colorMode == HeatmapColorMode.RELATIVE_TO_PORTFOLIO) {
        tile.relativeChangePct
    } else {
        tile.rawChangePct
    }

    val intensity = (abs(activeDelta) / maxAbsSpreadPct.coerceAtLeast(0.5)).toFloat().coerceIn(0.20f, 1f)
    val isNeutral = !tile.hasLivePrice || abs(activeDelta) <= 0.05

    val targetBaseColor = when {
        isNeutral -> if (isDark) Color(0xFF2C2C2E) else Color(0xFFD1D1D6)
        activeDelta > 0.0 -> {
            // Classic rich trading chart green spectrum (Apple Stocks / TradingView)
            val softGreen = if (isDark) Color(0xFF166534) else Color(0xFF86EFAC)
            val richGreen = if (isDark) Color(0xFF22C55E) else Color(0xFF16A34A)
            lerp(softGreen, richGreen, intensity)
        }
        else -> {
            // Brighter, fresher crimson-coral spectrum
            val softRed = if (isDark) Color(0xFFB91C1C) else Color(0xFFFDA4AF)
            val richRed = if (isDark) Color(0xFFEF4444) else Color(0xFFDC2626)
            lerp(softRed, richRed, intensity)
        }
    }

    val animatedBg by animateColorAsState(
        targetValue = targetBaseColor,
        animationSpec = tween(durationMillis = 360),
        label = "heatmap_tile_color"
    )
    val baseExtrusionColor = lerp(animatedBg, Color.Black, if (isDark) 0.44f else 0.25f)

    val useWhiteInk = !isNeutral && (isDark || intensity >= 0.34f)
    val titleColor = when {
        useWhiteInk -> Color.White
        activeDelta > 0.0 && !isNeutral -> Color(0xFF14532D)
        else -> tpColors.textPrimary
    }
    val subColor = when {
        useWhiteInk -> Color.White.copy(alpha = 0.88f)
        activeDelta > 0.0 && !isNeutral -> Color(0xFF166534)
        else -> tpColors.textSecondary
    }

    val symbolLabel = when (tile.asset.symbol) {
        "XAUUSD" -> "GOLD"
        "USDIDR" -> "USD/IDR"
        else -> tile.asset.symbol
    }

    val primaryDeltaLabel = if (!tile.hasLivePrice) "—" else PriceFormatter.formatPercent(activeDelta)

    val secondaryLabel = when {
        !tile.hasLivePrice -> "..."
        colorMode == HeatmapColorMode.RELATIVE_TO_PORTFOLIO -> {
            val benchTag = if (isPortfolioBenchmark) "vs Port" else "vs Avg"
            "$benchTag • ${tile.timeframe.label} ${PriceFormatter.formatPercent(tile.rawChangePct)}"
        }
        else -> tile.asset.displayName
    }

    val shape = RoundedCornerShape(12.dp)
    val corrGlowColor = Color(0xFFF59E0B)

    // 3D Extruded Tile Stack: darker bottom Z-slab + elevated specular top face + correlation glow rim
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(shape)
            .background(baseExtrusionColor)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize()
        ) {
            val availW = maxWidth
            val availH = maxHeight
            val safeExtrusionDp = ((3.0f + 3.5f * tile.volumeOrVolatilityDepth) + if (isSelected) 1.5f else 0f)
                .coerceAtMost((availH.value * 0.14f).coerceAtLeast(1.5f))
                .dp
            val extrusionDp by animateDpAsState(
                targetValue = safeExtrusionDp,
                animationSpec = tween(durationMillis = 220),
                label = "heatmap_extrusion"
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = extrusionDp)
                    .clip(shape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                lerp(animatedBg, Color.White, if (isDark) 0.14f else 0.20f),
                                animatedBg
                            )
                        )
                    )
                    .drawWithContent {
                        drawContent()
                        val r = 12.dp.toPx()
                        // Soft top iOS specular catch-light
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = if (isDark) 0.24f else 0.40f),
                                    Color.Transparent
                                ),
                                startY = 0f,
                                endY = size.height * 0.45f
                            ),
                            cornerRadius = CornerRadius(r, r)
                        )
                        // Ambient concentration correlation halo if strongly correlated with top holding
                        if (tile.isHighCorrelation) {
                            val glowStroke = 2.2.dp.toPx()
                            val glowInset = glowStroke / 2f
                            drawRoundRect(
                                color = corrGlowColor.copy(alpha = 0.88f),
                                topLeft = Offset(glowInset, glowInset),
                                size = Size(size.width - glowStroke, size.height - glowStroke),
                                cornerRadius = CornerRadius(r, r),
                                style = Stroke(width = glowStroke)
                            )
                        } else {
                            val strokePx = if (isSelected) 1.8.dp.toPx() else 1.dp.toPx()
                            val inset = strokePx / 2f
                            drawRoundRect(
                                color = if (isSelected) {
                                    Color.White.copy(alpha = 0.92f)
                                } else {
                                    Color.White.copy(alpha = if (isDark) 0.24f else 0.54f)
                                },
                                topLeft = Offset(inset, inset),
                                size = Size(size.width - strokePx, size.height - strokePx),
                                cornerRadius = CornerRadius(r, r),
                                style = Stroke(width = strokePx)
                            )
                        }
                    }
                    .padding(
                        horizontal = if (availW >= 56.dp) 8.dp else 4.dp,
                        vertical = if (availH >= 42.dp) 5.dp else 2.dp
                    )
            ) {
                val innerH = (availH - extrusionDp).coerceAtLeast(0.dp)
                val showSymbol = availW >= 28.dp && innerH >= 20.dp
                val showDelta = availW >= 36.dp && innerH >= 34.dp
                val isSpacious = availW >= 94.dp && innerH >= 68.dp
                val isMedium = availW >= 62.dp && innerH >= 48.dp

                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.Start
                ) {
                    if (showSymbol) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = symbolLabel,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = heatmapFixedSp(
                                        when {
                                            isSpacious -> 13.5f
                                            availW >= 48.dp -> 11f
                                            else -> 9f
                                        }
                                    ),
                                    color = titleColor
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (tile.isHighCorrelation && (isSpacious || isMedium)) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(Color(0xFFF59E0B).copy(alpha = 0.92f))
                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                ) {
                                    Text(
                                        text = "r${String.format(Locale.US, "%.1f", tile.correlationWithTopHolding)}",
                                        style = TabularMonoTextStyle.copy(
                                            fontSize = heatmapFixedSp(7.5f),
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color(0xFF1C1917)
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    if (showDelta) {
                        Text(
                            text = primaryDeltaLabel,
                            style = TabularMonoTextStyle.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = heatmapFixedSp(if (isSpacious) 12f else 9.8f),
                                color = titleColor
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Clip
                        )
                    }

                    if (isSpacious) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = secondaryLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = heatmapFixedSp(9.5f),
                                color = subColor,
                                fontWeight = FontWeight.Medium
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else if (isMedium && colorMode == HeatmapColorMode.RELATIVE_TO_PORTFOLIO && tile.hasLivePrice) {
                        Text(
                            text = "${tile.timeframe.label} ${PriceFormatter.formatPercent(tile.rawChangePct)}",
                            style = TabularMonoTextStyle.copy(
                                fontSize = heatmapFixedSp(8.5f),
                                color = subColor
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeatmapQuickRebalanceDialog(
    tile: HeatmapTileInput,
    holdings: List<PortfolioHolding>,
    snapshots: Map<String, MarketAssetSnapshot>,
    usdToIdrRate: Double,
    rebalanceTargets: Map<String, Double>,
    isId: Boolean,
    onSaveTargets: (Map<String, Double>) -> Unit,
    onAddToPortfolio: (() -> Unit)?,
    onOpenDetail: () -> Unit,
    onDismiss: () -> Unit
) {
    val tpColors = TradePulseTheme.colors
    val haptics = rememberTactileHaptics()
    val safeRate = if (usdToIdrRate.isFinite() && usdToIdrRate > 100.0) usdToIdrRate else 16_350.0

    val groupedHoldings = remember(holdings, snapshots, safeRate) {
        holdings.groupBy { it.tvSymbol }.mapValues { (_, list) ->
            list.sumOf { h ->
                val live = snapshots[h.tvSymbol]?.lastPrice?.takeIf { it > 0.0 } ?: h.averagePrice
                val factor = if (h.category == AssetCategory.IDX_STOCK.name) 1.0 / safeRate else 1.0
                (live * h.quantity * factor).coerceAtLeast(0.0)
            }
        }
    }
    val totalUsd = groupedHoldings.values.sum().coerceAtLeast(1e-6)
    val isHeld = groupedHoldings.containsKey(tile.asset.tvSymbol)
    val currentWeightPct = if (isHeld) ((groupedHoldings[tile.asset.tvSymbol] ?: 0.0) / totalUsd) * 100.0 else 0.0

    val holdingKeys = groupedHoldings.keys.toList()
    val equalWeight = if (holdingKeys.isNotEmpty()) 100.0 / holdingKeys.size else 100.0
    val initialTargetPct = (rebalanceTargets[tile.asset.tvSymbol] ?: equalWeight)
        .coerceIn(0.0, 100.0)
        .toFloat()

    var sliderPct by remember(tile.asset.tvSymbol) { mutableFloatStateOf(initialTargetPct) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tpColors.cardBg,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AssetLogoAvatar(asset = tile.asset, size = 40.dp)
                Column {
                    Text(
                        text = if (isId) "Quick Rebalance • ${tile.asset.symbol}" else "Quick Rebalance • ${tile.asset.symbol}",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = tpColors.textPrimary
                        )
                    )
                    Text(
                        text = tile.asset.displayName,
                        style = MaterialTheme.typography.labelSmall.copy(color = tpColors.textMuted),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (isHeld) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isId) "Bobot Saat Ini: ${String.format(Locale.US, "%.1f", currentWeightPct)}%"
                            else "Current Weight: ${String.format(Locale.US, "%.1f", currentWeightPct)}%",
                            style = TabularMonoTextStyle.copy(fontSize = 12.sp, color = tpColors.textMuted)
                        )
                        Text(
                            text = if (isId) "Target: ${sliderPct.roundToInt()}%" else "Target: ${sliderPct.roundToInt()}%",
                            style = TabularMonoTextStyle.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = tpColors.blueAccent
                            )
                        )
                    }

                    val maxSlider = if (holdingKeys.size <= 1) 100f else 85f
                    Slider(
                        value = sliderPct.coerceIn(0f, maxSlider),
                        onValueChange = { sliderPct = it.roundToInt().toFloat() },
                        valueRange = 0f..maxSlider,
                        colors = SliderDefaults.colors(
                            thumbColor = tpColors.blueAccent,
                            activeTrackColor = tpColors.blueAccent
                        ),
                        modifier = Modifier.testTag("quick_rebalance_slider")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "-5%" to ((sliderPct - 5f).coerceIn(0f, maxSlider)),
                            (if (isId) "Setara" else "Equal") to equalWeight.toFloat().coerceIn(0f, maxSlider),
                            "+5%" to ((sliderPct + 5f).coerceIn(0f, maxSlider))
                        ).forEach { (label, nextVal) ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(tpColors.subtleSurface)
                                    .clickable {
                                        haptics.selectionTick()
                                        sliderPct = nextVal.roundToInt().toFloat()
                                    }
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = tpColors.textPrimary
                                    )
                                )
                            }
                        }
                    }

                    Text(
                        text = if (isId) {
                            "Aset portofolio lain otomatis disesuaikan secara proporsional agar total tetap 100%."
                        } else {
                            "Other portfolio holdings scale proportionally so total allocation remains 100%."
                        },
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 11.sp,
                            color = tpColors.textMuted
                        )
                    )
                } else {
                    Text(
                        text = if (isId) {
                            "${tile.asset.symbol} ada di Watchlist tetapi belum dimiliki di Portofolio. Tambahkan posisi untuk menyertakannya di AI Rebalancing Assistant."
                        } else {
                            "${tile.asset.symbol} is on your Watchlist but not yet in your Portfolio. Add a holding to include it in the AI Rebalancing Assistant."
                        },
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = tpColors.textSecondary,
                            lineHeight = 18.sp
                        )
                    )
                    if (onAddToPortfolio != null) {
                        LiquidGlassButton(
                            onClick = onAddToPortfolio,
                            accentColor = tpColors.blueAccent,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("quick_rebalance_add_portfolio")
                        ) {
                            Text(
                                text = if (isId) "Tambah ke Portofolio" else "Add to Portfolio",
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (isHeld) {
                LiquidGlassButton(
                    onClick = {
                        val targetPct = sliderPct.roundToInt().toDouble().coerceIn(0.0, 100.0)
                        val remainingPct = (100.0 - targetPct).coerceAtLeast(0.0)
                        val others = holdingKeys.filter { it != tile.asset.tvSymbol }
                        val nextMap = LinkedHashMap<String, Double>()
                        nextMap[tile.asset.tvSymbol] = targetPct
                        if (others.isNotEmpty()) {
                            val otherExistingSum = others.sumOf { key ->
                                (rebalanceTargets[key] ?: equalWeight).coerceAtLeast(0.01)
                            }
                            others.forEach { key ->
                                val base = (rebalanceTargets[key] ?: equalWeight).coerceAtLeast(0.01)
                                nextMap[key] = (base / otherExistingSum) * remainingPct
                            }
                        }
                        onSaveTargets(nextMap)
                    },
                    accentColor = tpColors.blueAccent,
                    modifier = Modifier.testTag("quick_rebalance_save_button")
                ) {
                    Text(
                        text = if (isId) "Simpan Target" else "Save Target",
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                TextButton(onClick = onOpenDetail) {
                    Text(
                        text = if (isId) "Buka Detail" else "Open Detail",
                        color = tpColors.blueAccent,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = if (isId) "Batal" else "Cancel",
                    color = tpColors.textMuted
                )
            }
        }
    )
}
