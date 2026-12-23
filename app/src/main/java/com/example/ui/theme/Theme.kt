package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private const val THEME_ANIMATION_MS = 260

@Immutable
data class VinetaExtendedColors(
    val backgroundGradientTop: Color,
    val backgroundGradientBottom: Color,
    val reflectionFadeColor: Color,
    val emptyIllustrationBackdrop: Color,
    val cardShadowColor: Color,
    val focusedCardElevation: Dp,
    val unfocusedCardElevation: Dp,
    val coverOverlayScrim: Color,
    val coverOverlayText: Color,
    val coverOverlayAccent: Color,
    val bookmarkRibbon: Color
)

private val DarkExtendedColors = VinetaExtendedColors(
    backgroundGradientTop = ObsidianBackgroundTop,
    backgroundGradientBottom = ObsidianBackgroundBottom,
    reflectionFadeColor = ObsidianBackground,
    emptyIllustrationBackdrop = Color.Transparent,
    cardShadowColor = Color.Black,
    focusedCardElevation = 24.dp,
    unfocusedCardElevation = 8.dp,
    coverOverlayScrim = ObsidianBackground.copy(alpha = 0.78f),
    coverOverlayText = WarmIvory,
    coverOverlayAccent = AmberGold,
    bookmarkRibbon = BookmarkRed
)

private val LightExtendedColors = VinetaExtendedColors(
    backgroundGradientTop = DayBackgroundTop,
    backgroundGradientBottom = DayBackgroundBottom,
    reflectionFadeColor = DayBackground,
    emptyIllustrationBackdrop = DaySurfaceElevated.copy(alpha = 0.75f),
    cardShadowColor = DayShadow,
    focusedCardElevation = 14.dp,
    unfocusedCardElevation = 5.dp,
    coverOverlayScrim = ObsidianBackground.copy(alpha = 0.80f),
    coverOverlayText = WarmIvory,
    coverOverlayAccent = AmberGold,
    bookmarkRibbon = BookmarkRed
)

private val LocalVinetaExtendedColors = staticCompositionLocalOf { DarkExtendedColors }

private val VinetaDarkColorScheme = darkColorScheme(
    primary = AmberGold,
    onPrimary = Color(0xFF1A1205),
    primaryContainer = AmberGoldContainerDark,
    onPrimaryContainer = AmberGold,
    secondary = SlateMuted,
    onSecondary = ObsidianBackground,
    secondaryContainer = ObsidianSurfaceElevated,
    onSecondaryContainer = WarmIvory,
    tertiary = AmberGoldMuted,
    background = ObsidianBackground,
    onBackground = WarmIvory,
    surface = ObsidianSurface,
    onSurface = WarmIvory,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = SlateMuted,
    surfaceContainerLowest = Color(0xFF07080B),
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceElevated,
    surfaceContainerHigh = ObsidianSurfaceHighlight,
    outline = SlateBorder,
    outlineVariant = Color(0xFF1F2534),
    inverseSurface = WarmIvory,
    inverseOnSurface = ObsidianBackground,
    inversePrimary = DayAmberAccent,
    error = CoralError,
    onError = Color(0xFF280808)
)

private val VinetaLightColorScheme = lightColorScheme(
    primary = DayAmberAccent,
    onPrimary = Color.White,
    primaryContainer = DayAmberContainer,
    onPrimaryContainer = DayOnAmberContainer,
    secondary = DayMuted,
    onSecondary = Color.White,
    secondaryContainer = DaySurfaceElevated,
    onSecondaryContainer = DayInk,
    tertiary = DayAmberMuted,
    background = DayBackground,
    onBackground = DayInk,
    surface = DaySurface,
    onSurface = DayInk,
    surfaceVariant = DaySurfaceElevated,
    onSurfaceVariant = DayMuted,
    surfaceContainerLowest = DaySurface,
    surfaceContainerLow = DayBackground,
    surfaceContainer = DaySurfaceElevated,
    surfaceContainerHigh = DaySurfaceHighlight,
    outline = DayBorder,
    outlineVariant = DayBorderSubtle,
    inverseSurface = ObsidianSurfaceElevated,
    inverseOnSurface = WarmIvory,
    inversePrimary = AmberGold,
    error = DayError,
    onError = Color.White
)

