package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingFlat
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.MarketHeadline
import com.example.domain.Candle
import com.example.domain.CandlestickForecastDirection
import com.example.domain.CandlestickForwardForecast
import com.example.domain.candlestick.CalibrationReadinessTier
import com.example.domain.candlestick.EntryTimingVerdict
import com.example.domain.candlestick.HmmMarketRegime
import com.example.domain.candlestick.LiveCandlestickCalibrationEngine
import com.example.domain.candlestick.LiveSessionMode
import com.example.domain.candlestick.MicroTickSample
import com.example.domain.candlestick.PerSecondCandlestickEngine
import com.example.domain.candlestick.PerSecondEntryPlan
import com.example.domain.candlestick.TradeWindowDuration
import com.example.ui.theme.ConcentricTokens
import com.example.ui.theme.TabularMonoTextStyle
import com.example.ui.theme.TradePulseTheme
import com.example.ui.theme.rememberPrefersReducedMotion
import com.example.util.AppLanguage
import com.example.util.rememberTactileHaptics
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private enum class ProjectionHorizonMode {
    STANDARD_BAR,
    PER_SECOND_1S
}

/**
 * Compact, Apple HIG-proportioned Candlestick Pattern Projection card visually harmonized
 * with [NativeTechnicalGaugeCard] inside the Technical pager.
 *
 * Offers two switchable versions right in the card:
 * 1. **Standar (Bar)**: Multi-bar candlestick projection (`Candle 1..3`) with 100% OHLC & direction parity.
 * 2. **Per Detik (1s)**: Live 1-second 5-layer microstructure engine (`+1 dtk`, `+2 dtk`, `+3 dtk`)
 *    running in real time every second with 100% multi-layer analysis coverage.
 *
 * Deep calibration & risk diagnostics live inside an Apple HIG collapsible drawer so the card's
 * resting height stays balanced with the Real-Time Technical Gauge.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CandlestickForecastCard(
    symbol: String,
    candles: List<Candle>,
    forecast: CandlestickForwardForecast,
    language: AppLanguage,
    formatPrice: (Double) -> String,
    modifier: Modifier = Modifier,
    livePrice: Double? = null,
    sessionMode: LiveSessionMode = LiveSessionMode.MARKET_OPEN_LIVE,
    sessionBadgeLabel: String? = null,
    timeframeLabel: String? = null,
    assetNews: List<MarketHeadline> = emptyList(),
    liveClockMillis: Long = 0L,
    onOpenTimesFm: (() -> Unit)? = null
) {
    val isId = language == AppLanguage.ID
    val tpColors = TradePulseTheme.colors
    val haptics = rememberTactileHaptics()
    val prefersReducedMotion = rememberPrefersReducedMotion()

    var projectionModeName by rememberSaveable(symbol) { mutableStateOf(ProjectionHorizonMode.STANDARD_BAR.name) }
    val projectionMode = remember(projectionModeName) {
        ProjectionHorizonMode.entries.firstOrNull { it.name == projectionModeName }
            ?: ProjectionHorizonMode.STANDARD_BAR
    }
    var selectedDurationName by rememberSaveable(symbol) { mutableStateOf(TradeWindowDuration.SEC_3.name) }
    val selectedDuration = remember(selectedDurationName) {
        TradeWindowDuration.entries.firstOrNull { it.name == selectedDurationName } ?: TradeWindowDuration.SEC_3
    }
    var isDetailsExpanded by rememberSaveable(symbol) { mutableStateOf(false) }

    // Interactive Per-Second Entry & Countdown Timer state
    var activeTradeIsBuy by remember(symbol) { mutableStateOf<Boolean?>(null) }
    var lockedEntryPrice by remember(symbol) { mutableDoubleStateOf(0.0) }
    var tradeStartEpochMs by remember(symbol) { mutableLongStateOf(0L) }
    var tradeEndEpochMs by remember(symbol) { mutableLongStateOf(0L) }
    var tradeDurationSec by remember(symbol) { mutableIntStateOf(3) }
    var settledExitPrice by remember(symbol) { mutableStateOf<Double?>(null) }

    val isMarketLive = sessionMode != LiveSessionMode.MARKET_CLOSED_NEXT_OPEN

    // Isolated 1-second tick buffer & ticker (runs ONLY when Per Detik mode AND market is open; ZERO fake oscillation)
    val tickBuffer = remember(symbol) { mutableStateListOf<MicroTickSample>() }
    var secondPulseMillis by remember(symbol) {
        mutableLongStateOf(
            if (isMarketLive) System.currentTimeMillis()
            else candles.lastOrNull()?.timestampMillis?.takeIf { it > 0L } ?: System.currentTimeMillis()
        )
    }
    var latestMicroLivePrice by remember(symbol) {
        mutableDoubleStateOf(
            livePrice?.takeIf { it.isFinite() && it > 0.0 }
                ?: candles.lastOrNull()?.close?.takeIf { it.isFinite() && it > 0.0 }
                ?: 100.0
        )
    }

    val baseSpotPrice = livePrice?.takeIf { it.isFinite() && it > 0.0 }
        ?: candles.lastOrNull()?.close?.takeIf { it.isFinite() && it > 0.0 }
        ?: 0.0
    val currentSpotPrice = latestMicroLivePrice.takeIf { it.isFinite() && it > 0.0 } ?: baseSpotPrice

    LaunchedEffect(symbol, livePrice, isMarketLive) {
        val p = livePrice?.takeIf { it.isFinite() && it > 0.0 }
            ?: candles.lastOrNull()?.close?.takeIf { it.isFinite() && it > 0.0 }
            ?: return@LaunchedEffect
        latestMicroLivePrice = p
        if (!isMarketLive) {
            // Market closed: freeze active timers & keep only official static price without synthesizing ticks
            activeTradeIsBuy = null
            tradeStartEpochMs = 0L
            tradeEndEpochMs = 0L
            settledExitPrice = null
            val officialTs = candles.lastOrNull()?.timestampMillis?.takeIf { it > 0L } ?: secondPulseMillis
            secondPulseMillis = officialTs
            if (tickBuffer.isEmpty()) {
                tickBuffer.add(MicroTickSample(timestampMillis = officialTs, price = p))
            }
            return@LaunchedEffect
        }
        val now = System.currentTimeMillis()
        val last = tickBuffer.lastOrNull()
        if (last == null || abs(last.price - p) > 1e-9 || (now - last.timestampMillis) >= 950L) {
            tickBuffer.add(MicroTickSample(timestampMillis = now, price = p))
            if (tickBuffer.size > 48) {
                tickBuffer.removeAt(0)
            }
        }
    }

    LaunchedEffect(symbol, projectionMode, isMarketLive, activeTradeIsBuy != null && settledExitPrice == null) {
        if (!isMarketLive) {
            // Strictly freeze per-second loop whenever market is closed
            val officialTs = candles.lastOrNull()?.timestampMillis?.takeIf { it > 0L }
            if (officialTs != null) secondPulseMillis = officialTs
            return@LaunchedEffect
        }
        if (projectionMode == ProjectionHorizonMode.PER_SECOND_1S) {
            var lastSampleAppendMs = 0L
            while (true) {
                val now = System.currentTimeMillis()
                secondPulseMillis = now
                val anchorP = livePrice?.takeIf { it.isFinite() && it > 0.0 }
                    ?: candles.lastOrNull()?.close?.takeIf { it.isFinite() && it > 0.0 }
                if (anchorP != null) {
                    val last = tickBuffer.lastOrNull()
                    val priceChanged = last == null || abs(anchorP - last.price) > anchorP * 1e-9
                    if (priceChanged || (now - lastSampleAppendMs) >= 1_000L) {
                        lastSampleAppendMs = now
                        // Strictly record the real upstream price without injecting artificial sin/cos fluctuations
                        latestMicroLivePrice = anchorP
                        if (priceChanged || tickBuffer.isEmpty()) {
                            tickBuffer.add(MicroTickSample(timestampMillis = now, price = anchorP))
                            if (tickBuffer.size > 48) {
                                tickBuffer.removeAt(0)
                            }
                        }
                    }
                }
                // Check active trade expiry immediately inside the pulse loop so settlement never lags
                if (activeTradeIsBuy != null && settledExitPrice == null && tradeEndEpochMs > 0L && now >= tradeEndEpochMs) {
                    val exitP = latestMicroLivePrice.takeIf { it.isFinite() && it > 0.0 }
                        ?: baseSpotPrice.takeIf { it > 0.0 }
                        ?: lockedEntryPrice
                    settledExitPrice = exitP
                }
                // Use 250ms cadence while an active BUY/SELL countdown is running for crisp sub-second timer & progress bar
                val delayMs = if (activeTradeIsBuy != null && settledExitPrice == null) 250L else 1_000L
                delay(delayMs)
            }
        }
    }

    // Version 1: Standard multi-bar continuously calibrated projection
    val calibration = remember(
        symbol,
        candles,
        forecast,
        livePrice,
        sessionMode,
        language,
        assetNews.size
    ) {
        LiveCandlestickCalibrationEngine.calibrateLiveProjection(
            symbol = symbol,
            rawCandles = candles,
            baseForecast = forecast,
            livePrice = livePrice,
            sessionMode = sessionMode,
            language = language,
            assetNews = assetNews
        )
    }

    // Version 2: 1-second 100% full-analysis real-time microstructure projection with selectable expiry window
    val perSecondSnapshot = remember(
        symbol,
        projectionMode,
        selectedDuration,
        secondPulseMillis / 1_000L,
        currentSpotPrice,
        calibration.calibratedForecast,
        calibration.liveSyncedCandles,
        sessionMode,
        language,
        tickBuffer.size
    ) {
        if (projectionMode == ProjectionHorizonMode.PER_SECOND_1S) {
            val isLive = sessionMode != LiveSessionMode.MARKET_CLOSED_NEXT_OPEN
            val marketProfile = com.example.domain.AssetMarketProfile.resolve(null, symbol, isLive)
            PerSecondCandlestickEngine.computePerSecondProjection(
                baseCandles = calibration.liveSyncedCandles.ifEmpty { candles },
                baseForecast = calibration.calibratedForecast,
                ticks = tickBuffer.toList(),
                livePrice = currentSpotPrice.takeIf { it > 0.0 } ?: livePrice,
                sessionMode = sessionMode,
                language = language,
                nowMillis = secondPulseMillis,
                selectedDuration = selectedDuration,
                symbol = symbol,
                marketProfile = marketProfile,
                previousDirection = calibration.calibratedForecast.direction
            )
        } else {
            null
        }
    }

    val secSnapshot = perSecondSnapshot.takeIf { projectionMode == ProjectionHorizonMode.PER_SECOND_1S }
    val isPerSecond = secSnapshot != null
    val activeForecast = secSnapshot?.secondForecast ?: calibration.calibratedForecast
    val displayCandles = secSnapshot?.recentSecondCandles
        ?: calibration.liveSyncedCandles.ifEmpty { candles }.takeLast(6)
    val liveShape = calibration.liveCandleShape

    val accentColor = when (activeForecast.direction) {
        CandlestickForecastDirection.BULLISH -> tpColors.greenAccent
        CandlestickForecastDirection.BEARISH -> tpColors.redAccent
        CandlestickForecastDirection.CONSOLIDATION -> tpColors.amberAccent
    }
    val softBg = when (activeForecast.direction) {
        CandlestickForecastDirection.BULLISH -> tpColors.greenSoft
        CandlestickForecastDirection.BEARISH -> tpColors.redSoft
        CandlestickForecastDirection.CONSOLIDATION -> tpColors.amberSoft
    }
    val onSoftText = when (activeForecast.direction) {
        CandlestickForecastDirection.BULLISH -> tpColors.greenText
        CandlestickForecastDirection.BEARISH -> tpColors.redText
        CandlestickForecastDirection.CONSOLIDATION -> tpColors.amberText
    }
    val dirIcon = when (activeForecast.direction) {
        CandlestickForecastDirection.BULLISH -> Icons.Rounded.TrendingUp
        CandlestickForecastDirection.BEARISH -> Icons.Rounded.TrendingDown
        CandlestickForecastDirection.CONSOLIDATION -> Icons.Rounded.TrendingFlat
    }

    val liveDotAlpha = if (prefersReducedMotion || !isMarketLive) {
        1f
    } else {
        val pulseTransition = rememberInfiniteTransition(label = "live_session_dot")
        val anim by pulseTransition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = if (isPerSecond) 520 else 900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "dot_alpha"
        )
        anim
    }

    // Same AppleInsetGroupedCard shell & 16.dp padding as NativeTechnicalGaugeCard so both pages look harmonious!
    AppleInsetGroupedCard(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = tween(220))
            .testTag("candlestick_forecast_card"),
        ambientTint = accentColor
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(TechnicalCardLayoutTokens.CardOuterPadding),
            verticalArrangement = Arrangement.spacedBy(TechnicalCardLayoutTokens.CardSectionGap)
        ) {
            // 1. Header (synchronized with NativeTechnicalGaugeCard proportions)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(TechnicalCardLayoutTokens.HeaderIconGap),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(TechnicalCardLayoutTokens.HeaderIconSize)
                            .clip(CircleShape)
                            .background(softBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPerSecond) Icons.Rounded.Bolt else Icons.Rounded.AutoGraph,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(TechnicalCardLayoutTokens.HeaderIconInnerSize)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isId) "Proyeksi Pola Candlestick" else "Candlestick Pattern Projection",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = tpColors.textPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitleText = if (secSnapshot != null) {
                            if (!isMarketLive) {
                                if (isId) {
                                    "Pasar Tutup · Data Terakhir Resmi ($symbol)"
                                } else {
                                    "Market Closed · Last Official Close ($symbol)"
                                }
                            } else if (isId) {
                                "Analisis 100% · Update 1 dtk · OFI ${if (secSnapshot.orderFlowImbalancePct >= 0) "+" else ""}${secSnapshot.orderFlowImbalancePct}%"
                            } else {
                                "100% Analysis · 1s Live · OFI ${if (secSnapshot.orderFlowImbalancePct >= 0) "+" else ""}${secSnapshot.orderFlowImbalancePct}%"
                            }
                        } else {
                            val tfSuffix = timeframeLabel?.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                            val closedSuffix = if (!isMarketLive) (if (isId) " · Tutup" else " · Closed") else ""
                            val patternShort = activeForecast.expectedPatternTitle
                            "$patternShort$tfSuffix$closedSuffix ($symbol)"
                        }
                        Text(
                            text = subtitleText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = tpColors.textMuted,
                                fontSize = 11.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(Modifier.width(6.dp))

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(softBg)
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = dirIcon,
                        contentDescription = null,
                        tint = onSoftText,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = when (activeForecast.direction) {
                            CandlestickForecastDirection.BULLISH -> if (isId) "Naik" else "Bullish"
                            CandlestickForecastDirection.BEARISH -> if (isId) "Turun" else "Bearish"
                            CandlestickForecastDirection.CONSOLIDATION -> if (isId) "Sideways" else "Range"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = onSoftText,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // 2. Apple HIG 2-Version Mode Switcher: Standar (Bar) vs Per Detik (1s 100% Live)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(tpColors.subtleSurface)
                    .padding(3.dp)
                    .testTag("candlestick_mode_switcher"),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val modes = listOf(
                    ProjectionHorizonMode.STANDARD_BAR to (if (isId) "Standar (Bar)" else "Standard (Bar)"),
                    ProjectionHorizonMode.PER_SECOND_1S to if (!isMarketLive) {
                        if (isId) "Per Detik · Pasar Tutup" else "Per Second · Closed"
                    } else {
                        if (isId) "Per Detik · 100% Live" else "Per Second · 100% Live"
                    }
                )
                modes.forEach { (mode, label) ->
                    val selected = projectionMode == mode
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (selected) tpColors.cardBg else Color.Transparent)
                            .clickable { projectionModeName = mode.name }
                            .padding(vertical = 7.dp, horizontal = 8.dp)
                            .testTag(if (mode == ProjectionHorizonMode.STANDARD_BAR) "mode_standard_bar" else "mode_per_second"),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (mode == ProjectionHorizonMode.PER_SECOND_1S) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .alpha(if (!isMarketLive) 0.75f else if (selected) liveDotAlpha else 0.55f)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            !isMarketLive -> tpColors.amberAccent
                                            selected -> tpColors.greenAccent
                                            else -> tpColors.textSubtle
                                        }
                                    )
                            )
                            Spacer(Modifier.width(5.dp))
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) tpColors.textPrimary else tpColors.textMuted,
                                fontSize = 11.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // 2b. Compact Single-Row Trade Duration Picker + Optimal Pill (Per Detik 100% Live mode)
            if (isPerSecond && perSecondSnapshot != null) {
                val entryPlan = perSecondSnapshot.entryPlan
                val recDur = entryPlan.recommendedDuration
                val recLabel = if (isId) recDur.shortLabelId else recDur.shortLabelEn
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (selectedDuration == recDur) tpColors.greenSoft else tpColors.blueSoft
                            )
                            .clickable {
                                haptics.tap()
                                selectedDurationName = recDur.name
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                            .testTag("per_second_optimal_duration_pill"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Timer,
                            contentDescription = null,
                            tint = if (selectedDuration == recDur) tpColors.greenText else tpColors.blueOnSoft,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = recLabel,
                            style = TabularMonoTextStyle.copy(
                                color = if (selectedDuration == recDur) tpColors.greenText else tpColors.blueOnSoft,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(tpColors.subtleSurface)
                            .padding(2.5.dp)
                            .testTag("per_second_duration_picker"),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        TradeWindowDuration.entries.forEach { dur ->
                            val isSel = selectedDuration == dur
                            val isRec = recDur == dur
                            val durLbl = if (isId) dur.shortLabelId else dur.shortLabelEn
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (isSel) tpColors.cardBg else Color.Transparent)
                                    .clickable {
                                        haptics.tap()
                                        selectedDurationName = dur.name
                                    }
                                    .padding(vertical = 5.dp)
                                    .testTag("duration_chip_${dur.name.lowercase(Locale.US)}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = durLbl,
                                    style = TabularMonoTextStyle.copy(
                                        color = when {
                                            isSel -> tpColors.textPrimary
                                            isRec -> tpColors.blueAccent
                                            else -> tpColors.textMuted
                                        },
                                        fontWeight = if (isSel || isRec) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 10.sp
                                    ),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            // 3. Synchronized Hero Chart Tile (matches NativeTechnicalGaugeCard Hero Meter proportions)
            Ios3DSubTile(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = TechnicalCardLayoutTokens.HeroTileCornerRadius
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = TechnicalCardLayoutTokens.HeroTilePaddingH,
                            vertical = 10.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    // Single compact legend + live price line
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            CanvasLegendDot(
                                color = when {
                                    !isMarketLive -> tpColors.amberAccent
                                    liveShape.isBullishNow -> tpColors.greenAccent
                                    else -> tpColors.redAccent
                                },
                                label = if (isMarketLive) "LIVE" else if (isId) "TUTUP" else "CLOSED"
                            )
                            CanvasLegendDot(
                                color = accentColor.copy(alpha = 0.78f),
                                label = if (isPerSecond) {
                                    val durLbl = if (isId) selectedDuration.shortLabelId else selectedDuration.shortLabelEn
                                    if (isId) "Proyeksi $durLbl" else "Projected $durLbl"
                                } else {
                                    if (isId) "Proyeksi +1..+3" else "Projected +1..+3"
                                }
                            )
                        }
                        val liveLastClose = displayCandles.lastOrNull()?.close
                        if (liveLastClose != null && liveLastClose > 0.0) {
                            val momStr = String.format(Locale.US, "%+.2f%%", liveShape.intraBarMomentumPct)
                            Text(
                                text = "${formatPrice(liveLastClose)} ($momStr)",
                                style = TabularMonoTextStyle.copy(
                                    color = if (liveShape.intraBarMomentumPct >= 0.0) tpColors.greenText else tpColors.redText,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.5.sp
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    val axisStepLabels = remember(isPerSecond, selectedDuration, isId) {
                        if (isPerSecond) {
                            (1..3).map { selectedDuration.formatCompactAxisLabel(it, isId) }
                        } else {
                            emptyList()
                        }
                    }

                    // Bounded responsive aspect ratio (2.35:1, clamped 124..152dp) + 62/38 horizontal split
                    FutureCandlestickGhostCanvas(
                        recentCandles = displayCandles,
                        forecast = activeForecast,
                        bullColor = tpColors.greenAccent,
                        bearColor = tpColors.redAccent,
                        neutralColor = tpColors.amberAccent,
                        confirmColor = tpColors.blueAccent,
                        dividerColor = tpColors.hairline,
                        axisLabelColor = tpColors.textMuted,
                        liveLabelBg = tpColors.cardBorder,
                        liveLabelText = tpColors.textPrimary,
                        isMarketLive = isMarketLive,
                        isPerSecondMode = isPerSecond,
                        isId = isId,
                        stepLabels = axisStepLabels,
                        formatPrice = formatPrice,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(TechnicalCardLayoutTokens.CandlestickCanvasAspectRatio)
                            .heightIn(
                                min = TechnicalCardLayoutTokens.CandlestickCanvasMinHeight,
                                max = TechnicalCardLayoutTokens.CandlestickCanvasMaxHeight
                            )
                            .testTag("candlestick_ghost_canvas")
                    )

                    // 4. Compact 2-Row Projected Candle 1, 2, 3 Strip (100% Direction-to-Probability Aligned)
                    val previewGhosts = activeForecast.ghostCandles.take(TechnicalCardLayoutTokens.MaxVisibleGhostCandles)
                    if (previewGhosts.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("candlestick_projected_steps_row"),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            previewGhosts.forEach { ghost ->
                                val isGhostUp = ghost.close >= ghost.open
                                val ghostBg = if (isGhostUp) tpColors.greenSoft.copy(alpha = 0.65f) else tpColors.redSoft.copy(alpha = 0.65f)
                                val ghostFg = if (isGhostUp) tpColors.greenText else tpColors.redText
                                val arrowSym = if (isGhostUp) "▲" else "▼"
                                val rawStepOdds = if (isGhostUp) ghost.bullProbabilityPct else (100 - ghost.bullProbabilityPct)
                                val stepOdds = rawStepOdds.coerceIn(50, 88)
                                val stepTitle = if (isPerSecond) {
                                    selectedDuration.formatCompactAxisLabel(ghost.stepIndex, isId)
                                } else {
                                    "+${ghost.stepIndex}"
                                }

                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(ghostBg)
                                        .padding(horizontal = 6.dp, vertical = 5.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = stepTitle,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = tpColors.textMuted,
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                        Text(
                                            text = "$arrowSym$stepOdds%",
                                            style = TabularMonoTextStyle.copy(
                                                color = ghostFg,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                    Text(
                                        text = formatPrice(ghost.close),
                                        style = TabularMonoTextStyle.copy(
                                            color = tpColors.textPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 10.sp
                                        ),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // 5. Integrated Bullish vs Bearish Probability Bar (mirrors Gauge's linear spectrum track inside Hero Box!)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val bullFraction = (activeForecast.bullishProbabilityPct / 100f).coerceIn(0.15f, 0.85f)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50))
                                .background(tpColors.pillBg),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(bullFraction)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(topStart = 50.dp, bottomStart = 50.dp))
                                    .background(tpColors.greenAccent)
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f - bullFraction)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(topEnd = 50.dp, bottomEnd = 50.dp))
                                    .background(tpColors.redAccent)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isId) "Naik ${activeForecast.bullishProbabilityPct}%" else "Bullish ${activeForecast.bullishProbabilityPct}%",
                                style = TabularMonoTextStyle.copy(
                                    color = tpColors.greenText,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 10.5.sp
                                ),
                                maxLines = 1
                            )
                            Text(
                                text = if (isId) "Turun ${activeForecast.bearishProbabilityPct}%" else "Bearish ${activeForecast.bearishProbabilityPct}%",
                                style = TabularMonoTextStyle.copy(
                                    color = tpColors.redText,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 10.5.sp
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // 6. Synchronized Bottom Metric Slot:
            // - Standard Mode: 3-Column Price Levels (exact mirror of Gauge's 3-column GaugeCountTile strip)
            // - Per Detik Mode: Compact Live Entry Decision & Timer Panel (eliminates duplicate static row bloat)
            if (isPerSecond && perSecondSnapshot != null) {
                val remainingMs = if (activeTradeIsBuy != null && settledExitPrice == null && tradeEndEpochMs > 0L) {
                    (tradeEndEpochMs - secondPulseMillis).coerceAtLeast(0L)
                } else 0L
                val remainingSec = kotlin.math.ceil(remainingMs / 1000.0).toInt().coerceIn(0, tradeDurationSec)
                val totalDurationMs = (tradeDurationSec * 1000L).coerceAtLeast(1000L)
                val elapsedFraction = if (activeTradeIsBuy != null && settledExitPrice == null && tradeEndEpochMs > 0L) {
                    (1f - (remainingMs.toFloat() / totalDurationMs.toFloat())).coerceIn(0f, 1f)
                } else 1f

                PerSecondTradeTimingPanel(
                    entryPlan = perSecondSnapshot.entryPlan,
                    currentLivePrice = currentSpotPrice,
                    activeTradeIsBuy = activeTradeIsBuy,
                    lockedEntryPrice = lockedEntryPrice,
                    remainingSeconds = remainingSec,
                    totalDurationSeconds = tradeDurationSec,
                    elapsedProgressFraction = elapsedFraction,
                    settledExitPrice = settledExitPrice,
                    isMarketLive = isMarketLive,
                    isId = isId,
                    formatPrice = formatPrice,
                    onStartTrade = { isBuy ->
                        if (!isMarketLive) return@PerSecondTradeTimingPanel
                        haptics.tap()
                        val nowMs = System.currentTimeMillis()
                        val entryP = currentSpotPrice.takeIf { it > 0.0 } ?: perSecondSnapshot.entryPlan.idealEntryPrice
                        val durS = selectedDuration.seconds.coerceAtLeast(3)
                        secondPulseMillis = nowMs
                        activeTradeIsBuy = isBuy
                        lockedEntryPrice = entryP
                        tradeDurationSec = durS
                        tradeStartEpochMs = nowMs
                        tradeEndEpochMs = nowMs + durS * 1000L
                        settledExitPrice = null
                    },
                    onCancelOrResetTrade = {
                        haptics.tap()
                        activeTradeIsBuy = null
                        lockedEntryPrice = 0.0
                        tradeStartEpochMs = 0L
                        tradeEndEpochMs = 0L
                        settledExitPrice = null
                    }
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(TechnicalCardLayoutTokens.BottomStripGap)
                ) {
                    ForecastLevelMiniTile(
                        label = if (isId) "Konfirmasi" else "Confirm",
                        value = formatPrice(activeForecast.confirmTriggerPrice),
                        accent = tpColors.blueAccent,
                        modifier = Modifier.weight(1f)
                    )
                    ForecastLevelMiniTile(
                        label = if (isId) "Rentang 1–3 Bar" else "1–3 Bar Band",
                        value = "${formatPrice(activeForecast.projectedLow)}–${formatPrice(activeForecast.projectedHigh)}",
                        accent = accentColor,
                        modifier = Modifier.weight(1.3f)
                    )
                    ForecastLevelMiniTile(
                        label = if (isId) "Invalidasi" else "Invalidation",
                        value = formatPrice(activeForecast.invalidationPrice),
                        accent = tpColors.redAccent,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 7. Apple HIG Expandable Disclosure Row (synchronized height with Technical Gauge's footer bar!)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = TechnicalCardLayoutTokens.FooterRowMinHeight)
                    .clip(RoundedCornerShape(TechnicalCardLayoutTokens.FooterCornerRadius))
                    .background(tpColors.subtleSurface.copy(alpha = 0.72f))
                    .clickable { isDetailsExpanded = !isDetailsExpanded }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("candlestick_details_toggle"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = tpColors.blueAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (isDetailsExpanded) {
                            if (isId) "Sembunyikan Detail Kalibrasi & Risiko" else "Hide Calibration & Risk Details"
                        } else {
                            if (isPerSecond) {
                                if (isId) "Detail Analisis 100% & Kalibrasi" else "100% Analysis & Calibration Details"
                            } else {
                                if (isId) "Detail Kalibrasi, HMM & Risiko" else "Calibration, HMM & Risk Details"
                            }
                        },
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = tpColors.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.5.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = if (isDetailsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = tpColors.textMuted,
                    modifier = Modifier.size(18.dp)
                )
            }

            if (onOpenTimesFm != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(TechnicalCardLayoutTokens.FooterCornerRadius))
                        .background(tpColors.blueSoft.copy(alpha = 0.72f))
                        .clickable { onOpenTimesFm() }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("candlestick_open_timesfm_shortcut"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoGraph,
                            contentDescription = null,
                            tint = tpColors.blueOnSoft,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (isId) "Buka Fan Chart TimesFM (q10–q90)" else "Open TimesFM Fan Chart (q10–q90)",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = tpColors.blueOnSoft,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.5.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = if (isId) "Lihat" else "View",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = tpColors.blueOnSoft,
                            fontWeight = FontWeight.ExtraBold
                        )
                    )
                }
            }

            // Collapsible Deep Quantitative Diagnostics Drawer
            AnimatedVisibility(
                visible = isDetailsExpanded,
                enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val (tierBg, tierFg) = when (calibration.readinessTier) {
                        CalibrationReadinessTier.HIGH_CONFLUENCE -> tpColors.greenSoft to tpColors.greenText
                        CalibrationReadinessTier.MODERATE_CALIBRATED -> tpColors.blueSoft to tpColors.blueOnSoft
                        CalibrationReadinessTier.CAUTIOUS_UNCERTAIN -> tpColors.amberSoft to tpColors.amberText
                    }

                    Ios3DSubTile(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("candlestick_live_calibration_panel"),
                        cornerRadius = ConcentricTokens.TileRadius
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val dividerLineColor = tpColors.hairline
                            EqualHeightBentoRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(tpColors.subtleSurface)
                                    .drawBehind {
                                        val strokeW = 1.dp.toPx()
                                        val yPad = 6.dp.toPx()
                                        val x1 = size.width / 3f
                                        val x2 = (size.width * 2f) / 3f
                                        drawLine(
                                            color = dividerLineColor,
                                            start = androidx.compose.ui.geometry.Offset(x1, yPad),
                                            end = androidx.compose.ui.geometry.Offset(x1, size.height - yPad),
                                            strokeWidth = strokeW
                                        )
                                        drawLine(
                                            color = dividerLineColor,
                                            start = androidx.compose.ui.geometry.Offset(x2, yPad),
                                            end = androidx.compose.ui.geometry.Offset(x2, size.height - yPad),
                                            strokeWidth = strokeW
                                        )
                                    }
                                    .padding(vertical = 8.dp),
                                horizontalSpacing = 0.dp
                            ) {
                                if (isPerSecond && perSecondSnapshot != null) {
                                    CalibrationMetricColumn(
                                        label = if (isId) "Cakupan" else "Coverage",
                                        value = "${perSecondSnapshot.analysisCoveragePct}%",
                                        valueColor = tpColors.greenText,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    CalibrationMetricColumn(
                                        label = "Kecepatan",
                                        value = String.format(Locale.US, "%+.1f bps", perSecondSnapshot.tickVelocityBps),
                                        valueColor = tpColors.blueAccent,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    CalibrationMetricColumn(
                                        label = "Vol 1s",
                                        value = String.format(Locale.US, "%.1f bps", perSecondSnapshot.microVolatilityBps),
                                        valueColor = tpColors.textPrimary,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                } else {
                                    CalibrationMetricColumn(
                                        label = if (isId) "Kalibrasi" else "Calibration",
                                        value = "${calibration.calibrationQualityPct}%",
                                        valueColor = tierFg,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    CalibrationMetricColumn(
                                        label = if (isId) "Konsensus" else "Consensus",
                                        value = "${calibration.modelAgreementPct}%",
                                        valueColor = tpColors.blueAccent,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    CalibrationMetricColumn(
                                        label = "CLV",
                                        value = String.format(Locale.US, "%+.2f", activeForecast.closeLocationValue),
                                        valueColor = tpColors.textPrimary,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }

                            HorizontalDivider(thickness = 0.75.dp, color = tpColors.hairline.copy(alpha = 0.7f))

                            if (isPerSecond && perSecondSnapshot != null) {
                                val sig = perSecondSnapshot.stochasticSignature
                                val board = perSecondSnapshot.liveScoreboard
                                if (sig != null && board != null) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("per_second_stochastic_signature_row"),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        ForecastLevelMiniTile(
                                            label = if (isId) "Kou-Jump / RoughH" else "Kou-Jump / RoughH",
                                            value = "${(sig.jumpIntensityLambda * 100).toInt()}% · H=${String.format(Locale.US, "%.2f", sig.roughVolHurstH)}",
                                            accent = tpColors.blueAccent,
                                            modifier = Modifier.weight(1f)
                                        )
                                        ForecastLevelMiniTile(
                                            label = if (isId) "Lévy / Kausal TE" else "Lévy / Causal TE",
                                            value = "${String.format(Locale.US, "%+.2f", sig.signatureLevyAreaPriceFlow)} · ${String.format(Locale.US, "%+.2f", sig.netCausalFlowScore)}",
                                            accent = if (sig.isLiquiditySweepTrap || sig.isRetailFomoTrap) tpColors.amberAccent else tpColors.greenAccent,
                                            modifier = Modifier.weight(1.1f)
                                        )
                                        ForecastLevelMiniTile(
                                            label = if (isId) "Akurasi Live" else "Live Hit-Rate",
                                            value = "${board.hitRatePct}% (${board.evaluatedPredictions})",
                                            accent = tpColors.greenText,
                                            modifier = Modifier.weight(0.9f)
                                        )
                                    }
                                }
                            }

                            Text(
                                text = activeForecast.reasoning,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = tpColors.textPrimary,
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.5.sp
                                )
                            )

                            val risk = activeForecast.riskSizing
                            val wf = activeForecast.walkForwardStats
                            val drift = activeForecast.driftReport
                            val bandit = activeForecast.banditArm
                            if (risk != null && wf != null && drift != null && bandit != null) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("candlestick_quant_metrics_row"),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    ForecastLevelMiniTile(
                                        label = "Kelly / Vol",
                                        value = "${String.format(Locale.US, "%.1f%%", risk.recommendedPositionPct)} · ${String.format(Locale.US, "%.1fx", risk.payoffRatioB)}",
                                        accent = tpColors.blueAccent,
                                        modifier = Modifier.weight(1f)
                                    )
                                    ForecastLevelMiniTile(
                                        label = "Walk-Fwd",
                                        value = "${wf.directionalAccuracyPct}% · ${if (drift.isDriftDetected) "Drift" else if (isId) "Stabil" else "Stable"}",
                                        accent = if (drift.isDriftDetected) tpColors.amberAccent else tpColors.greenAccent,
                                        modifier = Modifier.weight(1.1f)
                                    )
                                    ForecastLevelMiniTile(
                                        label = "UCB1",
                                        value = "WR ${bandit.winRatePct}%",
                                        accent = tpColors.textPrimary,
                                        modifier = Modifier.weight(0.85f)
                                    )
                                }
                            }

                            if (activeForecast.featureAttributions.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    activeForecast.hmmRegime?.let { hmm ->
                                        val (regimeBg, regimeText) = when (hmm.regime) {
                                            HmmMarketRegime.BULLISH_TRENDING -> tpColors.greenSoft to tpColors.greenText
                                            HmmMarketRegime.BEARISH_TRENDING -> tpColors.redSoft to tpColors.redText
                                            HmmMarketRegime.SIDEWAYS -> tpColors.amberSoft to tpColors.amberText
                                            HmmMarketRegime.HIGH_VOLATILITY -> tpColors.blueSoft to tpColors.blueOnSoft
                                        }
                                        Text(
                                            text = "HMM: ${if (isId) hmm.regime.labelId else hmm.regime.labelEn}",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = regimeText,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 10.sp
                                            ),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(regimeBg)
                                                .padding(horizontal = 7.dp, vertical = 3.dp)
                                        )
                                    }
                                    activeForecast.featureAttributions.take(3).forEach { attr ->
                                        val isPos = attr.signedImpactPts >= 0.0
                                        val pillBg = if (isPos) tpColors.greenSoft else tpColors.redSoft
                                        val pillFg = if (isPos) tpColors.greenText else tpColors.redText
                                        val label = if (isId) attr.labelId else attr.labelEn
                                        Text(
                                            text = "$label ${String.format(Locale.US, "%+.1f%%", attr.signedImpactPts)}",
                                            style = TabularMonoTextStyle.copy(
                                                color = pillFg,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(pillBg)
                                                .padding(horizontal = 7.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }

                            val trap = activeForecast.trapAlert
                            if (trap != null && trap.isTrapWarning) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(tpColors.amberSoft)
                                        .padding(horizontal = 9.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.WarningAmber,
                                        contentDescription = null,
                                        tint = tpColors.amberText,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (isId) trap.adviceId else trap.adviceEn,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = tpColors.amberText,
                                            fontSize = 10.5.sp,
                                            lineHeight = 14.5.sp
                                        )
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(tpColors.blueSoft.copy(alpha = 0.55f))
                                    .padding(horizontal = 9.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (activeForecast.dataGuard != null) Icons.Rounded.Shield else Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = tpColors.blueAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (isPerSecond) {
                                        activeForecast.isLiveBarNote
                                    } else {
                                        if (isId) calibration.decisionGuardNoteId else calibration.decisionGuardNoteEn
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = tpColors.blueOnSoft,
                                        fontSize = 10.5.sp,
                                        lineHeight = 14.5.sp
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalibrationMetricColumn(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    val tpColors = TradePulseTheme.colors
    Column(
        modifier = modifier.padding(horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                color = tpColors.textMuted,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Medium
            ),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = TabularMonoTextStyle.copy(
                color = valueColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun CanvasLegendDot(
    color: Color,
    label: String
) {
    val tpColors = TradePulseTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.5.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                color = tpColors.textMuted,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium
            ),
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun ForecastLevelMiniTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val tpColors = TradePulseTheme.colors
    Ios3DSubTile(
        modifier = modifier.heightIn(min = TechnicalCardLayoutTokens.BottomTileMinHeight),
        cornerRadius = TechnicalCardLayoutTokens.BottomTileCornerRadius
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 9.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    color = tpColors.textMuted,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = TabularMonoTextStyle.copy(
                    color = accent,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FutureCandlestickGhostCanvas(
    recentCandles: List<Candle>,
    forecast: CandlestickForwardForecast,
    bullColor: Color,
    bearColor: Color,
    neutralColor: Color,
    confirmColor: Color,
    dividerColor: Color,
    axisLabelColor: Color,
    liveLabelBg: Color,
    liveLabelText: Color,
    isMarketLive: Boolean,
    isPerSecondMode: Boolean,
    isId: Boolean = true,
    stepLabels: List<String> = emptyList(),
    formatPrice: (Double) -> String,
    modifier: Modifier = Modifier
) {
    val prefersReducedMotion = rememberPrefersReducedMotion()
    val textMeasurer = rememberTextMeasurer()
    val axisTextStyle = TextStyle(
        fontSize = 8.5.sp,
        fontWeight = FontWeight.Medium,
        color = axisLabelColor
    )
    val stepTextStyle = TextStyle(
        fontSize = 8.5.sp,
        fontWeight = FontWeight.Bold,
        color = axisLabelColor
    )
    val liveTagStyle = TextStyle(
        fontSize = 8.5.sp,
        fontWeight = FontWeight.Bold,
        color = liveLabelText
    )

    val pulseAlpha = if (prefersReducedMotion || !isMarketLive) {
        0.86f
    } else {
        val transition = rememberInfiniteTransition(label = "ghost_candle_pulse")
        val animatedAlpha by transition.animateFloat(
            initialValue = 0.68f,
            targetValue = 0.96f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = if (isPerSecondMode) 850 else 1350, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulse_alpha"
        )
        animatedAlpha
    }

    Canvas(modifier = modifier) {
        if (recentCandles.isEmpty() || size.width < 24f || size.height < 24f) return@Canvas
        val lastBar = recentCandles.last()
        val lastClose = lastBar.close
        val visibleGhosts = forecast.ghostCandles.take(TechnicalCardLayoutTokens.MaxVisibleGhostCandles)

        val bounds = TechnicalCardLayoutTokens.computeBalancedChartBounds(
            recentCandles = recentCandles,
            visibleGhosts = visibleGhosts,
            fallbackLow = forecast.projectedLow,
            fallbackHigh = forecast.projectedHigh,
            isPerSecondMode = isPerSecondMode
        ) ?: return@Canvas
        val minP = bounds.minPrice
        val maxP = bounds.maxPrice
        val range = bounds.range

        val midP = (maxP + minP) * 0.5
        val topRes = textMeasurer.measure(formatPrice(maxP), style = axisTextStyle, maxLines = 1)
        val midRes = textMeasurer.measure(formatPrice(midP), style = axisTextStyle, maxLines = 1)
        val botRes = textMeasurer.measure(formatPrice(minP), style = axisTextStyle, maxLines = 1)
        val livePriceRes = textMeasurer.measure(formatPrice(lastClose), style = liveTagStyle, maxLines = 1)

        val maxLabelWidth = maxOf(
            topRes.size.width,
            midRes.size.width,
            botRes.size.width,
            livePriceRes.size.width
        ).toFloat()
        val maxAxisW = (size.width * 0.36f).coerceAtLeast(16f)
        val minAxisW = 52.dp.toPx().coerceAtMost(maxAxisW)
        val rightAxisW = (maxLabelWidth + 14.dp.toPx()).coerceIn(minAxisW, maxAxisW)
        val plotW = (size.width - rightAxisW).coerceAtLeast(24f)
        val padTop = 10.dp.toPx()
        val padBottom = 16.dp.toPx()
        val plotH = (size.height - padTop - padBottom).coerceAtLeast(24f)

        fun yOf(price: Double): Float {
            if (!price.isFinite()) return padTop + plotH * 0.5f
            val norm = ((price - minP) / range).toFloat().coerceIn(0f, 1f)
            return padTop + plotH * (1f - norm)
        }

        val split = TechnicalCardLayoutTokens.computeChartHorizontalSplit(
            plotWidthPx = plotW,
            historyCount = recentCandles.size,
            ghostCount = visibleGhosts.size.coerceAtLeast(1),
            minBodyWidthPx = 5.dp.toPx(),
            maxBodyWidthPx = 12.dp.toPx()
        )
        val sepX = split.separatorX
        val histSlotW = split.historySlotWidthPx
        val projSlotW = split.projectionSlotWidthPx
        val bodyW = split.candleBodyWidthPx

        val liveY = yOf(lastClose)
        val minAxisGapPx = 13.dp.toPx()

        // Subtle bounded backdrop for the 38% future projection zone
        val zoneTint = when (forecast.direction) {
            CandlestickForecastDirection.BULLISH -> bullColor
            CandlestickForecastDirection.BEARISH -> bearColor
            CandlestickForecastDirection.CONSOLIDATION -> neutralColor
        }
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    zoneTint.copy(alpha = 0.055f),
                    zoneTint.copy(alpha = 0.015f)
                ),
                startX = sepX,
                endX = plotW
            ),
            topLeft = Offset(sepX, padTop * 0.45f),
            size = Size((plotW - sepX).coerceAtLeast(0f), (size.height - padBottom - padTop * 0.45f).coerceAtLeast(0f))
        )

        val gridEntries = listOf(
            Triple(maxP, topRes, true),
            Triple(midP, midRes, false),
            Triple(minP, botRes, true)
        )
        gridEntries.forEach { (gp, labelRes, _) ->
            val gy = yOf(gp)
            drawLine(
                color = dividerColor.copy(alpha = 0.42f),
                start = Offset(0f, gy),
                end = Offset(plotW, gy),
                strokeWidth = 0.75.dp.toPx()
            )
            if (abs(gy - liveY) >= minAxisGapPx) {
                val maxLabelX = (size.width - labelRes.size.width).coerceAtLeast(0f)
                val maxLabelY = (size.height - padBottom - labelRes.size.height).coerceAtLeast(0f)
                drawText(
                    textLayoutResult = labelRes,
                    topLeft = Offset(
                        x = (plotW + 5.dp.toPx()).coerceIn(0f, maxLabelX),
                        y = (gy - labelRes.size.height / 2f).coerceIn(0f, maxLabelY)
                    )
                )
            }
        }

        val lastHistX = histSlotW * (recentCandles.size - 0.5f)
        if (visibleGhosts.isNotEmpty()) {
            val conePath = Path().apply {
                moveTo(lastHistX, liveY)
                visibleGhosts.forEachIndexed { idx, g ->
                    val gx = sepX + projSlotW * (idx + 0.5f)
                    lineTo(gx, yOf(g.upperBound.coerceIn(minP, maxP)))
                }
                for (idx in visibleGhosts.lastIndex downTo 0) {
                    val g = visibleGhosts[idx]
                    val gx = sepX + projSlotW * (idx + 0.5f)
                    lineTo(gx, yOf(g.lowerBound.coerceIn(minP, maxP)))
                }
                close()
            }
            drawPath(path = conePath, color = zoneTint.copy(alpha = 0.11f))
        }

        if (forecast.confirmTriggerPrice in minP..maxP) {
            val yConfirm = yOf(forecast.confirmTriggerPrice)
            drawLine(
                color = confirmColor.copy(alpha = 0.45f),
                start = Offset(sepX, yConfirm),
                end = Offset(plotW, yConfirm),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f), 0f)
            )
        }
        if (forecast.invalidationPrice in minP..maxP) {
            val yInv = yOf(forecast.invalidationPrice)
            drawLine(
                color = bearColor.copy(alpha = 0.42f),
                start = Offset(sepX, yInv),
                end = Offset(plotW, yInv),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f), 0f)
            )
        }

        recentCandles.forEachIndexed { idx, c ->
            val cx = histSlotW * (idx + 0.5f)
            val isBull = c.close >= c.open
            val isLiveBar = idx == recentCandles.lastIndex
            val color = if (isBull) bullColor else bearColor
            val yHigh = yOf(c.high)
            val yLow = yOf(c.low)
            val yTop = min(yOf(c.open), yOf(c.close))
            val yBot = max(yOf(c.open), yOf(c.close))
            val bodyH = max(yBot - yTop, 3.dp.toPx())

            if (isLiveBar) {
                drawRoundRect(
                    color = color.copy(alpha = if (isMarketLive) pulseAlpha * 0.16f else 0.10f),
                    topLeft = Offset(cx - bodyW * 0.85f, yHigh - 2.dp.toPx()),
                    size = Size(bodyW * 1.70f, max(yLow - yHigh + 4.dp.toPx(), bodyH + 4.dp.toPx())),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
            }

            drawLine(
                color = color.copy(alpha = if (isLiveBar) 1f else 0.88f),
                start = Offset(cx, yHigh),
                end = Offset(cx, yLow),
                strokeWidth = (if (isLiveBar) 1.7.dp else 1.35.dp).toPx(),
                cap = StrokeCap.Round
            )
            drawRoundRect(
                color = color,
                topLeft = Offset(cx - bodyW / 2f, yTop),
                size = Size(bodyW, bodyH),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
            )

            if (isLiveBar) {
                val barTagText = if (isMarketLive) "LIVE" else if (isId) "TUTUP" else "CLOSED"
                val liveLbl = textMeasurer.measure(barTagText, style = stepTextStyle.copy(color = color), maxLines = 1)
                val maxLiveY = (size.height - liveLbl.size.height).coerceAtLeast(0f)
                drawText(
                    textLayoutResult = liveLbl,
                    topLeft = Offset(
                        x = (cx - liveLbl.size.width / 2f).coerceIn(0f, (sepX - liveLbl.size.width - 2.dp.toPx()).coerceAtLeast(0f)),
                        y = (size.height - padBottom + 2.dp.toPx()).coerceIn(0f, maxLiveY)
                    )
                )
            }
        }

        val liveColor = if (lastBar.close >= lastBar.open) bullColor else bearColor
        drawLine(
            color = liveColor.copy(alpha = 0.62f),
            start = Offset(0f, liveY),
            end = Offset(plotW, liveY),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f), 0f)
        )
        val maxTagW = (rightAxisW - 3.dp.toPx()).coerceAtLeast(1f)
        val tagW = (livePriceRes.size.width + 8.dp.toPx()).coerceIn(1f, maxTagW)
        val tagH = (livePriceRes.size.height + 4.dp.toPx()).coerceAtLeast(1f)
        val maxTagY = (size.height - padBottom - tagH).coerceAtLeast(1f)
        val tagY = (liveY - tagH / 2f).coerceIn(1f, maxTagY)
        val tagX = (plotW + 3.dp.toPx()).coerceIn(0f, (size.width - tagW).coerceAtLeast(0f))
        drawRoundRect(
            color = liveColor.copy(alpha = 0.18f),
            topLeft = Offset(tagX, tagY),
            size = Size(tagW, tagH),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
        )
        drawRoundRect(
            color = liveLabelBg.copy(alpha = 0.60f),
            topLeft = Offset(tagX, tagY),
            size = Size(tagW, tagH),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
            style = Stroke(width = 0.8.dp.toPx())
        )
        val liveTextX = (plotW + 7.dp.toPx()).coerceIn(0f, (size.width - livePriceRes.size.width).coerceAtLeast(0f))
        val liveTextY = (tagY + 2.dp.toPx()).coerceIn(0f, (size.height - livePriceRes.size.height).coerceAtLeast(0f))
        drawText(
            textLayoutResult = livePriceRes,
            topLeft = Offset(liveTextX, liveTextY)
        )

        drawLine(
            color = dividerColor.copy(alpha = 0.92f),
            start = Offset(sepX, padTop * 0.45f),
            end = Offset(sepX, size.height - padBottom),
            strokeWidth = 1.1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f), 0f)
        )

        if (visibleGhosts.isNotEmpty()) {
            val trajPath = Path().apply {
                moveTo(lastHistX, liveY)
                visibleGhosts.forEachIndexed { idx, g ->
                    val gx = sepX + projSlotW * (idx + 0.5f)
                    lineTo(gx, yOf(g.close))
                }
            }
            drawPath(
                path = trajPath,
                color = zoneTint.copy(alpha = 0.52f),
                style = Stroke(
                    width = 1.4.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 3f), 0f)
                )
            )

            visibleGhosts.forEachIndexed { idx, g ->
                val cx = sepX + projSlotW * (idx + 0.5f)
                val stepFade = (1f - idx * 0.09f).coerceIn(0.62f, 1f)
                val alpha = pulseAlpha * stepFade
                val isGhostUp = g.close >= g.open
                val gColor = when {
                    g.close > g.open -> bullColor
                    g.close < g.open -> bearColor
                    else -> neutralColor
                }
                val gyHigh = yOf(g.high)
                val gyLow = yOf(g.low)
                val gyTop = min(yOf(g.open), yOf(g.close))
                val gyBot = max(yOf(g.open), yOf(g.close))
                val gBodyH = max(gyBot - gyTop, 4.5.dp.toPx())

                drawLine(
                    color = gColor.copy(alpha = alpha * 0.90f),
                    start = Offset(cx, gyHigh),
                    end = Offset(cx, gyLow),
                    strokeWidth = 1.35.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawRoundRect(
                    color = gColor.copy(alpha = alpha * 0.36f),
                    topLeft = Offset(cx - bodyW / 2f, gyTop),
                    size = Size(bodyW, gBodyH),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                )
                drawRoundRect(
                    color = gColor.copy(alpha = alpha),
                    topLeft = Offset(cx - bodyW / 2f, gyTop),
                    size = Size(bodyW, gBodyH),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                    style = Stroke(
                        width = 1.3.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 2.5f), 0f)
                    )
                )

                if (idx == 0) {
                    val arrowChar = if (isGhostUp) "▲" else "▼"
                    val arrowRes = textMeasurer.measure(
                        arrowChar,
                        style = TextStyle(fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = gColor),
                        maxLines = 1
                    )
                    val maxArrowY = (size.height - padBottom - arrowRes.size.height).coerceAtLeast(0f)
                    val arrowY = if (isGhostUp) {
                        (gyHigh - arrowRes.size.height - 1.dp.toPx()).coerceIn(0f, maxArrowY)
                    } else {
                        (gyLow + 1.dp.toPx()).coerceIn(0f, maxArrowY)
                    }
                    val arrowX = (cx - arrowRes.size.width / 2f).coerceIn(0f, (size.width - arrowRes.size.width).coerceAtLeast(0f))
                    drawText(
                        textLayoutResult = arrowRes,
                        topLeft = Offset(arrowX, arrowY)
                    )
                }

                val stepLabelText = stepLabels.getOrNull(idx)
                    ?: if (isPerSecondMode) "+${g.stepIndex}s" else "+${g.stepIndex}"
                val stepRes = textMeasurer.measure(
                    stepLabelText,
                    style = stepTextStyle.copy(color = gColor.copy(alpha = 0.92f)),
                    maxLines = 1
                )
                val minStepX = (sepX + 1.dp.toPx()).coerceAtMost(plotW)
                val maxStepX = (plotW - stepRes.size.width).coerceAtLeast(minStepX)
                val maxAllowedDrawX = (size.width - stepRes.size.width).coerceAtLeast(0f)
                val maxStepY = (size.height - stepRes.size.height).coerceAtLeast(0f)
                drawText(
                    textLayoutResult = stepRes,
                    topLeft = Offset(
                        x = (cx - stepRes.size.width / 2f).coerceIn(minStepX, maxStepX).coerceAtMost(maxAllowedDrawX),
                        y = (size.height - padBottom + 2.dp.toPx()).coerceIn(0f, maxStepY)
                    )
                )
            }
        }
    }
}

@Composable
private fun PerSecondTradeTimingPanel(
    entryPlan: PerSecondEntryPlan,
    currentLivePrice: Double,
    activeTradeIsBuy: Boolean?,
    lockedEntryPrice: Double,
    remainingSeconds: Int,
    totalDurationSeconds: Int,
    elapsedProgressFraction: Float = 0f,
    settledExitPrice: Double?,
    isMarketLive: Boolean = true,
    isId: Boolean,
    formatPrice: (Double) -> String,
    onStartTrade: (Boolean) -> Unit,
    onCancelOrResetTrade: () -> Unit
) {
    val tpColors = TradePulseTheme.colors
    val durLbl = if (isId) entryPlan.selectedDuration.shortLabelId else entryPlan.selectedDuration.shortLabelEn

    val (verdictLabel, verdictBg, verdictFg) = when (entryPlan.verdict) {
        EntryTimingVerdict.READY_BUY -> Triple(
            if (isId) entryPlan.entryDecisionBadgeId else entryPlan.entryDecisionBadgeEn,
            tpColors.greenSoft,
            tpColors.greenText
        )
        EntryTimingVerdict.READY_SELL -> Triple(
            if (isId) entryPlan.entryDecisionBadgeId else entryPlan.entryDecisionBadgeEn,
            tpColors.redSoft,
            tpColors.redText
        )
        EntryTimingVerdict.WAIT_PULLBACK -> Triple(
            if (isId) entryPlan.entryDecisionBadgeId else entryPlan.entryDecisionBadgeEn,
            tpColors.amberSoft,
            tpColors.amberText
        )
        EntryTimingVerdict.WAIT_CONFIRMATION -> Triple(
            if (isId) entryPlan.entryDecisionBadgeId else entryPlan.entryDecisionBadgeEn,
            if (entryPlan.preferredSide != "NETRAL") tpColors.amberSoft else tpColors.subtleSurface,
            if (entryPlan.preferredSide != "NETRAL") tpColors.amberText else tpColors.textSecondary
        )
    }

    Ios3DSubTile(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("per_second_trade_timing_panel"),
        cornerRadius = TechnicalCardLayoutTokens.BottomTileCornerRadius
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Header row: Live Per-Second Entry Decision Pill + Readiness % + Target %
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(verdictBg)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                            .testTag("per_second_entry_decision_badge")
                    ) {
                        Text(
                            text = verdictLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = verdictFg,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "${entryPlan.readinessScorePct}%",
                        style = TabularMonoTextStyle.copy(
                            color = tpColors.textPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }

                Spacer(Modifier.width(6.dp))
                val targetPctStr = String.format(Locale.US, "%+.2f%%", entryPlan.expectedMovePct)
                Text(
                    text = if (isId) "Target $durLbl: $targetPctStr" else "$durLbl Target: $targetPctStr",
                    style = TabularMonoTextStyle.copy(
                        color = if (entryPlan.expectedMovePct >= 0.0) tpColors.greenText else tpColors.redText,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.5.sp
                    ),
                    maxLines = 1,
                    softWrap = false
                )
            }

            // Live Per-Second Entry Decision Idea (refreshed every 1s, bounded to 2 lines for clean height)
            Text(
                text = if (isId) entryPlan.secondBySecondIdeaId else entryPlan.secondBySecondIdeaEn,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = tpColors.textPrimary,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    fontWeight = if (entryPlan.shouldEnterNow) FontWeight.SemiBold else FontWeight.Normal
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("per_second_entry_idea_text")
            )

            // When waiting for confirmation/pullback, display exact live BUY & SELL confirmation triggers
            if (!entryPlan.shouldEnterNow && activeTradeIsBuy == null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("per_second_wait_triggers_row"),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(tpColors.greenSoft.copy(alpha = 0.55f))
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isId) "Konfirm BUY >" else "BUY Trigger >",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = tpColors.greenText,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            maxLines = 1
                        )
                        Text(
                            text = formatPrice(entryPlan.buyTriggerPrice),
                            style = TabularMonoTextStyle.copy(
                                color = tpColors.greenText,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(tpColors.redSoft.copy(alpha = 0.55f))
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isId) "Konfirm SELL <" else "SELL Trigger <",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = tpColors.redText,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            maxLines = 1
                        )
                        Text(
                            text = formatPrice(entryPlan.sellTriggerPrice),
                            style = TabularMonoTextStyle.copy(
                                color = tpColors.redText,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                    }
                }
            }

            // Interactive Trade Entry & Live Countdown State Machine
            when {
                !isMarketLive -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(tpColors.amberSoft.copy(alpha = 0.72f))
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("per_second_market_closed_notice"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Timer,
                            contentDescription = null,
                            tint = tpColors.amberText,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (isId) {
                                "Pasar Tutup · Feed per detik dibekukan di harga penutupan resmi (tanpa simulasi tick)."
                            } else {
                                "Market Closed · Per-second feed frozen at official close (no simulated ticks)."
                            },
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = tpColors.amberText,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp,
                                lineHeight = 15.sp
                            )
                        )
                    }
                }

                activeTradeIsBuy == null -> {
                    val preferBuy = entryPlan.verdict == EntryTimingVerdict.READY_BUY ||
                        (entryPlan.verdict != EntryTimingVerdict.READY_SELL &&
                            (entryPlan.preferredSide == "BUY" || (entryPlan.preferredSide == "NETRAL" && entryPlan.expectedMovePct >= 0.0)))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (preferBuy) tpColors.greenAccent else tpColors.greenSoft)
                                .clickable { onStartTrade(true) }
                                .padding(horizontal = 10.dp, vertical = 10.dp)
                                .testTag("per_second_start_buy_btn"),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = if (preferBuy) Color.White else tpColors.greenText,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (isId) "Mulai BUY ($durLbl)" else "Start BUY ($durLbl)",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = if (preferBuy) Color.White else tpColors.greenText,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.5.sp
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (!preferBuy) tpColors.redAccent else tpColors.redSoft)
                                .clickable { onStartTrade(false) }
                                .padding(horizontal = 10.dp, vertical = 10.dp)
                                .testTag("per_second_start_sell_btn"),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = if (!preferBuy) Color.White else tpColors.redText,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (isId) "Mulai SELL ($durLbl)" else "Start SELL ($durLbl)",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = if (!preferBuy) Color.White else tpColors.redText,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.5.sp
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                settledExitPrice == null -> {
                    // Active Live Countdown
                    val liveP = currentLivePrice.takeIf { it > 0.0 } ?: lockedEntryPrice
                    val rawDeltaPct = if (lockedEntryPrice > 0.0) {
                        ((liveP - lockedEntryPrice) / lockedEntryPrice) * 100.0
                    } else 0.0
                    val pnlPct = if (activeTradeIsBuy) rawDeltaPct else -rawDeltaPct
                    val isProfit = pnlPct >= 0.0
                    val progress = elapsedProgressFraction.coerceIn(0.03f, 1f)
                    val dirLabel = if (activeTradeIsBuy) "BUY" else "SELL"
                    val targetPriceForSide = if (activeTradeIsBuy) {
                        max(entryPlan.targetPriceAtExpiry, entryPlan.buyTriggerPrice)
                    } else {
                        min(entryPlan.targetPriceAtExpiry, entryPlan.sellTriggerPrice)
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isProfit) tpColors.greenSoft.copy(alpha = 0.55f) else tpColors.redSoft.copy(alpha = 0.55f))
                            .padding(horizontal = 10.dp, vertical = 9.dp)
                            .testTag("per_second_active_timer_box"),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$dirLabel · ${remainingSeconds}d / ${totalDurationSeconds}d",
                                style = TabularMonoTextStyle.copy(
                                    color = tpColors.textPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.5.sp
                                )
                            )
                            Text(
                                text = "${String.format(Locale.US, "%+.3f%%", pnlPct)} · ${if (isProfit) "PROFIT" else "LOSS"}",
                                style = TabularMonoTextStyle.copy(
                                    color = if (isProfit) tpColors.greenText else tpColors.redText,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.5.sp
                                )
                            )
                        }
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(CircleShape),
                            color = if (isProfit) tpColors.greenAccent else tpColors.redAccent,
                            trackColor = tpColors.pillBg
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Entry ${formatPrice(lockedEntryPrice)} → Live ${formatPrice(liveP)} (TP ${formatPrice(targetPriceForSide)})",
                                style = TabularMonoTextStyle.copy(
                                    color = tpColors.textSecondary,
                                    fontSize = 10.sp
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(6.dp))
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(tpColors.cardBg)
                                    .clickable(onClick = onCancelOrResetTrade)
                                    .padding(horizontal = 9.dp, vertical = 4.dp)
                                    .testTag("per_second_cancel_timer_btn"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = null,
                                    tint = tpColors.textSecondary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = if (isId) "Batal" else "Stop",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = tpColors.textSecondary,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 10.sp
                                    )
                                )
                            }
                        }
                    }
                }

                else -> {
                    // Settled at 0 seconds!
                    val exitP = settledExitPrice
                    val rawDeltaPct = if (lockedEntryPrice > 0.0) {
                        ((exitP - lockedEntryPrice) / lockedEntryPrice) * 100.0
                    } else 0.0
                    val pnlPct = if (activeTradeIsBuy) rawDeltaPct else -rawDeltaPct
                    val outcomeTag = when {
                        pnlPct > 0.0005 -> if (isId) "SELESAI · PROFIT" else "SETTLED · PROFIT"
                        pnlPct < -0.0005 -> if (isId) "SELESAI · LOSS" else "SETTLED · LOSS"
                        else -> if (isId) "SELESAI · IMPAS" else "SETTLED · FLAT"
                    }
                    val outcomeFg = when {
                        pnlPct > 0.0005 -> tpColors.greenText
                        pnlPct < -0.0005 -> tpColors.redText
                        else -> tpColors.amberText
                    }
                    val outcomeBg = when {
                        pnlPct > 0.0005 -> tpColors.greenSoft
                        pnlPct < -0.0005 -> tpColors.redSoft
                        else -> tpColors.amberSoft
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(outcomeBg.copy(alpha = 0.72f))
                            .padding(horizontal = 11.dp, vertical = 9.dp)
                            .testTag("per_second_settled_outcome_box"),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = outcomeFg,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "$outcomeTag (${String.format(Locale.US, "%+.3f%%", pnlPct)})",
                                        style = TabularMonoTextStyle.copy(
                                            color = outcomeFg,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp
                                        ),
                                        maxLines = 1
                                    )
                                }
                                Text(
                                    text = "Entry ${formatPrice(lockedEntryPrice)} → Close ${formatPrice(exitP)}",
                                    style = TabularMonoTextStyle.copy(
                                        color = tpColors.textSecondary,
                                        fontSize = 10.sp
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            Row(
                                modifier = Modifier
                                    .heightIn(min = 36.dp)
                                    .clip(CircleShape)
                                    .background(tpColors.cardBg)
                                    .clickable(onClick = onCancelOrResetTrade)
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                                    .testTag("per_second_reset_trade_btn"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    tint = tpColors.blueAccent,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = if (isId) "Reset" else "Reset",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = tpColors.blueAccent,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp
                                    )
                                )
                            }
                        }

                        // Instant re-entry buttons right inside the settled box so user can immediately click Mulai BUY or Mulai SELL again!
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(tpColors.greenAccent)
                                    .clickable { onStartTrade(true) }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                                    .testTag("per_second_restart_buy_btn"),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(3.dp))
                                Text(
                                    text = if (isId) "BUY Lagi ($durLbl)" else "BUY Again ($durLbl)",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.5.sp
                                    ),
                                    maxLines = 1
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(tpColors.redAccent)
                                    .clickable { onStartTrade(false) }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                                    .testTag("per_second_restart_sell_btn"),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(3.dp))
                                Text(
                                    text = if (isId) "SELL Lagi ($durLbl)" else "SELL Again ($durLbl)",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.5.sp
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

