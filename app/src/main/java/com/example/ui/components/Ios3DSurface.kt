package com.example.ui.components

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AppleSystemBlue
import com.example.ui.theme.ConcentricTokens
import com.example.ui.theme.TradePulseTheme
import com.example.ui.theme.rememberPrefersReducedMotion
import kotlin.math.abs

/**
 * Depth-providing GPU RenderEffect blur strictly for ambient backdrop orbs & frosted glass underlays
 * behind cards/chrome (Android 12+ / API 31+). Never apply to foreground text or sharp controls.
 */
fun Modifier.appleBackdropBlur(radius: Dp = 18.dp): Modifier = composed {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val radiusPx = with(LocalDensity.current) { radius.toPx() }.coerceAtLeast(1f)
        val cachedBlurEffect = remember(radiusPx) {
            AndroidRenderEffect
                .createBlurEffect(radiusPx, radiusPx, Shader.TileMode.CLAMP)
                .asComposeRenderEffect()
        }
        this.graphicsLayer {
            renderEffect = cachedBlurEffect
        }
    } else {
        this
    }
}

/**
 * WWDC25 Session 356 Spatial Z0 Canvas Backdrop:
 * Combines the calm grouped canvas with a depth-blurred atmospheric top wash behind floating chrome.
 */
@Composable
fun AppleCanvasAtmosphere(
    modifier: Modifier = Modifier,
    accentTint: Color? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val tpColors = TradePulseTheme.colors
    val topWash = accentTint ?: tpColors.atmosphereTop
    val bgBrush = remember(tpColors.canvasBg, topWash, tpColors.isDark) {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to topWash.copy(alpha = if (tpColors.isDark) 0.58f else 0.65f),
                0.28f to tpColors.canvasBg,
                1.0f to tpColors.canvasBg
            )
        )
    }
    val topOrbBrush = remember(tpColors.blueAccent, tpColors.isDark) {
        Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to tpColors.blueAccent.copy(alpha = if (tpColors.isDark) 0.14f else 0.055f),
                0.45f to tpColors.blueAccent.copy(alpha = if (tpColors.isDark) 0.05f else 0.02f),
                1.0f to Color.Transparent
            )
        )
    }
    Box(
        modifier = modifier.background(bgBrush)
    ) {
        // Smooth radial ambient light wash in upper backdrop (zero Frame-1 RenderEffect stall)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp)
                .background(topOrbBrush)
        )
        content()
    }
}

/**
 * Apple HIG 'Cards and Groups' Inset Grouped Section Container:
 * Calm continuous rounded container with subtle outer-to-inner corner radius scaling,
 * whisper-thin rim stroke, and optional top ambient mist (zero per-frame Brush allocations).
 */
@Composable
fun AppleInsetGroupedCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = ConcentricTokens.CardRadius,
    elevation: Dp = 6.dp,
    containerColor: Color? = null,
    ambientTint: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val tpColors = TradePulseTheme.colors
    val isDark = tpColors.isDark
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val baseColor = containerColor ?: tpColors.cardBg
    val borderBrush = remember(isDark) {
        Brush.verticalGradient(
            colors = if (isDark) {
                listOf(Color.White.copy(alpha = 0.13f), Color.White.copy(alpha = 0.03f))
            } else {
                listOf(Color.White.copy(alpha = 0.96f), Color(0xFFE0E3EB).copy(alpha = 0.72f))
            }
        )
    }
    val ambientBrush = remember(ambientTint, isDark) {
        ambientTint?.let { tint ->
            Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to tint.copy(alpha = if (isDark) 0.28f else 0.24f),
                    0.50f to tint.copy(alpha = if (isDark) 0.12f else 0.10f),
                    1.0f to Color.Transparent
                )
            )
        }
    }
    val radialSilhouetteBrush = remember(ambientTint, isDark) {
        ambientTint?.let { tint ->
            Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to tint.copy(alpha = if (isDark) 0.24f else 0.20f),
                    0.60f to tint.copy(alpha = if (isDark) 0.08f else 0.06f),
                    1.0f to Color.Transparent
                )
            )
        }
    }

    Box(
        modifier = modifier
            .shadow(
                elevation = if (isDark) (elevation * 0.75f).coerceAtLeast(2.dp) else (elevation * 0.40f).coerceIn(1.dp, 4.dp),
                shape = shape,
                ambientColor = if (isDark) Color.Black.copy(alpha = 0.65f) else Color(0xFF141824).copy(alpha = 0.035f),
                spotColor = if (ambientTint != null) {
                    ambientTint.copy(alpha = if (isDark) 0.28f else 0.16f)
                } else {
                    if (isDark) Color.Black.copy(alpha = 0.78f) else Color(0xFF141824).copy(alpha = 0.06f)
                }
            )
            .clip(shape)
            .background(baseColor)
            .drawWithContent {
                drawContent()
                val r = cornerRadius.toPx()
                val strokePx = if (isDark) 0.85.dp.toPx() else 0.75.dp.toPx()
                val inset = strokePx / 2f
                drawRoundRect(
                    brush = borderBrush,
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - strokePx, size.height - strokePx),
                    cornerRadius = CornerRadius(r, r),
                    style = Stroke(width = strokePx)
                )
            }
    ) {
        if (ambientBrush != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(175.dp)
                    .background(ambientBrush)
            )
        }
        if (radialSilhouetteBrush != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .background(radialSilhouetteBrush)
            )
        }
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

