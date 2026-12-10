package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.MainTab
import com.example.ui.theme.TradePulseTheme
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

    val lensScaleX by animateFloatAsState(
        targetValue = if (isDragging && !prefersReducedMotion) 1.05f else 1.0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 260f),
        label = "liquid_lens_scale_x"
    )
    val lensScaleY by animateFloatAsState(
        targetValue = if (isDragging && !prefersReducedMotion) 1.06f else 1.0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 260f),
        label = "liquid_lens_scale_y"
    )

    val uiSpec = TradePulseTheme.adaptive.uiSpec
    val dockHeight = when {
        isCompactLandscape -> 54.dp
        uiSpec.isTabletLayout -> uiSpec.bottomDockHeightDp.coerceIn(56f, 60f).dp
        else -> uiSpec.bottomDockHeightDp.coerceIn(58f, 64f).dp
    }
    val dockCornerRadius = dockHeight * 0.5f
    val dockShape = androidx.compose.foundation.shape.CircleShape
    val lensPadding = if (isCompactLandscape) 4.dp else 4.5.dp
    val lensCornerRadius = dockCornerRadius - lensPadding
    val lensShape = androidx.compose.foundation.shape.CircleShape

    val capsuleGradient = if (isDark) {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xD91E2433),
                Color(0xE011141E)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xEBFFFFFF),
                Color(0xDCF2F5FC)
            )
        )
    }

    val activeInk = tpColors.blueAccent
    val inactiveInk = if (isDark) Color(0xFF9CA5B5) else Color(0xFF5D616B)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(dockHeight)
            .testTag("floating_bottom_liquid_nav")
            .shadow(
                elevation = if (isDark) 20.dp else 14.dp,
                shape = dockShape,
                ambientColor = if (isDark) Color.Black else Color(0xFF0F172A).copy(alpha = 0.09f),
                spotColor = if (isDark) Color.Black else Color(0xFF0F172A).copy(alpha = 0.14f)
            )
            .clip(dockShape)
            .background(capsuleGradient)
    ) {
        // WWDC25 Liquid Glass outer refraction sheen & bevel rim
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = size.minDimension * 0.5f

            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (isDark) 0.15f else 0.72f),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = size.height * 0.46f
                ),
                cornerRadius = CornerRadius(r, r)
            )

            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = if (isDark) {
                        listOf(
                            Color.White.copy(alpha = 0.30f),
                            Color.White.copy(alpha = 0.07f)
                        )
                    } else {
                        listOf(
                            Color.White,
                            Color(0xFFD5DAE5).copy(alpha = 0.85f)
                        )
                    }
                ),
                topLeft = Offset(0.8f, 0.8f),
                size = Size((size.width - 1.6f).coerceAtLeast(0f), (size.height - 1.6f).coerceAtLeast(0f)),
                cornerRadius = CornerRadius(r, r),
                style = Stroke(width = 1.05.dp.toPx())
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

                                // Hysteresis + brief dwell delay between preview steps; commit tab only on release
                                val deltaFromActive = rawSlot - lastNotifiedIdx.toFloat()
                                val canStep = (change.uptimeMillis - lastStepChangeMs) >= 120L
                                val hoveredIdx = if (canStep) {
                                    when {
                                        deltaFromActive > 0.72f -> (lastNotifiedIdx + 1).coerceIn(0, tabCount - 1)
                                        deltaFromActive < -0.72f -> (lastNotifiedIdx - 1).coerceIn(0, tabCount - 1)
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

            // Sliding Concentric Liquid Glass Lens
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (pillPosition.value * slotWidthPx).roundToInt(),
                            y = 0
                        )
                    }
                    .width(slotWidthDp)
                    .fillMaxHeight()
                    .graphicsLayer {
                        scaleX = lensScaleX
                        scaleY = lensScaleY
                    }
                    .shadow(
                        elevation = if (isDragging) 10.dp else 5.dp,
                        shape = lensShape,
                        ambientColor = activeInk.copy(alpha = if (isDark) 0.34f else 0.22f),
                        spotColor = activeInk.copy(alpha = if (isDark) 0.42f else 0.28f)
                    )
                    .clip(lensShape)
                    .background(
                        Brush.verticalGradient(
                            colors = if (isDark) {
                                listOf(
                                    Color(0xE8243656),
                                    Color(0xE8162238)
                                )
                            } else {
                                listOf(
                                    Color(0xFFFFFFFF),
                                    Color(0xFFE6F1FF)
                                )
                            }
                        )
                    )
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val r = lensCornerRadius.toPx()
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = if (isDark) {
                                listOf(
                                    Color(0xFF7CC4FF).copy(alpha = 0.50f),
                                    activeInk.copy(alpha = 0.24f)
                                )
                            } else {
                                listOf(
                                    Color.White,
                                    activeInk.copy(alpha = 0.24f)
                                )
                            }
                        ),
                        topLeft = Offset(0.8f, 0.8f),
                        size = Size((size.width - 1.6f).coerceAtLeast(0f), (size.height - 1.6f).coerceAtLeast(0f)),
                        cornerRadius = CornerRadius(r, r),
                        style = Stroke(width = 1.05.dp.toPx())
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val navTextScale = TradePulseTheme.uiSelfHeal.effectiveTextScale("nav_chrome")
                tabs.forEachIndexed { idx, tab ->
                    val isSelected = idx == activeIdx
                    val iconScale by animateFloatAsState(
                        targetValue = when {
                            prefersReducedMotion -> 1.0f
                            isSelected && isDragging -> 1.12f
                            isSelected -> 1.05f
                            else -> 1.0f
                        },
                        animationSpec = spring(dampingRatio = 0.78f, stiffness = 260f),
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
                                tint = if (isSelected) activeInk else inactiveInk,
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
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                    color = if (isSelected) activeInk else inactiveInk
                                ),
                                maxLines = 1,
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
                                tint = if (isSelected) activeInk else inactiveInk,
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
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                    color = if (isSelected) activeInk else inactiveInk
                                ),
                                maxLines = 1,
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
    val activeInk = tpColors.blueAccent
    val inactiveInk = if (isDark) Color(0xFF9CA5B5) else Color(0xFF5D616B)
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

    val lensScale by animateFloatAsState(
        targetValue = if (isDragging && !prefersReducedMotion) 1.05f else 1.0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 260f),
        label = "rail_liquid_lens_scale"
    )

    val itemHeightDp = 72.dp
    val totalInnerHeightDp = itemHeightDp * tabCount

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
                .shadow(
                    elevation = if (isDark) 20.dp else 14.dp,
                    shape = railShape,
                    ambientColor = if (isDark) Color.Black else Color(0xFF0F172A).copy(alpha = 0.09f),
                    spotColor = if (isDark) Color.Black else Color(0xFF0F172A).copy(alpha = 0.14f)
                )
                .clip(railShape)
                .background(
                    Brush.verticalGradient(
                        colors = if (isDark) {
                            listOf(Color(0xD91E2433), Color(0xE011141E))
                        } else {
                            listOf(Color(0xEBFFFFFF), Color(0xDCF2F5FC))
                        }
                    )
                )
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val r = size.minDimension * 0.5f
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (isDark) 0.14f else 0.68f),
                            Color.Transparent
                        ),
                        startY = 0f,
                        endY = size.height * 0.28f
                    ),
                    cornerRadius = CornerRadius(r, r)
                )
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = if (isDark) {
                            listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.07f))
                        } else {
                            listOf(Color.White, Color(0xFFD5DAE5).copy(alpha = 0.85f))
                        }
                    ),
                    topLeft = Offset(0.8f, 0.8f),
                    size = Size((size.width - 1.6f).coerceAtLeast(0f), (size.height - 1.6f).coerceAtLeast(0f)),
                    cornerRadius = CornerRadius(r, r),
                    style = Stroke(width = 1.05.dp.toPx())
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
                                    val canStep = (change.uptimeMillis - lastStepChangeMs) >= 120L
                                    val hoveredIdx = if (canStep) {
                                        when {
                                            deltaFromActive > 0.72f -> (lastNotifiedIdx + 1).coerceIn(0, tabCount - 1)
                                            deltaFromActive < -0.72f -> (lastNotifiedIdx - 1).coerceIn(0, tabCount - 1)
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

                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = 0,
                                y = (pillPosition.value * slotHeightPx).roundToInt()
                            )
                        }
                        .fillMaxWidth()
                        .height(itemHeightDp)
                        .graphicsLayer {
                            scaleX = lensScale
                            scaleY = lensScale
                        }
                        .shadow(
                            elevation = if (isDragging) 9.dp else 5.dp,
                            shape = lensShape,
                            ambientColor = activeInk.copy(alpha = if (isDark) 0.34f else 0.22f),
                            spotColor = activeInk.copy(alpha = if (isDark) 0.42f else 0.28f)
                        )
                        .clip(lensShape)
                        .background(
                            Brush.verticalGradient(
                                colors = if (isDark) {
                                    listOf(Color(0xE8243656), Color(0xE8162238))
                                } else {
                                    listOf(Color.White, Color(0xFFE6F1FF))
                                }
                            )
                        )
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val r = size.minDimension * 0.5f
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = if (isDark) {
                                    listOf(Color(0xFF7CC4FF).copy(alpha = 0.48f), activeInk.copy(alpha = 0.24f))
                                } else {
                                    listOf(Color.White, activeInk.copy(alpha = 0.24f))
                                }
                            ),
                            topLeft = Offset(0.8f, 0.8f),
                            size = Size((size.width - 1.6f).coerceAtLeast(0f), (size.height - 1.6f).coerceAtLeast(0f)),
                            cornerRadius = CornerRadius(r, r),
                            style = Stroke(width = 1.05.dp.toPx())
                        )
                    }
                }

                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    tabs.forEachIndexed { idx, tab ->
                        val isSelected = idx == activeIdx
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
                                    tint = if (isSelected) activeInk else inactiveInk,
                                    modifier = Modifier.size(23.dp)
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = if (isId) tab.labelId else tab.labelEn,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = labelFontSizeSp,
                                        letterSpacing = (-0.2).sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                        color = if (isSelected) activeInk else inactiveInk
                                    ),
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
