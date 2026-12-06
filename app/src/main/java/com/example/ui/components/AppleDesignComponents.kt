package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.TradePulseMotion
import com.example.ui.theme.TradePulseTheme
import com.example.ui.theme.rememberPrefersReducedMotion
import com.example.util.rememberTactileHaptics

// ============================================================================
// 1. SF SYMBOLS-ALIGNED ICON ARCHITECTURE
// ============================================================================

/**
 * Canonical Apple SF Symbol catalog mapped to precision Compose vectors or custom Canvas glyphs
 * so icon semantics, optical weights, and accessibility remain consistent across Android.
 */
enum class AppleSymbolName(val sfSymbolId: String) {
    CHEVRON_BACKWARD("chevron.backward"),
    CHEVRON_FORWARD("chevron.forward"),
    GEARSHAPE_FILL("gearshape.fill"),
    GAUGE_NEEDLE("gauge.with.needle"),
    CHART_LINE("chart.xyaxis.line"),
    MAGNIFYING_GLASS("magnifyingglass"),
    BELL_FILL("bell.fill"),
    BOOKMARK("bookmark"),
    BOOKMARK_FILL("bookmark.fill"),
    PLUS_CIRCLE_FILL("plus.circle.fill"),
    ARROW_CLOCKWISE("arrow.clockwise"),
    CHECKMARK_CIRCLE_FILL("checkmark.circle.fill"),
    XMARK_CIRCLE_FILL("xmark.circle.fill")
}

/**
 * Mirrors Apple SF Symbols rendering modes (`Monochrome`, `Hierarchical`, `Palette`).
 */
enum class AppleSymbolRenderingMode {
    MONOCHROME,
    HIERARCHICAL,
    PALETTE
}

/**
 * Mirrors Apple SF Symbols optical scales (`Small`, `Medium`, `Large`).
 */
enum class AppleSymbolScale(val sizeDp: Dp) {
    SMALL(15.dp),
    MEDIUM(19.dp),
    LARGE(23.dp)
}

/**
 * Renders a semantic SF Symbol glyph with optical scale, rendering mode, and accessibility support.
 */