/**
 * Virtualized single-row slice of an Apple HIG Inset Grouped Card.
 * Lets LazyColumn compose 1 market row per frame (~1ms) while preserving the seamless
 * top-rounded / square-middle / bottom-rounded grouped card visual appearance.
 */
@Composable
fun AppleInsetGroupedRowContainer(
    isFirst: Boolean,
    isLast: Boolean,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = ConcentricTokens.CardRadius,
    ambientTint: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val tpColors = TradePulseTheme.colors
    val isDark = tpColors.isDark
    val shape = remember(isFirst, isLast, cornerRadius) {
        RoundedCornerShape(
            topStart = if (isFirst) cornerRadius else 0.dp,
            topEnd = if (isFirst) cornerRadius else 0.dp,
            bottomStart = if (isLast) cornerRadius else 0.dp,
            bottomEnd = if (isLast) cornerRadius else 0.dp
        )
    }
    val topTintBrush = remember(isFirst, ambientTint, isDark) {
        if (isFirst && ambientTint != null) {
            Brush.verticalGradient(
                colors = listOf(
                    ambientTint.copy(alpha = if (isDark) 0.13f else 0.08f),
                    Color.Transparent
                )
            )
        } else null
    }
    val borderColor = if (isDark) Color.White.copy(alpha = 0.09f) else Color(0xFFE0E3EB).copy(alpha = 0.72f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tpColors.cardBg)
            .drawWithContent {
                drawContent()
                val strokePx = if (isDark) 0.8.dp.toPx() else 0.7.dp.toPx()
                val inset = strokePx / 2f
                // Left & right side hairlines for continuous grouped card walls
                drawLine(
                    color = borderColor,
                    start = Offset(inset, 0f),
                    end = Offset(inset, size.height),
                    strokeWidth = strokePx
                )
                drawLine(
                    color = borderColor,
                    start = Offset(size.width - inset, 0f),
                    end = Offset(size.width - inset, size.height),
                    strokeWidth = strokePx
                )
                if (isFirst) {
                    drawLine(
                        color = if (isDark) Color.White.copy(alpha = 0.13f) else Color.White.copy(alpha = 0.96f),
                        start = Offset(cornerRadius.toPx(), inset),
                        end = Offset(size.width - cornerRadius.toPx(), inset),
                        strokeWidth = strokePx
                    )
                }
                if (isLast) {
                    drawLine(
                        color = borderColor,
                        start = Offset(cornerRadius.toPx(), size.height - inset),
                        end = Offset(size.width - cornerRadius.toPx(), size.height - inset),
                        strokeWidth = strokePx
                    )
                }
            }
    ) {
        if (topTintBrush != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .background(topTintBrush)
            )
        }
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

