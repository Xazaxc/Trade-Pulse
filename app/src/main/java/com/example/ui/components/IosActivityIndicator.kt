package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ConcentricTokens
import com.example.ui.theme.TradePulseTheme
import com.example.ui.theme.rememberPrefersReducedMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// Vivid Apple iOS system blue & luminous sky-azure palette so every spoke stands out crisply
private val TradePulseSpokeBlueLight = Color(0xFF007AFF)
private val TradePulseSpokeBlueDark = Color(0xFF2997FF)
private val TradePulseSpokeHighlightLight = Color(0xFF0284C7)
private val TradePulseSpokeHighlightDark = Color(0xFF60D5FF)

/**
 * Unified Apple HIG 12-Spoke Radial Line Activity Indicator used across loading,
 * refresh, search, chart, AI, and pull-to-refresh states.
 */
@Composable
fun IosActivityIndicator(
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    color: Color = Color.Unspecified,
    isAnimating: Boolean = true,
    progressFraction: Float = 1f
) {
    val tpColors = TradePulseTheme.colors
    val primaryBlue = if (color == Color.Unspecified) {
        if (tpColors.isDark) TradePulseSpokeBlueDark else TradePulseSpokeBlueLight
    } else {
        color
    }
    val highlightSpokeColor = if (color == Color.Unspecified) {
        if (tpColors.isDark) TradePulseSpokeHighlightDark else TradePulseSpokeHighlightLight
    } else {
        color
    }

    val spokeCount = 12

    val activePhase = if (isAnimating) {
        val infinite = rememberInfiniteTransition(label = "tradepulse_spoke_spinner")
        val phase by infinite.animateFloat(
            initialValue = 0f,
            targetValue = spokeCount.toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 840, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "tp_spoke_phase"
        )
        phase
    } else {
        progressFraction.coerceIn(0f, 1f) * spokeCount.toFloat()
    }

    Canvas(modifier = modifier.size(size)) {
        val minDim = this.size.minDimension
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f

        val outerRadius = (minDim * 0.46f).coerceAtLeast(3f)
        val innerRadius = (minDim * 0.235f).coerceAtLeast(1.4f)
        val baseStrokeWidth = (minDim * 0.102f).coerceAtLeast(1.55.dp.toPx())

        val clampedProgress = progressFraction.coerceIn(0f, 1f)
        val visibleSpokes = if (isAnimating) {
            spokeCount
        } else {
            (clampedProgress * spokeCount).roundToInt().coerceIn(1, spokeCount)
        }

        val headIndex = activePhase

        for (i in 0 until visibleSpokes) {
            val rawDelta = (headIndex - i.toFloat()) % spokeCount.toFloat()
            val distanceBehind = if (rawDelta < 0f) rawDelta + spokeCount.toFloat() else rawDelta
            val normalizedTrail = (1f - (distanceBehind / spokeCount.toFloat())).coerceIn(0f, 1f)

            val spokeAlpha = if (isAnimating) {
                (0.16f + 0.84f * normalizedTrail * normalizedTrail * normalizedTrail).coerceIn(0.16f, 1f)
            } else {
                (0.28f + 0.72f * (i + 1).toFloat() / spokeCount.toFloat()).coerceIn(0.25f, 1f)
            }

            val lengthBoost = if (isAnimating && distanceBehind < 2.5f) {
                1f + 0.07f * (1f - distanceBehind / 2.5f)
            } else {
                1f
            }

            val angleDeg = -90.0 + (i * (360.0 / spokeCount.toDouble()))
            val angleRad = angleDeg * PI / 180.0
            val cosA = cos(angleRad).toFloat()
            val sinA = sin(angleRad).toFloat()

            val startPt = Offset(
                x = cx + innerRadius * cosA,
                y = cy + innerRadius * sinA
            )
            val endPt = Offset(
                x = cx + (outerRadius * lengthBoost) * cosA,
                y = cy + (outerRadius * lengthBoost) * sinA
            )

            val spokeColor = if (isAnimating && distanceBehind < 1.3f) {
                highlightSpokeColor
            } else {
                primaryBlue
            }

            drawLine(
                color = spokeColor.copy(alpha = spokeAlpha),
                start = startPt,
                end = endPt,
                strokeWidth = baseStrokeWidth,
                cap = StrokeCap.Round
            )
        }
    }
}