@Composable
fun AppleSymbol(
    symbol: AppleSymbolName,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    scale: AppleSymbolScale = AppleSymbolScale.MEDIUM,
    renderingMode: AppleSymbolRenderingMode = AppleSymbolRenderingMode.MONOCHROME,
    primaryTint: Color = TradePulseTheme.appleColors.systemBlue,
    secondaryTint: Color = primaryTint.copy(alpha = 0.28f)
) {
    val resolvedPrimary = when (renderingMode) {
        AppleSymbolRenderingMode.MONOCHROME -> primaryTint
        AppleSymbolRenderingMode.HIERARCHICAL -> primaryTint
        AppleSymbolRenderingMode.PALETTE -> primaryTint
    }
    val containerTint = when (renderingMode) {
        AppleSymbolRenderingMode.MONOCHROME -> Color.Transparent
        AppleSymbolRenderingMode.HIERARCHICAL -> primaryTint.copy(alpha = 0.14f)
        AppleSymbolRenderingMode.PALETTE -> secondaryTint
    }

    val containerMod = if (renderingMode != AppleSymbolRenderingMode.MONOCHROME) {
        modifier
            .size(scale.sizeDp + 12.dp)
            .clip(CircleShape)
            .background(containerTint)
            .testTag("apple_symbol_${symbol.name.lowercase()}")
    } else {
        modifier.testTag("apple_symbol_${symbol.name.lowercase()}")
    }

    Box(
        modifier = containerMod,
        contentAlignment = Alignment.Center
    ) {
        when (symbol) {
            AppleSymbolName.CHEVRON_BACKWARD -> AppleChevronLeftIcon(
                tint = resolvedPrimary,
                size = scale.sizeDp,
                modifier = if (contentDescription != null) {
                    Modifier.semantics { this.contentDescription = contentDescription }
                } else Modifier
            )

            AppleSymbolName.CHEVRON_FORWARD -> AppleChevronRightIcon(
                tint = resolvedPrimary,
                size = scale.sizeDp,
                modifier = if (contentDescription != null) {
                    Modifier.semantics { this.contentDescription = contentDescription }
                } else Modifier
            )

            AppleSymbolName.GEARSHAPE_FILL -> AppleSettingsGearIcon(
                tint = resolvedPrimary,
                contentDescription = contentDescription,
                size = scale.sizeDp
            )

            AppleSymbolName.GAUGE_NEEDLE -> AppleGaugeIcon(
                tint = resolvedPrimary,
                size = scale.sizeDp,
                modifier = if (contentDescription != null) {
                    Modifier.semantics { this.contentDescription = contentDescription }
                } else Modifier
            )

            else -> {
                val vector: ImageVector = when (symbol) {
                    AppleSymbolName.CHART_LINE -> Icons.AutoMirrored.Rounded.ShowChart
                    AppleSymbolName.MAGNIFYING_GLASS -> Icons.Rounded.Search
                    AppleSymbolName.BELL_FILL -> Icons.Rounded.Notifications
                    AppleSymbolName.BOOKMARK -> Icons.Rounded.BookmarkBorder
                    AppleSymbolName.BOOKMARK_FILL -> Icons.Rounded.Bookmark
                    AppleSymbolName.PLUS_CIRCLE_FILL -> Icons.Rounded.AddCircle
                    AppleSymbolName.ARROW_CLOCKWISE -> Icons.Rounded.Refresh
                    AppleSymbolName.CHECKMARK_CIRCLE_FILL -> Icons.Rounded.CheckCircle
                    AppleSymbolName.XMARK_CIRCLE_FILL -> Icons.Rounded.Cancel
                    else -> Icons.AutoMirrored.Rounded.ShowChart
                }
                Icon(
                    imageVector = vector,
                    contentDescription = contentDescription,
                    tint = resolvedPrimary,
                    modifier = Modifier.size(scale.sizeDp)
                )
            }
        }
    }
}

// ============================================================================
// 2. PLATFORM-SPECIFIC APPLE BUTTON STYLES
// ============================================================================

/**
 * Mirrors Apple HIG iOS Button Styles:
 * - [PLAIN]: Borderless accent text/icon button (UIKit `.plain()` / SwiftUI `.borderless`)
 * - [GRAY]: Subtle `tertiarySystemFill` container with accent label (UIKit `.gray()`)
 * - [TINTED]: Soft 15% accent-tinted container with accent label (UIKit `.tinted()` / SwiftUI `.bordered`)
 * - [FILLED]: High-emphasis solid accent fill with white label (UIKit `.filled()` / SwiftUI `.borderedProminent`)
 * - [DESTRUCTIVE]: Solid `systemRed` destructive confirmation CTA
 */
enum class AppleButtonStyle {
    PLAIN,
    GRAY,
    TINTED,
    FILLED,
    DESTRUCTIVE
}

enum class AppleButtonSize {
    SMALL,
    MEDIUM,
    LARGE
}

enum class AppleButtonShape {
    ROUNDED,
    CAPSULE
}

/**
 * Native Apple HIG Button implementing official UIKit / SwiftUI visual styles,
 * continuous corner radii, spring press physics, haptic feedback, and 48dp minimum touch targets.
 */
