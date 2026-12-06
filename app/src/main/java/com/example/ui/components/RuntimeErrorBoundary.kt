package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ChartTimeframe
import com.example.data.ResolvedAsset
import com.example.domain.Candle
import com.example.domain.LiveCrashAndStagedSelfHealEngine
import com.example.domain.LiveRecoverySessionState
import com.example.domain.StagedSelfHealPhase
import com.example.ui.theme.AppleAmber
import com.example.ui.theme.AppleGreen
import com.example.ui.theme.AppleRed
import com.example.ui.theme.ConcentricTokens
import com.example.ui.theme.TabularMonoTextStyle
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
import com.example.util.DisplayCurrency
import com.example.util.PriceFormatter
import com.example.util.rememberTactileHaptics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class BoundaryFaultPhase {
    HEALTHY,
    PROCESSING_DIAGNOSIS,
    DEEP_REPAIRING,
    SAFE_FALLBACK,
    AUTO_RECOVERED
}

data class ModuleErrorBoundaryState(
    val moduleKey: String,
    val phase: BoundaryFaultPhase = BoundaryFaultPhase.HEALTHY,
    val progress: Float = 0f,
    val headlineId: String = "",
    val headlineEn: String = "",
    val detailId: String = "",
    val detailEn: String = "",
    val exceptionClass: String = "",
    val occurrenceCount: Int = 0,
    val lastUpdatedEpochMs: Long = 0L
)

/**
 * Global runtime ErrorBoundary controller provided via [LocalRuntimeErrorBoundary].
 *
 * Catches non-cancellation runtime exceptions during chart state transitions, OHLCV sanitization,
 * EMA calculations, gesture interactions, and Canvas draw passes — routing them straight into
 * [LiveCrashAndStagedSelfHealEngine] while transitioning the affected module into a safe fallback
 * UI instead of letting the app force close.
 */
open class RuntimeErrorBoundaryController {

    private val _moduleStates = MutableStateFlow<Map<String, ModuleErrorBoundaryState>>(emptyMap())
    val moduleStatesFlow: StateFlow<Map<String, ModuleErrorBoundaryState>> = _moduleStates.asStateFlow()

    init {
        LiveCrashAndStagedSelfHealEngine.registerBoundaryPhaseSink { moduleKey, engineState ->
            syncFromSelfHealEngine(moduleKey, engineState)
        }
    }

    fun getModuleState(moduleKey: String): ModuleErrorBoundaryState {
        return _moduleStates.value[moduleKey] ?: ModuleErrorBoundaryState(moduleKey = moduleKey)
    }

    /**
     * Guards any state computation, transformation, or calculation block. If a runtime exception
     * occurs, catches it safely, triggers [LiveCrashAndStagedSelfHealEngine] (immediate or staged
     * async deep processing), updates module fallback state, and returns [fallback].
     */
    fun <T> guardOperation(
        moduleKey: String,
        operationTag: String,
        fallback: T,
        contextSymbol: String? = null,
        timeframe: String? = null,
        language: AppLanguage = AppLanguage.ID,
        allowImmediateRepair: Boolean = true,
        block: () -> T
    ): T {
        return try {
            block()
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            reportCaughtException(
                moduleKey = moduleKey,
                operationTag = operationTag,
                throwable = t,
                contextSymbol = contextSymbol,
                timeframe = timeframe,
                language = language,
                allowImmediateRepair = allowImmediateRepair
            )
            fallback
        }
    }

    fun guardUnit(
        moduleKey: String,
        operationTag: String,
        contextSymbol: String? = null,
        timeframe: String? = null,
        language: AppLanguage = AppLanguage.ID,
        allowImmediateRepair: Boolean = true,
        block: () -> Unit
    ) {
        guardOperation(
            moduleKey = moduleKey,
            operationTag = operationTag,
            fallback = Unit,
            contextSymbol = contextSymbol,
            timeframe = timeframe,
            language = language,
            allowImmediateRepair = allowImmediateRepair,
            block = block
        )
    }

