package com.example.ui.components

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AppleGreen
import com.example.ui.theme.AppleGreenDarkMode
import com.example.ui.theme.AppleSystemBlue
import com.example.ui.theme.ConcentricTokens
import com.example.ui.theme.LiquidGlassMode
import com.example.ui.theme.TradePulseTheme
import com.example.ui.theme.liquidGlassSpec
import com.example.ui.theme.rememberPrefersReducedMotion
import com.example.util.rememberTactileHaptics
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
        if (tpColors.isDark && accentTint == null) {
            Brush.verticalGradient(
                colors = listOf(tpColors.canvasBg, tpColors.canvasBg)
            )
        } else {
            Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to topWash.copy(alpha = if (tpColors.isDark) 0.45f else 0.65f),
                    0.28f to tpColors.canvasBg,
                    1.0f to tpColors.canvasBg
                )
            )
        }
    }
    Box(
        modifier = modifier.background(bgBrush)
    ) {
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
 * floating filter pills, tooltips) — translucent optical glass with live Clear/Regular/Tinted
 * presets, Fresnel specular top rim, Snell-Descartes bezel chromatic dispersion, and bottom caustic.
 */
@Composable
fun LiquidGlassChromeSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(ConcentricTokens.DockRadius),
    cornerRadius: Dp = ConcentricTokens.DockRadius,
    elevation: Dp = 14.dp,
    tintColor: Color? = null,
    glassMode: LiquidGlassMode = TradePulseTheme.liquidGlassMode,
    refractionEnabled: Boolean = TradePulseTheme.liquidGlassRefraction,
    contentAlignment: Alignment = Alignment.TopStart,
    onClick: (() -> Unit)? = null,
    reduceTransparency: Boolean = TradePulseTheme.reduceTransparency,
    content: @Composable BoxScope.() -> Unit
) {
    val isDark = TradePulseTheme.colors.isDark
    val prefersReducedMotion = rememberPrefersReducedMotion()
    val targetSpec = remember(isDark, glassMode) { liquidGlassSpec(isDark = isDark, mode = glassMode) }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val density = LocalDensity.current
    val cornerRadiusPx = if (shape == CircleShape) 999f else with(density) { cornerRadius.toPx() }

    val pressScale by animateFloatAsState(
        targetValue = if (onClick != null && isPressed && !prefersReducedMotion) 0.975f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium),
        label = "liquid_glass_press_scale"
    )
    val fillTop by animateColorAsState(
        targetValue = tintColor?.copy(alpha = if (isDark) 0.24f else 0.14f) ?: targetSpec.fillTop,
        animationSpec = tween(220),
        label = "liquid_glass_fill_top"
    )
    val fillBottom by animateColorAsState(
        targetValue = tintColor?.copy(alpha = if (isDark) 0.16f else 0.09f) ?: targetSpec.fillBottom,
        animationSpec = tween(220),
        label = "liquid_glass_fill_bottom"
    )
    val outerBorder by animateColorAsState(targetSpec.outerHairline, tween(220), label = "liquid_glass_border")
    val shadowElev by animateDpAsState(minOf(elevation, targetSpec.shadowElevation), tween(220), label = "liquid_glass_shadow")
    val refractionScale by animateFloatAsState(
        targetValue = if (refractionEnabled && !reduceTransparency) glassMode.refractionIntensity else 0f,
        animationSpec = tween(240),
        label = "liquid_glass_refraction"
    )
    val dispersionStroke by animateDpAsState(glassMode.dispersionStrokeDp, tween(240), label = "liquid_glass_disp_stroke")
    val fresnelStroke by animateDpAsState(glassMode.fresnelStrokeDp, tween(240), label = "liquid_glass_fresnel_stroke")
    val dispCool by animateColorAsState(targetSpec.dispersionCool, tween(220), label = "lg_disp_cool")
    val dispWarm by animateColorAsState(targetSpec.dispersionWarm, tween(220), label = "lg_disp_warm")
    val specTop by animateColorAsState(targetSpec.specularTopRim, tween(220), label = "lg_spec_top")
    val specBottom by animateColorAsState(targetSpec.specularBottomCaustic, tween(220), label = "lg_spec_bottom")
    val innerRim by animateColorAsState(targetSpec.innerRefractionRim, tween(220), label = "lg_inner_rim")

    val baseBackground = if (reduceTransparency) {
        val solidBg = if (isDark) Color(0xFF1C1C1E) else Color(0xFFFFFFFF)
        Brush.verticalGradient(listOf(solidBg, solidBg))
    } else {
        Brush.verticalGradient(listOf(fillTop, fillBottom))
    }

    val clickableModifier = if (onClick != null) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .outerGlassShadow(
                cornerRadiusDp = if (shape == CircleShape) null else cornerRadius,
                elevation = shadowElev,
                isDark = isDark,
                enabled = !reduceTransparency
            )
            .then(
                if (reduceTransparency) {
                    Modifier.shadow(
                        elevation = shadowElev,
                        shape = shape,
                        ambientColor = if (isDark) Color(0xB3000000) else Color(0x22000000),
                        spotColor = if (isDark) Color(0xCC000000) else Color(0x2B000000)
                    )
                } else {
                    Modifier
                }
            )
            .liquidGlassOpticalRefraction(
                glassMode = glassMode,
                refractionEnabled = refractionEnabled,
                isDark = isDark,
                cornerRadiusPx = cornerRadiusPx,
                isDragging = isPressed,
                reduceTransparency = reduceTransparency
            )
            .clip(shape)
            .background(baseBackground)
            .then(clickableModifier)
            .drawWithContent {
                val rPx = if (shape == CircleShape) {
                    size.minDimension * 0.5f
                } else {
                    cornerRadius.toPx().coerceAtMost(size.minDimension * 0.5f)
                }

                // 1. Diagonal crystalline body sheen (drawn behind content)
                if (!reduceTransparency) {
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                specTop.copy(alpha = specTop.alpha * 0.20f),
                                Color.Transparent,
                                specBottom.copy(alpha = specBottom.alpha * 0.24f)
                            ),
                            start = Offset(0f, 0f),
                            end = Offset(size.width, size.height)
                        ),
                        cornerRadius = CornerRadius(rPx, rPx)
                    )
                }

                drawContent()

                // 2. Optical perimeter dispersion + Fresnel specular rim (drawn above content)
                if (refractionScale > 0.01f) {
                    val inset = 1.15.dp.toPx()
                    val innerR = (rPx - inset).coerceAtLeast(0f)
                    val clampedScale = refractionScale.coerceAtMost(1.25f)

                    // Subtle chromatic lens dispersion at convex bezel
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                dispCool.copy(alpha = (dispCool.alpha * clampedScale).coerceAtMost(0.32f)),
                                Color.Transparent,
                                dispWarm.copy(alpha = (dispWarm.alpha * clampedScale).coerceAtMost(0.24f))
                            ),
                            start = Offset(0f, 0f),
                            end = Offset(size.width, size.height)
                        ),
                        topLeft = Offset(inset, inset),
                        size = Size(
                            (size.width - inset * 2f).coerceAtLeast(0f),
                            (size.height - inset * 2f).coerceAtLeast(0f)
                        ),
                        cornerRadius = CornerRadius(innerR, innerR),
                        style = Stroke(width = dispersionStroke.toPx())
                    )

                    // Top Fresnel catchlight + soft bottom caustic bounce
                    val rimPx = fresnelStroke.toPx()
                    val halfRim = rimPx * 0.5f
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.00f to specTop.copy(alpha = (specTop.alpha * clampedScale).coerceAtMost(0.95f)),
                                0.22f to innerRim.copy(alpha = (innerRim.alpha * 0.40f * clampedScale).coerceAtMost(0.55f)),
                                0.78f to Color.Transparent,
                                1.00f to specBottom.copy(alpha = (specBottom.alpha * clampedScale).coerceAtMost(0.50f))
                            )
                        ),
                        topLeft = Offset(halfRim, halfRim),
                        size = Size(
                            (size.width - rimPx).coerceAtLeast(0f),
                            (size.height - rimPx).coerceAtLeast(0f)
                        ),
                        cornerRadius = CornerRadius((rPx - halfRim).coerceAtLeast(0f), (rPx - halfRim).coerceAtLeast(0f)),
                        style = Stroke(width = rimPx)
                    )
                }

                // 3. Precision outer hairline contour
                val borderPx = 0.8.dp.toPx()
                val halfBorder = borderPx * 0.5f
                drawRoundRect(
                    color = outerBorder,
                    topLeft = Offset(halfBorder, halfBorder),
                    size = Size(
                        (size.width - borderPx).coerceAtLeast(0f),
                        (size.height - borderPx).coerceAtLeast(0f)
                    ),
                    cornerRadius = CornerRadius((rPx - halfBorder).coerceAtLeast(0f), (rPx - halfBorder).coerceAtLeast(0f)),
                    style = Stroke(width = borderPx)
                )
            },
        contentAlignment = contentAlignment,
        content = content
    )
}

