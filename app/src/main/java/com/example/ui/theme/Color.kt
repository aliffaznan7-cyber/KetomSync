package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import com.example.data.model.KeyboardThemeConfig
import kotlin.math.pow

// Light Palette - Crisp Precision Slate & Cyan/Indigo
val KetomPrimaryLight = Color(0xFF3730A3)
val KetomOnPrimaryLight = Color(0xFFFFFFFF)
val KetomPrimaryContainerLight = Color(0xFFE0E7FF)
val KetomOnPrimaryContainerLight = Color(0xFF1E1B4B)

val KetomSecondaryLight = Color(0xFF0E7490)
val KetomOnSecondaryLight = Color(0xFFFFFFFF)
val KetomSecondaryContainerLight = Color(0xFFCFFAFE)
val KetomOnSecondaryContainerLight = Color(0xFF083344)

val KetomTertiaryLight = Color(0xFF6D28D9)
val KetomOnTertiaryLight = Color(0xFFFFFFFF)
val KetomTertiaryContainerLight = Color(0xFFEDE9FE)
val KetomOnTertiaryContainerLight = Color(0xFF2E1065)

val KetomBackgroundLight = Color(0xFFF4F7FB)
val KetomOnBackgroundLight = Color(0xFF0F172A)
val KetomSurfaceLight = Color(0xFFFFFFFF)
val KetomOnSurfaceLight = Color(0xFF0F172A)
val KetomSurfaceVariantLight = Color(0xFFE2E8F0)
val KetomOnSurfaceVariantLight = Color(0xFF475569)
val KetomOutlineLight = Color(0xFFCBD5E1)

// Dark Palette - Obsidian Slate & Luminous Cyan
val KetomPrimaryDark = Color(0xFF818CF8)
val KetomOnPrimaryDark = Color(0xFF0F172A)
val KetomPrimaryContainerDark = Color(0xFF312E81)
val KetomOnPrimaryContainerDark = Color(0xFFE0E7FF)

val KetomSecondaryDark = Color(0xFF22D3EE)
val KetomOnSecondaryDark = Color(0xFF083344)
val KetomSecondaryContainerDark = Color(0xFF164E63)
val KetomOnSecondaryContainerDark = Color(0xFFCFFAFE)

val KetomTertiaryDark = Color(0xFFC4B5FD)
val KetomOnTertiaryDark = Color(0xFF2E1065)
val KetomTertiaryContainerDark = Color(0xFF4C1D95)
val KetomOnTertiaryContainerDark = Color(0xFFEDE9FE)

val KetomBackgroundDark = Color(0xFF090E1A)
val KetomOnBackgroundDark = Color(0xFFF1F5F9)
val KetomSurfaceDark = Color(0xFF111827)
val KetomOnSurfaceDark = Color(0xFFF1F5F9)
val KetomSurfaceVariantDark = Color(0xFF1E293B)
val KetomOnSurfaceVariantDark = Color(0xFF94A3B8)
val KetomOutlineDark = Color(0xFF334155)

val SyncPulseCyan = Color(0xFF06B6D4)
val IncognitoAmber = Color(0xFFF59E0B)
val DeleteHighlightRose = Color(0xFFF43F5E)

private fun linearizeSrgbChannel(channel: Float): Float {
    val c = channel.coerceIn(0f, 1f)
    return if (c <= 0.03928f) {
        c / 12.92f
    } else {
        ((c + 0.055f) / 1.055f).toDouble().pow(2.4).toFloat()
    }
}

/**
 * Pure WCAG 2.1 relative luminance in `[0f, 1f]`.
 */
fun wcagRelativeLuminance(color: Color): Float {
    val r = linearizeSrgbChannel(color.red)
    val g = linearizeSrgbChannel(color.green)
    val b = linearizeSrgbChannel(color.blue)
    return (0.2126f * r + 0.7152f * g + 0.0722f * b).coerceIn(0f, 1f)
}

/**
 * Composites [foreground] over [background] using standard source-over alpha blending.
 */
fun compositeOverSurface(foreground: Color, background: Color): Color {
    val fgA = foreground.alpha.coerceIn(0f, 1f)
    if (fgA >= 0.999f) return foreground.copy(alpha = 1f)
    val bgA = background.alpha.coerceIn(0f, 1f)
    val outA = fgA + bgA * (1f - fgA)
    if (outA <= 0.0001f) return Color.Transparent
    val r = (foreground.red * fgA + background.red * bgA * (1f - fgA)) / outA
    val g = (foreground.green * fgA + background.green * bgA * (1f - fgA)) / outA
    val b = (foreground.blue * fgA + background.blue * bgA * (1f - fgA)) / outA
    return Color(red = r.coerceIn(0f, 1f), green = g.coerceIn(0f, 1f), blue = b.coerceIn(0f, 1f), alpha = outA.coerceIn(0f, 1f))
}

/**
 * WCAG 2.1 contrast ratio in `[1f, 21f]`.
 */