/**
 * Apple HIG Skeleton Shimmer Block: communicates structural content layout calmly
 * while live data hydrates instead of flashing empty text placeholders.
 */
@Composable
fun AppleSkeletonBlock(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = ConcentricTokens.WellRadius
) {
    val tpColors = TradePulseTheme.colors
    val prefersReducedMotion = rememberPrefersReducedMotion()
    val baseColor = tpColors.pillBg.copy(alpha = if (tpColors.isDark) 0.72f else 0.85f)
    val sheenColor = if (tpColors.isDark) {
        Color.White.copy(alpha = 0.09f)
    } else {
        Color.White.copy(alpha = 0.75f)
    }

    if (prefersReducedMotion) {
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(cornerRadius))
                .background(baseColor)
        )
        return
    }

    val transition = rememberInfiniteTransition(label = "apple_skeleton_shimmer")
    val shimmerOffset by transition.animateFloat(
        initialValue = -0.4f,
        targetValue = 1.4f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "skeleton_sweep"
    )

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(baseColor)
            .background(
                Brush.horizontalGradient(
                    colorStops = arrayOf(
                        (shimmerOffset - 0.35f).coerceIn(0f, 1f) to Color.Transparent,
                        shimmerOffset.coerceIn(0f, 1f) to sheenColor,
                        (shimmerOffset + 0.35f).coerceIn(0f, 1f) to Color.Transparent
                    )
                )
            )
    )
}

/**
 * Apple HIG Skeleton Placeholder matching a standard market list row.
 */
@Composable
fun AppleAssetRowSkeleton(modifier: Modifier = Modifier) {
    Ios3DCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 22.dp,
        elevation = 4.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppleSkeletonBlock(
                modifier = Modifier.size(44.dp),
                cornerRadius = 22.dp
            )
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                AppleSkeletonBlock(
                    modifier = Modifier
                        .fillMaxWidth(0.45f)
                        .height(14.dp),
                    cornerRadius = 7.dp
                )
                AppleSkeletonBlock(
                    modifier = Modifier
                        .fillMaxWidth(0.72f)
                        .height(11.dp),
                    cornerRadius = 6.dp
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                AppleSkeletonBlock(
                    modifier = Modifier
                        .width(68.dp)
                        .height(14.dp),
                    cornerRadius = 7.dp
                )
                AppleSkeletonBlock(
                    modifier = Modifier
                        .width(50.dp)
                        .height(18.dp),
                    cornerRadius = 9.dp
                )
            }
        }
    }
}

/**
 * Apple HIG Spatial Chart Skeleton: subtle shimmering candlesticks/bars + timeline pills
 * replacing spinners inside chart containers while candles hydrate.
 */
@Composable
fun AppleChartSkeletonBox(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = ConcentricTokens.TileRadius
) {
    val tpColors = TradePulseTheme.colors
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(if (tpColors.isDark) Color(0xFF0A0D14) else Color(0xFFF5F7FB))
            .padding(horizontal = 16.dp, vertical = 16.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().align(Alignment.Center),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppleSkeletonBlock(
                    modifier = Modifier
                        .width(96.dp)
                        .height(14.dp),
                    cornerRadius = 7.dp
                )
                AppleSkeletonBlock(
                    modifier = Modifier
                        .width(54.dp)
                        .height(18.dp),
                    cornerRadius = 9.dp
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                val barFractions = listOf(0.42f, 0.68f, 0.54f, 0.85f, 0.62f, 0.78f, 0.94f, 0.72f)
                barFractions.forEach { frac ->
                    AppleSkeletonBlock(
                        modifier = Modifier
                            .weight(1f)
                            .height((104f * frac).dp),
                        cornerRadius = 8.dp
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AppleSkeletonBlock(
                    modifier = Modifier
                        .weight(1f)
                        .height(10.dp),
                    cornerRadius = 5.dp
                )
                AppleSkeletonBlock(
                    modifier = Modifier
                        .weight(1f)
                        .height(10.dp),
                    cornerRadius = 5.dp
                )
                AppleSkeletonBlock(
                    modifier = Modifier
                        .weight(0.8f)
                        .height(10.dp),
                    cornerRadius = 5.dp
                )
            }
        }
    }
}

/**
 * Staggered shimmering skeletal text bars matching Apple editorial paragraph blocks.
 */
@Composable
fun AppleShimmerTextLines(
    modifier: Modifier = Modifier,
    lineFractions: List<Float> = listOf(0.94f, 0.82f, 0.66f),
    lineHeight: Dp = 12.dp
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        lineFractions.forEach { frac ->
            AppleSkeletonBlock(
                modifier = Modifier
                    .fillMaxWidth(frac.coerceIn(0.2f, 1f))
                    .height(lineHeight),
                cornerRadius = lineHeight / 2f
            )
        }
    }
}

