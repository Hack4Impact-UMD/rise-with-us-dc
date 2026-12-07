package org.hack4impact.risedc.core.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import org.hack4impact.risedc.core.ui.resources.Res
import org.hack4impact.risedc.core.ui.resources.afacad_semibold
import org.hack4impact.risedc.core.ui.resources.lexend_bold
import org.hack4impact.risedc.core.ui.resources.lexend_light
import org.hack4impact.risedc.core.ui.resources.lexend_medium
import org.hack4impact.risedc.core.ui.resources.lexend_regular
import org.hack4impact.risedc.core.ui.resources.lexend_semibold
import org.jetbrains.compose.resources.Font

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

/**
 * The grey button fill, for `RiseButtonStyle.Secondary`, with Figma's white label. Figma's grey is
 * #9294A1 (Neutral/Dark/Lightest), but white on it is 3.01:1, below WCAG AA; this is the same hue a
 * shade darker, where white is 4.64:1. It also fills the grey "+" badges. It has no role in the
 * Material color scheme, so it lives here beside the palette.
 */
val SecondaryButtonColor = Color(0xFF717483)

/** Trip headings and progress fill. */
val RiseNavy = Color(0xFF2A2D41)

/** Trip instruction text and the Listen button. */
val RiseSlate = Color(0xFF595D72)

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
 * Root theme for every RISE DC app, Transit included: the light scheme from the Figma mockups.
 * Text roles are at least 4.5:1 on their surfaces and `outline` at least 3:1 on white.
 *
 * Interim: design rule 4 asks for a high-contrast dark theme, and adopting the mockups' light theme
 * still needs a decision page (wiki `open-questions.md`, "Mockup theme vs design rule 4"). Until then
 * this follows the Figma, as task 16 allows.
 * Every text style is set in Lexend, the Figma typeface.
 */
@Composable
fun RiseTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = RiseLightColors, typography = riseTypography(), content = content)
}

/** Lexend, the Figma typeface: static weights (light to bold) cut from the variable font (SIL OFL 1.1). */
@Composable
fun LexendFontFamily(): FontFamily = FontFamily(
    Font(Res.font.lexend_light, FontWeight.Light),
    Font(Res.font.lexend_regular, FontWeight.Normal),
    Font(Res.font.lexend_medium, FontWeight.Medium),
    Font(Res.font.lexend_semibold, FontWeight.SemiBold),
    Font(Res.font.lexend_bold, FontWeight.Bold),
)

/** Afacad SemiBold, which Figma uses only for Edit Cookbook's "Add New Recipe" label (SIL OFL 1.1). */
@Composable
fun AfacadFontFamily(): FontFamily = FontFamily(Font(Res.font.afacad_semibold, FontWeight.SemiBold))

/** Material's type scale (sizes and weights unchanged) in Lexend; built once per font family. */
@Composable
private fun riseTypography(): Typography {
    val lexend = LexendFontFamily()
    return remember(lexend) { lexendTypography(lexend) }
}

private fun lexendTypography(lexend: FontFamily): Typography = with(Typography()) {
    copy(
        displayLarge = displayLarge.copy(fontFamily = lexend),
        displayMedium = displayMedium.copy(fontFamily = lexend),
        displaySmall = displaySmall.copy(fontFamily = lexend),
        headlineLarge = headlineLarge.copy(fontFamily = lexend),
        headlineMedium = headlineMedium.copy(fontFamily = lexend),
        headlineSmall = headlineSmall.copy(fontFamily = lexend),
        titleLarge = titleLarge.copy(fontFamily = lexend),
        titleMedium = titleMedium.copy(fontFamily = lexend),
        titleSmall = titleSmall.copy(fontFamily = lexend),
        bodyLarge = bodyLarge.copy(fontFamily = lexend),
        bodyMedium = bodyMedium.copy(fontFamily = lexend),
        bodySmall = bodySmall.copy(fontFamily = lexend),
        labelLarge = labelLarge.copy(fontFamily = lexend),
        labelMedium = labelMedium.copy(fontFamily = lexend),
        labelSmall = labelSmall.copy(fontFamily = lexend),
    )
}
