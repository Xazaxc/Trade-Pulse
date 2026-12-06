package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.AiProcessingProgress
import com.example.ui.theme.TabularMonoTextStyle
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
import com.example.util.rememberTactileHaptics
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val SoftAzureBlueLight = Color(0xFF007AFF)
private val SoftAzureBlueDark = Color(0xFF2997FF)
private val ThinkingCyanLight = Color(0xFF06B6D4)
private val ThinkingCyanDark = Color(0xFF38BDF8)
private val ThinkingIndigoLight = Color(0xFF5856D6)
private val ThinkingIndigoDark = Color(0xFF818CF8)

/**
 * Tactile circular refresh button featuring 12 crisp radial line spokes ("garis-garis")
 * arranged in a ring—both at rest and while animating—for a cohesive Apple HIG look.
 */
@Composable
fun AiDottedBlueRefreshButton(
    isLoading: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp
) {
    val haptics = rememberTactileHaptics()
    val tpColors = TradePulseTheme.colors
    val spokeBlue = if (tpColors.isDark) SoftAzureBlueDark else SoftAzureBlueLight
    val ringBorderColor = if (tpColors.isDark) Color(0xFF283040) else Color(0xFFDCE7F9)
    val buttonSurface = if (tpColors.isDark) Color(0xFF141822) else Color.White

    Box(
        modifier = modifier
            .size(size)
            .shadow(
                elevation = if (isLoading) 6.dp else 3.dp,
                shape = CircleShape,
                ambientColor = spokeBlue.copy(alpha = if (isLoading) 0.22f else 0.10f),
                spotColor = spokeBlue.copy(alpha = if (isLoading) 0.26f else 0.14f)
            )
            .clip(CircleShape)
            .background(buttonSurface)
            .border(
                width = if (isLoading) 1.15.dp else 0.85.dp,
                color = if (isLoading) spokeBlue.copy(alpha = 0.42f) else ringBorderColor,
                shape = CircleShape
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = androidx.compose.material3.ripple(bounded = true, color = spokeBlue),
                role = Role.Button,
                onClickLabel = contentDescription
            ) {
                haptics.tap()
                onClick()
            }
            .testTag("ai_refresh_dotted_button"),
        contentAlignment = Alignment.Center
    ) {
        if (isLoading) {
            AppleShimmerPill(
                width = size * 0.56f,
                height = size * 0.56f
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = contentDescription,
                tint = spokeBlue,
                modifier = Modifier.size(size * 0.48f)
            )
        }
    }
}

/**
 * Apple shimmering skeletal capsule indicator replacing traditional radial spinners.
 */
@Composable
fun SmoothBlueOrbitalSpinner(
    modifier: Modifier = Modifier,
    size: Dp = 26.dp
) {
    AppleShimmerPill(
        modifier = modifier,
        width = size,
        height = size
    )
}

/**
 * Calm, Apple HIG-inspired processing badge with soft frosted glass fill, gentle breathing halo,
 * and a single slow monochrome sheen arc — refined, legible, and free of hectic spinning clutter.
 */
@Composable
fun AiThinkingPulseOrb(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp
) {
    val tpColors = TradePulseTheme.colors
    val primaryBlue = tpColors.blueAccent
    val glassBg = if (tpColors.isDark) Color(0xFF141E30) else Color(0xFFEDF4FF)

    val transition = rememberInfiniteTransition(label = "ai_processing_orb")
    val glideAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "soft_glide_angle"
    )
    val breathe by transition.animateFloat(
        initialValue = 0.60f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "soft_breathe"
    )

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(glassBg),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val radius = (this.size.minDimension / 2f).coerceAtLeast(1f)

            // Soft, understated ambient breathing tint
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryBlue.copy(alpha = (if (tpColors.isDark) 0.22f else 0.14f) * breathe),
                        Color.Transparent
                    ),
                    center = center,
                    radius = radius
                ),
                radius = radius,
                center = center
            )

            // Subtle static hairline ring
            val ringPad = 1.6.dp.toPx()
            val arcSize = Size(
                (this.size.width - ringPad * 2f).coerceAtLeast(1f),
                (this.size.height - ringPad * 2f).coerceAtLeast(1f)
            )
            drawCircle(
                color = primaryBlue.copy(alpha = if (tpColors.isDark) 0.18f else 0.14f),
                radius = (radius - ringPad).coerceAtLeast(1f),
                center = center,
                style = Stroke(width = 1.2.dp.toPx())
            )

            // Single slow, silky monochrome highlight arc gliding around the rim
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(
                        Color.Transparent,
                        primaryBlue.copy(alpha = 0.15f),
                        primaryBlue.copy(alpha = 0.78f),
                        Color.Transparent
                    ),
                    center = center
                ),
                startAngle = glideAngle,
                sweepAngle = 125f,
                useCenter = false,
                topLeft = Offset(ringPad, ringPad),
                size = arcSize,
                style = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = null,
            tint = primaryBlue.copy(alpha = 0.72f + 0.28f * breathe),
            modifier = Modifier.size(size * 0.44f)
        )
    }
}