/**
 * 3D Tactile Liquid Glass Action Button:
 * Replaces flat Material 3 buttons with a spatial 3D capsule featuring top specular dome sheen,
 * convex Fresnel rim catchlight, luminous gradient body (or neutral frosted glass when outlined),
 * outer spot halo shadow, damped spring press physics, and guaranteed 48.dp touch target.
 */
@Composable
fun LiquidGlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accentColor: Color = TradePulseTheme.colors.blueAccent,
    contentColor: Color? = null,
    isOutlined: Boolean = false,
    shape: Shape = CircleShape,
    cornerRadius: Dp = 24.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    content: @Composable RowScope.() -> Unit
) {
    val tpColors = TradePulseTheme.colors
    val isDark = tpColors.isDark
    val prefersReducedMotion = rememberPrefersReducedMotion()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val pressScale by animateFloatAsState(
        targetValue = if (enabled && isPressed && !prefersReducedMotion) 0.968f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 520f),
        label = "lg_button_press_scale"
    )

    val resolvedContentColor = contentColor ?: when {
        !enabled && !isOutlined -> Color.White.copy(alpha = 0.68f)
        !enabled && isOutlined -> tpColors.textMuted
        isOutlined -> accentColor
        else -> Color.White
    }

    val bodyBrush = remember(accentColor, isOutlined, enabled, isDark) {
        if (isOutlined) {
            val top = when {
                !enabled -> if (isDark) Color(0x661C1C24) else Color(0x99F1F5F9)
                isDark -> Color(0xD1282933)
                else -> Color(0xEFFFFFFF)
            }
            val bottom = when {
                !enabled -> if (isDark) Color(0x4D17171E) else Color(0x7AE2E8F0)
                isDark -> Color(0xBD1D1E26)
                else -> Color(0xCCF1F5F9)
            }
            Brush.verticalGradient(listOf(top, bottom))
        } else {
            val base = if (enabled) accentColor else accentColor.copy(alpha = 0.42f)
            val top = lerp(base, Color.White, if (isDark) 0.18f else 0.24f)
            val mid = base
            val bottom = lerp(base, Color.Black, if (isDark) 0.18f else 0.12f)
            Brush.verticalGradient(
                colorStops = arrayOf(
                    0.00f to top,
                    0.46f to mid,
                    1.00f to bottom
                )
            )
        }
    }

    val borderBrush = remember(accentColor, isOutlined, enabled, isDark) {
        if (isOutlined) {
            val tintAlpha = if (enabled) (if (isDark) 0.34f else 0.30f) else 0.12f
            Brush.verticalGradient(
                colors = listOf(
                    if (isDark) Color.White.copy(alpha = 0.26f) else Color.White.copy(alpha = 0.96f),
                    accentColor.copy(alpha = tintAlpha)
                )
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (enabled) 0.56f else 0.22f),
                    Color.White.copy(alpha = if (enabled) 0.14f else 0.06f),
                    Color.Black.copy(alpha = if (enabled) 0.16f else 0.04f)
                )
            )
        }
    }

    val shadowElevation = when {
        !enabled -> 0.dp
        isOutlined -> if (isDark) 4.dp else 3.dp
        isPressed -> 3.dp
        else -> if (isDark) 7.dp else 6.dp
    }
    val spotShadowColor = when {
        !enabled -> Color.Transparent
        isOutlined -> if (isDark) Color.Black.copy(alpha = 0.55f) else Color(0xFF0F172A).copy(alpha = 0.10f)
        else -> accentColor.copy(alpha = if (isDark) 0.38f else 0.32f)
    }

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .shadow(
                elevation = shadowElevation,
                shape = shape,
                ambientColor = if (isDark) Color.Black.copy(alpha = 0.50f) else Color(0xFF0F172A).copy(alpha = 0.08f),
                spotColor = spotShadowColor
            )
            .clip(shape)
            .background(bodyBrush)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(
                    color = if (isOutlined) accentColor else Color.White
                ),
                role = Role.Button,
                onClick = onClick
            )
            .drawWithContent {
                val rPx = if (shape == CircleShape) {
                    size.minDimension * 0.5f
                } else {
                    cornerRadius.toPx().coerceAtMost(size.minDimension * 0.5f)
                }
                drawContent()

                // Top specular dome sheen
                if (enabled) {
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.00f to Color.White.copy(alpha = if (isOutlined) 0.22f else 0.24f),
                                0.42f to Color.White.copy(alpha = 0.04f),
                                0.55f to Color.Transparent,
                                1.00f to Color.Transparent
                            )
                        ),
                        cornerRadius = CornerRadius(rPx, rPx)
                    )
                }

                // Convex Fresnel bevel rim
                val strokePx = 1.dp.toPx()
                val halfStroke = strokePx * 0.5f
                drawRoundRect(
                    brush = borderBrush,
                    topLeft = Offset(halfStroke, halfStroke),
                    size = Size(
                        (size.width - strokePx).coerceAtLeast(0f),
                        (size.height - strokePx).coerceAtLeast(0f)
                    ),
                    cornerRadius = CornerRadius((rPx - halfStroke).coerceAtLeast(0f), (rPx - halfStroke).coerceAtLeast(0f)),
                    style = Stroke(width = strokePx)
                )
            }
            .padding(contentPadding),
        contentAlignment = Alignment.Center
    ) {
        CompositionLocalProvider(LocalContentColor provides resolvedContentColor) {
            ProvideTextStyle(
                value = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    color = resolvedContentColor
                )
            ) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    content = content
                )
            }
        }
    }
}