/**
 * Apple HIG Inset List Divider aligned after leading icon/avatar (standard 62.dp iOS inset) or custom.
 */
@Composable
fun AppleInsetHairlineDivider(
    startIndent: Dp = 64.dp,
    endIndent: Dp = 14.dp
) {
    val tpColors = TradePulseTheme.colors
    HorizontalDivider(
        modifier = Modifier.padding(start = startIndent, end = endIndent),
        thickness = 0.55.dp,
        color = tpColors.hairline
    )
}

/**
 * Editorial Apple HIG Part & Section Header for organizing dense screens into scannable groups.
 */
@Composable
fun ApplePartSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    partTag: String? = null,
    subtitle: String? = null,
    trailingContent: (@Composable RowScope.() -> Unit)? = null
) {
    val tpColors = TradePulseTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (!partTag.isNullOrBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(tpColors.blueAccent)
                    )
                    Text(
                        text = partTag.uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.75.sp,
                            color = tpColors.blueAccent
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp,
                    color = tpColors.textPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.5.sp,
                        color = tpColors.textMuted
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailingContent != null) {
            Spacer(Modifier.width(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                content = trailingContent
            )
        }
    }
}

/**
 * WWDC25 Session 356 Floating Liquid Glass Chrome Surface:
 * Reserved strictly for floating navigation/control layers (floating dock, floating top bar,
 * floating filter pills, tooltips) — translucent optical glass with depth-blurred glow & specular rim.
 */
@Composable
fun LiquidGlassChromeSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(ConcentricTokens.DockRadius),
    cornerRadius: Dp = ConcentricTokens.DockRadius,
    elevation: Dp = 14.dp,
    tintColor: Color? = null,
    contentAlignment: Alignment = Alignment.TopStart,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val tpColors = TradePulseTheme.colors
    val isDark = tpColors.isDark
    val prefersReducedMotion = rememberPrefersReducedMotion()

    val pressModifier = if (onClick != null) {
        val interactionSource = remember { MutableInteractionSource() }
        val isPressed by interactionSource.collectIsPressedAsState()
        val pressScale by animateFloatAsState(
            targetValue = if (isPressed && !prefersReducedMotion) 0.975f else 1f,
            animationSpec = spring(dampingRatio = 0.78f, stiffness = 300f),
            label = "liquid_glass_press"
        )
        Modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
    } else {
        Modifier
    }

    val glassBrush = remember(isDark, tpColors.glassBase, tintColor) {
        if (tintColor != null) {
            Brush.verticalGradient(
                colors = listOf(
                    tintColor.copy(alpha = if (isDark) 0.30f else 0.16f),
                    tpColors.glassBase
                )
            )
        } else if (isDark) {
            Brush.verticalGradient(
                colors = listOf(
                    Color(0xD61A1F2B),
                    Color(0xDE10131B)
                )
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    Color(0xE8FFFFFF),
                    Color(0xD8F5F7FC)
                )
            )
        }
    }

    val rimBrush = remember(isDark) {
        if (isDark) {
            Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.30f),
                    Color.White.copy(alpha = 0.08f)
                )
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.96f),
                    Color(0xFFD6DAE3).copy(alpha = 0.72f)
                )
            )
        }
    }

    val topSheenBrush = remember(isDark) {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to Color.White.copy(alpha = if (isDark) 0.10f else 0.42f),
                0.45f to Color.Transparent,
                1.0f to Color.Transparent
            )
        )
    }

    val ambientMistBrush = remember(isDark, tintColor, tpColors.blueAccent) {
        Brush.horizontalGradient(
            colors = listOf(
                (tintColor ?: Color.White).copy(alpha = if (isDark) 0.05f else 0.18f),
                Color.Transparent,
                (tintColor ?: tpColors.blueAccent).copy(alpha = if (isDark) 0.04f else 0.08f)
            )
        )
    }

    Box(
        modifier = modifier
            .shadow(
                elevation = if (isDark) elevation else (elevation * 0.65f),
                shape = shape,
                ambientColor = if (isDark) Color.Black.copy(alpha = 0.7f) else Color(0xFF0F172A).copy(alpha = 0.08f),
                spotColor = if (isDark) Color.Black.copy(alpha = 0.85f) else Color(0xFF0F172A).copy(alpha = 0.14f)
            )
            .clip(shape)
            .background(glassBrush)
            .then(pressModifier)
            .drawWithContent {
                drawContent()
                val r = cornerRadius.toPx().coerceAtMost(size.minDimension / 2f)
                drawRoundRect(
                    brush = topSheenBrush,
                    cornerRadius = CornerRadius(r, r)
                )
                val strokePx = if (isDark) 1.dp.toPx() else 1.1.dp.toPx()
                val inset = strokePx / 2f
                drawRoundRect(
                    brush = rimBrush,
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - strokePx, size.height - strokePx),
                    cornerRadius = CornerRadius(r, r),
                    style = Stroke(width = strokePx)
                )
            },
        contentAlignment = contentAlignment
    ) {
        // Zero-cost ambient specular mist layer underneath crisp foreground controls
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(ambientMistBrush)
        )
        content()
    }
}