/**
 * Goal-oriented directional progress track with glowing shimmer sweep so users always see
 * forward momentum toward completion while waiting.
 */
@Composable
fun AiGoalProgressTrack(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp
) {
    val tpColors = TradePulseTheme.colors
    val primaryBlue = tpColors.blueAccent
    val softTintBlue = if (tpColors.isDark) Color(0xFF5AC8FA) else Color(0xFF3B9EFF)
    val trackBg = if (tpColors.isDark) Color(0xFF1D2432) else Color(0xFFE4ECF7)

    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0.08f, 0.98f),
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 220f),
        label = "goal_progress_fill"
    )
    val transition = rememberInfiniteTransition(label = "goal_shimmer")
    val shimmerX by transition.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1950, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_sweep"
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
    ) {
        val w = size.width
        val h = size.height
        val corner = CornerRadius(h / 2f, h / 2f)

        // Track background
        drawRoundRect(
            color = trackBg,
            size = size,
            cornerRadius = corner
        )

        val fillW = (w * animatedProgress).coerceAtLeast(h)
        // Refined monochrome Apple Blue tonal fill
        drawRoundRect(
            brush = Brush.horizontalGradient(
                colors = listOf(primaryBlue, softTintBlue),
                startX = 0f,
                endX = fillW
            ),
            size = Size(fillW, h),
            cornerRadius = corner
        )

        // Subtle silk sheen gliding smoothly toward the goal tip
        val highlightCenter = fillW * shimmerX
        val highlightHalf = (fillW * 0.28f).coerceAtLeast(18.dp.toPx())
        drawRoundRect(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    Color.White.copy(alpha = if (tpColors.isDark) 0.34f else 0.48f),
                    Color.Transparent
                ),
                startX = (highlightCenter - highlightHalf).coerceAtLeast(0f),
                endX = (highlightCenter + highlightHalf).coerceAtMost(fillW)
            ),
            size = Size(fillW, h),
            cornerRadius = corner
        )
    }
}

/**
 * Interactive, transparent Live Thinking & Processing tracker.
 * Clearly shows:
 * - What is currently being processed ("Apa yang sedang dilakukan sekarang")
 * - Where data is fetched from ("Mengambil data dari mana")
 * - What formulas/metrics are being computed ("Sedang menghitung apa")
 * - Goal-directed step progress bar, cognitive thinking orb, and live elapsed timer.
 */
