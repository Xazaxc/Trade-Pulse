// ============================================================================
// 1. TOKEN & MODE LIQUID GLASS (Theme.kt)
// ============================================================================
// Apple HIG (iOS 26 / iOS 26.1+) Neutral-First Optical Liquid Glass System:
// - Colorless crystal / neutral quartz base (zero artificial blue/neon cast)
// - Restrained Snell-Descartes chromatic edge dispersion (subtle, never neon)
// - Built-in Accessibility fallback (`reduceTransparency`)
// - 100% backward-compatible signatures with Theme.kt / LiquidGlassBottomBar.kt / Ios3DSurface.kt
// ============================================================================

enum class LiquidGlassMode(
    val label: String,
    val subtitleId: String,
    val subtitleEn: String,
    val refractionIntensity: Float,
    val dispersionStrokeDp: Dp,
    val fresnelStrokeDp: Dp,
    val innerHaloInsetDp: Dp
) {
    CLEAR(
        label = "Clear",
        subtitleId = "Transparan kristal dengan efek lensa tepi maksimal",
        subtitleEn = "Crystal clear with maximum convex edge refraction",
        refractionIntensity = 1.15f,
        dispersionStrokeDp = 2.0.dp,
        fresnelStrokeDp = 1.35.dp,
        innerHaloInsetDp = 2.6.dp
    ),
    REGULAR(
        label = "Regular",
        subtitleId = "Standar adaptif Apple Liquid Glass",
        subtitleEn = "Adaptive standard Apple Liquid Glass",
        refractionIntensity = 0.78f,
        dispersionStrokeDp = 1.45.dp,
        fresnelStrokeDp = 1.1.dp,
        innerHaloInsetDp = 2.0.dp
    ),
    TINTED(
        label = "Tinted",
        subtitleId = "Opasitas lebih pekat untuk keterbacaan tinggi",
        subtitleEn = "Higher opacity tint for maximum contrast",
        refractionIntensity = 0.28f,
        dispersionStrokeDp = 0.9.dp,
        fresnelStrokeDp = 0.85.dp,
        innerHaloInsetDp = 1.4.dp
    );

    fun subtitle(isId: Boolean): String = if (isId) subtitleId else subtitleEn
}

@Immutable
data class LiquidGlassSpec(
    val fillTop: Color,
    val fillBottom: Color,
    val specularTopRim: Color,
    val specularBottomCaustic: Color,
    val outerHairline: Color,
    val innerRefractionRim: Color,
    val dispersionCool: Color,
    val dispersionWarm: Color,
    val shadowElevation: Dp
)

fun liquidGlassSpec(
    isDark: Boolean,
    mode: LiquidGlassMode
): LiquidGlassSpec = when (mode) {
    // CLEAR: Ultra-clean colorless crystal lens, minimal frost, crisp Fresnel edge
    LiquidGlassMode.CLEAR -> if (isDark) {
        LiquidGlassSpec(
            fillTop = Color(0x402C2C2E),
            fillBottom = Color(0x2B161618),
            specularTopRim = Color(0x99FFFFFF),
            specularBottomCaustic = Color(0x2EFFFFFF),
            outerHairline = Color(0x47FFFFFF),
            innerRefractionRim = Color(0x36FFFFFF),
            dispersionCool = Color(0x297AC8FF),      // Restrained optical cool edge (16%)
            dispersionWarm = Color(0x1CFFE2BD),      // Restrained optical warm edge (11%)
            shadowElevation = 16.dp
        )
    } else {
        LiquidGlassSpec(
            fillTop = Color(0x78FFFFFF),
            fillBottom = Color(0x52F5F5F7),
            specularTopRim = Color(0xFAFFFFFF),
            specularBottomCaustic = Color(0x52FFFFFF),
            outerHairline = Color(0x70D2D2D7),
            innerRefractionRim = Color(0x9EFFFFFF),
            dispersionCool = Color(0x1F007AFF),      // Subtle Apple blue prism hint (12%)
            dispersionWarm = Color(0x14FF9F0A),      // Subtle warm prism hint (8%)
            shadowElevation = 11.dp
        )
    }

    // REGULAR: Official adaptive Apple Liquid Glass — balanced crystal depth & legibility
    LiquidGlassMode.REGULAR -> if (isDark) {
        LiquidGlassSpec(
            fillTop = Color(0xAD262628),
            fillBottom = Color(0x9918181A),
            specularTopRim = Color(0x6EFFFFFF),
            specularBottomCaustic = Color(0x1FFFFFFF),
            outerHairline = Color(0x36FFFFFF),
            innerRefractionRim = Color(0x24FFFFFF),
            dispersionCool = Color(0x1F64B5FF),      // 12%
            dispersionWarm = Color(0x14FFE0B8),      // 8%
            shadowElevation = 18.dp
        )
    } else {
        LiquidGlassSpec(
            fillTop = Color(0xC7FFFFFF),
            fillBottom = Color(0xB3F5F5F7),
            specularTopRim = Color(0xFFFFFFFF),
            specularBottomCaustic = Color(0x66FFFFFF),
            outerHairline = Color(0xB8DCDCE2),
            innerRefractionRim = Color(0x94FFFFFF),
            dispersionCool = Color(0x17007AFF),      // 9%
            dispersionWarm = Color(0x0FFF9F0A),      // 6%
            shadowElevation = 13.dp
        )
    }

    // TINTED: iOS 26.1+ High-contrast translucent titanium/graphite surface
    LiquidGlassMode.TINTED -> if (isDark) {
        LiquidGlassSpec(
            fillTop = Color(0xEB222224),
            fillBottom = Color(0xF0171719),
            specularTopRim = Color(0x3DFFFFFF),
            specularBottomCaustic = Color(0x14FFFFFF),
            outerHairline = Color(0x3DFFFFFF),
            innerRefractionRim = Color(0x17FFFFFF),
            dispersionCool = Color(0x0F64B5FF),      // 6%
            dispersionWarm = Color(0x08FFFFFF),      // 3%
            shadowElevation = 20.dp
        )
    } else {
        LiquidGlassSpec(
            fillTop = Color(0xF5FFFFFF),
            fillBottom = Color(0xEDF0F0F5),
            specularTopRim = Color(0xF2FFFFFF),
            specularBottomCaustic = Color(0x47FFFFFF),
            outerHairline = Color(0xFFD2D2D7),
            innerRefractionRim = Color(0x70FFFFFF),
            dispersionCool = Color(0x0D007AFF),      // 5%
            dispersionWarm = Color(0x08FFFFFF),      // 3%
            shadowElevation = 15.dp
        )
    }
}