/**
 * Compact shimmering skeletal capsule for inline toolbar refresh or streaming badges.
 */
@Composable
fun AppleShimmerPill(
    modifier: Modifier = Modifier,
    width: Dp = 24.dp,
    height: Dp = 24.dp
) {
    AppleSkeletonBlock(
        modifier = modifier.size(width = width, height = height),
        cornerRadius = height / 2f
    )
}

/**
 * Clean Pull-to-Refresh wrapper featuring the unified 12-spoke radial line indicator.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IosPullToRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    respectStatusBarInset: Boolean = false,
    indicatorTopOffset: Dp = 0.dp,
    state: PullToRefreshState = rememberPullToRefreshState(),
    content: @Composable BoxScope.() -> Unit
) {
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier,
        state = state,
        indicator = {
            IosPullToRefreshIndicator(
                state = state,
                isRefreshing = isRefreshing,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .then(if (respectStatusBarInset) Modifier.statusBarsPadding() else Modifier)
                    .then(if (indicatorTopOffset > 0.dp) Modifier.padding(top = indicatorTopOffset) else Modifier)
            )
        },
        content = content
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IosPullToRefreshIndicator(
    state: PullToRefreshState,
    isRefreshing: Boolean,
    modifier: Modifier = Modifier
) {
    val rawFraction = state.distanceFraction.coerceIn(0f, 1.4f)
    val isActive = isRefreshing || rawFraction > 0.03f
    if (!isActive) return

    val targetTopPadding = when {
        isRefreshing -> 14.dp
        else -> (rawFraction.coerceAtMost(1.25f) * 40f).dp
    }
    val topPadding by animateDpAsState(
        targetValue = targetTopPadding,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "tp_ptr_offset"
    )

    val pullProgress = rawFraction.coerceIn(0f, 1f)
    val scale by animateFloatAsState(
        targetValue = if (isRefreshing) 1f else (0.76f + 0.24f * pullProgress),
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 420f),
        label = "tp_ptr_scale"
    )
    val visualAlpha = if (isRefreshing) 1f else ((rawFraction - 0.03f) / 0.28f).coerceIn(0f, 1f)

    val tpColors = TradePulseTheme.colors
    Box(
        modifier = modifier
            .padding(top = topPadding)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .alpha(visualAlpha)
            .clip(CircleShape)
            .background(tpColors.glassBase.copy(alpha = 0.94f))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        if (isRefreshing) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppleShimmerPill(width = 36.dp, height = 8.dp)
                AppleShimmerPill(width = 14.dp, height = 8.dp)
            }
        } else {
            val capsuleWidth = (18f + 34f * pullProgress).dp
            Box(
                modifier = Modifier
                    .width(52.dp)
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(tpColors.pillBg.copy(alpha = 0.7f)),
                contentAlignment = Alignment.CenterStart
            ) {
                Box(
                    modifier = Modifier
                        .width(capsuleWidth)
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(tpColors.textSecondary.copy(alpha = 0.35f + 0.4f * pullProgress))
                )
            }
        }
    }
}
