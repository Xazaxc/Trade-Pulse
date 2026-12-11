package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AssetCategory
import com.example.data.MarketAssetSnapshot
import com.example.data.ResolvedAsset
import com.example.ui.theme.AppleGreen
import com.example.ui.theme.AppleRed
import com.example.ui.theme.ConcentricTokens
import com.example.ui.theme.TabularMonoTextStyle
import com.example.ui.theme.TradePulseTheme
import com.example.util.DisplayCurrency
import com.example.util.PriceFormatter
import com.example.util.rememberTactileHaptics

/**
 * Pure Apple Stocks Inset Row used directly inside AppleInsetGroupedCard containers
 * (zero outer card chrome so rows unite into clean iOS grouped sections with 0.55dp hairlines).
 */
@Composable
fun MarketAssetRowContent(
    asset: ResolvedAsset,
    snapshot: MarketAssetSnapshot?,
    currency: DisplayCurrency,
    usdToIdrRate: Double,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false
) {
    val haptics = rememberTactileHaptics()
    val tpColors = TradePulseTheme.colors
    val adaptive = TradePulseTheme.adaptive
    val pct = snapshot?.changePercent ?: 0.0
    val isUp = pct >= 0.0
    val lineColor = if (isUp) AppleGreen else AppleRed
    val isGoldSpot = asset.symbol == "XAUUSD"

    val tickFlash = rememberLivePriceTickFlash(
        price = snapshot?.lastPrice,
        symbolKey = asset.tvSymbol
    )

    val lastPrice = snapshot?.lastPrice
    val priceScale = snapshot?.priceScale ?: 100
    val priceText = remember(lastPrice, priceScale, asset.category, asset.symbol, currency, usdToIdrRate, isGoldSpot) {
        if (lastPrice != null) {
            PriceFormatter.formatPriceDisplay(
                price = lastPrice,
                isIdxStock = asset.category == AssetCategory.IDX_STOCK,
                isIndex = asset.category == AssetCategory.INDEX,
                isUsdIdr = asset.symbol == "USDIDR",
                currency = currency,
                usdToIdrRate = usdToIdrRate,
                compact = true,
                priceScale = priceScale,
                isGoldSpot = isGoldSpot
            )
        } else null
    }

    val goldIdrPerGramLabel = remember(isGoldSpot, lastPrice, usdToIdrRate) {
        if (isGoldSpot && lastPrice != null && lastPrice > 0.0 && usdToIdrRate > 0.0) {
            "≈ ${PriceFormatter.formatGoldIdrPerGram(lastPrice, usdToIdrRate)}"
        } else null
    }

    val pctText = remember(pct) { PriceFormatter.formatPercent(pct) }
    val sparklinePrices = remember(snapshot?.sparklineCloses, snapshot?.dailyCandles, lastPrice) {
        snapshot?.effectiveSparklinePrices().orEmpty()
    }

    val rowHighlight = if (isSelected) {
        if (tpColors.isDark) Color(0xFF242426) else tpColors.blueSoft
    } else {
        Color.Transparent
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .testTag("market_card_${asset.symbol}")
            .background(rowHighlight)
            .iosTactilePress {
                haptics.tap()
                onClick()
            }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (adaptive.shouldStackHeaderRows) 8.dp else 11.dp)
    ) {
        // Left: Asset Emblem + Symbol + Exchange Pill + Company Name
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AssetLogoAvatar(
                asset = asset,
                size = adaptive.avatarSizeDp.coerceIn(38f, 44f).dp
            )
            Spacer(Modifier.width(if (adaptive.shouldStackHeaderRows) 9.dp else 12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = when (asset.symbol) {
                            "USDIDR" -> "USD/IDR"
                            "EURUSD" -> "EUR/USD"
                            "XAUUSD" -> "XAU/USD"
                            "XAGUSD" -> "XAG/USD"
                            else -> asset.symbol
                        },
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = tpColors.textPrimary,
                            fontSize = adaptive.constrainedBadgeSp(14.5f).sp,
                            letterSpacing = (-0.25).sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(tpColors.blueSoft)
                            .border(0.6.dp, tpColors.blueAccent.copy(alpha = 0.25f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 5.5.dp, vertical = 1.5.dp)
                    ) {
                        Text(
                            text = asset.exchange,
                            style = TabularMonoTextStyle.copy(
                                fontSize = adaptive.constrainedBadgeSp(9f).sp,
                                color = tpColors.blueOnSoft,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (goldIdrPerGramLabel != null) {
                    val goldPillBg = if (tpColors.isDark) Color(0xFF231A0B) else Color(0xFFFFF8E6)
                    val goldPillBorder = if (tpColors.isDark) {
                        Color(0xFFFBBF24).copy(alpha = 0.45f)
                    } else {
                        Color(0xFFD97706).copy(alpha = 0.45f)
                    }
                    val goldPillInk = if (tpColors.isDark) Color(0xFFFDE68A) else Color(0xFF6E3200)
                    Box(
                        modifier = Modifier
                            .testTag("market_gold_idr_label")
                            .clip(CircleShape)
                            .background(goldPillBg)
                            .border(BorderStroke(0.75.dp, goldPillBorder), CircleShape)
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = goldIdrPerGramLabel,
                            style = TabularMonoTextStyle.copy(
                                color = goldPillInk,
                                fontSize = adaptive.constrainedBadgeSp(10.8f).sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Text(
                        text = asset.displayName,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = tpColors.textMuted,
                            fontSize = adaptive.constrainedBadgeSp(11.5f).sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Center: Synchronized Intraday Sparkline
        IntradaySparkline(
            prices = sparklinePrices,
            previousClose = snapshot?.previousClose,
            lineColor = lineColor,
            tickFlash = tickFlash,
            modifier = Modifier
                .width(adaptive.sparklineWidthDp.dp)
                .height(28.dp)
        )

        // Right: Tabular Live Price + Apple Stocks Uniform-Width Delta Pill
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (priceText != null) {
                Text(
                    text = priceText,
                    style = TabularMonoTextStyle.copy(
                        fontSize = adaptive.constrainedBadgeSp(14f).sp,
                        fontWeight = FontWeight.Bold,
                        color = tpColors.textPrimary
                    ),
                    maxLines = 1
                )
            } else {
                AppleSkeletonBlock(
                    modifier = Modifier
                        .width(64.dp)
                        .height(15.dp),
                    cornerRadius = 7.dp
                )
            }

            if (snapshot != null) {
                Box(
                    modifier = Modifier
                        .widthIn(min = 66.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isUp) tpColors.greenSoft else tpColors.redSoft)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = pctText,
                        style = TabularMonoTextStyle.copy(
                            fontSize = adaptive.constrainedBadgeSp(10.5f).sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isUp) tpColors.greenText else tpColors.redText
                        ),
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                }
            } else {
                AppleSkeletonBlock(
                    modifier = Modifier
                        .width(56.dp)
                        .height(18.dp),
                    cornerRadius = 8.dp
                )
            }
        }
    }
}

/**
 * Standalone Card wrapper for 2-column Tablet/Landscape grid cells and inline search overlays.
 */
@Composable
fun MarketListCard(
    asset: ResolvedAsset,
    snapshot: MarketAssetSnapshot?,
    currency: DisplayCurrency,
    usdToIdrRate: Double,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false
) {
    val tpColors = TradePulseTheme.colors
    val cardBg = if (isSelected) {
        if (tpColors.isDark) Color(0xFF242426) else tpColors.blueSoft
    } else {
        tpColors.cardBg
    }
    val liveBorderAccent = if (isSelected) tpColors.blueAccent else null

    Ios3DCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = ConcentricTokens.CardRadius - 4.dp,
        elevation = if (isSelected) 9.dp else 5.dp,
        containerColor = cardBg,
        accentGlowColor = if (isSelected) tpColors.blueAccent else null,
        borderAccentColor = liveBorderAccent
    ) {
        MarketAssetRowContent(
            asset = asset,
            snapshot = snapshot,
            currency = currency,
            usdToIdrRate = usdToIdrRate,
            onClick = onClick,
            isSelected = isSelected
        )
    }
}

@Composable
fun IntradaySparkline(
    prices: List<Double>,
    previousClose: Double?,
    lineColor: Color,
    modifier: Modifier = Modifier,
    tickFlash: LiveTickFlashState = LiveTickFlashState()
) {
    val tpColors = TradePulseTheme.colors
    val baselineColor = if (tpColors.isDark) Color(0xFF3F3F46) else Color(0xFFCBD5E1)
    val refLineColor = if (tpColors.isDark) Color(0xFF52525B) else Color(0xFF94A3B8)
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f) }

    Box(
        modifier = modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val padY = 3.5.dp.toPx()
            val padRight = 5.dp.toPx()
            val drawW = (w - padRight).coerceAtLeast(1f)
            val glowStroke = Stroke(width = 3.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            val mainStroke = Stroke(width = 1.85.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            val baselineStrokePx = 1.2.dp.toPx()
            val refStrokePx = 0.9.dp.toPx()
            val dotHaloRadius = 4.2.dp.toPx()
            val dotCoreRadius = 2.3.dp.toPx()

            if (prices.size < 2) {
                onDrawBehind {
                    drawLine(
                        color = baselineColor,
                        start = Offset(0f, h / 2f),
                        end = Offset(w, h / 2f),
                        strokeWidth = baselineStrokePx,
                        pathEffect = dashEffect
                    )
                }
            } else {
                var minVal = Double.POSITIVE_INFINITY
                var maxVal = Double.NEGATIVE_INFINITY
                for (i in prices.indices) {
                    val v = prices[i]
                    if (v < minVal) minVal = v
                    if (v > maxVal) maxVal = v
                }
                if (previousClose != null && previousClose > 0.0) {
                    if (previousClose < minVal) minVal = previousClose
                    if (previousClose > maxVal) maxVal = previousClose
                }
                if (!minVal.isFinite() || !maxVal.isFinite()) {
                    onDrawBehind {}
                } else {
                    val rawRange = maxVal - minVal
                    fun mapY(v: Double): Float {
                        if (rawRange <= 1e-12) return h / 2f
                        val norm = ((v - minVal) / rawRange).toFloat().coerceIn(0f, 1f)
                        return h - padY - norm * (h - padY * 2f)
                    }

                    val refY = if (previousClose != null && previousClose > 0.0) mapY(previousClose) else null
                    val stepX = drawW / (prices.size - 1).coerceAtLeast(1).toFloat()
                    val linePath = Path()
                    val fillPath = Path()
                    var prevX = 0f
                    var prevY = 0f
                    for (idx in prices.indices) {
                        val ptX = idx * stepX
                        val ptY = mapY(prices[idx])
                        if (idx == 0) {
                            linePath.moveTo(ptX, ptY)
                            fillPath.moveTo(ptX, h)
                            fillPath.lineTo(ptX, ptY)
                        } else {
                            val midX = (prevX + ptX) * 0.5f
                            linePath.cubicTo(midX, prevY, midX, ptY, ptX, ptY)
                            fillPath.cubicTo(midX, prevY, midX, ptY, ptX, ptY)
                        }
                        prevX = ptX
                        prevY = ptY
                    }
                    fillPath.lineTo(prevX, h)
                    fillPath.close()

                    val endPt = Offset(prevX, prevY)
                    val baseFillBrush = Brush.verticalGradient(
                        colors = listOf(lineColor.copy(alpha = 0.24f), Color.Transparent),
                        startY = padY,
                        endY = h
                    )
                    val refColorAlpha = refLineColor.copy(alpha = 0.7f)
                    val baseGlowColor = lineColor.copy(alpha = 0.22f)
                    val haloColor = lineColor.copy(alpha = 0.30f)

                    onDrawBehind {
                        if (refY != null) {
                            drawLine(
                                color = refColorAlpha,
                                start = Offset(0f, refY),
                                end = Offset(drawW, refY),
                                strokeWidth = refStrokePx,
                                pathEffect = dashEffect
                            )
                        }
                        if (tickFlash.isActive) {
                            val flashBrush = Brush.verticalGradient(
                                colors = listOf(
                                    lineColor.copy(alpha = 0.24f + 0.14f * tickFlash.intensity),
                                    Color.Transparent
                                ),
                                startY = padY,
                                endY = h
                            )
                            drawPath(path = fillPath, brush = flashBrush)
                            drawPath(
                                path = linePath,
                                color = lineColor.copy(alpha = 0.22f + 0.16f * tickFlash.intensity),
                                style = glowStroke
                            )
                        } else {
                            drawPath(path = fillPath, brush = baseFillBrush)
                            drawPath(path = linePath, color = baseGlowColor, style = glowStroke)
                        }
                        drawPath(path = linePath, color = lineColor, style = mainStroke)

                        if (tickFlash.isActive) {
                            val expandProgress = 1f - tickFlash.intensity
                            val rippleRadius = (3.4f + expandProgress * 4.8f).dp.toPx()
                            drawCircle(
                                color = lineColor.copy(alpha = (0.38f * tickFlash.intensity).coerceIn(0f, 1f)),
                                radius = rippleRadius,
                                center = endPt
                            )
                        }
                        drawCircle(color = haloColor, radius = dotHaloRadius, center = endPt)
                        drawCircle(color = lineColor, radius = dotCoreRadius, center = endPt)
                    }
                }
            }
        }
    )
}