@Immutable
data class LiquidGlassLensSpec(
    val fillTop: Color,
    val fillMid: Color,
    val fillBottom: Color,
    val specularDome: Color,
    val causticGlow: Color,
    val rimTop: Color,
    val rimBottom: Color,
    val outerContour: Color,
    val dispersionCool: Color,
    val dispersionWarm: Color,
    val shadowTint: Color,
    val activeInk: Color
)

fun liquidGlassLensSpec(
    isDark: Boolean,
    mode: LiquidGlassMode
): LiquidGlassLensSpec = when (mode) {
    LiquidGlassMode.CLEAR -> if (isDark) {
        LiquidGlassLensSpec(
            fillTop = Color(0x30FFFFFF),
            fillMid = Color(0x0DFFFFFF),
            fillBottom = Color(0x1CFFFFFF),
            specularDome = Color(0x78FFFFFF),
            causticGlow = Color(0x33A8DCFF),
            rimTop = Color(0xEBFFFFFF),
            rimBottom = Color(0x52FFFFFF),
            outerContour = Color(0x38FFFFFF),
            dispersionCool = Color(0x4764D2FF),      // Refined 28% (replaces harsh 72% cyan)
            dispersionWarm = Color(0x30FFD6A5),      // Refined 19% (replaces harsh 46% orange)
            shadowTint = Color(0x47000000),
            activeInk = Color(0xFFF5F5F7)
        )
    } else {
        LiquidGlassLensSpec(
            fillTop = Color(0x8AFFFFFF),
            fillMid = Color(0x26FFFFFF),
            fillBottom = Color(0x47F5F5F7),
            specularDome = Color(0xFAFFFFFF),
            causticGlow = Color(0x26007AFF),
            rimTop = Color(0xFFFFFFFF),
            rimBottom = Color(0x66C7C7CC),
            outerContour = Color(0x24000000),
            dispersionCool = Color(0x36007AFF),      // Refined 21%
            dispersionWarm = Color(0x24FF9F0A),      // Refined 14%
            shadowTint = Color(0x2B000000),
            activeInk = Color(0xFF007AFF)            // Official Apple System Blue
        )
    }

    LiquidGlassMode.REGULAR -> if (isDark) {
        LiquidGlassLensSpec(
            fillTop = Color(0x42FFFFFF),
            fillMid = Color(0x1FFFFFFF),
            fillBottom = Color(0x29F2F2F7),
            specularDome = Color(0x5CFFFFFF),
            causticGlow = Color(0x268CC8FF),
            rimTop = Color(0xC2FFFFFF),
            rimBottom = Color(0x47FFFFFF),
            outerContour = Color(0x33FFFFFF),
            dispersionCool = Color(0x3364C2FF),      // 20%
            dispersionWarm = Color(0x21FFD8A8),      // 13%
            shadowTint = Color(0x52000000),
            activeInk = Color(0xFFF5F5F7)
        )
    } else {
        LiquidGlassLensSpec(
            fillTop = Color(0xE6FFFFFF),
            fillMid = Color(0xB8FFFFFF),
            fillBottom = Color(0xCCF5F5F7),
            specularDome = Color(0xFFFFFFFF),
            causticGlow = Color(0x1C007AFF),
            rimTop = Color(0xFFFFFFFF),
            rimBottom = Color(0x6BC7C7CC),
            outerContour = Color(0x1F000000),
            dispersionCool = Color(0x24007AFF),      // 14%
            dispersionWarm = Color(0x17FF9F0A),      // 9%
            shadowTint = Color(0x2E000000),
            activeInk = Color(0xFF007AFF)            // Official Apple System Blue
        )
    }

    LiquidGlassMode.TINTED -> if (isDark) {
        LiquidGlassLensSpec(
            fillTop = Color(0x59FFFFFF),
            fillMid = Color(0x38FFFFFF),
            fillBottom = Color(0x40E5E5EA),
            specularDome = Color(0x3DFFFFFF),
            causticGlow = Color(0x1A80C4FF),
            rimTop = Color(0xA6FFFFFF),
            rimBottom = Color(0x42FFFFFF),
            outerContour = Color(0x3DFFFFFF),
            dispersionCool = Color(0x1C64B5FF),      // 11%
            dispersionWarm = Color(0x12FFE0B2),      // 7%
            shadowTint = Color(0x61000000),
            activeInk = Color(0xFFF5F5F7)
        )
    } else {
        LiquidGlassLensSpec(
            fillTop = Color(0xFCFFFFFF),
            fillMid = Color(0xF2FFFFFF),
            fillBottom = Color(0xF5F2F2F7),
            specularDome = Color(0xFFFFFFFF),
            causticGlow = Color(0x14007AFF),
            rimTop = Color(0xFFFFFFFF),
            rimBottom = Color(0x7AC7C7CC),
            outerContour = Color(0x26000000),
            dispersionCool = Color(0x17007AFF),      // 9%
            dispersionWarm = Color(0x0DFFFFFF),      // 5%
            shadowTint = Color(0x36000000),
            activeInk = Color(0xFF0040DD)            // Official Apple Accessible Blue
        )
    }
}

