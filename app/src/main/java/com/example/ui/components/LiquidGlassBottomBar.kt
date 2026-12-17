package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.MainTab
import com.example.ui.theme.LiquidGlassLensSpec
import com.example.ui.theme.LiquidGlassMode
import com.example.ui.theme.TradePulseTheme
import com.example.ui.theme.rememberPrefersReducedMotion
import com.example.util.AppLanguage
import com.example.util.TactileHaptics
import com.example.util.rememberTactileHaptics
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

// WCAG AA+ Neutral Transparent & Translucent Gray Liquid Glass tokens for Bottom Dock & Side Rail Capsules
private object NeutralLiquidGlassPalette {
    fun dockFillTop(isDark: Boolean, mode: LiquidGlassMode): Color = when (mode) {
        LiquidGlassMode.CLEAR -> if (isDark) Color(0x3D2C2C2E) else Color(0x38FFFFFF)
        LiquidGlassMode.REGULAR -> if (isDark) Color(0x8A242426) else Color(0x94FFFFFF)
        LiquidGlassMode.TINTED -> if (isDark) Color(0xBA222224) else Color(0xC7FFFFFF)
    }

    fun dockFillBottom(isDark: Boolean, mode: LiquidGlassMode): Color = when (mode) {
        LiquidGlassMode.CLEAR -> if (isDark) Color(0x261C1C1E) else Color(0x24F2F2F7)
        LiquidGlassMode.REGULAR -> if (isDark) Color(0x7818181A) else Color(0x7AF2F2F7)
        LiquidGlassMode.TINTED -> if (isDark) Color(0xAD161618) else Color(0xB3E5E5EA)
    }

    fun dockHairline(isDark: Boolean, mode: LiquidGlassMode): Color = when (mode) {
        LiquidGlassMode.CLEAR -> if (isDark) Color(0x45FFFFFF) else Color(0xC7FFFFFF)
        LiquidGlassMode.REGULAR -> if (isDark) Color(0x38FFFFFF) else Color(0xDBFFFFFF)
        LiquidGlassMode.TINTED -> if (isDark) Color(0x47FFFFFF) else Color(0xF0FFFFFF)
    }

    fun dockOuterEdgeContrast(isDark: Boolean): Color =
        if (isDark) Color(0x18FFFFFF) else Color(0x1A3C3C43)

    val RestingPillowTopLight = Color(0x6BFFFFFF)
    val RestingPillowMidLight = Color(0x36E5E5EA)
    val RestingPillowBottomLight = Color(0x47D1D1D6)

    val RestingPillowTopDark = Color(0x38FFFFFF)
    val RestingPillowMidDark = Color(0x248E8E93)
    val RestingPillowBottomDark = Color(0x2E636366)

    val ActiveInkLight = Color(0xFF007AFF)
    val ActiveInkDark = Color(0xFF60A5FA)

    val InactiveInkLight = Color(0xFF3A3A3C)
    val InactiveInkDark = Color(0xFFA1A1AA)
}

private fun neutralFrostedLensSpec(isDark: Boolean): LiquidGlassLensSpec {
    return if (isDark) {
        LiquidGlassLensSpec(
            fillTop = NeutralLiquidGlassPalette.RestingPillowTopDark,
            fillMid = NeutralLiquidGlassPalette.RestingPillowMidDark,
            fillBottom = NeutralLiquidGlassPalette.RestingPillowBottomDark,
            specularDome = Color(0xEBFFFFFF),
            causticGlow = Color(0x47AEAEB2),
            rimTop = Color(0xC7FFFFFF),
            rimBottom = Color(0x478E8E93),
            outerContour = Color(0x40FFFFFF),
            dispersionCool = Color(0x52FFFFFF),
            dispersionWarm = Color(0x388E8E93),
            shadowTint = Color(0x80000000),
            activeInk = NeutralLiquidGlassPalette.ActiveInkDark
        )
    } else {
        LiquidGlassLensSpec(
            fillTop = NeutralLiquidGlassPalette.RestingPillowTopLight,
            fillMid = NeutralLiquidGlassPalette.RestingPillowMidLight,
            fillBottom = NeutralLiquidGlassPalette.RestingPillowBottomLight,
            specularDome = Color(0xFCFFFFFF),
            causticGlow = Color(0x5CE5E5EA),
            rimTop = Color(0xFCFFFFFF),
            rimBottom = Color(0x4D8E8E93),
            outerContour = Color(0x293C3C43),
            dispersionCool = Color(0x5CFFFFFF),
            dispersionWarm = Color(0x388E8E93),
            shadowTint = Color(0x24000000),
            activeInk = NeutralLiquidGlassPalette.ActiveInkLight
        )
    }
}

/**
 * Draws an outer-only diffused ambient shadow around translucent glass pills by excluding the
 * interior capsule with [ClipOp.Difference]. Prevents Android's default `Modifier.shadow(...)`
 * from muddying the translucent glass interior with a dark fill underneath.
 */
internal fun Modifier.outerGlassShadow(
    cornerRadiusDp: Dp? = null,
    elevation: Dp = 14.dp,
    isDark: Boolean = false,
    enabled: Boolean = true
): Modifier {
    if (!enabled || elevation <= 0.dp) return this
    return this.drawBehind {
        val maxR = size.minDimension * 0.5f
        val r = cornerRadiusDp?.toPx()?.coerceIn(0f, maxR) ?: maxR
        val innerPath = Path().apply {
            addRoundRect(
                RoundRect(
                    left = 0f,
                    top = 0f,
                    right = size.width,
                    bottom = size.height,
                    cornerRadius = CornerRadius(r, r)
                )
            )
        }
        val elevPx = elevation.toPx()
        val baseAlpha = if (isDark) 0.42f else 0.13f
        val yBias = elevPx * 0.18f
        clipPath(innerPath, clipOp = ClipOp.Difference) {
            val steps = 4
            for (step in steps downTo 1) {
                val frac = step.toFloat() / steps.toFloat()
                val spread = elevPx * 0.85f * frac
                val alpha = baseAlpha * (1.15f - frac) * 0.55f
                val outerR = r + spread
                drawRoundRect(
                    color = Color.Black.copy(alpha = alpha.coerceIn(0f, 0.45f)),
                    topLeft = Offset(-spread * 0.65f, yBias - spread * 0.45f),
                    size = Size(size.width + spread * 1.30f, size.height + spread * 1.25f),
                    cornerRadius = CornerRadius(outerR, outerR)
                )
            }
        }
    }
}

/**
 * WWDC25 Session 356 Floating Liquid Glass Capsule Navigation Dock (Optical Droplet Style):
 * - Genuinely translucent neutral frosted dock (`CLEAR` ~18-23%, `REGULAR` ~32-43%, `TINTED` ~65-72%)
 *   with outer-only shadow halo so content behind shines cleanly without muddy gray fill bleed.
 * - Luminous neutral resting glass lens (`#007AFF` Light / `#60A5FA` Dark active ink) that blooms
 *   immediately on touch-down and lifts into a crystal-clear optical droplet (`zIndex(2f)`,
 *   `scaleX = 1.08f`, `scaleY = 1.38f`) above the icons while sliding.
 * - Dual synchronized Android 13+ AGSL RuntimeShader passes warp both the icons/labels AND the
 *   dock's specular rim underneath the lifted glass droplet.
 */
