package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.example.data.model.KeyboardThemeConfig
import com.example.data.model.ThemeMode

private val DarkColorScheme = darkColorScheme(
    primary = KetomPrimaryDark,
    onPrimary = KetomOnPrimaryDark,
    primaryContainer = KetomPrimaryContainerDark,
    onPrimaryContainer = KetomOnPrimaryContainerDark,
    secondary = KetomSecondaryDark,
    onSecondary = KetomOnSecondaryDark,
    secondaryContainer = KetomSecondaryContainerDark,
    onSecondaryContainer = KetomOnSecondaryContainerDark,
    tertiary = KetomTertiaryDark,
    onTertiary = KetomOnTertiaryDark,
    tertiaryContainer = KetomTertiaryContainerDark,
    onTertiaryContainer = KetomOnTertiaryContainerDark,
    background = KetomBackgroundDark,
    onBackground = KetomOnBackgroundDark,
    surface = KetomSurfaceDark,
    onSurface = KetomOnSurfaceDark,
    surfaceVariant = KetomSurfaceVariantDark,
    onSurfaceVariant = KetomOnSurfaceVariantDark,
    outline = KetomOutlineDark
)

private val LightColorScheme = lightColorScheme(
    primary = KetomPrimaryLight,
    onPrimary = KetomOnPrimaryLight,
    primaryContainer = KetomPrimaryContainerLight,
    onPrimaryContainer = KetomOnPrimaryContainerLight,
    secondary = KetomSecondaryLight,
    onSecondary = KetomOnSecondaryLight,
    secondaryContainer = KetomSecondaryContainerLight,
    onSecondaryContainer = KetomOnSecondaryContainerLight,
    tertiary = KetomTertiaryLight,
    onTertiary = KetomOnTertiaryLight,
    tertiaryContainer = KetomTertiaryContainerLight,
    onTertiaryContainer = KetomOnTertiaryContainerLight,
    background = KetomBackgroundLight,
    onBackground = KetomOnBackgroundLight,
    surface = KetomSurfaceLight,
    onSurface = KetomOnSurfaceLight,
    surfaceVariant = KetomSurfaceVariantLight,
    onSurfaceVariant = KetomOnSurfaceVariantLight,
    outline = KetomOutlineLight
)

@Immutable
data class KetomSurfaceTokens(
    val keyboardDeck: Color,
    val onKeyboardDeck: Color,
    val onKeyboardDeckMuted: Color,
    val keycapStandard: Color,
    val onKeycapStandard: Color,
    val numberHintText: Color,
    val keycapModifier: Color,
    val onKeycapModifier: Color,
    val keycapPressed: Color,
    val onKeycapPressed: Color,
    val keycapAccent: Color,
    val onKeycapAccent: Color,
    val keycapBorder: Color,
    val showKeyBorder: Boolean,
    val keyCornerRadiusDp: Float?,
    val showNumberHints: Boolean,
    val keyTouchAnimationsEnabled: Boolean = true,
    val incognitoAccent: Color,
    val syncAccent: Color,
    val deleteHighlight: Color
)

val LocalKetomTokens = staticCompositionLocalOf {
    KetomSurfaceTokens(
        keyboardDeck = Color(0xFF0E1525),
        onKeyboardDeck = KetomOnSurfaceDark,
        onKeyboardDeckMuted = KetomOnSurfaceVariantDark,
        keycapStandard = Color(0xFF1E293B),
        onKeycapStandard = KetomOnSurfaceDark,
        numberHintText = KetomOnSurfaceVariantDark.copy(alpha = 0.7f),
        keycapModifier = Color(0xFF162033),
        onKeycapModifier = KetomOnSurfaceDark,
        keycapPressed = Color(0xFF334155),
        onKeycapPressed = KetomOnSurfaceDark,
        keycapAccent = KetomPrimaryContainerDark,
        onKeycapAccent = KetomOnPrimaryContainerDark,
        keycapBorder = Color.White.copy(alpha = 0.18f),
        showKeyBorder = false,
        keyCornerRadiusDp = null,
        showNumberHints = true,
        keyTouchAnimationsEnabled = true,
        incognitoAccent = IncognitoAmber,
        syncAccent = SyncPulseCyan,
        deleteHighlight = DeleteHighlightRose
    )
}

/**
 * Pure deterministic resolver merging Material 3 System/Dynamic palette with user-selected
 * keyboard overrides and WCAG relative luminance foreground contrast calculation.
 */