    fun reportCaughtException(
        moduleKey: String,
        operationTag: String,
        throwable: Throwable,
        contextSymbol: String? = null,
        timeframe: String? = null,
        language: AppLanguage = AppLanguage.ID,
        allowImmediateRepair: Boolean = true
    ) {
        val now = System.currentTimeMillis()
        val exName = throwable::class.java.simpleName.ifBlank { "RuntimeException" }
        _moduleStates.update { map ->
            val prev = map[moduleKey]
            map + (
                moduleKey to ModuleErrorBoundaryState(
                    moduleKey = moduleKey,
                    phase = BoundaryFaultPhase.PROCESSING_DIAGNOSIS,
                    progress = 0.22f,
                    headlineId = "Mendeteksi anomali $operationTag...",
                    headlineEn = "Detected anomaly in $operationTag...",
                    detailId = "Menjaga grafik tetap aman sementara algoritma self-healing memproses masalah ($exName).",
                    detailEn = "Protecting chart in safe mode while self-healing processes $exName.",
                    exceptionClass = exName,
                    occurrenceCount = (prev?.occurrenceCount ?: 0) + 1,
                    lastUpdatedEpochMs = now
                )
            )
        }
        val engineState = LiveCrashAndStagedSelfHealEngine.reportLiveCaughtRuntimeException(
            moduleKey = moduleKey,
            operationTag = operationTag,
            throwable = throwable,
            contextSymbol = contextSymbol,
            timeframe = timeframe,
            language = language,
            allowImmediateRepair = allowImmediateRepair
        )
        syncFromSelfHealEngine(moduleKey, engineState)
    }

    fun syncFromSelfHealEngine(moduleKey: String, engineState: LiveRecoverySessionState) {
        val mappedPhase = when (engineState.phase) {
            StagedSelfHealPhase.IDLE -> BoundaryFaultPhase.HEALTHY
            StagedSelfHealPhase.IMMEDIATE_REPAIR,
            StagedSelfHealPhase.ANALYZING_ROOT_CAUSE -> BoundaryFaultPhase.PROCESSING_DIAGNOSIS
            StagedSelfHealPhase.ISOLATING_FAULT_DOMAIN,
            StagedSelfHealPhase.EXECUTING_DEEP_REPAIR,
            StagedSelfHealPhase.VERIFYING_RECOVERY -> BoundaryFaultPhase.DEEP_REPAIRING
            StagedSelfHealPhase.RESOLVED_AND_UPDATED -> BoundaryFaultPhase.AUTO_RECOVERED
            StagedSelfHealPhase.SAFE_MODE_ISOLATED -> BoundaryFaultPhase.SAFE_FALLBACK
        }
        _moduleStates.update { map ->
            val prev = map[moduleKey]
            map + (
                moduleKey to ModuleErrorBoundaryState(
                    moduleKey = moduleKey,
                    phase = mappedPhase,
                    progress = engineState.progress,
                    headlineId = engineState.headlineId,
                    headlineEn = engineState.headlineEn,
                    detailId = engineState.detailId,
                    detailEn = engineState.detailEn,
                    exceptionClass = engineState.exceptionSummary.substringBefore(':').ifBlank { prev?.exceptionClass.orEmpty() },
                    occurrenceCount = prev?.occurrenceCount ?: 1,
                    lastUpdatedEpochMs = System.currentTimeMillis()
                )
            )
        }
    }

    fun clearModuleFault(moduleKey: String) {
        _moduleStates.update { map ->
            map + (moduleKey to ModuleErrorBoundaryState(moduleKey = moduleKey, phase = BoundaryFaultPhase.HEALTHY))
        }
    }

    fun resetForTest() {
        _moduleStates.value = emptyMap()
        LiveCrashAndStagedSelfHealEngine.registerBoundaryPhaseSink { moduleKey, engineState ->
            syncFromSelfHealEngine(moduleKey, engineState)
        }
    }
}

object GlobalRuntimeErrorBoundary : RuntimeErrorBoundaryController()

val LocalRuntimeErrorBoundary = staticCompositionLocalOf<RuntimeErrorBoundaryController> {
    GlobalRuntimeErrorBoundary
}

/**
 * ErrorBoundary wrapper protecting the Candlestick Chart module from runtime exceptions during
 * state transitions, timeframe switching, gesture scrubbing, or Canvas drawing.
 *
 * When a fault is intercepted:
 * - Renders a sleek Apple-HIG / Material-3 Safe Fallback Card showing the asset price, a crash-proof
 *   sparkline preview, live multi-stage algorithm processing progress, and accessible recovery actions.
 * - Automatically restores the full interactive candlestick chart once [LiveCrashAndStagedSelfHealEngine]
 *   completes root-cause verification!
 */