@Composable
fun FloatingLiquidGlassNavBar(
    selectedTab: MainTab,
    language: AppLanguage,
    onSelectTab: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
    isCompactLandscape: Boolean = false
) {
    val tabs = MainTab.entries
    val tabCount = tabs.size
    val isId = language == AppLanguage.ID
    val haptics: TactileHaptics = rememberTactileHaptics()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val tpColors = TradePulseTheme.colors
    val isDark = tpColors.isDark
    val prefersReducedMotion = rememberPrefersReducedMotion()

    val currentSelectedIndex = tabs.indexOf(selectedTab).coerceAtLeast(0)
    val latestOnSelectTab by rememberUpdatedState(onSelectTab)
    val latestSelectedIndex by rememberUpdatedState(currentSelectedIndex)

    val pillPosition = remember { Animatable(currentSelectedIndex.toFloat()) }
    var isTouching by remember { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }
    var dragPreviewIndex by remember { mutableIntStateOf(currentSelectedIndex) }
    var dragTilt by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(currentSelectedIndex, prefersReducedMotion) {
        if (!isDragging) {
            dragPreviewIndex = currentSelectedIndex
            if (prefersReducedMotion) {
                pillPosition.snapTo(currentSelectedIndex.toFloat())
            } else {
                pillPosition.animateTo(
                    targetValue = currentSelectedIndex.toFloat(),
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 240f)
                )
            }
        }
    }

    val uiSpec = TradePulseTheme.adaptive.uiSpec
    val dockHeight = when {
        isCompactLandscape -> 54.dp
        uiSpec.isTabletLayout -> uiSpec.bottomDockHeightDp.coerceIn(56f, 60f).dp
        else -> uiSpec.bottomDockHeightDp.coerceIn(58f, 64f).dp
    }
    val dockShape = CircleShape
    val lensPadding = if (isCompactLandscape) 4.dp else 4.5.dp
    val lensShape = CircleShape

    val glassMode = TradePulseTheme.liquidGlassMode
    val refractionEnabled = TradePulseTheme.liquidGlassRefraction
    val reduceTransparency = TradePulseTheme.reduceTransparency
    val lensSpec = remember(isDark, glassMode) {
        neutralFrostedLensSpec(isDark = isDark).let { base ->
            when (glassMode) {
                LiquidGlassMode.CLEAR -> base.copy(
                    fillTop = base.fillTop.copy(alpha = (base.fillTop.alpha * 0.75f).coerceAtLeast(0.18f)),
                    fillMid = base.fillMid.copy(alpha = (base.fillMid.alpha * 0.68f).coerceAtLeast(0.12f)),
                    fillBottom = base.fillBottom.copy(alpha = (base.fillBottom.alpha * 0.75f).coerceAtLeast(0.15f))
                )
                LiquidGlassMode.REGULAR -> base
                LiquidGlassMode.TINTED -> base.copy(
                    fillTop = if (isDark) Color(0x4DFFFFFF) else Color(0xA6FFFFFF),
                    fillMid = if (isDark) Color(0x2E636366) else Color(0x66E5E5EA),
                    fillBottom = if (isDark) Color(0x3D48484A) else Color(0x78D1D1D6)
                )
            }
        }
    }

    val dockFillTop by animateColorAsState(
        targetValue = NeutralLiquidGlassPalette.dockFillTop(isDark, glassMode),
        animationSpec = tween(220),
        label = "navDockFillTop"
    )
    val dockFillBottom by animateColorAsState(
        targetValue = NeutralLiquidGlassPalette.dockFillBottom(isDark, glassMode),
        animationSpec = tween(220),
        label = "navDockFillBottom"
    )
    val dockHairline by animateColorAsState(
        targetValue = NeutralLiquidGlassPalette.dockHairline(isDark, glassMode),
        animationSpec = tween(220),
        label = "navDockHairline"
    )
    val dockShadowElev by animateDpAsState(
        targetValue = if (isDark) 16.dp else 13.dp,
        animationSpec = tween(220),
        label = "navDockShadow"
    )
    val activeInk by animateColorAsState(
        targetValue = if (isDark) NeutralLiquidGlassPalette.ActiveInkDark else NeutralLiquidGlassPalette.ActiveInkLight,
        animationSpec = tween(180),
        label = "navActiveInk"
    )

    val dropletSpring = spring<Float>(dampingRatio = 0.65f, stiffness = 340f)
    val dragProgress by animateFloatAsState(
        targetValue = when {
            isDragging -> 1f
            isTouching -> 0.28f
            else -> 0f
        },
        animationSpec = dropletSpring,
        label = "navDropletDragProgress"
    )
    val tiltStretch by animateFloatAsState(
        targetValue = if (isDragging && !prefersReducedMotion) (abs(dragTilt) * 0.045f).coerceAtMost(0.045f) else 0f,
        animationSpec = spring(dampingRatio = 0.70f, stiffness = 380f),
        label = "navDropletTiltStretch"
    )
    val dropletScaleX by animateFloatAsState(
        targetValue = when {
            prefersReducedMotion -> 1f
            isDragging -> 1.08f + tiltStretch
            isTouching -> 1.025f
            else -> 1f
        },
        animationSpec = dropletSpring,
        label = "navDropletScaleX"
    )
    val dropletScaleY by animateFloatAsState(
        targetValue = when {
            prefersReducedMotion -> 1f
            isDragging -> 1.38f
            isTouching -> 1.12f
            else -> 1f
        },
        animationSpec = dropletSpring,
        label = "navDropletScaleY"
    )

    val dockBackground = if (reduceTransparency) {
        val solidBg = if (isDark) Color(0xFF1C1C1E) else Color(0xFFFFFFFF)
        Brush.verticalGradient(listOf(solidBg, solidBg))
    } else {
        Brush.verticalGradient(listOf(dockFillTop, dockFillBottom))
    }

    // Outer BoxWithConstraints explicitly disables clipping so the lifted optical droplet can expand
    // smoothly above & below dock bounds while backdrop + foreground share exact synchronized coordinates.
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(dockHeight)
            .graphicsLayer { clip = false }
            .testTag("floating_bottom_liquid_nav")
    ) {
        val padX = lensPadding + 1.dp
        val padY = lensPadding
        val innerWidth = (maxWidth - padX * 2).coerceAtLeast(1.dp)
        val innerHeight = (maxHeight - padY * 2).coerceAtLeast(1.dp)
        val slotWidthDp = innerWidth / tabCount
        val slotWidthPx = with(density) { slotWidthDp.toPx() }
        val slotHeightPx = with(density) { innerHeight.toPx() }
        val padXPx = with(density) { padX.toPx() }
        val padYPx = with(density) { padY.toPx() }

        val activeIdx = if (isDragging) dragPreviewIndex else currentSelectedIndex
        val safePillPos = pillPosition.value.takeIf { it.isFinite() }
            ?.coerceIn(0f, (tabCount - 1).coerceAtLeast(0).toFloat())
            ?: currentSelectedIndex.toFloat()

        val rowLensCenterPx = Offset(
            x = (safePillPos + 0.5f) * slotWidthPx,
            y = slotHeightPx * 0.5f
        )
        val dockLensCenterPx = Offset(
            x = rowLensCenterPx.x + padXPx,
            y = rowLensCenterPx.y + padYPx
        )
        val lensSizePx = Size(
            width = slotWidthPx * dropletScaleX,
            height = slotHeightPx * dropletScaleY
        )
        val lensOnTop = isDragging || dragProgress > 0.24f

        // Isolated backdrop capsule clipped to CircleShape (with outer-only shadow halo so interior stays crystal clear)
        Box(
            modifier = Modifier
                .matchParentSize()
                .outerGlassShadow(
                    cornerRadiusDp = null,
                    elevation = dockShadowElev,
                    isDark = isDark,
                    enabled = !reduceTransparency
                )
                .then(
                    if (reduceTransparency) {
                        Modifier.shadow(
                            elevation = dockShadowElev,
                            shape = dockShape,
                            ambientColor = if (isDark) Color(0xB3000000) else Color(0x1F000000),
                            spotColor = if (isDark) Color(0xCC000000) else Color(0x29000000)
                        )
                    } else {
                        Modifier
                    }
                )
                .liquidGlassOpticalRefraction(
                    glassMode = glassMode,
                    refractionEnabled = refractionEnabled && dragProgress <= 0.005f,
                    isDark = isDark,
                    cornerRadiusPx = 999f,
                    isDragging = false,
                    reduceTransparency = reduceTransparency
                )
                .liquidGlassDockDropletRefraction(
                    lensCenterPx = dockLensCenterPx,
                    lensSizePx = lensSizePx,
                    dragProgress = dragProgress,
                    refractionEnabled = refractionEnabled,
                    isDark = isDark,
                    reduceTransparency = reduceTransparency
                )
                .clip(dockShape)
                .background(dockBackground)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = size.minDimension * 0.5f

                if (!reduceTransparency) {
                    // Crisp upper optical specular frost band + subtle lower inner bounce
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.00f to Color.White.copy(alpha = if (isDark) 0.14f else 0.46f),
                                0.26f to Color.White.copy(alpha = if (isDark) 0.04f else 0.10f),
                                0.55f to Color.Transparent,
                                1.00f to Color.White.copy(alpha = if (isDark) 0.05f else 0.18f)
                            )
                        ),
                        cornerRadius = CornerRadius(r, r)
                    )
                }

                // Precision double-contour glass rim: subtle dark/cool outer edge + bright inner specular hairline
                val outerPx = 0.7.dp.toPx()
                val outerHalf = outerPx * 0.5f
                drawRoundRect(
                    color = NeutralLiquidGlassPalette.dockOuterEdgeContrast(isDark),
                    topLeft = Offset(outerHalf, outerHalf),
                    size = Size(
                        (size.width - outerPx).coerceAtLeast(0f),
                        (size.height - outerPx).coerceAtLeast(0f)
                    ),
                    cornerRadius = CornerRadius((r - outerHalf).coerceAtLeast(0f), (r - outerHalf).coerceAtLeast(0f)),
                    style = Stroke(width = outerPx)
                )

                val borderPx = 1.0.dp.toPx()
                val insetPx = outerPx + borderPx * 0.5f
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.00f to dockHairline,
                            0.45f to dockHairline.copy(alpha = dockHairline.alpha * 0.42f),
                            1.00f to dockHairline.copy(alpha = dockHairline.alpha * 0.72f)
                        )
                    ),
                    topLeft = Offset(insetPx, insetPx),
                    size = Size(
                        (size.width - insetPx * 2f).coerceAtLeast(0f),
                        (size.height - insetPx * 2f).coerceAtLeast(0f)
                    ),
                    cornerRadius = CornerRadius((r - insetPx).coerceAtLeast(0f), (r - insetPx).coerceAtLeast(0f)),
                    style = Stroke(width = borderPx)
                )
            }
        }

        // Inner unclipped gesture & tab container
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = padX, vertical = padY)
                .graphicsLayer { clip = false }
                .pointerInput(tabCount, innerWidth) {
                    if (tabCount <= 1) return@pointerInput
                    val touchSlop = viewConfiguration.touchSlop
                    val cancelMarginPx = 22.dp.toPx()

                    awaitEachGesture {
                        val currentSlotWidthPx = size.width.toFloat() / tabCount.toFloat()
                        if (!currentSlotWidthPx.isFinite() || currentSlotWidthPx <= 1f) return@awaitEachGesture

                        val down = awaitFirstDown(requireUnconsumed = false)
                        val startX = down.position.x
                        val startY = down.position.y
                        val downTimeMs = down.uptimeMillis
                        val downSlotIdx = (startX / currentSlotWidthPx)
                            .takeIf { it.isFinite() }
                            ?.toInt()
                            ?.coerceIn(0, tabCount - 1)
                            ?: latestSelectedIndex
                        var dragged = false
                        var cancelled = false
                        var movedBeyondTap = false
                        var lastNotifiedIdx = latestSelectedIndex
                        var lastStepChangeMs = downTimeMs
                        var lastMoveX = startX

                        isTouching = true
                        dragTilt = 0f

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break

                            if (!change.pressed) {
                                val insideDockBounds =
                                    change.position.y >= -cancelMarginPx &&
                                        change.position.y <= size.height + cancelMarginPx &&
                                        change.position.x >= -cancelMarginPx &&
                                        change.position.x <= size.width + cancelMarginPx

                                val releaseIdx = when {
                                    cancelled || !insideDockBounds -> latestSelectedIndex
                                    dragged -> lastNotifiedIdx
                                    !movedBeyondTap -> {
                                        val upSlotIdx = (change.position.x / currentSlotWidthPx)
                                            .takeIf { it.isFinite() }
                                            ?.toInt()
                                            ?.coerceIn(0, tabCount - 1)
                                            ?: latestSelectedIndex
                                        if (upSlotIdx == downSlotIdx) upSlotIdx else latestSelectedIndex
                                    }
                                    else -> latestSelectedIndex
                                }

                                val shouldCommit = !cancelled && insideDockBounds && (
                                    (dragged && releaseIdx != latestSelectedIndex) ||
                                        (!dragged && !movedBeyondTap && releaseIdx == downSlotIdx)
                                    )

                                isTouching = false
                                isDragging = false
                                dragTilt = 0f
                                dragPreviewIndex = releaseIdx
                                if (shouldCommit) {
                                    haptics.tap()
                                    latestOnSelectTab(tabs[releaseIdx])
                                }
                                scope.launch {
                                    val safeTarget = releaseIdx.toFloat().coerceIn(0f, (tabCount - 1).toFloat())
                                    if (prefersReducedMotion) {
                                        pillPosition.snapTo(safeTarget)
                                    } else {
                                        pillPosition.animateTo(
                                            targetValue = safeTarget,
                                            animationSpec = spring(dampingRatio = 0.76f, stiffness = 270f)
                                        )
                                    }
                                }
                                break
                            }

                            val dx = change.position.x - startX
                            val dy = change.position.y - startY

                            if (abs(dx) > touchSlop * 1.05f || abs(dy) > touchSlop * 1.05f) {
                                movedBeyondTap = true
                            }

                            if (!dragged && !cancelled && abs(dy) > touchSlop * 1.15f && abs(dy) > abs(dx) * 1.15f) {
                                cancelled = true
                                isTouching = false
                                dragTilt = 0f
                            }

                            if (!dragged && !cancelled &&
                                abs(dx) > touchSlop * 1.15f &&
                                abs(dx) > abs(dy) * 1.25f
                            ) {
                                dragged = true
                                isDragging = true
                                lastNotifiedIdx = latestSelectedIndex
                                haptics.bounceImpact()
                            }

                            if (dragged) {
                                change.consume()
                                val deltaStepX = change.position.x - lastMoveX
                                lastMoveX = change.position.x
                                dragTilt = (deltaStepX / (currentSlotWidthPx * 0.25f)).coerceIn(-1f, 1f)

                                val rawSlot = ((change.position.x / currentSlotWidthPx) - 0.5f)
                                    .takeIf { it.isFinite() }
                                    ?.coerceIn(0f, (tabCount - 1).toFloat())
                                    ?: lastNotifiedIdx.toFloat()
                                val currentVisual = pillPosition.value.takeIf { it.isFinite() }
                                    ?: lastNotifiedIdx.toFloat()
                                val dampedSlot = (currentVisual + (rawSlot - currentVisual) * 0.42f)
                                    .coerceIn(0f, (tabCount - 1).toFloat())
                                scope.launch { pillPosition.snapTo(dampedSlot) }

                                val deltaFromActive = rawSlot - lastNotifiedIdx.toFloat()
                                val canStep = (change.uptimeMillis - lastStepChangeMs) >= 45L
                                val hoveredIdx = if (canStep) {
                                    when {
                                        deltaFromActive > 0.48f -> (lastNotifiedIdx + 1).coerceIn(0, tabCount - 1)
                                        deltaFromActive < -0.48f -> (lastNotifiedIdx - 1).coerceIn(0, tabCount - 1)
                                        else -> lastNotifiedIdx
                                    }
                                } else {
                                    lastNotifiedIdx
                                }
                                if (hoveredIdx != lastNotifiedIdx) {
                                    lastNotifiedIdx = hoveredIdx
                                    lastStepChangeMs = change.uptimeMillis
                                    dragPreviewIndex = hoveredIdx
                                    haptics.selectionTick()
                                }
                            }
                        }
                    }
                }
        ) {
            // Resting: luminous neutral glass cushion beneath icons (`zIndex(0f)`).
            // Touch/Slide: crystal-clear optical droplet lifted ABOVE icons (`zIndex(2f)`),
            // expanding vertically past dock bounds (`scaleX = 1.08f`, `scaleY = 1.38f`).
            LiquidGlassSlidingLens(
                lensSpec = lensSpec,
                glassMode = glassMode,
                isDragging = isDragging,
                isTouching = isTouching,
                dragTilt = dragTilt,
                refractionEnabled = refractionEnabled,
                shape = lensShape,
                reduceTransparency = reduceTransparency,
                neutralRestingPill = true,
                modifier = Modifier
                    .zIndex(if (lensOnTop) 2f else 0f)
                    .offset {
                        IntOffset(
                            x = (safePillPos * slotWidthPx).roundToInt(),
                            y = 0
                        )
                    }
                    .width(slotWidthDp)
                    .fillMaxHeight()
            )

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(1f)
                    .liquidGlassDropletLensRefraction(
                        lensCenterPx = rowLensCenterPx,
                        lensSizePx = lensSizePx,
                        dragProgress = dragProgress,
                        refractionEnabled = refractionEnabled,
                        isDark = isDark,
                        reduceTransparency = reduceTransparency
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val navTextScale = TradePulseTheme.uiSelfHeal.effectiveTextScale("nav_chrome")
                tabs.forEachIndexed { idx, tab ->
                    val opticalState = liquidGlassTabOpticalState(
                        tabIndex = idx,
                        activeIndex = activeIdx,
                        pillPosition = pillPosition.value,
                        isDragging = isDragging,
                        glassMode = glassMode,
                        activeInk = activeInk,
                        isDark = isDark,
                        prefersReducedMotion = prefersReducedMotion
                    )
                    val tabInk = opticalState.inkColor
                    val iconScale by animateFloatAsState(
                        targetValue = opticalState.scale,
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = 320f),
                        label = "tab_icon_scale_$idx"
                    )
                    if (isCompactLandscape) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .uiSelfHealProbe(
                                    screenId = "nav_chrome",
                                    nodeId = "nav_tab_${tab.name}",
                                    groupId = "bottom_nav_tabs",
                                    rowBaselineGroup = "bottom_nav_row",
                                    role = com.example.domain.UiScreenRole.CHROME_NAVIGATION,
                                    isInteractive = true
                                )
                                .testTag(tab.tag),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = if (isId) tab.labelId else tab.labelEn,
                                tint = tabInk,
                                modifier = Modifier
                                    .size(20.dp)
                                    .graphicsLayer {
                                        scaleX = iconScale
                                        scaleY = iconScale
                                    }
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isId) tab.labelId else tab.labelEn,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = (12f * navTextScale).sp,
                                    fontWeight = opticalState.fontWeight,
                                    color = tabInk
                                ),
                                maxLines = 1,
                                modifier = Modifier.graphicsLayer {
                                    val txtScale = 1f + (iconScale - 1f) * 0.45f
                                    scaleX = txtScale
                                    scaleY = txtScale
                                },
                                onTextLayout = {
                                    reportSelfHealTextLayout(
                                        screenId = "nav_chrome",
                                        nodeId = "nav_label_${tab.name}",
                                        role = com.example.domain.UiScreenRole.CHROME_NAVIGATION,
                                        maxLines = 1,
                                        result = it
                                    )
                                }
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .uiSelfHealProbe(
                                    screenId = "nav_chrome",
                                    nodeId = "nav_tab_${tab.name}",
                                    groupId = "bottom_nav_tabs",
                                    rowBaselineGroup = "bottom_nav_row",
                                    role = com.example.domain.UiScreenRole.CHROME_NAVIGATION,
                                    isInteractive = true
                                )
                                .testTag(tab.tag),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = if (isId) tab.labelId else tab.labelEn,
                                tint = tabInk,
                                modifier = Modifier
                                    .size(22.dp)
                                    .graphicsLayer {
                                        scaleX = iconScale
                                        scaleY = iconScale
                                    }
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = if (isId) tab.labelId else tab.labelEn,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = (11f * navTextScale).sp,
                                    fontWeight = opticalState.fontWeight,
                                    color = tabInk
                                ),
                                maxLines = 1,
                                modifier = Modifier.graphicsLayer {
                                    val txtScale = 1f + (iconScale - 1f) * 0.45f
                                    scaleX = txtScale
                                    scaleY = txtScale
                                },
                                onTextLayout = {
                                    reportSelfHealTextLayout(
                                        screenId = "nav_chrome",
                                        nodeId = "nav_label_${tab.name}",
                                        role = com.example.domain.UiScreenRole.CHROME_NAVIGATION,
                                        maxLines = 1,
                                        result = it
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Adaptive Vertical Liquid Glass Sidebar Rail for Expanded / Tablet screens:
 * Separated neutral translucent frosted capsules (`RoundedCornerShape(24.dp)`, `12.dp` spacing),
 * outer-only shadow halo so translucent interiors stay luminous, luminous resting crystal cushion
 * with `cornerRadiusDp = 20.dp`, and WCAG AA+ TradePulse Blue active ink (`#007AFF` / `#60A5FA`).
 */
@Composable
fun FloatingLiquidGlassSideRail(
    selectedTab: MainTab,
    language: AppLanguage,
    onSelectTab: (MainTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val tabs = MainTab.entries
    val isId = language == AppLanguage.ID
    val haptics: TactileHaptics = rememberTactileHaptics()
    val tpColors = TradePulseTheme.colors
    val uiSpec = TradePulseTheme.adaptive.uiSpec
    val isDark = tpColors.isDark
    val prefersReducedMotion = rememberPrefersReducedMotion()
    val railGlassMode = TradePulseTheme.liquidGlassMode
    val railRefractionEnabled = TradePulseTheme.liquidGlassRefraction
    val railReduceTransparency = TradePulseTheme.reduceTransparency
    val railLensSpec = remember(isDark, railGlassMode) {
        neutralFrostedLensSpec(isDark = isDark).let { base ->
            when (railGlassMode) {
                LiquidGlassMode.CLEAR -> base.copy(
                    fillTop = base.fillTop.copy(alpha = (base.fillTop.alpha * 0.75f).coerceAtLeast(0.18f)),
                    fillMid = base.fillMid.copy(alpha = (base.fillMid.alpha * 0.68f).coerceAtLeast(0.12f)),
                    fillBottom = base.fillBottom.copy(alpha = (base.fillBottom.alpha * 0.75f).coerceAtLeast(0.15f))
                )
                LiquidGlassMode.REGULAR -> base
                LiquidGlassMode.TINTED -> base.copy(
                    fillTop = if (isDark) Color(0x4DFFFFFF) else Color(0xA6FFFFFF),
                    fillMid = if (isDark) Color(0x2E636366) else Color(0x66E5E5EA),
                    fillBottom = if (isDark) Color(0x3D48484A) else Color(0x78D1D1D6)
                )
            }
        }
    }
    val activeInk by animateColorAsState(
        targetValue = if (isDark) NeutralLiquidGlassPalette.ActiveInkDark else NeutralLiquidGlassPalette.ActiveInkLight,
        animationSpec = tween(180),
        label = "railActiveInk"
    )
    val railFillTop by animateColorAsState(
        targetValue = NeutralLiquidGlassPalette.dockFillTop(isDark, railGlassMode),
        animationSpec = tween(220),
        label = "railFillTop"
    )
    val railFillBottom by animateColorAsState(
        targetValue = NeutralLiquidGlassPalette.dockFillBottom(isDark, railGlassMode),
        animationSpec = tween(220),
        label = "railFillBottom"
    )
    val railHairline by animateColorAsState(
        targetValue = NeutralLiquidGlassPalette.dockHairline(isDark, railGlassMode),
        animationSpec = tween(220),
        label = "railHairline"
    )
    val railOuterWidthDp = maxOf(132.dp, uiSpec.sideRailWidthDp.dp)
    val labelFontSizeSp = uiSpec.sideRailLabelFontSp.sp
    val capsuleCorner = 24.dp
    val capsuleShape = RoundedCornerShape(capsuleCorner)
    val density = LocalDensity.current
    val capsuleCornerPx = with(density) { capsuleCorner.toPx() }

    Column(
        modifier = modifier
            .width(railOuterWidthDp)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
    ) {
        tabs.forEachIndexed { idx, tab ->
            val isSelected = tab == selectedTab
            val opticalState = liquidGlassTabOpticalState(
                tabIndex = idx,
                activeIndex = tabs.indexOf(selectedTab).coerceAtLeast(0),
                pillPosition = tabs.indexOf(selectedTab).coerceAtLeast(0).toFloat(),
                isDragging = false,
                glassMode = railGlassMode,
                activeInk = activeInk,
                isDark = isDark,
                prefersReducedMotion = prefersReducedMotion
            )
            val railTabInk = opticalState.inkColor
            val railIconScale by animateFloatAsState(
                targetValue = if (isSelected && !prefersReducedMotion) 1.07f else 1.0f,
                animationSpec = spring(dampingRatio = 0.74f, stiffness = 320f),
                label = "rail_capsule_scale_$idx"
            )
            val interactionSource = remember { MutableInteractionSource() }
            val isPressed by interactionSource.collectIsPressedAsState()
            val pressScale by animateFloatAsState(
                targetValue = if (isPressed && !prefersReducedMotion) 0.97f else 1f,
                animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium),
                label = "rail_press_scale_$idx"
            )
            val capsuleElevation by animateDpAsState(
                targetValue = if (isSelected) 12.dp else 7.dp,
                animationSpec = tween(200),
                label = "rail_elev_$idx"
            )
            val capsuleBg = if (railReduceTransparency) {
                val solid = if (isDark) Color(0xFF1C1C1E) else Color(0xFFFFFFFF)
                Brush.verticalGradient(listOf(solid, solid))
            } else {
                Brush.verticalGradient(listOf(railFillTop, railFillBottom))
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .graphicsLayer {
                        scaleX = pressScale
                        scaleY = pressScale
                    }
                    .outerGlassShadow(
                        cornerRadiusDp = capsuleCorner,
                        elevation = capsuleElevation,
                        isDark = isDark,
                        enabled = !railReduceTransparency
                    )
                    .then(
                        if (railReduceTransparency) {
                            Modifier.shadow(
                                elevation = capsuleElevation,
                                shape = capsuleShape,
                                ambientColor = if (isDark) Color(0xA6000000) else Color(0x1D000000),
                                spotColor = if (isDark) Color(0xBF000000) else Color(0x26000000)
                            )
                        } else {
                            Modifier
                        }
                    )
                    .liquidGlassOpticalRefraction(
                        glassMode = railGlassMode,
                        refractionEnabled = railRefractionEnabled,
                        isDark = isDark,
                        cornerRadiusPx = capsuleCornerPx,
                        isDragging = isPressed,
                        reduceTransparency = railReduceTransparency
                    )
                    .clip(capsuleShape)
                    .background(capsuleBg)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null
                    ) {
                        if (!isSelected) {
                            haptics.selectionTick()
                            onSelectTab(tab)
                        } else {
                            haptics.tap()
                        }
                    }
                    .testTag("${tab.tag}_rail"),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val r = capsuleCorner.toPx().coerceAtMost(size.minDimension * 0.5f)
                    if (!railReduceTransparency) {
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.00f to Color.White.copy(alpha = if (isDark) 0.14f else 0.44f),
                                    0.32f to Color.Transparent,
                                    1.00f to Color.White.copy(alpha = if (isDark) 0.04f else 0.16f)
                                )
                            ),
                            cornerRadius = CornerRadius(r, r)
                        )
                    }
                    val outerPx = 0.7.dp.toPx()
                    val outerHalf = outerPx * 0.5f
                    drawRoundRect(
                        color = NeutralLiquidGlassPalette.dockOuterEdgeContrast(isDark),
                        topLeft = Offset(outerHalf, outerHalf),
                        size = Size(
                            (size.width - outerPx).coerceAtLeast(0f),
                            (size.height - outerPx).coerceAtLeast(0f)
                        ),
                        cornerRadius = CornerRadius((r - outerHalf).coerceAtLeast(0f), (r - outerHalf).coerceAtLeast(0f)),
                        style = Stroke(width = outerPx)
                    )
                    val borderPx = 0.9.dp.toPx()
                    val insetPx = outerPx + borderPx * 0.5f
                    drawRoundRect(
                        color = railHairline,
                        topLeft = Offset(insetPx, insetPx),
                        size = Size(
                            (size.width - insetPx * 2f).coerceAtLeast(0f),
                            (size.height - insetPx * 2f).coerceAtLeast(0f)
                        ),
                        cornerRadius = CornerRadius((r - insetPx).coerceAtLeast(0f), (r - insetPx).coerceAtLeast(0f)),
                        style = Stroke(width = borderPx)
                    )
                }

                if (isSelected) {
                    LiquidGlassSlidingLens(
                        lensSpec = railLensSpec,
                        glassMode = railGlassMode,
                        isDragging = false,
                        isTouching = isPressed,
                        refractionEnabled = railRefractionEnabled,
                        shape = RoundedCornerShape(20.dp),
                        reduceTransparency = railReduceTransparency,
                        cornerRadiusDp = 20.dp,
                        neutralRestingPill = true,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(4.dp)
                    )
                }

                Column(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = if (isId) tab.labelId else tab.labelEn,
                        tint = railTabInk,
                        modifier = Modifier
                            .size(23.dp)
                            .graphicsLayer {
                                scaleX = railIconScale
                                scaleY = railIconScale
                            }
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (isId) tab.labelId else tab.labelEn,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = labelFontSizeSp,
                            letterSpacing = (-0.2).sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = railTabInk
                        ),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.graphicsLayer {
                            val txtScale = 1f + (railIconScale - 1f) * 0.45f
                            scaleX = txtScale
                            scaleY = txtScale
                        }
                    )
                }
            }
        }
    }
}

