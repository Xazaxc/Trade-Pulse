package com.example.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.Candle
import com.example.domain.candlestick.TimesFmForecastResponse
import com.example.domain.candlestick.TimesFmQuantileForecastEngine
import com.example.domain.candlestick.TimesFmSignal
import com.example.ui.theme.ConcentricTokens
import com.example.ui.theme.TabularMonoTextStyle
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
import com.example.util.rememberTactileHaptics
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

@Immutable
sealed interface TimesFmAiRiskUiState {
    data object Idle : TimesFmAiRiskUiState
    data class Loading(val symbol: String) : TimesFmAiRiskUiState
    data class Success(
        val horizonDays: Int,
        val narrative: String,
        val engineLabel: String,
        val usedCloudAi: Boolean
    ) : TimesFmAiRiskUiState
    data class Error(val message: String) : TimesFmAiRiskUiState
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TimesFmQuantileForecastCard(
    symbol: String,
    candles: List<Candle>,
    language: AppLanguage,
    formatPrice: (Double) -> String,
    modifier: Modifier = Modifier,
    livePrice: Double? = null,
    contextLength: Int = TimesFmQuantileForecastEngine.DEFAULT_CONTEXT_LENGTH,
    aiRiskUiState: TimesFmAiRiskUiState = TimesFmAiRiskUiState.Idle,
    onAnalyzeRiskWithAi: ((TimesFmForecastResponse) -> Unit)? = null,
    backendEndpointUrl: String? = null
) {
    val isId = language == AppLanguage.ID
    val tpColors = TradePulseTheme.colors
    val haptics = rememberTactileHaptics()

    var selectedHorizon by rememberSaveable(symbol) {
        mutableIntStateOf(TimesFmQuantileForecastEngine.DEFAULT_HORIZON_DAYS)
    }

    val immediateFallback = remember(symbol, candles, livePrice, contextLength, selectedHorizon) {
        TimesFmQuantileForecastEngine.computeLocalQuantileFallback(
            ticker = symbol,
            candles = candles,
            contextLength = contextLength,
            horizon = selectedHorizon,
            livePriceOverride = livePrice
        )
    }

    val forecastResponse by produceState<TimesFmForecastResponse?>(
        initialValue = immediateFallback,
        key1 = symbol,
        key2 = candles.size,
        key3 = Triple(livePrice, selectedHorizon, backendEndpointUrl)
    ) {
        value = immediateFallback
        if (!backendEndpointUrl.isNullOrBlank()) {
            val resolved = TimesFmQuantileForecastEngine.forecastWithBackendFallback(
                ticker = symbol,
                candles = candles,
                contextLength = contextLength,
                horizon = selectedHorizon,
                livePriceOverride = livePrice,
                backendEndpointUrl = backendEndpointUrl
            )
            if (resolved != null) value = resolved
        }
    }

    Ios3DCard(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize()
            .testTag("timesfm_forecast_card"),
        cornerRadius = ConcentricTokens.HeroRadius,
        elevation = 8.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(TechnicalCardLayoutTokens.CardOuterPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val activeForecast = forecastResponse

            // 1. Header: Clear Title + Plain Horizon Context + BULLISH/BEARISH Signal Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(tpColors.blueSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ShowChart,
                            contentDescription = if (isId) "Ikon Prediksi Harga TimesFM" else "TimesFM Price Forecast Icon",
                            tint = tpColors.blueOnSoft,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isId) "Prediksi Harga TimesFM" else "TimesFM Price Forecast",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                color = tpColors.textPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val histCount = activeForecast?.historyCloses?.size ?: 0
                        val subCaption = when {
                            activeForecast?.usedRemoteBackend == true ->
                                if (isId) "TimesFM 3.0 • Proyeksi $selectedHorizon hari ($histCount hari data)"
                                else "TimesFM 3.0 • $selectedHorizon-day forecast (${histCount}d data)"
                            isId -> "Proyeksi $selectedHorizon hari ke depan (dari $histCount hari data)"
                            else -> "$selectedHorizon-day probability range (${histCount}d history)"
                        }
                        Text(
                            text = subCaption,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = tpColors.textMuted,
                                fontSize = 10.5.sp
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (activeForecast != null) {
                    val isBullish = activeForecast.summary.signal == TimesFmSignal.BULLISH
                    val badgeBg = if (isBullish) tpColors.greenSoft else tpColors.redSoft
                    val badgeInk = if (isBullish) tpColors.greenText else tpColors.redText
                    Surface(
                        modifier = Modifier.testTag("timesfm_signal_badge"),
                        shape = CircleShape,
                        color = badgeBg
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isBullish) Icons.AutoMirrored.Rounded.TrendingUp else Icons.AutoMirrored.Rounded.TrendingDown,
                                contentDescription = activeForecast.summary.signal.name,
                                tint = badgeInk,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = activeForecast.summary.signal.name,
                                style = TabularMonoTextStyle.copy(
                                    color = badgeInk,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 11.sp
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            // 2. Intuitive Time Horizon Switcher (3 Hari / 7 Hari / 14 Hari)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(tpColors.subtleSurface)
                    .padding(3.dp)
                    .testTag("timesfm_horizon_selector"),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(3, 7, 14).forEach { horizonOption ->
                    val selected = selectedHorizon == horizonOption
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) tpColors.cardBg else Color.Transparent)
                            .clickable {
                                if (!selected) {
                                    haptics.selectionTick()
                                    selectedHorizon = horizonOption
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 8.dp)
                            .testTag("timesfm_horizon_$horizonOption"),
                        contentAlignment = Alignment.Center
                    ) {
                        val label = if (isId) "$horizonOption Hari" else "$horizonOption Days"
                        Text(
                            text = label,
                            style = TabularMonoTextStyle.copy(
                                color = if (selected) tpColors.blueAccent else tpColors.textMuted,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 12.sp
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            if (activeForecast == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(ConcentricTokens.TileRadius))
                        .background(tpColors.subtleSurface)
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isId) {
                            "Menunggu riwayat harga untuk menghitung kipas prediksi TimesFM."
                        } else {
                            "Waiting for price history to compute the TimesFM quantile fan."
                        },
                        style = MaterialTheme.typography.bodySmall.copy(color = tpColors.textMuted)
                    )
                }
            } else {
                // 3. Forecast Fan Chart Canvas (fixed height inside padding so Y-axis never collapses)
                TimesFmFanChartCanvas(
                    forecast = activeForecast,
                    formatPrice = formatPrice,
                    isId = isId,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("timesfm_fan_chart")
                )

                // Plain-language Legend Row
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    val isBull = activeForecast.summary.signal == TimesFmSignal.BULLISH
                    val fanColor = if (isBull) tpColors.greenText else tpColors.redText
                    FanLegendChip(
                        color = tpColors.blueAccent,
                        label = if (isId) "Riwayat Harga" else "History",
                        alpha = 1f
                    )
                    FanLegendChip(
                        color = fanColor,
                        label = if (isId) "Target Utama (q50)" else "Target (q50)",
                        alpha = 1f
                    )
                    FanLegendChip(
                        color = fanColor,
                        label = if (isId) "Zona 50% (q25–q75)" else "50% Zone (q25–q75)",
                        alpha = 0.45f
                    )
                    FanLegendChip(
                        color = fanColor,
                        label = if (isId) "Batas 80% (q10–q90)" else "80% Band (q10–q90)",
                        alpha = 0.22f
                    )
                }

                // 4. Target, Potential Move & Volatility Metrics Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val isBull = activeForecast.summary.signal == TimesFmSignal.BULLISH
                    val retPrefix = if (activeForecast.summary.expectedReturnPct >= 0.0) "+" else ""
                    TimesFmMetricMiniTile(
                        title = if (isId) "Target ${selectedHorizon}H" else "${selectedHorizon}D Target",
                        value = formatPrice(activeForecast.summary.targetPrice),
                        valueColor = tpColors.textPrimary,
                        modifier = Modifier.weight(1.1f)
                    )
                    TimesFmMetricMiniTile(
                        title = if (isId) "Potensi Arah" else "Exp. Return",
                        value = "$retPrefix${String.format(Locale.US, "%.2f%%", activeForecast.summary.expectedReturnPct)}",
                        valueColor = if (isBull) tpColors.greenText else tpColors.redText,
                        modifier = Modifier.weight(0.95f)
                    )
                    TimesFmMetricMiniTile(
                        title = if (isId) "Volatilitas" else "Volatility",
                        value = "${String.format(Locale.US, "%.2f%%", activeForecast.summary.volatilityPct)}",
                        valueColor = tpColors.amberText,
                        modifier = Modifier.weight(0.9f)
                    )
                }

                // 5. Clear Actionable Risk Reference Cards (Support/SL & Resistance/TP)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Ios3DSubTile(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .border(
                                width = 1.dp,
                                color = if (tpColors.isDark) com.example.ui.theme.TimesFmDownsideBorder else tpColors.redAccent.copy(alpha = 0.28f),
                                shape = RoundedCornerShape(ConcentricTokens.WellRadius)
                            )
                            .testTag("timesfm_downside_q10_tile"),
                        containerColor = if (tpColors.isDark) com.example.ui.theme.TimesFmDownsideBg else tpColors.redSoft,
                        cornerRadius = ConcentricTokens.WellRadius
                    ) {
                        Column(
                            modifier = Modifier.padding(11.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = if (isId) "Batas Risiko (q10)" else "Downside Risk (q10)",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (tpColors.isDark) com.example.ui.theme.TimesFmDownsideTitle else tpColors.redText,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.5.sp
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = formatPrice(activeForecast.summary.downsideRiskQ10),
                                style = TabularMonoTextStyle.copy(
                                    color = tpColors.textPrimary,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.5.sp
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isId) "Acuan Support / Stop-Loss" else "Support / Stop-Loss Reference",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = tpColors.textMuted,
                                    fontSize = 10.sp
                                ),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Ios3DSubTile(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .border(
                                width = 1.dp,
                                color = if (tpColors.isDark) com.example.ui.theme.TimesFmUpsideBorder else tpColors.greenAccent.copy(alpha = 0.30f),
                                shape = RoundedCornerShape(ConcentricTokens.WellRadius)
                            )
                            .testTag("timesfm_upside_q90_tile"),
                        containerColor = if (tpColors.isDark) com.example.ui.theme.TimesFmUpsideBg else tpColors.greenSoft,
                        cornerRadius = ConcentricTokens.WellRadius
                    ) {
                        Column(
                            modifier = Modifier.padding(11.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = if (isId) "Target Atas (q90)" else "Upside Target (q90)",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (tpColors.isDark) com.example.ui.theme.TimesFmUpsideTitle else tpColors.greenText,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.5.sp
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = formatPrice(activeForecast.summary.upsideTargetQ90),
                                style = TabularMonoTextStyle.copy(
                                    color = tpColors.textPrimary,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.5.sp
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isId) "Acuan Resistance / Take-Profit" else "Resistance / Take-Profit Reference",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = tpColors.textMuted,
                                    fontSize = 10.sp
                                ),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // 6. Fast Gemini AI Risk & Scenario Commentary Section
                if (onAnalyzeRiskWithAi != null) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("timesfm_ai_scenario_box"),
                        shape = RoundedCornerShape(ConcentricTokens.TileRadius),
                        color = tpColors.subtleSurface,
                        border = BorderStroke(1.dp, tpColors.cardBorder)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = tpColors.blueAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (isId) "Analisis Skenario Gemini AI" else "Gemini AI Risk & Scenario",
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = tpColors.textPrimary,
                                            fontSize = 12.5.sp
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                val isLoadingAi = aiRiskUiState is TimesFmAiRiskUiState.Loading
                                OutlinedButton(
                                    onClick = {
                                        haptics.tap()
                                        onAnalyzeRiskWithAi(activeForecast)
                                    },
                                    enabled = !isLoadingAi,
                                    shape = CircleShape,
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = tpColors.blueSoft,
                                        contentColor = tpColors.blueOnSoft
                                    ),
                                    border = BorderStroke(1.dp, tpColors.blueAccent.copy(alpha = 0.25f)),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("timesfm_ai_scenario_btn")
                                ) {
                                    if (isLoadingAi) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(14.dp),
                                            strokeWidth = 2.dp,
                                            color = tpColors.blueOnSoft
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = if (isId) "Memproses" else "Analyzing",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                                        )
                                    } else {
                                        Text(
                                            text = when (aiRiskUiState) {
                                                is TimesFmAiRiskUiState.Success -> if (isId) "Perbarui AI" else "Refresh AI"
                                                is TimesFmAiRiskUiState.Error -> if (isId) "Coba Lagi" else "Retry AI"
                                                else -> if (isId) "Analisis AI" else "Analyze AI"
                                            },
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                                        )
                                    }
                                }
                            }