fun wcagContrastRatio(foreground: Color, background: Color): Float {
    val opaqueBg = background.copy(alpha = 1f)
    val resolvedFg = if (foreground.alpha < 1f) compositeOverSurface(foreground, opaqueBg) else foreground
    val l1 = wcagRelativeLuminance(resolvedFg)
    val l2 = wcagRelativeLuminance(opaqueBg)
    val lighter = maxOf(l1, l2)
    val darker = minOf(l1, l2)
    return (lighter + 0.05f) / (darker + 0.05f)
}

/**
 * Selects high-contrast foreground color based on surface relative luminance so labels & icons
 * stay legible even on extreme custom colors (pure black, pure white, bright neon yellow, deep navy).
 */
fun accessibleOnColor(
    surface: Color,
    underSurface: Color = Color.Black,
    darkCandidate: Color = Color(0xFF0F172A),
    lightCandidate: Color = Color(0xFFF8FAFC)
): Color {
    val effectiveBg = if (surface.alpha < 1f) {
        compositeOverSurface(surface, underSurface.copy(alpha = 1f))
    } else {
        surface
    }
    val lightContrast = wcagContrastRatio(lightCandidate, effectiveBg)
    val darkContrast = wcagContrastRatio(darkCandidate, effectiveBg)
    val chosen = if (lightContrast >= darkContrast) lightCandidate else darkCandidate
    val chosenContrast = maxOf(lightContrast, darkContrast)
    if (chosenContrast >= 4.5f) return chosen

    // Fallback to pure White / Black if midtone reduces slightly tinted slate contrast below AA
    val whiteContrast = wcagContrastRatio(Color.White, effectiveBg)
    val blackContrast = wcagContrastRatio(Color.Black, effectiveBg)
    val extremeWinner = if (whiteContrast >= blackContrast) Color.White else Color.Black
    return if (maxOf(whiteContrast, blackContrast) > chosenContrast) extremeWinner else chosen
}

/**
 * Produces a readable muted foreground color for secondary labels (e.g. Q–P number hints, cursor hints)
 * while maintaining at least ~3.5:1 contrast against [surface].
 */
fun accessibleSecondaryOnColor(
    primaryContent: Color,
    surface: Color,
    underSurface: Color = Color.Black
): Color {
    val effectiveBg = if (surface.alpha < 1f) {
        compositeOverSurface(surface, underSurface.copy(alpha = 1f))
    } else {
        surface
    }
    val soft = primaryContent.copy(alpha = 0.70f)
    if (wcagContrastRatio(soft, effectiveBg) >= 3.5f) return soft
    val medium = primaryContent.copy(alpha = 0.86f)
    return if (wcagContrastRatio(medium, effectiveBg) >= 3.5f) medium else primaryContent
}

/**
 * Derives a distinct tactile pressed surface color visible on any custom keycap color.
 */
fun derivePressedKeyColor(
    baseSurface: Color,
    accent: Color,
    deckSurface: Color
): Color {
    val effective = if (baseSurface.alpha < 1f) compositeOverSurface(baseSurface, deckSurface) else baseSurface
    val lum = wcagRelativeLuminance(effective)
    val targetShift = if (lum > 0.42f) {
        lerp(accent, Color.Black, 0.25f)
    } else {
        lerp(accent, Color.White, 0.22f)
    }
    val accentBlended = lerp(effective, targetShift, 0.28f)
    // Ensure pressed color noticeably differs in luminance if accent happens to match base
    return if (wcagContrastRatio(accentBlended, effective) >= 1.18f) {
        accentBlended
    } else {
        val neutralShift = if (lum > 0.42f) Color.Black else Color.White
        lerp(effective, neutralShift, 0.22f)
    }
}

/**
 * Derives a subtle 1dp border color that remains gentle yet visible on both dark and light keycaps.
 */
fun deriveSubtleKeyBorderColor(
    keySurface: Color,
    deckSurface: Color
): Color {
    val effective = if (keySurface.alpha < 1f) compositeOverSurface(keySurface, deckSurface) else keySurface
    val lum = wcagRelativeLuminance(effective)
    return if (lum < 0.35f) {
        Color.White.copy(alpha = 0.20f)
    } else {
        Color(0xFF0F172A).copy(alpha = 0.16f)
    }
}

fun formatArgbHex(argb: Int): String = String.format("#%06X", argb and 0x00FFFFFF)

@Immutable
data class KetomColorSwatch(
    val name: String,
    val argb: Int
)

val KetomBackgroundSwatches: List<KetomColorSwatch> = listOf(
    KetomColorSwatch("Obsidian", 0xFF090E1A.toInt()),
    KetomColorSwatch("AMOLED", 0xFF000000.toInt()),
    KetomColorSwatch("Slate Night", 0xFF1E293B.toInt()),
    KetomColorSwatch("Deep Navy", 0xFF0B1D3A.toInt()),
    KetomColorSwatch("Forest", 0xFF0B241E.toInt()),
    KetomColorSwatch("Soft Mist", 0xFFE9EEF5.toInt()),
    KetomColorSwatch("Paper White", 0xFFFFFFFF.toInt()),
    KetomColorSwatch("Warm Sand", 0xFFF2EDE4.toInt())
)