/**
 * Optical Droplet Sliding Lens:
 * - At rest (`neutralRestingPill == true`, `isDragging == false`): luminous translucent neutral glass
 *   cushion with top specular arc, subtle outer contrast contour, and outer shadow halo (zero muddy
 *   gray interior fill) — keeping TradePulse Blue `#007AFF`/`#60A5FA` active ink sharp & legible.
 * - On touch-down (`isTouching == true`): blooms smoothly (`1.025x` / `1.12x`) and clarifies.
 * - While sliding (`isDragging == true`): lifts above the icons (`scaleX = 1.08f`, `scaleY = 1.38f`),
 *   drops body fill to crystal-clear (`alpha <= 0.10f`) so underlying magnified icons/labels shine
 *   through, and renders a curved meniscus edge (outer refraction shadow line + crisp white specular
 *   dome + bottom caustic bounce + prismatic cyan/magenta dispersion arc).
 */
@Composable
internal fun LiquidGlassSlidingLens(
    lensSpec: LiquidGlassLensSpec,
    glassMode: LiquidGlassMode,
    isDragging: Boolean,
    refractionEnabled: Boolean,
    shape: Shape,
    modifier: Modifier = Modifier,
    isTouching: Boolean = false,
    dragTilt: Float = 0f,
    reduceTransparency: Boolean = TradePulseTheme.reduceTransparency,
    cornerRadiusDp: Dp? = null,
    neutralRestingPill: Boolean = false
) {
    val isDark = TradePulseTheme.colors.isDark
    val prefersReducedMotion = rememberPrefersReducedMotion()
    val density = LocalDensity.current

    val dropletSpring = spring<Float>(dampingRatio = 0.65f, stiffness = 340f)
    val dragBoost by animateFloatAsState(
        targetValue = when {
            isDragging -> 1f
            isTouching -> 0.34f
            else -> 0f
        },
        animationSpec = dropletSpring,
        label = "lensDragBoost"
    )
    val lensElevation by animateDpAsState(
        targetValue = when {
            isDragging -> 16.dp
            isTouching -> 8.dp
            neutralRestingPill -> 3.dp
            else -> 6.dp
        },
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 340f),
        label = "lensElevation"
    )
    val tiltBonus by animateFloatAsState(
        targetValue = if (isDragging && !prefersReducedMotion) (abs(dragTilt) * 0.045f).coerceAtMost(0.045f) else 0f,
        animationSpec = spring(dampingRatio = 0.70f, stiffness = 380f),
        label = "lensTiltBonus"
    )
    val dragScaleX by animateFloatAsState(
        targetValue = when {
            prefersReducedMotion -> 1f
            isDragging -> 1.08f + tiltBonus
            isTouching -> 1.025f
            else -> 1f
        },
        animationSpec = dropletSpring,
        label = "lensDragScaleX"
    )
    val dragScaleY by animateFloatAsState(
        targetValue = when {
            prefersReducedMotion -> 1f
            isDragging -> 1.38f
            isTouching -> 1.12f
            else -> 1f
        },
        animationSpec = dropletSpring,
        label = "lensDragScaleY"
    )

    val restTopColor = if (neutralRestingPill) {
        if (isDark) NeutralLiquidGlassPalette.RestingPillowTopDark else NeutralLiquidGlassPalette.RestingPillowTopLight
    } else {
        lensSpec.fillTop
    }
    val restMidColor = if (neutralRestingPill) {
        if (isDark) NeutralLiquidGlassPalette.RestingPillowMidDark else NeutralLiquidGlassPalette.RestingPillowMidLight
    } else {
        lensSpec.fillMid
    }
    val restBottomColor = if (neutralRestingPill) {
        if (isDark) NeutralLiquidGlassPalette.RestingPillowBottomDark else NeutralLiquidGlassPalette.RestingPillowBottomLight
    } else {
        lensSpec.fillBottom
    }

    // Crystal-clear transparent center with soft translucent neutral gray glass bounce while lifted/dragging
    val crystalTop = if (isDark) Color(0x21FFFFFF) else Color(0x21FFFFFF)
    val crystalMid = if (isDark) Color(0x068E8E93) else Color(0x068E8E93)
    val crystalBottom = if (isDark) Color(0x1A8E8E93) else Color(0x1C8E8E93)

    val fillTop by animateColorAsState(
        targetValue = lerp(restTopColor, crystalTop, dragBoost),
        animationSpec = tween(150),
        label = "lensFillTop"
    )
    val fillMid by animateColorAsState(
        targetValue = lerp(restMidColor, crystalMid, dragBoost),
        animationSpec = tween(150),
        label = "lensFillMid"
    )
    val fillBottom by animateColorAsState(
        targetValue = lerp(restBottomColor, crystalBottom, dragBoost),
        animationSpec = tween(150),
        label = "lensFillBottom"
    )

    val specularDome by animateColorAsState(lensSpec.specularDome, tween(200), label = "lensSpecular")
    val causticGlow by animateColorAsState(lensSpec.causticGlow, tween(200), label = "lensCaustic")
    val rimTop by animateColorAsState(lensSpec.rimTop, tween(200), label = "lensRimTop")
    val rimBottom by animateColorAsState(lensSpec.rimBottom, tween(200), label = "lensRimBottom")
    val outerContour by animateColorAsState(lensSpec.outerContour, tween(200), label = "lensOuterContour")
    val dispersionCool by animateColorAsState(lensSpec.dispersionCool, tween(200), label = "lensDispCool")
    val dispersionWarm by animateColorAsState(lensSpec.dispersionWarm, tween(200), label = "lensDispWarm")
    val shadowTint by animateColorAsState(lensSpec.shadowTint, tween(200), label = "lensShadowTint")

    val refractionScale by animateFloatAsState(
        targetValue = if (refractionEnabled && !reduceTransparency) glassMode.refractionIntensity else 0f,
        animationSpec = tween(220),
        label = "lensRefractionScale"
    )
    val dispersionStroke by animateDpAsState(glassMode.dispersionStrokeDp, tween(220), label = "lensDispStroke")
    val fresnelStroke by animateDpAsState(glassMode.fresnelStrokeDp, tween(220), label = "lensFresnelStroke")
    val haloInsetDp by animateDpAsState(glassMode.innerHaloInsetDp, tween(220), label = "lensHaloInset")

    val cornerPx = remember(cornerRadiusDp, density) {
        cornerRadiusDp?.let { with(density) { it.toPx() } } ?: 999f
    }

    val boxFillBrush = if (reduceTransparency) {
        if (isDragging) {
            Brush.verticalGradient(
                listOf(
                    if (isDark) Color(0x2EFFFFFF) else Color(0x243C3C43),
                    if (isDark) Color(0x248E8E93) else Color(0x1C8E8E93)
                )
            )
        } else {
            val solidRest = if (neutralRestingPill) {
                if (isDark) Color(0xFF2C2C2E) else Color(0xFFE5E5EA)
            } else {
                fillTop.copy(alpha = 0.92f)
            }
            Brush.verticalGradient(listOf(solidRest, solidRest))
        }
    } else {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.00f to fillTop.copy(alpha = fillTop.alpha.coerceAtMost(if (isDragging) 0.13f else 1f)),
                0.48f to fillMid.copy(alpha = fillMid.alpha.coerceAtMost(if (isDragging) 0.08f else 1f)),
                1.00f to fillBottom.copy(alpha = fillBottom.alpha.coerceAtMost(if (isDragging) 0.12f else 1f))
            )
        )
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = dragScaleX
                scaleY = dragScaleY
            }
            .outerGlassShadow(
                cornerRadiusDp = cornerRadiusDp,
                elevation = lensElevation,
                isDark = isDark,
                enabled = !reduceTransparency && lensElevation > 0.dp
            )
            .then(
                if (reduceTransparency && lensElevation > 0.dp) {
                    Modifier.shadow(
                        elevation = lensElevation,
                        shape = shape,
                        ambientColor = shadowTint.copy(alpha = 0.45f),
                        spotColor = shadowTint.copy(alpha = 0.60f)
                    )
                } else {
                    Modifier
                }
            )
            .liquidGlassOpticalRefraction(
                glassMode = glassMode,
                refractionEnabled = refractionEnabled && (!neutralRestingPill || isDragging),
                isDark = isDark,
                cornerRadiusPx = cornerPx,
                isDragging = isDragging,
                reduceTransparency = reduceTransparency
            )
            .clip(shape)
            .background(boxFillBrush)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val maxRadius = size.minDimension * 0.5f
            val r = if (cornerRadiusDp != null) {
                cornerRadiusDp.toPx().coerceIn(0f, maxRadius)
            } else {
                maxRadius
            }

            if (!reduceTransparency) {
                // Subtle diagonal specular shimmer even at rest so active lens reads as Apple glass
                val restSheenAlpha = if (isDark) 0.12f else 0.34f
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.00f to specularDome.copy(alpha = lerpAlpha(restSheenAlpha, 0.72f, dragBoost)),
                            0.26f to specularDome.copy(alpha = lerpAlpha(restSheenAlpha * 0.28f, 0.20f, dragBoost)),
                            0.52f to Color.Transparent
                        )
                    ),
                    cornerRadius = CornerRadius(r, r)
                )

                if (dragBoost > 0.02f) {
                    // 1. Inner curved top meniscus specular crescent
                    val sheenInsetX = 6.dp.toPx()
                    val sheenInsetY = 2.dp.toPx()
                    val sheenHeight = (size.height * 0.28f).coerceAtLeast(8f)
                    val sheenWidth = (size.width - sheenInsetX * 2f).coerceAtLeast(0f)
                    if (sheenWidth > 4f) {
                        val sheenR = (sheenHeight * 0.5f).coerceAtMost(r)
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = (0.68f * dragBoost).coerceAtMost(0.76f)),
                                    Color.Transparent
                                ),
                                startY = sheenInsetY,
                                endY = sheenInsetY + sheenHeight
                            ),
                            topLeft = Offset(sheenInsetX, sheenInsetY),
                            size = Size(sheenWidth, sheenHeight),
                            cornerRadius = CornerRadius(sheenR, sheenR)
                        )
                    }

                    // 2. Focused lower caustic bounce pool (converged refracted light at droplet base)
                    val causticCenter = Offset(size.width * 0.5f, size.height * 0.94f)
                    val causticRadius = (size.width * 0.62f).coerceAtLeast(size.height * 0.72f)
                    drawRoundRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = (0.40f * dragBoost).coerceAtMost(0.45f)),
                                causticGlow.copy(alpha = (0.42f * dragBoost).coerceAtMost(0.48f)),
                                Color.Transparent
                            ),
                            center = causticCenter,
                            radius = causticRadius
                        ),
                        cornerRadius = CornerRadius(r, r)
                    )

                    // 3. Prismatic Chromatic Dispersion Bezel + Endcap Refraction
                    val dispAlphaScale = (0.65f + 0.75f * refractionScale).coerceAtMost(1.45f) * dragBoost
                    val inset = 1.25.dp.toPx()
                    val innerR = (r - inset).coerceAtLeast(0f)
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                dispersionCool.copy(alpha = (dispersionCool.alpha * dispAlphaScale).coerceAtMost(0.65f)),
                                Color.Transparent,
                                dispersionWarm.copy(alpha = (dispersionWarm.alpha * dispAlphaScale).coerceAtMost(0.56f))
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
                        style = Stroke(width = (dispersionStroke.toPx() + 0.75.dp.toPx() * dragBoost))
                    )

                    val capRadius = (size.height * 0.64f).coerceAtLeast(14f)
                    drawRoundRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                dispersionCool.copy(alpha = (0.34f * dragBoost).coerceAtMost(0.38f)),
                                Color.Transparent
                            ),
                            center = Offset(size.height * 0.22f, size.height * 0.5f),
                            radius = capRadius
                        ),
                        cornerRadius = CornerRadius(r, r)
                    )
                    drawRoundRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                dispersionWarm.copy(alpha = (0.28f * dragBoost).coerceAtMost(0.32f)),
                                Color.Transparent
                            ),
                            center = Offset(size.width - size.height * 0.22f, size.height * 0.5f),
                            radius = capRadius
                        ),
                        cornerRadius = CornerRadius(r, r)
                    )

                    // Recessed inner Fresnel depth halo
                    val haloInset = haloInsetDp.toPx()
                    val haloR = (r - haloInset).coerceAtLeast(0f)
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.00f to Color.White.copy(alpha = (0.60f * dragBoost).coerceAtMost(0.72f)),
                                0.28f to Color.Transparent,
                                0.76f to Color.Transparent,
                                1.00f to causticGlow.copy(alpha = (0.45f * dragBoost).coerceAtMost(0.50f))
                            )
                        ),
                        topLeft = Offset(haloInset, haloInset),
                        size = Size(
                            (size.width - haloInset * 2f).coerceAtLeast(0f),
                            (size.height - haloInset * 2f).coerceAtLeast(0f)
                        ),
                        cornerRadius = CornerRadius(haloR, haloR),
                        style = Stroke(width = fresnelStroke.toPx())
                    )
                }

                // 4. Specular Top Hairline & Concentric Fresnel Rim
                val rimStroke = if (neutralRestingPill && dragBoost < 0.05f) {
                    1.0.dp.toPx()
                } else {
                    fresnelStroke.toPx() + 0.45.dp.toPx() * dragBoost
                }
                val halfStroke = rimStroke * 0.5f
                val restTopRim = if (isDark) Color(0x66FFFFFF) else Color(0xF5FFFFFF)
                val restBotRim = if (isDark) Color(0x24AEAEB2) else Color(0x2E636366)
                val activeTopRim = if (neutralRestingPill) lerp(restTopRim, Color.White, dragBoost) else rimTop
                val activeBotRim = if (neutralRestingPill) lerp(restBotRim, rimBottom, dragBoost) else rimBottom

                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.00f to activeTopRim,
                            0.32f to activeTopRim.copy(alpha = activeTopRim.alpha * 0.42f),
                            0.74f to activeBotRim.copy(alpha = activeBotRim.alpha * 0.70f),
                            1.00f to activeBotRim
                        )
                    ),
                    topLeft = Offset(halfStroke, halfStroke),
                    size = Size(
                        (size.width - rimStroke).coerceAtLeast(0f),
                        (size.height - rimStroke).coerceAtLeast(0f)
                    ),
                    cornerRadius = CornerRadius((r - halfStroke).coerceAtLeast(0f), (r - halfStroke).coerceAtLeast(0f)),
                    style = Stroke(width = rimStroke)
                )
            }

            // 5. Meniscus outer refraction contour (defines crisp neutral glass rim against light & dark surfaces)
            val contourPx = when {
                isDragging -> 1.15.dp.toPx()
                isTouching -> 0.95.dp.toPx()
                else -> 0.75.dp.toPx()
            }
            val contourHalf = contourPx * 0.5f
            val contourColor = when {
                isDragging && reduceTransparency -> if (isDark) Color(0x8AAEAEB2) else Color(0x70636366)
                isDragging -> if (isDark) Color(0x61FFFFFF) else Color(0x4D636366)
                else -> outerContour
            }
            drawRoundRect(
                color = contourColor,
                topLeft = Offset(contourHalf, contourHalf),
                size = Size(
                    (size.width - contourPx).coerceAtLeast(0f),
                    (size.height - contourPx).coerceAtLeast(0f)
                ),
                cornerRadius = CornerRadius((r - contourHalf).coerceAtLeast(0f), (r - contourHalf).coerceAtLeast(0f)),
                style = Stroke(width = contourPx)
            )
        }
    }
}

