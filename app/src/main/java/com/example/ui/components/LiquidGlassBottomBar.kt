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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.MainTab
import com.example.ui.theme.LiquidGlassLensSpec
import com.example.ui.theme.LiquidGlassMode
import com.example.ui.theme.TradePulseTheme
import com.example.ui.theme.liquidGlassLensSpec
import com.example.ui.theme.liquidGlassSpec
import com.example.ui.theme.rememberPrefersReducedMotion
import com.example.util.AppLanguage
import com.example.util.rememberTactileHaptics
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * WWDC25 Session 356 Floating Liquid Glass Capsule Navigation Dock:
 * - Translucent optical refraction glass capsule floating above edge-faded content
 * - Concentric luminous sliding glass lens with press-and-drag tactile spring physics
 * - Reduced-motion aware transitions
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
    val haptics = rememberTactileHaptics()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val tpColors = TradePulseTheme.colors
    val isDark = tpColors.isDark
    val prefersReducedMotion = rememberPrefersReducedMotion()

    val currentSelectedIndex = tabs.indexOf(selectedTab).coerceAtLeast(0)
    val latestOnSelectTab by rememberUpdatedState(onSelectTab)
    val latestSelectedIndex by rememberUpdatedState(currentSelectedIndex)

    val pillPosition = remember { Animatable(currentSelectedIndex.toFloat()) }
    var isDragging by remember { mutableStateOf(false) }
    var dragPreviewIndex by remember { mutableIntStateOf(currentSelectedIndex) }

    LaunchedEffect(currentSelectedIndex, prefersReducedMotion) {
        if (!isDragging) {
            dragPreviewIndex = currentSelectedIndex
            if (prefersReducedMotion) {
                pillPosition.snapTo(currentSelectedIndex.toFloat())
            } else {
                pillPosition.animateTo(
                    targetValue = currentSelectedIndex.toFloat(),
                    animationSpec = spring(dampingRatio = 0.80f, stiffness = 230f)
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
    val dockShape = androidx.compose.foundation.shape.CircleShape
    val lensPadding = if (isCompactLandscape) 4.dp else 4.5.dp
    val lensShape = androidx.compose.foundation.shape.CircleShape

    val glassMode = TradePulseTheme.liquidGlassMode
    val refractionEnabled = TradePulseTheme.liquidGlassRefraction
    val reduceTransparency = TradePulseTheme.reduceTransparency
    val glassSpec = remember(isDark, glassMode) { liquidGlassSpec(isDark = isDark, mode = glassMode) }
    val lensSpec = remember(isDark, glassMode) { liquidGlassLensSpec(isDark = isDark, mode = glassMode) }
    val fillTop by animateColorAsState(glassSpec.fillTop, tween(220), label = "navFillTop")
    val fillBottom by animateColorAsState(glassSpec.fillBottom, tween(220), label = "navFillBottom")
    val outerHairline by animateColorAsState(glassSpec.outerHairline, tween(220), label = "navBorder")
    val dockSpecTop by animateColorAsState(glassSpec.specularTopRim, tween(220), label = "navSpecTop")
    val dockSpecBottom by animateColorAsState(glassSpec.specularBottomCaustic, tween(220), label = "navSpecBottom")
    val dockInnerRim by animateColorAsState(glassSpec.innerRefractionRim, tween(220), label = "navInnerRim")
    val dockDispCool by animateColorAsState(glassSpec.dispersionCool, tween(220), label = "navDispCool")
    val dockDispWarm by animateColorAsState(glassSpec.dispersionWarm, tween(220), label = "navDispWarm")
    val dockShadowElev by animateDpAsState(glassSpec.shadowElevation, tween(220), label = "navShadow")
    val refractionScale by animateFloatAsState(
        targetValue = if (refractionEnabled && !reduceTransparency) glassMode.refractionIntensity else 0f,
        animationSpec = tween(240),
        label = "navRefraction"
    )
    val dockDispStroke by animateDpAsState(glassMode.dispersionStrokeDp, tween(240), label = "navDispStroke")
    val dockFresnelStroke by animateDpAsState(glassMode.fresnelStrokeDp, tween(240), label = "navFresnelStroke")

    val activeInk by animateColorAsState(lensSpec.activeInk, tween(180), label = "navActiveInk")
    val dockBackground = if (reduceTransparency) {
        val solidBg = if (isDark) Color(0xFF1C1C1E) else Color(0xFFFFFFFF)
        Brush.verticalGradient(listOf(solidBg, solidBg))
    } else {
        Brush.verticalGradient(listOf(fillTop, fillBottom))
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(dockHeight)
            .testTag("floating_bottom_liquid_nav")
            .liquidGlassOpticalRefraction(
                glassMode = glassMode,
                refractionEnabled = refractionEnabled,
                isDark = isDark,
                cornerRadiusPx = 999f,
                isDragging = isDragging,
                reduceTransparency = reduceTransparency
            )
            .shadow(
                elevation = dockShadowElev,
                shape = dockShape,
                ambientColor = if (isDark) Color(0xB3000000) else Color(0x22000000),
                spotColor = if (isDark) Color(0xCC000000) else Color(0x2B000000)
            )
            .clip(dockShape)
            .background(dockBackground)
    ) {
        // Apple HIG Neutral-First Liquid Glass optical refraction sheen, restrained chromatic bezel dispersion & Fresnel rim
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = size.minDimension * 0.5f

            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        dockSpecTop.copy(alpha = dockSpecTop.alpha * 0.20f),
                        Color.Transparent,
                        dockSpecBottom.copy(alpha = dockSpecBottom.alpha * 0.24f)
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, size.height)
                ),
                cornerRadius = CornerRadius(r, r)
            )

            if (refractionScale > 0.01f) {
                val inset = 1.15.dp.toPx()
                val innerR = (r - inset).coerceAtLeast(0f)
                val clampedScale = refractionScale.coerceAtMost(1.25f)

                drawRoundRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            dockDispCool.copy(alpha = (dockDispCool.alpha * clampedScale).coerceAtMost(0.32f)),
                            Color.Transparent,
                            dockDispWarm.copy(alpha = (dockDispWarm.alpha * clampedScale).coerceAtMost(0.24f))
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(size.width, size.height)
                    ),
                    topLeft = Offset(inset, inset),
                    size = Size((size.width - inset * 2f).coerceAtLeast(0f), (size.height - inset * 2f).coerceAtLeast(0f)),
                    cornerRadius = CornerRadius(innerR, innerR),
                    style = Stroke(width = dockDispStroke.toPx())
                )

                val rimPx = dockFresnelStroke.toPx()
                val halfRim = rimPx * 0.5f
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.00f to dockSpecTop.copy(alpha = (dockSpecTop.alpha * clampedScale).coerceAtMost(0.95f)),
                            0.22f to dockInnerRim.copy(alpha = (dockInnerRim.alpha * 0.40f * clampedScale).coerceAtMost(0.55f)),
                            0.78f to Color.Transparent,
                            1.00f to dockSpecBottom.copy(alpha = (dockSpecBottom.alpha * clampedScale).coerceAtMost(0.50f))
                        )
                    ),
                    topLeft = Offset(halfRim, halfRim),
                    size = Size((size.width - rimPx).coerceAtLeast(0f), (size.height - rimPx).coerceAtLeast(0f)),
                    cornerRadius = CornerRadius((r - halfRim).coerceAtLeast(0f), (r - halfRim).coerceAtLeast(0f)),
                    style = Stroke(width = rimPx)
                )
            }

            val borderPx = 0.8.dp.toPx()
            val halfBorder = borderPx * 0.5f
            drawRoundRect(
                color = outerHairline,
                topLeft = Offset(halfBorder, halfBorder),
                size = Size((size.width - borderPx).coerceAtLeast(0f), (size.height - borderPx).coerceAtLeast(0f)),
                cornerRadius = CornerRadius((r - halfBorder).coerceAtLeast(0f), (r - halfBorder).coerceAtLeast(0f)),
                style = Stroke(width = borderPx)
            )
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = lensPadding + 1.dp, vertical = lensPadding)
                .pointerInput(tabCount) {
                    val slotWidthPx = size.width.toFloat() / tabCount.toFloat()
                    val touchSlop = viewConfiguration.touchSlop
                    val cancelMarginPx = 18.dp.toPx()

                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val startX = down.position.x
                        val startY = down.position.y
                        val downTimeMs = down.uptimeMillis
                        val downSlotIdx = (startX / slotWidthPx)
                            .toInt()
                            .coerceIn(0, tabCount - 1)
                        var dragged = false
                        var cancelled = false
                        var movedBeyondTap = false
                        var lastNotifiedIdx = latestSelectedIndex
                        var lastStepChangeMs = downTimeMs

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
                                        val upSlotIdx = (change.position.x / slotWidthPx)
                                            .toInt()
                                            .coerceIn(0, tabCount - 1)
                                        if (upSlotIdx == downSlotIdx) upSlotIdx else latestSelectedIndex
                                    }
                                    else -> latestSelectedIndex
                                }

                                val shouldCommit = !cancelled && insideDockBounds && (
                                    (dragged && releaseIdx != latestSelectedIndex) ||
                                        (!dragged && !movedBeyondTap && releaseIdx == downSlotIdx)
                                    )

                                isDragging = false
                                dragPreviewIndex = releaseIdx
                                if (shouldCommit) {
                                    haptics.tap()
                                    latestOnSelectTab(tabs[releaseIdx])
                                }
                                scope.launch {
                                    if (prefersReducedMotion) {
                                        pillPosition.snapTo(releaseIdx.toFloat())
                                    } else {
                                        pillPosition.animateTo(
                                            targetValue = releaseIdx.toFloat(),
                                            animationSpec = spring(dampingRatio = 0.80f, stiffness = 230f)
                                        )
                                    }
                                }
                                break
                            }

                            val dx = change.position.x - startX
                            val dy = change.position.y - startY
                            val heldMs = change.uptimeMillis - downTimeMs

                            if (abs(dx) > touchSlop * 1.1f || abs(dy) > touchSlop * 1.1f) {
                                movedBeyondTap = true
                            }

                            // Cancel dock gesture if the user is scrolling vertically near the dock
                            if (!dragged && !cancelled && abs(dy) > touchSlop * 1.15f && abs(dy) > abs(dx) * 1.15f) {
                                cancelled = true
                            }

                            // Require deliberate horizontal intent + slight dwell delay (~110ms) before engaging Liquid Glass slide
                            if (!dragged && !cancelled &&
                                abs(dx) > touchSlop * 2.1f &&
                                abs(dx) > abs(dy) * 1.65f &&
                                heldMs >= 110L
                            ) {
                                dragged = true
                                isDragging = true
                                lastNotifiedIdx = latestSelectedIndex
                                haptics.bounceImpact()
                            }

                            if (dragged) {
                                change.consume()
                                val rawSlot = ((change.position.x / slotWidthPx) - 0.5f)
                                    .coerceIn(0f, (tabCount - 1).toFloat())
                                // Viscous fluid damping so the Liquid Glass lens glides smoothly behind the finger
                                val currentVisual = pillPosition.value
                                val dampedSlot = currentVisual + (rawSlot - currentVisual) * 0.24f
                                scope.launch { pillPosition.snapTo(dampedSlot) }

                                // Responsive preview tracking so the active tab highlights bold immediately as the lens glides over it
                                val deltaFromActive = rawSlot - lastNotifiedIdx.toFloat()
                                val canStep = (change.uptimeMillis - lastStepChangeMs) >= 55L
                                val hoveredIdx = if (canStep) {
                                    when {
                                        deltaFromActive > 0.52f -> (lastNotifiedIdx + 1).coerceIn(0, tabCount - 1)
                                        deltaFromActive < -0.52f -> (lastNotifiedIdx - 1).coerceIn(0, tabCount - 1)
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
            val slotWidthDp = maxWidth / tabCount
            val slotWidthPx = with(density) { slotWidthDp.toPx() }
            val activeIdx = if (isDragging) dragPreviewIndex else currentSelectedIndex

            // Sliding Concentric Apple iOS 26 Liquid Glass Optical Lens
            LiquidGlassSlidingLens(
                lensSpec = lensSpec,
                glassMode = glassMode,
                isDragging = isDragging,
                refractionEnabled = refractionEnabled,
                shape = lensShape,
                reduceTransparency = reduceTransparency,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (pillPosition.value * slotWidthPx).roundToInt(),
                            y = 0
                        )
                    }
                    .width(slotWidthDp)
                    .fillMaxHeight()
            )

            Row(
                modifier = Modifier.fillMaxSize(),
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
                        animationSpec = spring(dampingRatio = 0.74f, stiffness = 320f),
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
 * Adaptive Vertical Liquid Glass Sidebar Rail for Expanded / Tablet screens
 * with concentric sliding WWDC25 Liquid Glass lens.
 */
@Composable
fun FloatingLiquidGlassSideRail(
    selectedTab: MainTab,
    language: AppLanguage,
    onSelectTab: (MainTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val tabs = MainTab.entries
    val tabCount = tabs.size
    val isId = language == AppLanguage.ID
    val haptics = rememberTactileHaptics()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val tpColors = TradePulseTheme.colors
    val uiSpec = TradePulseTheme.adaptive.uiSpec
    val isDark = tpColors.isDark
    val prefersReducedMotion = rememberPrefersReducedMotion()
    val railGlassMode = TradePulseTheme.liquidGlassMode
    val railRefractionEnabled = TradePulseTheme.liquidGlassRefraction
    val railReduceTransparency = TradePulseTheme.reduceTransparency
    val railGlassSpec = remember(isDark, railGlassMode) { liquidGlassSpec(isDark = isDark, mode = railGlassMode) }
    val railLensSpec = remember(isDark, railGlassMode) { liquidGlassLensSpec(isDark = isDark, mode = railGlassMode) }
    val activeInk by animateColorAsState(railLensSpec.activeInk, tween(180), label = "railActiveInk")
    // True semicircular capsule geometry identical to Phone FloatingLiquidGlassNavBar
    val railShape = androidx.compose.foundation.shape.CircleShape
    val lensShape = androidx.compose.foundation.shape.CircleShape
    val railOuterWidthDp = maxOf(136.dp, uiSpec.sideRailWidthDp.dp)
    val labelFontSizeSp = uiSpec.sideRailLabelFontSp.sp

    val currentSelectedIndex = tabs.indexOf(selectedTab).coerceAtLeast(0)
    val latestOnSelectTab by rememberUpdatedState(onSelectTab)
    val latestSelectedIndex by rememberUpdatedState(currentSelectedIndex)

    val pillPosition = remember { Animatable(currentSelectedIndex.toFloat()) }
    var isDragging by remember { mutableStateOf(false) }
    var dragPreviewIndex by remember { mutableIntStateOf(currentSelectedIndex) }

    LaunchedEffect(currentSelectedIndex, prefersReducedMotion) {
        if (!isDragging) {
            dragPreviewIndex = currentSelectedIndex
            if (prefersReducedMotion) {
                pillPosition.snapTo(currentSelectedIndex.toFloat())
            } else {
                pillPosition.animateTo(
                    targetValue = currentSelectedIndex.toFloat(),
                    animationSpec = spring(dampingRatio = 0.80f, stiffness = 230f)
                )
            }
        }
    }

    val itemHeightDp = 72.dp
    val totalInnerHeightDp = itemHeightDp * tabCount

    val railFillTop by animateColorAsState(railGlassSpec.fillTop, tween(220), label = "railFillTop")
    val railFillBottom by animateColorAsState(railGlassSpec.fillBottom, tween(220), label = "railFillBottom")
    val railOuterHairline by animateColorAsState(railGlassSpec.outerHairline, tween(220), label = "railBorder")
    val railSpecTop by animateColorAsState(railGlassSpec.specularTopRim, tween(220), label = "railSpecTop")
    val railSpecBottom by animateColorAsState(railGlassSpec.specularBottomCaustic, tween(220), label = "railSpecBottom")
    val railInnerRim by animateColorAsState(railGlassSpec.innerRefractionRim, tween(220), label = "railInnerRim")
    val railDispCool by animateColorAsState(railGlassSpec.dispersionCool, tween(220), label = "railDispCool")
    val railDispWarm by animateColorAsState(railGlassSpec.dispersionWarm, tween(220), label = "railDispWarm")
    val railShadowElev by animateDpAsState(railGlassSpec.shadowElevation, tween(220), label = "railShadow")
    val railRefractionScale by animateFloatAsState(
        targetValue = if (railRefractionEnabled && !railReduceTransparency) railGlassMode.refractionIntensity else 0f,
        animationSpec = tween(240),
        label = "railRefraction"
    )
    val railDispStroke by animateDpAsState(railGlassMode.dispersionStrokeDp, tween(240), label = "railDispStroke")
    val railFresnelStroke by animateDpAsState(railGlassMode.fresnelStrokeDp, tween(240), label = "railFresnelStroke")
    val railBackground = if (railReduceTransparency) {
        val solidBg = if (isDark) Color(0xFF1C1C1E) else Color(0xFFFFFFFF)
        Brush.verticalGradient(listOf(solidBg, solidBg))
    } else {
        Brush.verticalGradient(listOf(railFillTop, railFillBottom))
    }

    Column(
        modifier = modifier
            .width(railOuterWidthDp)
            .padding(vertical = 8.dp, horizontal = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlassOpticalRefraction(
                    glassMode = railGlassMode,
                    refractionEnabled = railRefractionEnabled,
                    isDark = isDark,
                    cornerRadiusPx = 999f,
                    isDragging = isDragging,
                    reduceTransparency = railReduceTransparency
                )
                .shadow(
                    elevation = railShadowElev,
                    shape = railShape,
                    ambientColor = if (isDark) Color(0xB3000000) else Color(0x22000000),
                    spotColor = if (isDark) Color(0xCC000000) else Color(0x2B000000)
                )
                .clip(railShape)
                .background(railBackground)
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val r = size.minDimension * 0.5f
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            railSpecTop.copy(alpha = railSpecTop.alpha * 0.20f),
                            Color.Transparent,
                            railSpecBottom.copy(alpha = railSpecBottom.alpha * 0.24f)
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(size.width, size.height)
                    ),
                    cornerRadius = CornerRadius(r, r)
                )
                if (railRefractionScale > 0.01f) {
                    val inset = 1.15.dp.toPx()
                    val innerR = (r - inset).coerceAtLeast(0f)
                    val clampedScale = railRefractionScale.coerceAtMost(1.25f)
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                railDispCool.copy(alpha = (railDispCool.alpha * clampedScale).coerceAtMost(0.32f)),
                                Color.Transparent,
                                railDispWarm.copy(alpha = (railDispWarm.alpha * clampedScale).coerceAtMost(0.24f))
                            ),
                            start = Offset(0f, 0f),
                            end = Offset(size.width, size.height)
                        ),
                        topLeft = Offset(inset, inset),
                        size = Size((size.width - inset * 2f).coerceAtLeast(0f), (size.height - inset * 2f).coerceAtLeast(0f)),
                        cornerRadius = CornerRadius(innerR, innerR),
                        style = Stroke(width = railDispStroke.toPx())
                    )
                    val rimPx = railFresnelStroke.toPx()
                    val halfRim = rimPx * 0.5f
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.00f to railSpecTop.copy(alpha = (railSpecTop.alpha * clampedScale).coerceAtMost(0.95f)),
                                0.22f to railInnerRim.copy(alpha = (railInnerRim.alpha * 0.40f * clampedScale).coerceAtMost(0.55f)),
                                0.78f to Color.Transparent,
                                1.00f to railSpecBottom.copy(alpha = (railSpecBottom.alpha * clampedScale).coerceAtMost(0.50f))
                            )
                        ),
                        topLeft = Offset(halfRim, halfRim),
                        size = Size((size.width - rimPx).coerceAtLeast(0f), (size.height - rimPx).coerceAtLeast(0f)),
                        cornerRadius = CornerRadius((r - halfRim).coerceAtLeast(0f), (r - halfRim).coerceAtLeast(0f)),
                        style = Stroke(width = rimPx)
                    )
                }
                val borderPx = 0.8.dp.toPx()
                val halfBorder = borderPx * 0.5f
                drawRoundRect(
                    color = railOuterHairline,
                    topLeft = Offset(halfBorder, halfBorder),
                    size = Size((size.width - borderPx).coerceAtLeast(0f), (size.height - borderPx).coerceAtLeast(0f)),
                    cornerRadius = CornerRadius((r - halfBorder).coerceAtLeast(0f), (r - halfBorder).coerceAtLeast(0f)),
                    style = Stroke(width = borderPx)
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp, horizontal = 6.dp)
                    .height(totalInnerHeightDp)
                    .pointerInput(tabCount) {
                        val slotHeightPx = size.height.toFloat() / tabCount.toFloat()
                        val touchSlop = viewConfiguration.touchSlop
                        val cancelMarginPx = 18.dp.toPx()

                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val startX = down.position.x
                            val startY = down.position.y
                            val downTimeMs = down.uptimeMillis
                            val downSlotIdx = (startY / slotHeightPx)
                                .toInt()
                                .coerceIn(0, tabCount - 1)
                            var dragged = false
                            var cancelled = false
                            var movedBeyondTap = false
                            var lastNotifiedIdx = latestSelectedIndex
                            var lastStepChangeMs = downTimeMs

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break

                                if (!change.pressed) {
                                    val insideRailBounds =
                                        change.position.x >= -cancelMarginPx &&
                                            change.position.x <= size.width + cancelMarginPx &&
                                            change.position.y >= -cancelMarginPx &&
                                            change.position.y <= size.height + cancelMarginPx

                                    val releaseIdx = when {
                                        cancelled || !insideRailBounds -> latestSelectedIndex
                                        dragged -> lastNotifiedIdx
                                        !movedBeyondTap -> {
                                            val upSlotIdx = (change.position.y / slotHeightPx)
                                                .toInt()
                                                .coerceIn(0, tabCount - 1)
                                            if (upSlotIdx == downSlotIdx) upSlotIdx else latestSelectedIndex
                                        }
                                        else -> latestSelectedIndex
                                    }

                                    val shouldCommit = !cancelled && insideRailBounds && (
                                        (dragged && releaseIdx != latestSelectedIndex) ||
                                            (!dragged && !movedBeyondTap && releaseIdx == downSlotIdx)
                                        )

                                    isDragging = false
                                    dragPreviewIndex = releaseIdx
                                    if (shouldCommit) {
                                        haptics.tap()
                                        latestOnSelectTab(tabs[releaseIdx])
                                    }
                                    scope.launch {
                                        if (prefersReducedMotion) {
                                            pillPosition.snapTo(releaseIdx.toFloat())
                                        } else {
                                            pillPosition.animateTo(
                                                targetValue = releaseIdx.toFloat(),
                                                animationSpec = spring(dampingRatio = 0.80f, stiffness = 230f)
                                            )
                                        }
                                    }
                                    break
                                }

                                val dx = change.position.x - startX
                                val dy = change.position.y - startY
                                val heldMs = change.uptimeMillis - downTimeMs

                                if (abs(dx) > touchSlop * 1.1f || abs(dy) > touchSlop * 1.1f) {
                                    movedBeyondTap = true
                                }

                                if (!dragged && !cancelled && abs(dx) > touchSlop * 1.15f && abs(dx) > abs(dy) * 1.15f) {
                                    cancelled = true
                                }

                                if (!dragged && !cancelled &&
                                    abs(dy) > touchSlop * 2.1f &&
                                    abs(dy) > abs(dx) * 1.65f &&
                                    heldMs >= 110L
                                ) {
                                    dragged = true
                                    isDragging = true
                                    lastNotifiedIdx = latestSelectedIndex
                                    haptics.bounceImpact()
                                }

                                if (dragged) {
                                    change.consume()
                                    val rawSlot = ((change.position.y / slotHeightPx) - 0.5f)
                                        .coerceIn(0f, (tabCount - 1).toFloat())
                                    val currentVisual = pillPosition.value
                                    val dampedSlot = currentVisual + (rawSlot - currentVisual) * 0.24f
                                    scope.launch { pillPosition.snapTo(dampedSlot) }

                                    val deltaFromActive = rawSlot - lastNotifiedIdx.toFloat()
                                    val canStep = (change.uptimeMillis - lastStepChangeMs) >= 55L
                                    val hoveredIdx = if (canStep) {
                                        when {
                                            deltaFromActive > 0.52f -> (lastNotifiedIdx + 1).coerceIn(0, tabCount - 1)
                                            deltaFromActive < -0.52f -> (lastNotifiedIdx - 1).coerceIn(0, tabCount - 1)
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
                val slotHeightPx = with(density) { itemHeightDp.toPx() }
                val activeIdx = if (isDragging) dragPreviewIndex else currentSelectedIndex

                LiquidGlassSlidingLens(
                    lensSpec = railLensSpec,
                    glassMode = railGlassMode,
                    isDragging = isDragging,
                    refractionEnabled = railRefractionEnabled,
                    shape = lensShape,
                    reduceTransparency = railReduceTransparency,
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = 0,
                                y = (pillPosition.value * slotHeightPx).roundToInt()
                            )
                        }
                        .fillMaxWidth()
                        .height(itemHeightDp)
                )

                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    tabs.forEachIndexed { idx, tab ->
                        val opticalState = liquidGlassTabOpticalState(
                            tabIndex = idx,
                            activeIndex = activeIdx,
                            pillPosition = pillPosition.value,
                            isDragging = isDragging,
                            glassMode = railGlassMode,
                            activeInk = activeInk,
                            isDark = isDark,
                            prefersReducedMotion = prefersReducedMotion
                        )
                        val railTabInk = opticalState.inkColor
                        val railIconScale by animateFloatAsState(
                            targetValue = opticalState.scale,
                            animationSpec = spring(dampingRatio = 0.74f, stiffness = 320f),
                            label = "rail_icon_scale_$idx"
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(itemHeightDp)
                                .testTag("${tab.tag}_rail"),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 4.dp),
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
                                        fontWeight = opticalState.fontWeight,
                                        color = railTabInk
                                    ),
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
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
        }
    }
}