val KetomLetterKeySwatches: List<KetomColorSwatch> = listOf(
    KetomColorSwatch("Slate Key", 0xFF1F2937.toInt()),
    KetomColorSwatch("Carbon", 0xFF121212.toInt()),
    KetomColorSwatch("Steel Blue", 0xFF263B59.toInt()),
    KetomColorSwatch("Pine", 0xFF163830.toInt()),
    KetomColorSwatch("Crisp White", 0xFFFFFFFF.toInt()),
    KetomColorSwatch("Cloud", 0xFFF1F5F9.toInt()),
    KetomColorSwatch("Cream", 0xFFFFFBF2.toInt()),
    KetomColorSwatch("Canary", 0xFFFDE047.toInt())
)

val KetomModifierKeySwatches: List<KetomColorSwatch> = listOf(
    KetomColorSwatch("Deep Slate", 0xFF131C2E.toInt()),
    KetomColorSwatch("Onyx", 0xFF1C1C1E.toInt()),
    KetomColorSwatch("Indigo Gray", 0xFF2E3452.toInt()),
    KetomColorSwatch("Sage", 0xFF214A3E.toInt()),
    KetomColorSwatch("Cool Gray", 0xFFD6E0EC.toInt()),
    KetomColorSwatch("Stone", 0xFFE4DFD5.toInt()),
    KetomColorSwatch("Plum", 0xFF4C1D95.toInt()),
    KetomColorSwatch("Cobalt", 0xFF1D4ED8.toInt())
)

val KetomAccentSwatches: List<KetomColorSwatch> = listOf(
    KetomColorSwatch("Cyan", 0xFF06B6D4.toInt()),
    KetomColorSwatch("Indigo", 0xFF4F46E5.toInt()),
    KetomColorSwatch("Emerald", 0xFF10B981.toInt()),
    KetomColorSwatch("Amber", 0xFFF59E0B.toInt()),
    KetomColorSwatch("Rose", 0xFFF43F5E.toInt()),
    KetomColorSwatch("Violet", 0xFF8B5CF6.toInt()),
    KetomColorSwatch("Neon Lime", 0xFFA3E635.toInt()),
    KetomColorSwatch("Jet Black", 0xFF0F172A.toInt())
)

@Immutable
data class KetomThemePreset(
    val id: String,
    val label: String,
    val config: KeyboardThemeConfig
)

val KetomCuratedThemePresets: List<KetomThemePreset> = listOf(
    KetomThemePreset(
        id = "midnight_cyan",
        label = "Midnight Cyan",
        config = KeyboardThemeConfig(
            keyboardBackgroundArgb = 0xFF090E1A.toInt(),
            letterKeyArgb = 0xFF1B2436.toInt(),
            modifierKeyArgb = 0xFF121A2B.toInt(),
            accentArgb = 0xFF06B6D4.toInt(),
            keyCornerRadiusDp = 10f,
            showKeyBorder = false,
            showNumberHints = true
        )
    ),
    KetomThemePreset(
        id = "paper_minimal",
        label = "Paper Light",
        config = KeyboardThemeConfig(
            keyboardBackgroundArgb = 0xFFE9EEF5.toInt(),
            letterKeyArgb = 0xFFFFFFFF.toInt(),
            modifierKeyArgb = 0xFFD5DFEB.toInt(),
            accentArgb = 0xFF3730A3.toInt(),
            keyCornerRadiusDp = 10f,
            showKeyBorder = true,
            showNumberHints = true
        )
    ),
    KetomThemePreset(
        id = "amoled_neon",
        label = "AMOLED Lime",
        config = KeyboardThemeConfig(
            keyboardBackgroundArgb = 0xFF000000.toInt(),
            letterKeyArgb = 0xFF121212.toInt(),
            modifierKeyArgb = 0xFF1D1D20.toInt(),
            accentArgb = 0xFFA3E635.toInt(),
            keyCornerRadiusDp = 12f,
            showKeyBorder = true,
            showNumberHints = true
        )
    ),
    KetomThemePreset(
        id = "emerald_terminal",
        label = "Forest Slate",
        config = KeyboardThemeConfig(
            keyboardBackgroundArgb = 0xFF0B241E.toInt(),
            letterKeyArgb = 0xFF163830.toInt(),
            modifierKeyArgb = 0xFF0F2C25.toInt(),
            accentArgb = 0xFF10B981.toInt(),
            keyCornerRadiusDp = 4f,
            showKeyBorder = true,
            showNumberHints = true
        )
    ),
    KetomThemePreset(
        id = "high_contrast",
        label = "High Contrast",
        config = KeyboardThemeConfig(
            keyboardBackgroundArgb = 0xFF000000.toInt(),
            letterKeyArgb = 0xFF000000.toInt(),
            modifierKeyArgb = 0xFF18181B.toInt(),
            accentArgb = 0xFFFDE047.toInt(),
            keyCornerRadiusDp = 6f,
            showKeyBorder = true,
            showNumberHints = true
        )
    )
)

fun ketomAccentSwatchArgb(): Int = SyncPulseCyan.toArgb()