private fun lerpAlpha(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction.coerceIn(0f, 1f)

/**
 * Calibrated Apple iOS 26 tab optical magnification & ink interpolation helper
 * for use inside `FloatingLiquidGlassNavBar` and `FloatingLiquidGlassSideRail`.
 * Active ink defaults to sharp TradePulse Blue (`#007AFF` Light / `#60A5FA` Dark) with
 * WCAG AA+ inactive neutral ink (`#3A3A3C` Light / `#A1A1AA` Dark).
 */
@Immutable
data class LiquidGlassTabOpticalState(
    val isSelected: Boolean,
    val inkColor: Color,
    val scale: Float,
    val fontWeight: FontWeight
)

fun liquidGlassTabOpticalState(
    tabIndex: Int,
    activeIndex: Int,
    pillPosition: Float,
    isDragging: Boolean,
    glassMode: LiquidGlassMode,
    activeInk: Color,
    isDark: Boolean,
    prefersReducedMotion: Boolean = false
): LiquidGlassTabOpticalState {
    val inactiveInk = if (isDark) {
        NeutralLiquidGlassPalette.InactiveInkDark
    } else {
        NeutralLiquidGlassPalette.InactiveInkLight
    }
    val lensProximity = (1f - abs(pillPosition - tabIndex.toFloat())).coerceIn(0f, 1f)
    val isSelected = if (isDragging) lensProximity >= 0.48f else tabIndex == activeIndex
    val blendFraction = if (isDragging) lensProximity else if (isSelected) 1f else 0f
    val tabInk = lerp(inactiveInk, activeInk, blendFraction)

    val opticalMagBoost = when (glassMode) {
        LiquidGlassMode.CLEAR -> 0.085f
        LiquidGlassMode.REGULAR -> 0.065f
        LiquidGlassMode.TINTED -> 0.035f
    }
    val targetScale = when {
        prefersReducedMotion -> 1.0f
        isDragging -> 1.0f + (opticalMagBoost + 0.035f) * lensProximity
        isSelected -> 1.0f + opticalMagBoost * 0.65f
        else -> 1.0f
    }

    return LiquidGlassTabOpticalState(
        isSelected = isSelected,
        inkColor = tabInk,
        scale = targetScale,
        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
    )
}