// ============================================================================
// 2. LENSA GESER & BAR NAVIGASI LIQUID GLASS (LiquidGlassBottomBar.kt)
// ============================================================================

@Composable
internal fun LiquidGlassSlidingLens(
    lensSpec: LiquidGlassLensSpec,
    glassMode: LiquidGlassMode,
    isDragging: Boolean,
    refractionEnabled: Boolean,
    shape: androidx.compose.ui.graphics.Shape,
    modifier: Modifier = Modifier,
    reduceTransparency: Boolean = false
) {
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
        targetValue = if (isDragging) 1.035f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
        label = "lensDragScaleX"
    )
    val dragScaleY by animateFloatAsState(
        targetValue = if (isDragging) 1.06f else 1f,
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
 * for use inside `FloatingLiquidGlassNavBar`.
 * Keeps magnification refined (1.03x–1.10x) so labels stay crisp without jitter.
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
    val lensProximity = (1f - kotlin.math.abs(pillPosition - tabIndex.toFloat())).coerceIn(0f, 1f)
    val isSelected = if (isDragging) lensProximity >= 0.48f else tabIndex == activeIndex
    val blendFraction = if (isDragging) lensProximity else if (isSelected) 1f else 0f
    val tabInk = androidx.compose.ui.graphics.lerp(inactiveInk, activeInk, blendFraction)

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

// ============================================================================
// 3. PERMUKAAN LIQUID GLASS KAPSUL HEADER & FADE BAWAH (Ios3DSurface.kt)
// ============================================================================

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
    reduceTransparency: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val isDark = TradePulseTheme.colors.isDark
    val targetSpec = remember(isDark, glassMode) { liquidGlassSpec(isDark = isDark, mode = glassMode) }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val pressScale by animateFloatAsState(
        targetValue = if (onClick != null && isPressed) 0.975f else 1f,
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
            .shadow(
                elevation = shadowElev,
                shape = shape,
                ambientColor = if (isDark) Color(0xB3000000) else Color(0x22000000),
                spotColor = if (isDark) Color(0xCC000000) else Color(0x2B000000)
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
            LiquidGlassMode.CLEAR -> 0.22f
            LiquidGlassMode.REGULAR -> 0.42f
            LiquidGlassMode.TINTED -> 0.68f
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