/**
 * WWDC25 Scroll-Edge Scrim: softens scrolling list items as they pass behind floating chrome.
 */
@Composable
fun ScrollEdgeAtmosphereFade(
    isTop: Boolean,
    modifier: Modifier = Modifier,
    height: Dp = 28.dp
) {
    val tpColors = TradePulseTheme.colors
    val colors = remember(tpColors.canvasBg, isTop) {
        if (isTop) {
            listOf(tpColors.canvasBg.copy(alpha = 0.88f), Color.Transparent)
        } else {
            listOf(Color.Transparent, tpColors.canvasBg.copy(alpha = 0.94f))
        }
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(Brush.verticalGradient(colors))
    )
}

/**
 * Clean Apple HIG Z1/Z2 Content Card Surface:
 * Calm, readable grouped card surface with subtle concentric bevels & damped spring press feedback.
 */
@Composable
fun Ios3DCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = ConcentricTokens.CardRadius,
    elevation: Dp = 8.dp,
    containerColor: Color? = null,
    accentGlowColor: Color? = null,
    borderAccentColor: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val tpColors = TradePulseTheme.colors
    val isDark = tpColors.isDark
    val prefersReducedMotion = rememberPrefersReducedMotion()
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val baseColor = containerColor ?: tpColors.cardBg

    val pressModifier = if (onClick != null) {
        val interactionSource = remember { MutableInteractionSource() }
        val isPressed by interactionSource.collectIsPressedAsState()
        val pressScale by animateFloatAsState(
            targetValue = if (isPressed && !prefersReducedMotion) 0.985f else 1f,
            animationSpec = spring(dampingRatio = 0.68f, stiffness = 520f),
            label = "ios3d_press_scale"
        )
        Modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
    } else {
        Modifier
    }

    val effectiveElevation = if (isDark) (elevation * 0.85f).coerceAtLeast(2.dp) else (elevation * 0.45f).coerceIn(1.dp, 5.dp)
    val ambientShadow = if (isDark) {
        Color.Black.copy(alpha = 0.65f)
    } else {
        Color(0xFF141824).copy(alpha = 0.038f)
    }
    val spotShadow = when {
        accentGlowColor != null -> accentGlowColor.copy(alpha = if (isDark) 0.22f else 0.11f)
        isDark -> Color.Black.copy(alpha = 0.78f)
        else -> Color(0xFF141824).copy(alpha = 0.065f)
    }

    val surfaceBrush = remember(baseColor, isDark) {
        if (isDark) {
            Brush.verticalGradient(
                colors = listOf(
                    Color(
                        red = (baseColor.red + 0.022f).coerceAtMost(1f),
                        green = (baseColor.green + 0.024f).coerceAtMost(1f),
                        blue = (baseColor.blue + 0.032f).coerceAtMost(1f),
                        alpha = baseColor.alpha
                    ),
                    baseColor
                )
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    Color.White,
                    baseColor
                )
            )
        }
    }

    val bevelBrush = remember(isDark, borderAccentColor) {
        Brush.verticalGradient(
            colors = when {
                borderAccentColor != null -> listOf(
                    borderAccentColor.copy(alpha = if (isDark) 0.65f else 0.55f),
                    borderAccentColor.copy(alpha = if (isDark) 0.22f else 0.24f)
                )
                isDark -> listOf(
                    Color.White.copy(alpha = 0.15f),
                    Color.White.copy(alpha = 0.035f)
                )
                else -> listOf(
                    Color(0xFFDCE2EC),
                    Color(0xFFD2DAE6)
                )
            }
        )
    }

    val darkSheenBrush = remember(isDark) {
        if (isDark) {
            Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to Color.White.copy(alpha = 0.035f),
                    0.25f to Color.Transparent,
                    1.0f to Color.Transparent
                )
            )
        } else null
    }

    val accentSilhouetteBrush = remember(accentGlowColor, isDark) {
        accentGlowColor?.let { tint ->
            Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to tint.copy(alpha = if (isDark) 0.25f else 0.20f),
                    0.50f to tint.copy(alpha = if (isDark) 0.09f else 0.07f),
                    1.0f to Color.Transparent
                )
            )
        }
    }

    Box(
        modifier = modifier
            .shadow(
                elevation = effectiveElevation,
                shape = shape,
                ambientColor = ambientShadow,
                spotColor = spotShadow
            )
            .clip(shape)
            .then(if (surfaceBrush != null) Modifier.background(surfaceBrush) else Modifier.background(baseColor))
            .then(pressModifier)
            .drawWithContent {
                drawContent()
                val radiusPx = cornerRadius.toPx()

                if (darkSheenBrush != null) {
                    drawRoundRect(
                        brush = darkSheenBrush,
                        cornerRadius = CornerRadius(radiusPx, radiusPx)
                    )
                }

                val strokePx = if (borderAccentColor != null) 1.05.dp.toPx() else if (isDark) 0.85.dp.toPx() else 0.75.dp.toPx()
                val inset = strokePx / 2f
                drawRoundRect(
                    brush = bevelBrush,
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - strokePx, size.height - strokePx),
                    cornerRadius = CornerRadius(radiusPx, radiusPx),
                    style = Stroke(width = strokePx)
                )
            }
    ) {
        if (accentSilhouetteBrush != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(155.dp)
                    .background(accentSilhouetteBrush)
            )
        }
        content()
    }
}