/**
 * Authentic Apple iOS 26 Liquid Glass Toggle Switch.
 * Uses Official Apple System Green (#34C759 light / #30D158 dark), spring-animated
 * thumb travel, tactile press-squish expansion (28.dp -> 34.dp), and translucent
 * liquid-glass rim sheen while pressed.
 */
@Composable
fun AppleLiquidGlassSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    isDark: Boolean = TradePulseTheme.colors.isDark,
    enabled: Boolean = true
) {
    val haptics = rememberTactileHaptics()
    val prefersReducedMotion = rememberPrefersReducedMotion()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val trackWidth = 52.dp
    val trackHeight = 32.dp
    val thumbPadding = 2.dp
    val thumbHeight = 28.dp

    val thumbWidth by animateDpAsState(
        targetValue = if (isPressed && enabled && !prefersReducedMotion) 34.dp else 28.dp,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium),
        label = "appleSwitchThumbWidth"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) (trackWidth - thumbWidth - thumbPadding) else thumbPadding,
        animationSpec = if (prefersReducedMotion) tween(0) else spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow),
        label = "appleSwitchThumbOffset"
    )
    val trackColor by animateColorAsState(
        targetValue = when {
            checked && enabled -> if (isDark) AppleGreenDarkMode else AppleGreen
            checked && !enabled -> (if (isDark) AppleGreenDarkMode else AppleGreen).copy(alpha = 0.45f)
            isDark -> Color(0xFF39393D).copy(alpha = if (enabled) 1f else 0.5f)
            else -> Color(0xFFE5E5EA).copy(alpha = if (enabled) 1f else 0.6f)
        },
        animationSpec = tween(200),
        label = "appleSwitchTrackColor"
    )
    val thumbColor by animateColorAsState(
        targetValue = if (isPressed && enabled) Color(0xEBFFFFFF) else Color.White.copy(alpha = if (enabled) 1f else 0.85f),
        animationSpec = tween(140),
        label = "appleSwitchThumbColor"
    )
    val thumbScale by animateFloatAsState(
        targetValue = if (isPressed && enabled && !prefersReducedMotion) 1.03f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
        label = "appleSwitchScale"
    )

    // 48.dp minimum touch target wrapper per Android Accessibility + Apple HIG
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 52.dp, minHeight = 48.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Switch,
                onClick = {
                    haptics.selectionTick()
                    onCheckedChange(!checked)
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = trackWidth, height = trackHeight)
                .clip(CircleShape)
                .background(trackColor)
                .drawWithContent {
                    drawContent()
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (checked) 0.22f else 0.10f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.08f)
                            )
                        ),
                        cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                        style = Stroke(width = 0.9.dp.toPx())
                    )
                }
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = thumbOffset)
                    .scale(thumbScale)
                    .size(width = thumbWidth, height = thumbHeight)
                    .shadow(
                        elevation = if (isPressed) 5.dp else 3.dp,
                        shape = CircleShape,
                        ambientColor = Color(0x38000000),
                        spotColor = Color(0x45000000)
                    )
                    .clip(CircleShape)
                    .background(thumbColor)
                    .drawWithContent {
                        drawContent()
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.White,
                                    Color.White.copy(alpha = 0.35f),
                                    Color(0x18000000)
                                )
                            ),
                            cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                            style = Stroke(width = 0.9.dp.toPx())
                        )
                    }
            )
        }
    }
}