@Composable
fun CandlestickChartErrorBoundary(
    asset: ResolvedAsset,
    candles: List<Candle>,
    lastPrice: Double?,
    changePercent: Double?,
    selectedTimeframe: ChartTimeframe,
    currency: DisplayCurrency,
    usdToIdrRate: Double,
    language: AppLanguage,
    onRetryResetChart: () -> Unit,
    onSwitchSafeLineMode: (() -> Unit)? = null,
    fillMaxHeight: Boolean = false,
    priceScale: Int = 100,
    modifier: Modifier = Modifier,
    moduleKey: String = LiveCrashAndStagedSelfHealEngine.MODULE_CANDLESTICK_CHART,
    content: @Composable () -> Unit
) {
    val boundary = LocalRuntimeErrorBoundary.current
    val allStates by boundary.moduleStatesFlow.collectAsStateWithLifecycle()
    val moduleState = allStates[moduleKey] ?: ModuleErrorBoundaryState(moduleKey = moduleKey)
    val isId = language == AppLanguage.ID
    val tpColors = TradePulseTheme.colors
    val haptics = rememberTactileHaptics()

    // Auto-clear the brief "Auto-Recovered" chip after 5 seconds so normal chart stays pristine
    LaunchedEffect(moduleState.phase, moduleState.lastUpdatedEpochMs) {
        if (moduleState.phase == BoundaryFaultPhase.AUTO_RECOVERED) {
            delay(5_000L)
            val latest = boundary.getModuleState(moduleKey)
            if (latest.phase == BoundaryFaultPhase.AUTO_RECOVERED) {
                boundary.clearModuleFault(moduleKey)
            }
        }
    }

    val isFallbackActive = moduleState.phase == BoundaryFaultPhase.PROCESSING_DIAGNOSIS ||
        moduleState.phase == BoundaryFaultPhase.DEEP_REPAIRING ||
        moduleState.phase == BoundaryFaultPhase.SAFE_FALLBACK

    if (!isFallbackActive) {
        Box(modifier = modifier) {
            content()
            AnimatedVisibility(
                visible = moduleState.phase == BoundaryFaultPhase.AUTO_RECOVERED,
                enter = fadeIn() + slideInVertically { -it / 2 },
                exit = fadeOut() + slideOutVertically { -it / 2 },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 10.dp, end = 12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .testTag("candlestick_auto_recovered_badge")
                        .clip(CircleShape)
                        .background(tpColors.greenSoft.copy(alpha = 0.94f))
                        .border(0.8.dp, AppleGreen.copy(alpha = 0.40f), CircleShape)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = if (isId) "Grafik pulih otomatis" else "Chart auto-recovered",
                        tint = tpColors.greenText,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (isId) "Grafik Pulih Otomatis" else "Chart Auto-Repaired",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = tpColors.greenText
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    } else {
        val safeCloses = remember(candles, lastPrice) {
            val finite = candles.mapNotNull { c -> c.close.takeIf { it.isFinite() && it > 0.0 } }
            when {
                finite.size >= 2 -> finite.takeLast(36)
                lastPrice != null && lastPrice.isFinite() && lastPrice > 0.0 -> listOf(lastPrice, lastPrice)
                else -> emptyList()
            }
        }
        val safePrice = (lastPrice?.takeIf { it.isFinite() && it > 0.0 } ?: safeCloses.lastOrNull() ?: 0.0)
        val safePct = changePercent?.takeIf { it.isFinite() } ?: 0.0
        val accentColor = if (safePct >= 0.0) AppleGreen else AppleRed
        val isProcessing = moduleState.phase == BoundaryFaultPhase.PROCESSING_DIAGNOSIS ||
            moduleState.phase == BoundaryFaultPhase.DEEP_REPAIRING

        val formattedPrice = remember(safePrice, asset.tvSymbol, currency, usdToIdrRate, priceScale) {
            runCatching {
                PriceFormatter.formatPriceDisplay(
                    price = safePrice,
                    isIdxStock = asset.category == com.example.data.AssetCategory.IDX_STOCK,
                    isIndex = asset.category == com.example.data.AssetCategory.INDEX,
                    isUsdIdr = asset.symbol == "USDIDR",
                    currency = currency,
                    usdToIdrRate = usdToIdrRate,
                    compact = false,
                    priceScale = priceScale,
                    isGoldSpot = asset.symbol == "XAUUSD"
                )
            }.getOrDefault("--")
        }

        Ios3DCard(
            modifier = (if (fillMaxHeight) modifier.fillMaxSize() else modifier.fillMaxWidth())
                .testTag("candlestick_error_boundary_fallback"),
            cornerRadius = if (fillMaxHeight) ConcentricTokens.CardRadius else ConcentricTokens.HeroRadius,
            elevation = 8.dp
        ) {
            Column(
                modifier = (if (fillMaxHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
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
                                .background(if (isProcessing) tpColors.blueSoft else tpColors.amberSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isProcessing) Icons.Rounded.AutoFixHigh else Icons.Rounded.HealthAndSafety,
                                contentDescription = if (isId) "Pelindung grafik aktif" else "Chart protection active",
                                tint = if (isProcessing) tpColors.blueAccent else AppleAmber,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${asset.symbol} • ${selectedTimeframe.label}",
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = tpColors.textPrimary
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = formattedPrice,
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = tpColors.textPrimary
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (isProcessing) tpColors.blueSoft else tpColors.amberSoft)
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = if (isProcessing) {
                                if (isId) "Self-Healing Aktif" else "Self-Healing"
                            } else {
                                if (isId) "Mode Aman" else "Safe Mode"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isProcessing) tpColors.blueAccent else tpColors.amberText
                            ),
                            maxLines = 1
                        )
                    }
                }

                // Crash-proof lightweight sparkline preview so user still sees market trend during recovery
                Box(
                    modifier = (if (fillMaxHeight) {
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .height(112.dp)
                    })
                        .clip(RoundedCornerShape(ConcentricTokens.TileRadius))
                        .background(if (tpColors.isDark) Color(0xFF0A0C10) else Color(0xFFF3F6FB))
                        .border(0.75.dp, tpColors.hairline, RoundedCornerShape(ConcentricTokens.TileRadius))
                        .padding(12.dp)
                ) {
                    if (safeCloses.size >= 2) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val w = size.width
                            val h = size.height
                            if (w <= 4f || h <= 4f) return@Canvas
                            val lo = safeCloses.minOrNull() ?: 0.0
                            val hi = safeCloses.maxOrNull() ?: lo
                            val span = (hi - lo).takeIf { it.isFinite() && it > 1e-9 } ?: 1.0
                            val linePath = Path()
                            val fillPath = Path()
                            safeCloses.forEachIndexed { idx, v ->
                                val x = (idx.toFloat() / (safeCloses.size - 1).coerceAtLeast(1)) * w
                                val norm = ((v - lo) / span).toFloat().coerceIn(0f, 1f)
                                val y = h - norm * h * 0.85f - h * 0.075f
                                if (idx == 0) {
                                    linePath.moveTo(x, y)
                                    fillPath.moveTo(x, h)
                                    fillPath.lineTo(x, y)
                                } else {
                                    linePath.lineTo(x, y)
                                    fillPath.lineTo(x, y)
                                }
                                if (idx == safeCloses.lastIndex) {
                                    fillPath.lineTo(x, h)
                                    fillPath.close()
                                }
                            }
                            drawPath(
                                path = fillPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(accentColor.copy(alpha = 0.22f), Color.Transparent),
                                    startY = 0f,
                                    endY = h
                                )
                            )
                            drawPath(
                                path = linePath,
                                color = accentColor,
                                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }
                    } else {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = if (isId) {
                                    "Pratinjau aman aktif — aplikasi terlindung dari force close."
                                } else {
                                    "Safe preview active — protected against force close."
                                },
                                style = MaterialTheme.typography.bodySmall.copy(color = tpColors.textMuted)
                            )
                        }
                    }
                }

                // Live Staged Diagnosis & Auto-Repair Progress Strip
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(tpColors.subtleSurface)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = if (isId) {
                            moduleState.headlineId.ifBlank { "Memproses pembenaran grafik otomatis..." }
                        } else {
                            moduleState.headlineEn.ifBlank { "Processing automatic chart recovery..." }
                        },
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = tpColors.textPrimary
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isId) {
                            moduleState.detailId.ifBlank { "Algoritma sedang menganalisis akar masalah dan memverifikasi kestabilan data." }
                        } else {
                            moduleState.detailEn.ifBlank { "Algorithm is diagnosing the root cause and verifying clean OHLCV bounds." }
                        },
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 11.5.sp,
                            color = tpColors.textSecondary
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isProcessing) {
                        LinearProgressIndicator(
                            progress = { moduleState.progress.coerceIn(0.12f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CircleShape),
                            color = tpColors.blueAccent,
                            trackColor = tpColors.blueSoft
                        )
                    }
                }

                // Accessible Action Controls (min 48dp touch targets)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val retryCd = if (isId) "Pulihkan grafik candlestick sekarang" else "Retry candlestick chart recovery"
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(12.dp))
                            .background(tpColors.blueAccent)
                            .semantics { contentDescription = retryCd }
                            .clickable(role = Role.Button) {
                                haptics.tap()
                                boundary.clearModuleFault(moduleKey)
                                onRetryResetChart()
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("candlestick_fallback_retry_button"),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isId) "Pulihkan Grafik" else "Restore Chart",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            ),
                            maxLines = 1
                        )
                    }

                    if (onSwitchSafeLineMode != null) {
                        val lineCd = if (isId) "Beralih ke mode garis aman" else "Switch to safe line chart mode"
                        Row(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .background(tpColors.subtleSurface)
                                .border(0.8.dp, tpColors.hairline, RoundedCornerShape(12.dp))
                                .semantics { contentDescription = lineCd }
                                .clickable(role = Role.Button) {
                                    haptics.tap()
                                    boundary.clearModuleFault(moduleKey)
                                    onSwitchSafeLineMode()
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("candlestick_fallback_safe_line_button"),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ShowChart,
                                contentDescription = null,
                                tint = tpColors.textPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = if (isId) "Mode Garis" else "Line Mode",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    color = tpColors.textPrimary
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

/**
 * Non-intrusive top-level Apple-HIG recovery pill displayed ONLY when [LiveCrashAndStagedSelfHealEngine]
 * is actively processing a live/post-force-close repair or has just completed automatic recovery.
 */
@Composable
fun GlobalSelfHealRecoveryBanner(
    language: AppLanguage,
    modifier: Modifier = Modifier
) {
    val recovery by LiveCrashAndStagedSelfHealEngine.recoveryStateFlow.collectAsStateWithLifecycle()
    val tpColors = TradePulseTheme.colors
    val isId = language == AppLanguage.ID

    val shouldShow = recovery.phase != StagedSelfHealPhase.IDLE &&
        (recovery.isActive ||
            recovery.phase == StagedSelfHealPhase.RESOLVED_AND_UPDATED ||
            recovery.phase == StagedSelfHealPhase.SAFE_MODE_ISOLATED)

    LaunchedEffect(recovery.phase, recovery.lastCompletedEpochMs) {
        if (recovery.phase == StagedSelfHealPhase.RESOLVED_AND_UPDATED) {
            delay(5_500L)
            LiveCrashAndStagedSelfHealEngine.dismissRecoveryBanner()
        }
    }

    AnimatedVisibility(
        visible = shouldShow,
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        val isResolved = recovery.phase == StagedSelfHealPhase.RESOLVED_AND_UPDATED
        val isSafeMode = recovery.phase == StagedSelfHealPhase.SAFE_MODE_ISOLATED
        val accent = when {
            isResolved -> AppleGreen
            isSafeMode -> AppleAmber
            else -> tpColors.blueAccent
        }
        val surfaceBg = if (tpColors.isDark) Color(0xEE14171F) else Color(0xF5FFFFFF)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("global_self_heal_recovery_banner")
                .clip(RoundedCornerShape(16.dp))
                .background(surfaceBg)
                .border(1.dp, accent.copy(alpha = 0.40f), RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = when {
                        isResolved -> Icons.Rounded.CheckCircle
                        isSafeMode -> Icons.Rounded.HealthAndSafety
                        else -> Icons.Rounded.AutoFixHigh
                    },
                    contentDescription = if (isId) "Status pembenaran otomatis" else "Auto-repair status",
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isId) recovery.headlineId else recovery.headlineEn,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = tpColors.textPrimary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val detail = if (isId) recovery.detailId else recovery.detailEn
                    if (detail.isNotBlank()) {
                        Text(
                            text = detail,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.5.sp,
                                color = tpColors.textSecondary
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (!recovery.isActive) {
                    IconButton(
                        onClick = { LiveCrashAndStagedSelfHealEngine.dismissRecoveryBanner() },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("dismiss_self_heal_banner_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = if (isId) "Tutup notifikasi pemulihan" else "Dismiss recovery notice",
                            tint = tpColors.textMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
            if (recovery.isActive) {
                LinearProgressIndicator(
                    progress = { recovery.progress.coerceIn(0.10f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.5.dp)
                        .clip(CircleShape),
                    color = accent,
                    trackColor = accent.copy(alpha = 0.18f)
                )
            }
        }
    }
}