@Composable
fun AppleButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: AppleButtonStyle = AppleButtonStyle.FILLED,
    size: AppleButtonSize = AppleButtonSize.MEDIUM,
    shape: AppleButtonShape = AppleButtonShape.ROUNDED,
    leadingSymbol: AppleSymbolName? = null,
    accentColor: Color = TradePulseTheme.appleColors.systemBlue,
    enabled: Boolean = true,
    fullWidth: Boolean = false
) {
    val appleColors = TradePulseTheme.appleColors
    val spacing = TradePulseTheme.spacing
    val appleType = TradePulseTheme.appleTypography
    val haptics = rememberTactileHaptics()
    val prefersReducedMotion = rememberPrefersReducedMotion()

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && enabled && !prefersReducedMotion) 0.97f else 1f,
        animationSpec = TradePulseMotion.tactileSpring(),
        label = "apple_button_scale"
    )
    val pressAlpha by animateFloatAsState(
        targetValue = when {
            !enabled -> 0.38f
            isPressed && style == AppleButtonStyle.PLAIN -> 0.45f
            isPressed -> 0.84f
            else -> 1f
        },
        animationSpec = TradePulseMotion.quickFade(110),
        label = "apple_button_alpha"
    )

    val resolvedBg = when (style) {
        AppleButtonStyle.PLAIN -> Color.Transparent
        AppleButtonStyle.GRAY -> appleColors.tertiarySystemFill
        AppleButtonStyle.TINTED -> accentColor.copy(alpha = if (appleColors.isDark) 0.22f else 0.14f)
        AppleButtonStyle.FILLED -> accentColor
        AppleButtonStyle.DESTRUCTIVE -> appleColors.systemRed
    }
    val resolvedFg = when (style) {
        AppleButtonStyle.PLAIN, AppleButtonStyle.GRAY, AppleButtonStyle.TINTED -> accentColor
        AppleButtonStyle.FILLED, AppleButtonStyle.DESTRUCTIVE -> Color.White
    }

    val visualHeight = when (size) {
        AppleButtonSize.SMALL -> spacing.buttonHeightSmall
        AppleButtonSize.MEDIUM -> spacing.buttonHeightMedium
        AppleButtonSize.LARGE -> spacing.buttonHeightLarge
    }
    val horizontalPad = when (size) {
        AppleButtonSize.SMALL -> spacing.buttonHorizontalPaddingSmall
        AppleButtonSize.MEDIUM -> spacing.buttonHorizontalPaddingMedium
        AppleButtonSize.LARGE -> spacing.buttonHorizontalPaddingLarge
    }
    val cornerShape = when (shape) {
        AppleButtonShape.CAPSULE -> CircleShape
        AppleButtonShape.ROUNDED -> RoundedCornerShape(
            when (size) {
                AppleButtonSize.SMALL -> spacing.buttonCornerSmall
                AppleButtonSize.MEDIUM -> spacing.buttonCornerMedium
                AppleButtonSize.LARGE -> spacing.buttonCornerLarge
            }
        )
    }
    val labelStyle = when (size) {
        AppleButtonSize.SMALL -> appleType.subheadline.copy(fontWeight = FontWeight.SemiBold)
        AppleButtonSize.MEDIUM -> appleType.callout.copy(fontWeight = FontWeight.SemiBold)
        AppleButtonSize.LARGE -> appleType.headline
    }
    val iconScale = when (size) {
        AppleButtonSize.SMALL -> AppleSymbolScale.SMALL
        AppleButtonSize.MEDIUM -> AppleSymbolScale.MEDIUM
        AppleButtonSize.LARGE -> AppleSymbolScale.MEDIUM
    }

    Box(
        modifier = modifier
            .then(if (fullWidth) Modifier.fillMaxWidth() else Modifier)
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
                alpha = pressAlpha
            }
            .clip(cornerShape)
            .background(resolvedBg)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    haptics.tap()
                    onClick()
                }
            )
            .heightIn(min = visualHeight)
            .padding(horizontal = horizontalPad)
            .testTag("apple_button_${style.name.lowercase()}"),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.iconTextGap, Alignment.CenterHorizontally)
        ) {
            if (leadingSymbol != null) {
                AppleSymbol(
                    symbol = leadingSymbol,
                    contentDescription = null,
                    scale = iconScale,
                    primaryTint = resolvedFg
                )
            }
            Text(
                text = text,
                style = labelStyle,
                color = resolvedFg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// ============================================================================
// 3. STANDARD APPLE NAVIGATION BAR (INLINE & COLLAPSING LARGE TITLE)
// ============================================================================

enum class AppleNavigationBarMode {
    INLINE,
    LARGE_TITLE
}

/**
 * Native Apple HIG Navigation Bar supporting:
 * - **Inline Mode** (44pt bar height, centered 17pt `Headline` title, leading Back chevron + label, trailing actions)
 * - **Large Title Mode** (34pt bold `LargeTitle` that collapses cleanly into the inline bar when scrolled)
 * - Translucent chrome surface with hairline 0.5dp bottom separator when content scrolls underneath
 * - Full `statusBarsPadding()` safe-area compliance
 */
@Composable
fun AppleNavigationBar(
    title: String,
    modifier: Modifier = Modifier,
    mode: AppleNavigationBarMode = AppleNavigationBarMode.INLINE,
    isScrolled: Boolean = false,
    backLabel: String? = null,
    onBackClick: (() -> Unit)? = null,
    trailingActions: (@Composable RowScope.() -> Unit)? = null
) {
    val appleColors = TradePulseTheme.appleColors
    val spacing = TradePulseTheme.spacing
    val appleType = TradePulseTheme.appleTypography
    val haptics = rememberTactileHaptics()

    val showInlineTitle = mode == AppleNavigationBarMode.INLINE || isScrolled
    val showLargeTitle = mode == AppleNavigationBarMode.LARGE_TITLE && !isScrolled
    val barBackground = if (isScrolled || mode == AppleNavigationBarMode.INLINE) {
        appleColors.systemBackground.copy(alpha = if (appleColors.isDark) 0.88f else 0.92f)
    } else {
        Color.Transparent
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(barBackground)
            .statusBarsPadding()
            .testTag("apple_navigation_bar")
    ) {
        // Standard 44pt Inline Navigation Row
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = spacing.navBarInlineHeight)
                .padding(horizontal = spacing.xs),
            contentAlignment = Alignment.Center
        ) {
            // Leading iOS Back Action (Chevron + Optional Parent Label)
            if (onBackClick != null) {
                Row(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(role = Role.Button) {
                            haptics.tap()
                            onBackClick()
                        }
                        .padding(horizontal = spacing.xs, vertical = spacing.xxs)
                        .testTag("apple_nav_back_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    AppleSymbol(
                        symbol = AppleSymbolName.CHEVRON_BACKWARD,
                        contentDescription = backLabel ?: "Back",
                        scale = AppleSymbolScale.MEDIUM,
                        primaryTint = appleColors.systemBlue
                    )
                    if (!backLabel.isNullOrBlank()) {
                        Text(
                            text = backLabel,
                            style = appleType.body,
                            color = appleColors.systemBlue,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Centered Inline Headline Title (17pt Semibold)
            androidx.compose.animation.AnimatedVisibility(
                visible = showInlineTitle,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 76.dp)
            ) {
                Text(
                    text = title,
                    style = appleType.headline,
                    color = appleColors.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("apple_nav_inline_title")
                )
            }

            // Trailing Action Cluster
            if (trailingActions != null) {
                Row(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = spacing.xxs)
                        .testTag("apple_nav_trailing_actions"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.xxs),
                    content = trailingActions
                )
            }
        }

        // Collapsing Large Title Row (34pt Bold)
        AnimatedVisibility(visible = showLargeTitle) {
            Text(
                text = title,
                style = appleType.largeTitle,
                color = appleColors.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = spacing.screenMarginCompact,
                        end = spacing.screenMarginCompact,
                        top = spacing.xxs,
                        bottom = spacing.sm
                    )
                    .testTag("apple_nav_large_title")
            )
        }

        // Hairline 0.5dp Bottom Separator (visible on scroll or inline bars)
        if (isScrolled || mode == AppleNavigationBarMode.INLINE) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = appleColors.separator,
                modifier = Modifier.alpha(if (isScrolled) 1f else 0.6f)
            )
        }
    }
}