@Composable
fun AiLiquidFlowLoadingBox(
    statusText: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    progress: AiProcessingProgress? = null,
    language: AppLanguage = AppLanguage.ID
) {
    val isId = language == AppLanguage.ID
    val tpColors = TradePulseTheme.colors
    val primaryBlue = if (tpColors.isDark) SoftAzureBlueDark else SoftAzureBlueLight
    val accentCyan = if (tpColors.isDark) ThinkingCyanDark else ThinkingCyanLight
    val cardBg = if (tpColors.isDark) Color(0xFF0E1420) else Color(0xFFF3F8FF)
    val cardBorder = if (tpColors.isDark) primaryBlue.copy(alpha = 0.28f) else primaryBlue.copy(alpha = 0.20f)
    val subCardBg = if (tpColors.isDark) Color(0xFF141C2B) else Color.White.copy(alpha = 0.90f)

    val startTimeMs = remember(progress?.startedAtMillis) {
        progress?.startedAtMillis ?: System.currentTimeMillis()
    }
    var elapsedMs by remember(startTimeMs) { mutableLongStateOf(0L) }
    LaunchedEffect(startTimeMs) {
        while (true) {
            elapsedMs = (System.currentTimeMillis() - startTimeMs).coerceAtLeast(0L)
            delay(250L)
        }
    }
    val elapsedSec = elapsedMs / 1000.0
    val elapsedLabel = if (isId) {
        String.format(Locale.US, "%.1f dtk", elapsedSec)
    } else {
        String.format(Locale.US, "%.1fs", elapsedSec)
    }

    // Subtle trickle so waiting feels purposeful and steadily moving toward completion
    val baseFraction = progress?.progressFraction ?: 0.35f
    val trickleBonus = ((elapsedSec / 14.0).toFloat() * 0.14f).coerceIn(0f, 0.14f)
    val liveProgress = (baseFraction + trickleBonus).coerceIn(0.16f, 0.96f)

    // Rotating subtle cue when a step stays active > 2.2s so the UI stays calmly informative
    val microPhaseIndex = ((elapsedMs / 2400L) % 3L).toInt()
    val waitingCue = if (isId) {
        when (microPhaseIndex) {
            0 -> "Menelaah pola data & memverifikasi angka..."
            1 -> "Menyelaraskan sinyal pasar agar tetap presisi..."
            else -> "Merapikan ringkasan agar mudah dibaca..."
        }
    } else {
        when (microPhaseIndex) {
            0 -> "Analyzing data patterns & cross-checking figures..."
            1 -> "Aligning live market signals for precision..."
            else -> "Polishing a clear, readable summary..."
        }
    }

    val activeAction = progress?.currentAction?.takeIf { it.isNotBlank() } ?: statusText
    val activeSource = progress?.dataSourceLabel?.takeIf { it.isNotBlank() }
        ?: if (isId) "Feed Pasar Live, Berita Terkini & Mesin Kuantitatif" else "Live Market Feed, Latest News & Quant Engine"
    val activeCalc = progress?.calculationDetail?.takeIf { it.isNotBlank() }
        ?: waitingCue
    val activeEngine = progress?.activeEngineLabel?.takeIf { it.isNotBlank() }
        ?: if (isId) "Mesin Analisis" else "Analysis Engine"
    val steps = progress?.steps.orEmpty()
    val currentStepIdx = progress?.currentStepIndex ?: 0

    if (compact) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(cardBg)
                .border(0.9.dp, cardBorder, RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .testTag("ai_liquid_flow_box"),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                AiThinkingPulseOrb(size = 28.dp)
                Column(modifier = Modifier.weight(1f)) {
                    AnimatedContent(
                        targetState = activeAction,
                        transitionSpec = {
                            (fadeIn(tween(220)) + slideInVertically { it / 3 })
                                .togetherWith(fadeOut(tween(160)) + slideOutVertically { -it / 3 })
                        },
                        label = "compact_action_text"
                    ) { text ->
                        Text(
                            text = text,
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = tpColors.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "$activeSource • $activeCalc",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = tpColors.textMuted,
                            fontSize = 10.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(tpColors.blueSoft)
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = elapsedLabel,
                        style = TabularMonoTextStyle.copy(
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = tpColors.blueOnSoft
                        )
                    )
                }
            }

            AiGoalProgressTrack(progress = liveProgress, height = 4.5.dp)
            AppleShimmerTextLines(
                lineFractions = listOf(0.88f, 0.62f),
                lineHeight = 9.dp
            )
        }
        return
    }

    // Full Interactive Thinking & Processing Card (WWDC25 Concentric Geometry)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.verticalGradient(
                    colors = if (tpColors.isDark) {
                        listOf(Color(0xFF0E1626), Color(0xFF0A101B))
                    } else {
                        listOf(Color(0xFFF3F8FF), Color(0xFFECF4FF))
                    }
                )
            )
            .border(1.dp, cardBorder, RoundedCornerShape(24.dp))
            .padding(16.dp)
            .testTag("ai_liquid_flow_box"),
        verticalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        // 1. Top Row: Thinking Orb + Live Action Title + Engine & Elapsed Pills
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AiThinkingPulseOrb(size = 38.dp)

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (isId) "SEDANG MEMPROSES" else "PROCESSING NOW",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.6.sp,
                            color = primaryBlue
                        )
                    )
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(tpColors.blueSoft)
                            .padding(horizontal = 6.dp, vertical = 1.5.dp)
                    ) {
                        Text(
                            text = activeEngine,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = tpColors.blueOnSoft
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                AnimatedContent(
                    targetState = activeAction,
                    transitionSpec = {
                        (fadeIn(tween(240)) + slideInVertically { it / 2 })
                            .togetherWith(fadeOut(tween(180)) + slideOutVertically { -it / 2 })
                    },
                    label = "full_action_text"
                ) { text ->
                    Text(
                        text = text,
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = tpColors.textPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp,
                            lineHeight = 18.5.sp
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(subCardBg)
                        .border(0.6.dp, cardBorder, RoundedCornerShape(10.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "${(liveProgress * 100).toInt()}%",
                        style = TabularMonoTextStyle.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryBlue
                        )
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = elapsedLabel,
                    style = TabularMonoTextStyle.copy(
                        fontSize = 9.5.sp,
                        color = tpColors.textMuted
                    )
                )
            }
        }

        // 2. Goal-Directed Shimmer Progress Bar + Spatial Skeletal Preview
        AiGoalProgressTrack(progress = liveProgress, height = 6.dp)
        AppleShimmerTextLines(
            lineFractions = listOf(0.95f, 0.78f, 0.58f),
            lineHeight = 10.dp
        )

        // 3. Milestone Stepper (visual journey toward final result)
        if (steps.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                steps.forEachIndexed { idx, step ->
                    val completed = idx < currentStepIdx
                    val active = idx == currentStepIdx
                    val pillBg = when {
                        completed -> tpColors.greenSoft
                        active -> primaryBlue
                        else -> subCardBg
                    }
                    val pillFg = when {
                        completed -> tpColors.greenText
                        active -> Color.White
                        else -> tpColors.textMuted
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(pillBg)
                            .border(
                                width = if (active) 0.dp else 0.5.dp,
                                color = if (active) Color.Transparent else cardBorder.copy(alpha = 0.6f),
                                shape = CircleShape
                            )
                            .padding(horizontal = 6.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        if (completed) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = pillFg,
                                modifier = Modifier.size(11.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                        } else {
                            Text(
                                text = "${idx + 1}.",
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = pillFg
                                )
                            )
                            Spacer(Modifier.width(2.dp))
                        }
                        Text(
                            text = step.shortLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = if (active || completed) FontWeight.Bold else FontWeight.Medium,
                                color = pillFg
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 4. Transparent Info Boxes: Data Source + What Is Being Calculated
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(subCardBg)
                .border(0.6.dp, cardBorder.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ProcessingDetailRow(
                icon = Icons.Rounded.CloudSync,
                iconTint = primaryBlue,
                label = if (isId) "Sumber Data" else "Data Source",
                value = activeSource
            )
            ProcessingDetailRow(
                icon = Icons.Rounded.Functions,
                iconTint = accentCyan,
                label = if (isId) "Sedang Dihitung" else "Calculating",
                value = activeCalc
            )
            if (elapsedSec >= 2.2) {
                AnimatedContent(
                    targetState = waitingCue,
                    transitionSpec = { fadeIn(tween(260)).togetherWith(fadeOut(tween(180))) },
                    label = "thinking_cue"
                ) { cue ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = if (tpColors.isDark) ThinkingIndigoDark else ThinkingIndigoLight,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = cue,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = tpColors.textSecondary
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
private fun ProcessingDetailRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    label: String,
    value: String
) {
    val tpColors = TradePulseTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .padding(top = 1.dp)
                .size(20.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(iconTint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(12.dp)
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = tpColors.textMuted
                )
            )
            AnimatedContent(
                targetState = value,
                transitionSpec = { fadeIn(tween(220)).togetherWith(fadeOut(tween(150))) },
                label = "detail_value_$label"
            ) { text ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = tpColors.textPrimary
                    )
                )
            }
        }
    }
}

/**
 * Slim animated streaming banner shown at the top of ResearchResultCard while tokens arrive live.
 */
@Composable
fun AiStreamingProgressBanner(
    language: AppLanguage,
    modifier: Modifier = Modifier
) {
    val isId = language == AppLanguage.ID
    val tpColors = TradePulseTheme.colors
    val primaryBlue = if (tpColors.isDark) SoftAzureBlueDark else SoftAzureBlueLight

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(tpColors.blueSoft.copy(alpha = 0.55f))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            AiThinkingPulseOrb(size = 18.dp)
            Text(
                text = if (isId) {
                    "Sedang menyusun & menulis analisis secara langsung..."
                } else {
                    "Streaming live analysis & verifying figures..."
                },
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = primaryBlue
                )
            )
        }
        AiGoalProgressTrack(progress = 0.86f, height = 3.5.dp)
    }
}

@Composable
fun AiFlowAnimatedBorderOverlay(
    isActive: Boolean,
    cornerRadius: Dp = 18.dp,
    modifier: Modifier = Modifier
) {
    // Intentionally empty: flow background & rim effects removed for cleaner focus on content.
}