fun resolveKetomSurfaceTokens(
    colorScheme: ColorScheme,
    darkTheme: Boolean,
    customTheme: KeyboardThemeConfig = KeyboardThemeConfig(),
    keyTouchAnimationsEnabled: Boolean = true
): KetomSurfaceTokens {
    val defaultDeck = if (darkTheme) colorScheme.surfaceContainerLowest else colorScheme.surfaceContainerLow
    val defaultLetter = if (darkTheme) colorScheme.surfaceContainerHigh else colorScheme.surfaceContainerLowest
    val defaultModifier = if (darkTheme) colorScheme.surfaceContainer else colorScheme.surfaceContainerHigh

    val keyboardDeck = customTheme.keyboardBackgroundArgb?.let(::Color) ?: defaultDeck
    val keycapStandard = customTheme.letterKeyArgb?.let(::Color) ?: defaultLetter
    val keycapModifier = customTheme.modifierKeyArgb?.let(::Color) ?: defaultModifier

    val customAccent = customTheme.accentArgb?.let(::Color)
    val keycapAccent = customAccent ?: colorScheme.primaryContainer
    val onKeycapAccent = if (customAccent != null) {
        accessibleOnColor(customAccent, underSurface = keyboardDeck)
    } else {
        colorScheme.onPrimaryContainer
    }
    val syncAccent = customAccent ?: colorScheme.secondary

    val onKeyboardDeck = if (customTheme.keyboardBackgroundArgb != null) {
        accessibleOnColor(keyboardDeck)
    } else {
        colorScheme.onSurface
    }
    val onKeyboardDeckMuted = if (customTheme.keyboardBackgroundArgb != null) {
        accessibleSecondaryOnColor(onKeyboardDeck, keyboardDeck)
    } else {
        colorScheme.onSurfaceVariant
    }

    val onKeycapStandard = if (customTheme.letterKeyArgb != null || customTheme.keyboardBackgroundArgb != null) {
        accessibleOnColor(keycapStandard, underSurface = keyboardDeck)
    } else {
        colorScheme.onSurface
    }
    val numberHintText = if (customTheme.letterKeyArgb != null || customTheme.keyboardBackgroundArgb != null) {
        accessibleSecondaryOnColor(onKeycapStandard, keycapStandard, underSurface = keyboardDeck)
    } else {
        colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
    }

    val onKeycapModifier = if (customTheme.modifierKeyArgb != null || customTheme.keyboardBackgroundArgb != null) {
        accessibleOnColor(keycapModifier, underSurface = keyboardDeck)
    } else {
        colorScheme.onSurface
    }

    val keycapPressed = if (customTheme.hasCustomPaletteOverrides) {
        derivePressedKeyColor(
            baseSurface = keycapStandard,
            accent = syncAccent,
            deckSurface = keyboardDeck
        )
    } else {
        colorScheme.primaryContainer
    }
    val onKeycapPressed = if (customTheme.hasCustomPaletteOverrides) {
        accessibleOnColor(keycapPressed, underSurface = keyboardDeck)
    } else {
        colorScheme.onPrimaryContainer
    }

    val keycapBorder = deriveSubtleKeyBorderColor(
        keySurface = keycapStandard,
        deckSurface = keyboardDeck
    )

    return KetomSurfaceTokens(
        keyboardDeck = keyboardDeck,
        onKeyboardDeck = onKeyboardDeck,
        onKeyboardDeckMuted = onKeyboardDeckMuted,
        keycapStandard = keycapStandard,
        onKeycapStandard = onKeycapStandard,
        numberHintText = numberHintText,
        keycapModifier = keycapModifier,
        onKeycapModifier = onKeycapModifier,
        keycapPressed = keycapPressed,
        onKeycapPressed = onKeycapPressed,
        keycapAccent = keycapAccent,
        onKeycapAccent = onKeycapAccent,
        keycapBorder = keycapBorder,
        showKeyBorder = customTheme.showKeyBorder,
        keyCornerRadiusDp = customTheme.keyCornerRadiusDp,
        showNumberHints = customTheme.showNumberHints,
        keyTouchAnimationsEnabled = keyTouchAnimationsEnabled,
        incognitoAccent = IncognitoAmber,
        syncAccent = syncAccent,
        deleteHighlight = DeleteHighlightRose
    )
}

fun minimumKeyboardContrastRatio(tokens: KetomSurfaceTokens): Float {
    val letterRatio = wcagContrastRatio(tokens.onKeycapStandard, compositeOverSurface(tokens.keycapStandard, tokens.keyboardDeck))
    val modRatio = wcagContrastRatio(tokens.onKeycapModifier, compositeOverSurface(tokens.keycapModifier, tokens.keyboardDeck))
    val accentRatio = wcagContrastRatio(tokens.onKeycapAccent, compositeOverSurface(tokens.keycapAccent, tokens.keyboardDeck))
    return minOf(letterRatio, modRatio, accentRatio)
}

@Composable
fun rememberKetomColorScheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = true
): Pair<ColorScheme, Boolean> {
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }
    return colorScheme to darkTheme
}

@Composable
fun KetomSyncTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = true,
    customTheme: KeyboardThemeConfig = KeyboardThemeConfig(),
    keyTouchAnimationsEnabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val (colorScheme, darkTheme) = rememberKetomColorScheme(
        themeMode = themeMode,
        dynamicColor = dynamicColor
    )

    val tokens = remember(colorScheme, darkTheme, customTheme, keyTouchAnimationsEnabled) {
        resolveKetomSurfaceTokens(
            colorScheme = colorScheme,
            darkTheme = darkTheme,
            customTheme = customTheme,
            keyTouchAnimationsEnabled = keyTouchAnimationsEnabled
        )
    }

    CompositionLocalProvider(LocalKetomTokens provides tokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
