package org.hack4impact.risedc.core.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Figma variables from the mockups (wiki task 7 colour table). Contrast against white unless noted.
private val BurntOrange = Color(0xFFBA3E00) // white on it 5.56:1
private val OrangeContainer = Color(0xFFFFDBCC)
private val OnOrangeContainer = Color(0xFF3A1000) // 12.96:1 on OrangeContainer
private val NeutralDarkest = Color(0xFF1F2024) // Neutral/Dark/Darkest: 16.27:1, 15.48:1 on NeutralLightLight
private val NeutralDark = Color(0xFF494A50) // Neutral/Dark/Dark: 8.83:1, 7.84:1 on HighlightLightest
private val NeutralDarkLight = Color(0xFF71727A) // Neutral/Dark/Light: 4.78:1 (outlines need 3:1)
private val NeutralLightDarkest = Color(0xFFC5C6CC) // Neutral/Light/Darkest: 1.70:1, decorative only
private val NeutralLightDark = Color(0xFFE8E9F1) // Neutral/Light/Dark
private val NeutralLightMedium = Color(0xFFF1F2F6)
private val NeutralLightLight = Color(0xFFF8F9FE) // Neutral/Light/Light: card label strip
private val HighlightLightest = Color(0xFFEAF2FF) // Highlight/Lightest: image well
private val InverseSurface = Color(0xFF2F3036)
private val InversePrimary = Color(0xFFFFB59A)

private val RiseLightColors =
    lightColorScheme(
        primary = BurntOrange,
        onPrimary = Color.White,
        primaryContainer = OrangeContainer,
        onPrimaryContainer = OnOrangeContainer,
        inversePrimary = InversePrimary,
        // Neutral secondary/tertiary so no Material default (lavender) shows through.
        secondary = NeutralDark,
        onSecondary = Color.White,
        secondaryContainer = NeutralLightDark,
        onSecondaryContainer = NeutralDarkest,
        tertiary = NeutralDark,
        onTertiary = Color.White,
        tertiaryContainer = NeutralLightDark,
        onTertiaryContainer = NeutralDarkest,
        background = Color.White,
        onBackground = NeutralDarkest,
        surface = Color.White,
        onSurface = NeutralDarkest,
        surfaceVariant = HighlightLightest,
        onSurfaceVariant = NeutralDark,
        // No tonal-elevation tint: raised surfaces stay white instead of turning orange.
        surfaceTint = Color.White,
        inverseSurface = InverseSurface,
        inverseOnSurface = NeutralLightLight,
        outline = NeutralDarkLight,
        outlineVariant = NeutralLightDarkest,
        surfaceBright = Color.White,
        surfaceDim = NeutralLightDark,
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = NeutralLightLight,
        surfaceContainer = NeutralLightLight,
        surfaceContainerHigh = NeutralLightMedium,
        surfaceContainerHighest = NeutralLightDark,
    )

/**
 * Root theme for every RISE DC app: the light scheme from the Figma mockups.
 * Text roles are at least 4.5:1 on their surfaces and `outline` at least 3:1 on white.
 * TODO(lexend): Lexend type is still to come.
 */
@Composable
fun RiseTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = RiseLightColors, content = content)
}