object VinetaTheme {
    val extendedColors: VinetaExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalVinetaExtendedColors.current
}

@Composable
private fun animateColor(target: Color, label: String): Color {
    val animated by animateColorAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = THEME_ANIMATION_MS),
        label = label
    )
    return animated
}

@Composable
private fun animateDp(target: Dp, label: String): Dp {
    val animated by animateDpAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = THEME_ANIMATION_MS),
        label = label
    )
    return animated
}

@Composable
fun VinetaTheme(
    isLightTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val targetScheme = if (isLightTheme) VinetaLightColorScheme else VinetaDarkColorScheme
    val targetExtended = if (isLightTheme) LightExtendedColors else DarkExtendedColors

    val animatedScheme: ColorScheme = targetScheme.copy(
        primary = animateColor(targetScheme.primary, "primary"),
        onPrimary = animateColor(targetScheme.onPrimary, "onPrimary"),
        primaryContainer = animateColor(targetScheme.primaryContainer, "primaryContainer"),
        onPrimaryContainer = animateColor(targetScheme.onPrimaryContainer, "onPrimaryContainer"),
        secondary = animateColor(targetScheme.secondary, "secondary"),
        onSecondary = animateColor(targetScheme.onSecondary, "onSecondary"),
        secondaryContainer = animateColor(targetScheme.secondaryContainer, "secondaryContainer"),
        onSecondaryContainer = animateColor(targetScheme.onSecondaryContainer, "onSecondaryContainer"),
        tertiary = animateColor(targetScheme.tertiary, "tertiary"),
        background = animateColor(targetScheme.background, "background"),
        onBackground = animateColor(targetScheme.onBackground, "onBackground"),
        surface = animateColor(targetScheme.surface, "surface"),
        onSurface = animateColor(targetScheme.onSurface, "onSurface"),
        surfaceVariant = animateColor(targetScheme.surfaceVariant, "surfaceVariant"),
        onSurfaceVariant = animateColor(targetScheme.onSurfaceVariant, "onSurfaceVariant"),
        surfaceContainerLowest = animateColor(targetScheme.surfaceContainerLowest, "surfaceContainerLowest"),
        surfaceContainerLow = animateColor(targetScheme.surfaceContainerLow, "surfaceContainerLow"),
        surfaceContainer = animateColor(targetScheme.surfaceContainer, "surfaceContainer"),
        surfaceContainerHigh = animateColor(targetScheme.surfaceContainerHigh, "surfaceContainerHigh"),
        outline = animateColor(targetScheme.outline, "outline"),
        outlineVariant = animateColor(targetScheme.outlineVariant, "outlineVariant"),
        inverseSurface = animateColor(targetScheme.inverseSurface, "inverseSurface"),
        inverseOnSurface = animateColor(targetScheme.inverseOnSurface, "inverseOnSurface"),
        inversePrimary = animateColor(targetScheme.inversePrimary, "inversePrimary"),
        error = animateColor(targetScheme.error, "error"),
        onError = animateColor(targetScheme.onError, "onError")
    )

    val animatedExtended = targetExtended.copy(
        backgroundGradientTop = animateColor(targetExtended.backgroundGradientTop, "bgTop"),
        backgroundGradientBottom = animateColor(targetExtended.backgroundGradientBottom, "bgBottom"),
        reflectionFadeColor = animateColor(targetExtended.reflectionFadeColor, "reflectionFade"),
        emptyIllustrationBackdrop = animateColor(targetExtended.emptyIllustrationBackdrop, "emptyBackdrop"),
        cardShadowColor = animateColor(targetExtended.cardShadowColor, "cardShadow"),
        focusedCardElevation = animateDp(targetExtended.focusedCardElevation, "focusedElevation"),
        unfocusedCardElevation = animateDp(targetExtended.unfocusedCardElevation, "unfocusedElevation")
    )

    CompositionLocalProvider(LocalVinetaExtendedColors provides animatedExtended) {
        MaterialTheme(
            colorScheme = animatedScheme,
            typography = VinetaTypography,
            content = content
        )
    }
}