/**
 * Concentric nested sub-tile for dashboard cells (Major Indices, Commodities, Key Metrics).
 */
@Composable
fun Ios3DSubTile(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = ConcentricTokens.TileRadius,
    containerColor: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val tpColors = TradePulseTheme.colors
    val isDark = tpColors.isDark
    val prefersReducedMotion = rememberPrefersReducedMotion()
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val baseColor = containerColor ?: tpColors.subtleSurface

    val pressModifier = if (onClick != null) {
        val interactionSource = remember { MutableInteractionSource() }
        val isPressed by interactionSource.collectIsPressedAsState()
        val pressScale by animateFloatAsState(
            targetValue = if (isPressed && !prefersReducedMotion) 0.976f else 1f,
            animationSpec = spring(dampingRatio = 0.65f, stiffness = 540f),
            label = "ios3d_subtile_scale"
        )
        Modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
    } else {
        Modifier
    }

    val tileBevelBrush = remember(isDark) {
        Brush.verticalGradient(
            colors = if (isDark) {
                listOf(
                    Color.White.copy(alpha = 0.11f),
                    Color.White.copy(alpha = 0.025f)
                )
            } else {
                listOf(
                    Color(0xFFE4E6EE).copy(alpha = 0.85f),
                    Color(0xFFDADCE5).copy(alpha = 0.65f)
                )
            }
        )
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(baseColor)
            .then(pressModifier)
            .drawWithContent {
                drawContent()
                val r = cornerRadius.toPx()
                val strokePx = if (isDark) 0.75.dp.toPx() else 0.65.dp.toPx()
                val inset = strokePx / 2f
                drawRoundRect(
                    brush = tileBevelBrush,
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - strokePx, size.height - strokePx),
                    cornerRadius = CornerRadius(r, r),
                    style = Stroke(width = strokePx)
                )
            },
        content = content
    )
}

