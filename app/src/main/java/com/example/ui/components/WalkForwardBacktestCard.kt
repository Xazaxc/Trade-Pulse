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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.example.domain.BacktestSignalVerdict
import com.example.domain.WalkForwardBacktestReport
import com.example.ui.theme.AppleAmber
import com.example.ui.theme.AppleGreen
import com.example.ui.theme.AppleRed
import com.example.ui.theme.AppleSystemBlue
import com.example.ui.theme.ConcentricTokens
import com.example.ui.theme.TabularMonoTextStyle
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
import java.util.Locale

/**
 * Displays Walk-Forward Historical Strategy Backtesting metrics (Win Rate, Sharpe Ratio,
 * Max Drawdown, Profit Factor), out-of-sample equity curve, fold stability, and the objective
 * Self-Learning reliability verdict.
 */
@Composable
fun WalkForwardBacktestCard(
    report: WalkForwardBacktestReport,
    language: AppLanguage,
    modifier: Modifier = Modifier,
    timingPlan: com.example.domain.ActionableTradeTimingPlan? = null
) {
    val tpColors = TradePulseTheme.colors
    val isId = language == AppLanguage.ID

    val verdictAccent = when (report.verdict) {
        BacktestSignalVerdict.VALIDATED_EDGE -> AppleGreen
        BacktestSignalVerdict.MARGINAL_EDGE -> AppleAmber
        BacktestSignalVerdict.UNRELIABLE_REGIME -> AppleRed
        BacktestSignalVerdict.INSUFFICIENT_DATA -> tpColors.textMuted
    }
    val verdictLabel = when (report.verdict) {
        BacktestSignalVerdict.VALIDATED_EDGE -> if (isId) "TERVALIDASI" else "VALIDATED"
        BacktestSignalVerdict.MARGINAL_EDGE -> if (isId) "MODERAT" else "MARGINAL"
        BacktestSignalVerdict.UNRELIABLE_REGIME -> if (isId) "RISIKO TINGGI" else "WEAK EDGE"
        BacktestSignalVerdict.INSUFFICIENT_DATA -> if (isId) "DATA TERBATAS" else "LOW DATA"
    }

    Ios3DCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("walk_forward_backtest_card"),
        cornerRadius = ConcentricTokens.CardRadius,
        elevation = 6.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(tpColors.blueSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Science,
                            contentDescription = null,
                            tint = tpColors.blueAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = if (isId) "Backtest Walk-Forward" else "Walk-Forward Backtest",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = tpColors.textPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isId) {
                                "${report.totalCandlesEvaluated} bar real • ${report.totalTrades} trade OOS"
                            } else {
                                "${report.totalCandlesEvaluated} real bars • ${report.totalTrades} OOS trades"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = tpColors.textMuted
                            )
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = verdictAccent.copy(alpha = 0.16f),
                    border = BorderStroke(0.8.dp, verdictAccent.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = verdictLabel,
                        style = TabularMonoTextStyle.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = verdictAccent
                        ),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            // Practical Action Directive Banner (How Much Size & Execute or Wait)
            val directiveText = if (isId) {
                report.actionDirectiveId.ifBlank { report.summaryId }
            } else {
                report.actionDirectiveEn.ifBlank { report.summaryEn }
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = verdictAccent.copy(alpha = if (tpColors.isDark) 0.14f else 0.09f),
                border = BorderStroke(0.85.dp, verdictAccent.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("walk_forward_action_directive")
            ) {
                Column(
                    modifier = Modifier.padding(11.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isId) "ARAHAN EKSEKUSI WALK-FORWARD" else "WALK-FORWARD ACTION DIRECTIVE",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.5.sp,
                                color = verdictAccent
                            )
                        )
                        Text(
                            text = if (isId) "Porsi ${report.recommendedPositionSizingPct}%" else "Size ${report.recommendedPositionSizingPct}%",
                            style = TabularMonoTextStyle.copy(
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = verdictAccent
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Text(
                        text = directiveText,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = tpColors.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 16.5.sp
                        )
                    )
                }
            }

            // 2x2 Bento KPI Grid: Win Rate, Sharpe Ratio, Max Drawdown, Profit Factor
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BacktestMetricWell(
                        label = "Win Rate",
                        value = "${fmt1(report.winRatePct)}%",
                        valueColor = if (report.winRatePct >= 50.0) AppleGreen else tpColors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    BacktestMetricWell(
                        label = "Sharpe Ratio",
                        value = fmt2(report.sharpeRatio),
                        valueColor = if (report.sharpeRatio >= 0.8) AppleGreen else if (report.sharpeRatio < 0.0) AppleRed else tpColors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BacktestMetricWell(
                        label = "Max Drawdown",
                        value = "-${fmt1(report.maxDrawdownPct)}%",
                        valueColor = if (report.maxDrawdownPct <= 12.0) AppleGreen else AppleRed,
                        modifier = Modifier.weight(1f)
                    )
                    BacktestMetricWell(
                        label = "Profit Factor",
                        value = fmt2(report.profitFactor),
                        valueColor = if (report.profitFactor >= 1.25) AppleGreen else if (report.profitFactor < 1.0) AppleRed else AppleAmber,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Active Optimized Rules Strip (EMA / RSI / ATR Stop / TP)
            report.bestActiveParams?.let { params ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "EMA ${params.fastEma}/${params.slowEma}",
                        "RSI <= ${params.rsiEntryMax.toInt()}",
                        "SL ${fmt1(params.atrStopMult)}x ATR",
                        "TP ${fmt1(params.takeProfitRMultiple)}R"
                    ).forEach { chip ->
                        Surface(
                            shape = CircleShape,
                            color = tpColors.surfaceWell,
                            border = BorderStroke(0.65.dp, tpColors.hairline),
                            modifier = Modifier.weight(1f)
                        ) {
                            AutoFitSingleLineText(
                                text = chip,
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = tpColors.textSecondary
                                ),
                                minFontSize = 8.sp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 5.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }
            }

            // Out-of-Sample Equity Curve Sparkline
            if (report.equityCurve.size >= 3) {
                val curvePositive = report.equityCurve.last() >= 100.0
                val curveColor = if (curvePositive) AppleGreen else AppleRed
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(tpColors.surfaceWell)
                        .border(0.75.dp, tpColors.hairline, RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isId) "Kurva Ekuitas Out-of-Sample" else "Out-of-Sample Equity Curve",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = tpColors.textSecondary,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        Text(
                            text = "${if (report.totalReturnPct >= 0) "+" else ""}${fmt1(report.totalReturnPct)}%",
                            style = TabularMonoTextStyle.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = curveColor
                            )
                        )
                    }

                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                    ) {
                        val pts = report.equityCurve
                        val minV = (pts.minOrNull() ?: 95.0).coerceAtMost(99.0)
                        val maxV = (pts.maxOrNull() ?: 105.0).coerceAtLeast(101.0)
                        val span = (maxV - minV).coerceAtLeast(1.0)
                        val stepX = size.width / (pts.size - 1).coerceAtLeast(1)

                        // Baseline 100 dashed line
                        val y100 = size.height - (((100.0 - minV) / span).toFloat().coerceIn(0f, 1f) * size.height)
                        drawLine(
                            color = tpColors.hairline,
                            start = Offset(0f, y100),
                            end = Offset(size.width, y100),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f)
                        )

                        val linePath = Path()
                        val fillPath = Path()
                        pts.forEachIndexed { idx, eq ->
                            val x = idx * stepX
                            val y = size.height - (((eq - minV) / span).toFloat().coerceIn(0f, 1f) * size.height)
                            if (idx == 0) {
                                linePath.moveTo(x, y)
                                fillPath.moveTo(x, size.height)
                                fillPath.lineTo(x, y)
                            } else {
                                linePath.lineTo(x, y)
                                fillPath.lineTo(x, y)
                            }
                        }
                        fillPath.lineTo(size.width, size.height)
                        fillPath.close()

                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(curveColor.copy(alpha = 0.25f), Color.Transparent)
                            )
                        )
                        drawPath(
                            path = linePath,
                            color = curveColor,
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }
                }
            }

            // Walk-Forward Fold Stability Strip
            if (report.folds.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    report.folds.forEach { fold ->
                        val fColor = if (fold.foldReturnPct >= 0.0) AppleGreen else AppleRed
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(fColor.copy(alpha = 0.10f))
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "F${fold.foldNumber}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.5.sp,
                                    color = tpColors.textMuted
                                )
                            )
                            Text(
                                text = "${if (fold.foldReturnPct >= 0) "+" else ""}${fmt1(fold.foldReturnPct)}%",
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = fColor
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Clear How-To-Use Guide (Cara Menggunakan Validasi Ini)
            val steps = if (isId) report.howToUseStepsId else report.howToUseStepsEn
            if (steps.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = tpColors.blueSoft.copy(alpha = if (tpColors.isDark) 0.35f else 0.50f),
                    border = BorderStroke(0.75.dp, tpColors.blueAccent.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("walk_forward_how_to_use_box")
                ) {
                    Column(
                        modifier = Modifier.padding(11.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (isId) "Cara Pakai Walk-Forward untuk Entry" else "How to Use Walk-Forward Validation",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = tpColors.blueOnSoft
                            )
                        )
                        steps.forEach { step ->
                            Text(
                                text = step,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = tpColors.textPrimary,
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp
                                )
                            )
                        }
                    }
                }
            }

            // Self-Learning Signal Gate Summary + Unified Decision Link
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = tpColors.surfaceWell,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isId) "Gate Bobot Self-Learning" else "Self-Learning Confidence Gate",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = tpColors.textSecondary
                            )
                        )
                        Text(
                            text = "${fmt2(report.selfLearningConfidenceMultiplier)}x",
                            style = TabularMonoTextStyle.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = AppleSystemBlue
                            )
                        )
                    }
                    Text(
                        text = if (isId) report.summaryId else report.summaryEn,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = tpColors.textSecondary,
                            lineHeight = 16.sp
                        )
                    )
                    if (timingPlan != null) {
                        Text(
                            text = if (isId) timingPlan.todayDecisionId else timingPlan.todayDecisionEn,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = tpColors.blueOnSoft,
                                fontWeight = FontWeight.SemiBold,
                                lineHeight = 16.sp
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BacktestMetricWell(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    val tpColors = TradePulseTheme.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(tpColors.surfaceWell)
            .border(0.75.dp, tpColors.hairline.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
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
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                color = valueColor
            ),
            maxLines = 1
        )
    }
}

private fun fmt1(v: Double): String = String.format(Locale.US, "%.1f", v)
private fun fmt2(v: Double): String = String.format(Locale.US, "%.2f", v)