                            when (aiRiskUiState) {
                                is TimesFmAiRiskUiState.Idle -> {
                                    Text(
                                        text = if (isId) {
                                            "Ketuk Analisis AI untuk merangkum skenario Stop-Loss di ${formatPrice(activeForecast.summary.downsideRiskQ10)} dan target Take-Profit di ${formatPrice(activeForecast.summary.upsideTargetQ90)}."
                                        } else {
                                            "Tap Analyze AI to synthesize Stop-Loss (${formatPrice(activeForecast.summary.downsideRiskQ10)}) and Take-Profit (${formatPrice(activeForecast.summary.upsideTargetQ90)}) scenarios."
                                        },
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = tpColors.textMuted,
                                            fontSize = 11.5.sp
                                        )
                                    )
                                }
                                is TimesFmAiRiskUiState.Loading -> {
                                    Text(
                                        text = if (isId) {
                                            "Menganalisis skenario ${aiRiskUiState.symbol} dengan Gemini Flash-Lite..."
                                        } else {
                                            "Analyzing ${aiRiskUiState.symbol} risk scenarios with Gemini Flash-Lite..."
                                        },
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = tpColors.textMuted,
                                            fontSize = 11.5.sp
                                        )
                                    )
                                }
                                is TimesFmAiRiskUiState.Success -> {
                                    Text(
                                        text = aiRiskUiState.narrative,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = tpColors.textPrimary,
                                            lineHeight = 17.sp,
                                            fontSize = 12.sp
                                        ),
                                        modifier = Modifier.testTag("timesfm_ai_scenario_narrative")
                                    )
                                    if (aiRiskUiState.engineLabel.isNotBlank()) {
                                        Text(
                                            text = aiRiskUiState.engineLabel,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = tpColors.blueOnSoft,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        )
                                    }
                                }
                                is TimesFmAiRiskUiState.Error -> {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ErrorOutline,
                                            contentDescription = null,
                                            tint = tpColors.redText,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = aiRiskUiState.message,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                color = tpColors.redText,
                                                fontSize = 11.5.sp
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = tpColors.hairline, thickness = 0.7.dp)

                // 7. Mandatory Probabilistic Disclaimer
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("timesfm_disclaimer_text"),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = tpColors.textSubtle,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "Probabilistic AI Forecast — Not Financial Advice",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = tpColors.textSubtle,
                            fontSize = 10.5.sp
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun TimesFmFanChartCanvas(
    forecast: TimesFmForecastResponse,
    formatPrice: (Double) -> String,
    isId: Boolean,
    modifier: Modifier = Modifier
) {
    val tpColors = TradePulseTheme.colors
    val textMeasurer = rememberTextMeasurer()
    val histSeries = remember(forecast.historyCloses, forecast.latestPrice) {
        val raw = forecast.historyCloses.filter { it.isFinite() && it > 0.0 }.takeLast(18)
        if (raw.isNotEmpty()) raw else listOf(forecast.latestPrice)
    }
    val points = forecast.forecast
    val isBullish = forecast.summary.signal == TimesFmSignal.BULLISH
    val fanColor = if (isBullish) tpColors.greenText else tpColors.redText
    val historyLineColor = tpColors.blueAccent
    val gridColor = tpColors.chartGrid
    val axisInk = tpColors.textMuted
    val cardBg = tpColors.cardBg

    val labelStyle = MaterialTheme.typography.labelSmall.copy(
        fontSize = 9.5.sp,
        color = axisInk,
        fontWeight = FontWeight.Medium
    )

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(ConcentricTokens.TileRadius),
        color = if (tpColors.isDark) com.example.ui.theme.ProChartContainerBg else tpColors.subtleSurface,
        border = BorderStroke(1.dp, if (tpColors.isDark) com.example.ui.theme.ProChartBorder else tpColors.cardBorder)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp)
        ) {
            // Fixed height ensures Compose Canvas (Spacer) expands to full 192.dp rather than collapsing!
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(192.dp)
            ) {
                if (points.isEmpty()) return@Canvas

                val rightAxisReserve = 76.dp.toPx().coerceAtMost(size.width * 0.30f)
                val bottomAxisReserve = 20.dp.toPx()
                val topPad = 10.dp.toPx()
                val leftPad = 4.dp.toPx()

                val plotW = (size.width - rightAxisReserve - leftPad).coerceAtLeast(32f)
                val plotH = (size.height - bottomAxisReserve - topPad).coerceAtLeast(48f)
                val plotRight = leftPad + plotW
                val plotBottom = topPad + plotH

                // Compute price min & max across history + all q10..q90 bands
                var minPrice = Double.POSITIVE_INFINITY
                var maxPrice = Double.NEGATIVE_INFINITY
                for (h in histSeries) {
                    if (h < minPrice) minPrice = h
                    if (h > maxPrice) maxPrice = h
                }
                for (pt in points) {
                    minPrice = min(minPrice, pt.q10)
                    maxPrice = max(maxPrice, pt.q90)
                }
                if (!minPrice.isFinite() || !maxPrice.isFinite()) return@Canvas
                val minSpan = max(forecast.latestPrice * 0.004, 1e-6)
                val rawSpan = max(maxPrice - minPrice, minSpan)
                val paddedMin = minPrice - rawSpan * 0.06
                val paddedMax = maxPrice + rawSpan * 0.06
                val totalRange = max(paddedMax - paddedMin, 1e-6)

                fun yFor(price: Double): Float {
                    val norm = ((price - paddedMin) / totalRange).coerceIn(0.0, 1.0)
                    return (plotBottom - (norm * plotH).toFloat())
                }

                // Draw top, mid, and bottom grid lines + non-overlapping right Y-axis labels
                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                val topPrice = points.last().q90.coerceAtLeast(maxPrice)
                val bottomPrice = points.last().q10.coerceAtMost(minPrice)
                val midPrice = forecast.latestPrice

                val topMeasured = textMeasurer.measure(formatPrice(topPrice), style = labelStyle)
                val bottomMeasured = textMeasurer.measure(formatPrice(bottomPrice), style = labelStyle)
                val midMeasured = textMeasurer.measure(formatPrice(midPrice), style = labelStyle)
                val labelH = maxOf(topMeasured.size.height, bottomMeasured.size.height, midMeasured.size.height).toFloat()
                val minGapPx = labelH + 4.dp.toPx()

                val topGridY = yFor(topPrice)
                val bottomGridY = yFor(bottomPrice)
                val midGridY = yFor(midPrice)

                drawLine(color = gridColor, start = Offset(leftPad, topGridY), end = Offset(plotRight, topGridY), strokeWidth = 1.dp.toPx(), pathEffect = dashEffect)
                drawLine(color = gridColor, start = Offset(leftPad, midGridY), end = Offset(plotRight, midGridY), strokeWidth = 1.dp.toPx(), pathEffect = dashEffect)
                drawLine(color = gridColor, start = Offset(leftPad, bottomGridY), end = Offset(plotRight, bottomGridY), strokeWidth = 1.dp.toPx(), pathEffect = dashEffect)

                val topTextY = (topGridY - labelH / 2f).coerceIn(0f, (plotBottom - labelH * 2f).coerceAtLeast(0f))
                val bottomTextY = (bottomGridY - labelH / 2f).coerceIn(topTextY + minGapPx, plotBottom - labelH)
                val axisX = plotRight + 6.dp.toPx()

                drawText(textLayoutResult = topMeasured, topLeft = Offset(axisX, topTextY))
                drawText(textLayoutResult = bottomMeasured, topLeft = Offset(axisX, bottomTextY))

                val midTextY = midGridY - midMeasured.size.height / 2f
                if (midTextY >= topTextY + minGapPx && midTextY + midMeasured.size.height + 4.dp.toPx() <= bottomTextY) {
                    drawText(textLayoutResult = midMeasured, topLeft = Offset(axisX, midTextY))
                }

                val histShare = if (histSeries.size >= 2) 0.48f else 0.16f
                val nowX = leftPad + plotW * histShare
                val projWidth = (plotRight - nowX).coerceAtLeast(16f)
                val projStepX = projWidth / points.size.toFloat()

                // NOW vertical divider
                drawLine(
                    color = axisInk.copy(alpha = 0.45f),
                    start = Offset(nowX, topPad),
                    end = Offset(nowX, plotBottom),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = dashEffect
                )

                // 1. Historical line (ending right at nowX, latestPrice)
                val histPath = Path()
                if (histSeries.size >= 2) {
                    val histStep = (nowX - leftPad) / (histSeries.size - 1).toFloat()
                    histSeries.forEachIndexed { idx, price ->
                        val x = leftPad + idx * histStep
                        val y = yFor(price)
                        if (idx == 0) histPath.moveTo(x, y) else histPath.lineTo(x, y)
                    }
                } else {
                    val y = yFor(forecast.latestPrice)
                    histPath.moveTo(leftPad, y)
                    histPath.lineTo(nowX, y)
                }
                drawPath(
                    path = histPath,
                    color = historyLineColor,
                    style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )

                val nowY = yFor(forecast.latestPrice)

                // 2. Outer Quantile Fan Band (q10..q90)
                val outerBandPath = Path().apply {
                    moveTo(nowX, nowY)
                    points.forEachIndexed { idx, pt ->
                        lineTo(nowX + (idx + 1) * projStepX, yFor(pt.q90))
                    }
                    for (idx in points.indices.reversed()) {
                        lineTo(nowX + (idx + 1) * projStepX, yFor(points[idx].q10))
                    }
                    close()
                }
                drawPath(path = outerBandPath, color = fanColor.copy(alpha = 0.16f))

                // 3. Inner Quantile Fan Band (q25..q75)
                val innerBandPath = Path().apply {
                    moveTo(nowX, nowY)
                    points.forEachIndexed { idx, pt ->
                        lineTo(nowX + (idx + 1) * projStepX, yFor(pt.q75))
                    }
                    for (idx in points.indices.reversed()) {
                        lineTo(nowX + (idx + 1) * projStepX, yFor(points[idx].q25))
                    }
                    close()
                }
                drawPath(path = innerBandPath, color = fanColor.copy(alpha = 0.32f))

                // Dashed outlines for q90 & q10 edges
                val q90Path = Path().apply {
                    moveTo(nowX, nowY)
                    points.forEachIndexed { idx, pt -> lineTo(nowX + (idx + 1) * projStepX, yFor(pt.q90)) }
                }
                val q10Path = Path().apply {
                    moveTo(nowX, nowY)
                    points.forEachIndexed { idx, pt -> lineTo(nowX + (idx + 1) * projStepX, yFor(pt.q10)) }
                }
                drawPath(
                    path = q90Path,
                    color = fanColor.copy(alpha = 0.50f),
                    style = Stroke(width = 1.dp.toPx(), pathEffect = dashEffect)
                )
                drawPath(
                    path = q10Path,
                    color = fanColor.copy(alpha = 0.50f),
                    style = Stroke(width = 1.dp.toPx(), pathEffect = dashEffect)
                )

                // 4. Center Point Forecast Line (q50)
                val q50Path = Path().apply {
                    moveTo(nowX, nowY)
                    points.forEachIndexed { idx, pt ->
                        lineTo(nowX + (idx + 1) * projStepX, yFor(pt.q50))
                    }
                }
                drawPath(
                    path = q50Path,
                    color = fanColor,
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )

                // Anchor dots at NOW and terminal q50
                drawCircle(color = cardBg, radius = 4.5.dp.toPx(), center = Offset(nowX, nowY))
                drawCircle(color = historyLineColor, radius = 3.dp.toPx(), center = Offset(nowX, nowY))

                val endX = nowX + points.size * projStepX
                val endY = yFor(points.last().q50)
                drawCircle(color = cardBg, radius = 4.5.dp.toPx(), center = Offset(endX, endY))
                drawCircle(color = fanColor, radius = 3.2.dp.toPx(), center = Offset(endX, endY))

                // Bottom X-axis labels ("Saat Ini" and "+7 Hari")
                val nowLabelText = if (isId) "Saat Ini" else "Now"
                val nowMeasured = textMeasurer.measure(nowLabelText, style = labelStyle)
                val endLabelText = if (isId) "+${points.size} Hari" else "+${points.size} Days"
                val endMeasured = textMeasurer.measure(endLabelText, style = labelStyle)

                val nowLabelX = (nowX - nowMeasured.size.width / 2f).coerceIn(leftPad, plotRight - nowMeasured.size.width)
                val endLabelX = (endX - endMeasured.size.width).coerceAtLeast(nowLabelX + nowMeasured.size.width + 8.dp.toPx())
                drawText(textLayoutResult = nowMeasured, topLeft = Offset(nowLabelX, plotBottom + 4.dp.toPx()))
                if (endLabelX + endMeasured.size.width <= size.width) {
                    drawText(textLayoutResult = endMeasured, topLeft = Offset(endLabelX, plotBottom + 4.dp.toPx()))
                }
            }
        }
    }
}

@Composable
private fun FanLegendChip(
    color: Color,
    label: String,
    alpha: Float
) {
    val tpColors = TradePulseTheme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(width = 12.dp, height = 6.dp)
                .clip(RoundedCornerShape(50))
                .background(color.copy(alpha = alpha))
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                color = tpColors.textMuted,
                fontSize = 10.sp
            ),
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun TimesFmMetricMiniTile(
    title: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    val tpColors = TradePulseTheme.colors
    Ios3DSubTile(
        modifier = modifier.fillMaxHeight(),
        containerColor = tpColors.subtleSurface,
        cornerRadius = ConcentricTokens.WellRadius
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall.copy(
                    color = tpColors.textMuted,
                    fontSize = 10.sp
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = TabularMonoTextStyle.copy(
                    color = valueColor,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