/**
 * 3D bevel & directional glow shadow modifier for featured spatial Z2 hero cards.
 */
fun Modifier.ios3DHeroBevel(
    shape: Shape,
    cornerRadius: Dp = ConcentricTokens.HeroRadius,
    elevation: Dp = 14.dp,
    spotColor: Color = AppleSystemBlue.copy(alpha = 0.30f),
    isDark: Boolean = false
): Modifier = this
    .shadow(
        elevation = (elevation * 0.75f).coerceIn(4.dp, 14.dp),
        shape = shape,
        ambientColor = if (isDark) Color.Black else Color(0xFF0F172A).copy(alpha = 0.14f),
        spotColor = spotColor
    )
    .drawWithContent {
        drawContent()
        val r = cornerRadius.toPx()
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (isDark) 0.16f else 0.24f),
                    Color.Transparent
                ),
                startY = 0f,
                endY = size.height * 0.38f
            ),
            cornerRadius = CornerRadius(r, r)
        )
        val strokePx = 1.dp.toPx()
        val inset = strokePx / 2f
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (isDark) 0.30f else 0.52f),
                    Color.White.copy(alpha = 0.08f)
                )
            ),
            topLeft = Offset(inset, inset),
            size = Size(size.width - strokePx, size.height - strokePx),
            cornerRadius = CornerRadius(r, r),
            style = Stroke(width = strokePx)
        )
    }

/**
 * Tactile spring press effect without altering existing layout structure.
 */
fun Modifier.iosTactilePress(
    enabled: Boolean = true,
    onClick: () -> Unit
): Modifier = composed {
    val prefersReducedMotion = rememberPrefersReducedMotion()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled && !prefersReducedMotion) 0.98f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 520f),
        label = "ios_tactile_scale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            enabled = enabled,
            interactionSource = interactionSource,
            indication = androidx.compose.material3.ripple(),
            onClick = onClick
        )
}

/**
 * Zero-recomposition iOS horizontal carousel scroll depth effect.
 */
fun Modifier.iosCarouselItem3D(
    listState: LazyListState,
    itemIndex: Int
): Modifier = this.graphicsLayer {
    val layoutInfo = listState.layoutInfo
    val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == itemIndex }
    if (itemInfo != null && layoutInfo.viewportSize.width > 0) {
        val viewportCenter = layoutInfo.viewportStartOffset + layoutInfo.viewportSize.width / 2f
        val itemCenter = itemInfo.offset + itemInfo.size / 2f
        val normalized = ((itemCenter - viewportCenter) / (layoutInfo.viewportSize.width * 0.65f))
            .coerceIn(-1.2f, 1.2f)
        val dist = abs(normalized).coerceIn(0f, 1f)
        val scale = 1f - (dist * 0.035f)
        scaleX = scale
        scaleY = scale
        alpha = 1f - (dist * 0.10f)
    }
}

/**
 * High-refresh-rate scroll optimization: avoids per-pixel layoutInfo scanning and alpha < 1f
 * hardware saveLayer compositing inside vertical LazyColumn items so 90/120/144Hz fling stays locked.
 */
@Suppress("UNUSED_PARAMETER")
fun Modifier.iosVerticalScrollItem3D(
    listState: LazyListState,
    itemKey: Any
): Modifier = this

/**
 * SaveLayer-free subtle hero card scale parallax as the user scrolls past the top of PortfolioScreen
 * (intentionally keeps alpha = 1f to avoid expensive offscreen hardware layers on 120Hz scroll).
 */
fun Modifier.iosHeroScrollParallax(
    listState: LazyListState
): Modifier = this.graphicsLayer {
    val idx = listState.firstVisibleItemIndex
    val offset = listState.firstVisibleItemScrollOffset
    if (idx <= 1) {
        val progress = ((idx * 180f + offset) / 520f).coerceIn(0f, 1f)
        val scale = 1f - (progress * 0.018f)
        scaleX = scale
        scaleY = scale
        translationY = progress * 6f
    }
}