/**
 * WWDC25 Scroll-Edge Scrim: softens scrolling list items as they pass behind floating chrome.
 */
@Composable
fun ScrollEdgeAtmosphereFade(
    isTop: Boolean,
    modifier: Modifier = Modifier,
    height: Dp = 32.dp
) {
    val tpColors = TradePulseTheme.colors
    val glassMode = TradePulseTheme.liquidGlassMode
    val peakAlpha = when {
        isTop -> when (glassMode) {
            LiquidGlassMode.CLEAR -> 0.72f
            LiquidGlassMode.REGULAR -> 0.84f
            LiquidGlassMode.TINTED -> 0.94f
        }
        else -> when (glassMode) {
            LiquidGlassMode.CLEAR -> 0.12f
            LiquidGlassMode.REGULAR -> 0.22f
            LiquidGlassMode.TINTED -> 0.48f
        }
    }

    // 4-stop cubic ease-out Apple ScrollEdgeEffect scrim — eliminates hard gradient seams
    val brush = remember(tpColors.canvasBg, isTop, peakAlpha) {
        if (isTop) {
            Brush.verticalGradient(
                colorStops = arrayOf(
                    0.00f to tpColors.canvasBg.copy(alpha = peakAlpha),
                    0.35f to tpColors.canvasBg.copy(alpha = peakAlpha * 0.68f),
                    0.72f to tpColors.canvasBg.copy(alpha = peakAlpha * 0.24f),
                    1.00f to Color.Transparent
                )
            )
        } else {
            Brush.verticalGradient(
                colorStops = arrayOf(
                    0.00f to Color.Transparent,
                    0.28f to tpColors.canvasBg.copy(alpha = peakAlpha * 0.22f),
                    0.65f to tpColors.canvasBg.copy(alpha = peakAlpha * 0.66f),
                    1.00f to tpColors.canvasBg.copy(alpha = peakAlpha)
                )
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(brush)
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
                        green = (baseColor.green + 0.022f).coerceAtMost(1f),
                        blue = (baseColor.blue + 0.022f).coerceAtMost(1f),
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