/**
 * Authentic Apple iOS 26 / iOS 26.1+ Liquid Glass Sliding Optical Lens:
 * Renders a neutral-first, curved convex glass droplet that adapts to Clear / Regular / Tinted
 * Liquid Glass presets, with top specular reflection dome, subtle bottom optical caustic bounce,
 * restrained Snell-Descartes chromatic bezel refraction, tactile droplet morph while dragging,
 * and built-in Accessibility `reduceTransparency` fallback.
 */
@Composable
internal fun LiquidGlassSlidingLens(
    lensSpec: LiquidGlassLensSpec,
    glassMode: LiquidGlassMode,
    isDragging: Boolean,
    refractionEnabled: Boolean,
    shape: androidx.compose.ui.graphics.Shape,
    modifier: Modifier = Modifier,
    reduceTransparency: Boolean = TradePulseTheme.reduceTransparency
) {
    val prefersReducedMotion = rememberPrefersReducedMotion()
    val fillTop by animateColorAsState(lensSpec.fillTop, tween(220), label = "lensFillTop")
    val fillMid by animateColorAsState(lensSpec.fillMid, tween(220), label = "lensFillMid")
    val fillBottom by animateColorAsState(lensSpec.fillBottom, tween(220), label = "lensFillBottom")
    val specularDome by animateColorAsState(lensSpec.specularDome, tween(220), label = "lensSpecular")
    val causticGlow by animateColorAsState(lensSpec.causticGlow, tween(220), label = "lensCaustic")
    val rimTop by animateColorAsState(lensSpec.rimTop, tween(220), label = "lensRimTop")
    val rimBottom by animateColorAsState(lensSpec.rimBottom, tween(220), label = "lensRimBottom")
    val outerContour by animateColorAsState(lensSpec.outerContour, tween(220), label = "lensOuterContour")
    val dispersionCool by animateColorAsState(lensSpec.dispersionCool, tween(220), label = "lensDispCool")
    val dispersionWarm by animateColorAsState(lensSpec.dispersionWarm, tween(220), label = "lensDispWarm")
    val shadowTint by animateColorAsState(lensSpec.shadowTint, tween(220), label = "lensShadowTint")

    val refractionScale by animateFloatAsState(
        targetValue = if (refractionEnabled && !reduceTransparency) glassMode.refractionIntensity else 0f,
        animationSpec = tween(240),
        label = "lensRefractionScale"
    )
    val dispersionStroke by animateDpAsState(glassMode.dispersionStrokeDp, tween(240), label = "lensDispStroke")
    val fresnelStroke by animateDpAsState(glassMode.fresnelStrokeDp, tween(240), label = "lensFresnelStroke")
    val haloInsetDp by animateDpAsState(glassMode.innerHaloInsetDp, tween(240), label = "lensHaloInset")
    val dragBoost by animateFloatAsState(
        targetValue = if (isDragging) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "lensDragBoost"
    )
    val lensElevation by animateDpAsState(
        targetValue = if (isDragging) 12.dp else 6.dp,
        animationSpec = spring(dampingRatio = 0.74f, stiffness = 340f),
        label = "lensElevation"
    )
    // Authentic iOS 26 liquid droplet morph: subtle stretch & lift while actively dragging
    val dragScaleX by animateFloatAsState(
        targetValue = if (isDragging && !prefersReducedMotion) 1.035f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
        label = "lensDragScaleX"
    )
    val dragScaleY by animateFloatAsState(
        targetValue = if (isDragging && !prefersReducedMotion) 1.06f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
        label = "lensDragScaleY"
    )

    // While dragging, crystal body becomes slightly clearer so underlying icons refract crisply
    val dragClarity = if (reduceTransparency) 1f else (1f - 0.24f * dragBoost)

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = dragScaleX
                scaleY = dragScaleY
            }
            .liquidGlassOpticalRefraction(
                glassMode = glassMode,
                refractionEnabled = refractionEnabled,
                isDark = TradePulseTheme.colors.isDark,
                cornerRadiusPx = 999f,
                isDragging = isDragging,
                reduceTransparency = reduceTransparency
            )
            .shadow(
                elevation = lensElevation,
                shape = shape,
                ambientColor = shadowTint.copy(alpha = (shadowTint.alpha * (1f + 0.25f * dragBoost)).coerceAtMost(0.75f)),
                spotColor = shadowTint.copy(alpha = (shadowTint.alpha * (1.15f + 0.30f * dragBoost)).coerceAtMost(0.85f))
            )
            .clip(shape)
            .background(
                if (reduceTransparency) {
                    Brush.verticalGradient(listOf(fillTop.copy(alpha = 0.96f), fillBottom.copy(alpha = 0.96f)))
                } else {
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.00f to fillTop.copy(alpha = fillTop.alpha * dragClarity),
                            0.50f to fillMid.copy(alpha = fillMid.alpha * dragClarity),
                            1.00f to fillBottom.copy(alpha = fillBottom.alpha * dragClarity)
                        )
                    )
                }
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = size.minDimension * 0.5f

            if (!reduceTransparency) {
                // 1. Upper convex specular dome catchlight
                val domeBoost = 1f + 0.22f * dragBoost
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.00f to specularDome.copy(alpha = (specularDome.alpha * 0.58f * domeBoost).coerceAtMost(0.88f)),
                            0.28f to specularDome.copy(alpha = (specularDome.alpha * 0.16f * domeBoost).coerceAtMost(0.36f)),
                            0.54f to Color.Transparent
                        )
                    ),
                    cornerRadius = CornerRadius(r, r)
                )

                // 1b. Inner top crystal crescent reflection
                val sheenInsetX = 5.dp.toPx()
                val sheenInsetY = 2.dp.toPx()
                val sheenHeight = (size.height * 0.32f).coerceAtLeast(9f)
                val sheenWidth = (size.width - sheenInsetX * 2f).coerceAtLeast(0f)
                if (sheenWidth > 4f) {
                    val sheenR = sheenHeight * 0.5f
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                specularDome.copy(alpha = (specularDome.alpha * 0.52f * domeBoost).coerceAtMost(0.82f)),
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

                // 2. Subtle lower optical caustic bounce pool
                val causticCenter = Offset(size.width * 0.5f, size.height * 0.96f)
                val causticRadius = (size.width * 0.58f).coerceAtLeast(size.height * 0.72f)
                drawRoundRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            causticGlow.copy(alpha = (causticGlow.alpha * (1f + 0.28f * dragBoost)).coerceAtMost(0.42f)),
                            Color.Transparent
                        ),
                        center = causticCenter,
                        radius = causticRadius
                    ),
                    cornerRadius = CornerRadius(r, r)
                )

                // 3. Restrained Snell-Descartes chromatic bezel dispersion + endcap lensing
                if (refractionScale > 0.01f) {
                    val inset = 1.25.dp.toPx()
                    val innerR = (r - inset).coerceAtLeast(0f)
                    val refractBoost = (refractionScale * (1f + 0.30f * dragBoost)).coerceAtMost(1.45f)

                    drawRoundRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                dispersionCool.copy(alpha = (dispersionCool.alpha * refractBoost).coerceAtMost(0.40f)),
                                Color.Transparent,
                                dispersionWarm.copy(alpha = (dispersionWarm.alpha * refractBoost).coerceAtMost(0.32f))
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
                        style = Stroke(width = (dispersionStroke.toPx() + 0.45.dp.toPx() * dragBoost))
                    )

                    // Subtle curved endcap refraction flares
                    val capRadius = (size.height * 0.66f).coerceAtLeast(14f)
                    drawRoundRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                dispersionCool.copy(alpha = (dispersionCool.alpha * 0.36f * refractBoost).coerceAtMost(0.28f)),
                                Color.Transparent
                            ),
                            center = Offset(size.height * 0.24f, size.height * 0.5f),
                            radius = capRadius
                        ),
                        cornerRadius = CornerRadius(r, r)
                    )
                    drawRoundRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                dispersionWarm.copy(alpha = (dispersionWarm.alpha * 0.32f * refractBoost).coerceAtMost(0.24f)),
                                Color.Transparent
                            ),
                            center = Offset(size.width - size.height * 0.24f, size.height * 0.5f),
                            radius = capRadius
                        ),
                        cornerRadius = CornerRadius(r, r)
                    )

                    // Inner recessed Fresnel depth halo
                    val haloInset = haloInsetDp.toPx()
                    val haloR = (r - haloInset).coerceAtLeast(0f)
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.00f to specularDome.copy(alpha = (specularDome.alpha * 0.38f * refractBoost).coerceAtMost(0.68f)),
                                0.26f to Color.Transparent,
                                0.76f to Color.Transparent,
                                1.00f to causticGlow.copy(alpha = (causticGlow.alpha * 0.42f * refractBoost).coerceAtMost(0.45f))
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
            }

            // 4. Dual-tone concentric Fresnel lens rim
            val rimStroke = fresnelStroke.toPx()
            val halfStroke = rimStroke * 0.5f
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.00f to rimTop.copy(alpha = (rimTop.alpha * (1f + 0.14f * dragBoost)).coerceAtMost(1f)),
                        0.32f to rimTop.copy(alpha = rimTop.alpha * 0.40f),
                        0.72f to rimBottom.copy(alpha = rimBottom.alpha * 0.55f),
                        1.00f to rimBottom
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

            // 5. Hairline outer optical contour
            val contourPx = 0.75.dp.toPx()
            val contourHalf = contourPx * 0.5f
            drawRoundRect(
                color = outerContour,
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

/**
 * Calibrated Apple iOS 26 tab optical magnification & ink interpolation helper
 * for use inside `FloatingLiquidGlassNavBar` and `FloatingLiquidGlassSideRail`.
 * Keeps magnification refined (1.03x-1.10x) so labels stay crisp without jitter.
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
    val inactiveInk = if (isDark) Color(0xB8EBEBF5) else Color(0xFF424245)
    val lensProximity = (1f - abs(pillPosition - tabIndex.toFloat())).coerceIn(0f, 1f)
    val isSelected = if (isDragging) lensProximity >= 0.48f else tabIndex == activeIndex
    val blendFraction = if (isDragging) lensProximity else if (isSelected) 1f else 0f
    val tabInk = lerp(inactiveInk, activeInk, blendFraction)

    val opticalMagBoost = when (glassMode) {
        LiquidGlassMode.CLEAR -> 0.075f
        LiquidGlassMode.REGULAR -> 0.055f
        LiquidGlassMode.TINTED -> 0.030f
    }
    val targetScale = when {
        prefersReducedMotion -> 1.0f
        isDragging -> 1.0f + (opticalMagBoost + 0.025f) * lensProximity
        isSelected -> 1.0f + opticalMagBoost * 0.60f
        else -> 1.0f
    }

    return LiquidGlassTabOpticalState(
        isSelected = isSelected,
        inkColor = tabInk,
        scale = targetScale,
        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
    )
}


