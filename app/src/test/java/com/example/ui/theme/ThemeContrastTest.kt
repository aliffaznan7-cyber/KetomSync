package com.example.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.example.data.model.KeyShapePreset
import com.example.data.model.KeyboardThemeConfig
import com.example.data.model.MAX_KEY_CORNER_RADIUS_DP
import com.example.data.model.MIN_KEY_CORNER_RADIUS_DP
import com.example.data.model.clampKeyCornerRadiusDp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeContrastTest {

    @Test
    fun accessibleOnColor_maintainsWcagContrastAcrossExtremeBackgrounds() {
        val extremeBackgrounds = listOf(
            Color.Black,
            Color.White,
            Color(0xFFFDE047), // Bright Neon Yellow
            Color(0xFFA3E635), // Neon Lime
            Color(0xFF06B6D4), // Cyan
            Color(0xFF0B1D3A), // Deep Navy
            Color(0xFF808080), // Neutral Midtone Gray
            Color(0xFFF43F5E)  // Vibrant Rose
        )

        extremeBackgrounds.forEach { bg ->
            val fg = accessibleOnColor(bg)
            val ratio = wcagContrastRatio(fg, bg)
            assertTrue("Expected >= 4.5:1 contrast on $bg, got $ratio", ratio >= 4.5f)
        }
    }

    @Test
    fun resolveKetomSurfaceTokens_computesReadableTokensAndDerivesPressedAndBorder() {
        val customConfig = KeyboardThemeConfig(
            keyboardBackgroundArgb = 0xFF000000.toInt(),
            letterKeyArgb = 0xFFFDE047.toInt(), // Neon yellow keys on AMOLED black deck
            modifierKeyArgb = 0xFF0F172A.toInt(),
            accentArgb = 0xFF06B6D4.toInt(),
            keyCornerRadiusDp = 16f,
            showKeyBorder = true,
            showNumberHints = false
        )

        val tokens = resolveKetomSurfaceTokens(
            colorScheme = darkColorScheme(),
            darkTheme = true,
            customTheme = customConfig
        )

        assertEquals(Color(0xFF000000), tokens.keyboardDeck)
        assertEquals(Color(0xFFFDE047), tokens.keycapStandard)
        assertEquals(Color(0xFF0F172A), tokens.keycapModifier)
        assertEquals(Color(0xFF06B6D4), tokens.keycapAccent)
        assertEquals(Color(0xFF06B6D4), tokens.syncAccent)
        assertEquals(16f, tokens.keyCornerRadiusDp)
        assertTrue(tokens.showKeyBorder)
        assertFalse(tokens.showNumberHints)

        // Neon yellow keys get dark ink; obsidian modifier keys get light ink
        assertTrue(wcagContrastRatio(tokens.onKeycapStandard, tokens.keycapStandard) >= 10f)
        assertTrue(wcagContrastRatio(tokens.onKeycapModifier, tokens.keycapModifier) >= 10f)
        assertTrue(wcagContrastRatio(tokens.onKeycapAccent, tokens.keycapAccent) >= 4.5f)
        assertTrue(wcagContrastRatio(tokens.keycapPressed, tokens.keycapStandard) >= 1.15f)
    }

    @Test
    fun resolveKetomSurfaceTokens_defaultConfigPreservesDynamicLightAndDarkBase() {
        val lightScheme = lightColorScheme()
        val darkScheme = darkColorScheme()

        val lightTokens = resolveKetomSurfaceTokens(
            colorScheme = lightScheme,
            darkTheme = false,
            customTheme = KeyboardThemeConfig()
        )
        val darkTokens = resolveKetomSurfaceTokens(
            colorScheme = darkScheme,
            darkTheme = true,
            customTheme = KeyboardThemeConfig()
        )

        assertEquals(lightScheme.surfaceContainerLow, lightTokens.keyboardDeck)
        assertEquals(lightScheme.surfaceContainerLowest, lightTokens.keycapStandard)
        assertEquals(darkScheme.surfaceContainerLowest, darkTokens.keyboardDeck)
        assertEquals(darkScheme.surfaceContainerHigh, darkTokens.keycapStandard)
        assertNull(lightTokens.keyCornerRadiusDp)
        assertFalse(lightTokens.showKeyBorder)
        assertTrue(lightTokens.showNumberHints)
    }

    @Test
    fun cornerRadiusClampingAndPresets_matchExpectedBounds() {
        assertEquals(MIN_KEY_CORNER_RADIUS_DP, clampKeyCornerRadiusDp(-12f), 0.001f)
        assertEquals(MAX_KEY_CORNER_RADIUS_DP, clampKeyCornerRadiusDp(42f), 0.001f)
        assertEquals(KeyShapePreset.ADAPTIVE, KeyShapePreset.matchingPreset(null))
        assertEquals(KeyShapePreset.SHARP, KeyShapePreset.matchingPreset(4f))
        assertEquals(KeyShapePreset.ROUNDED, KeyShapePreset.matchingPreset(10f))
        assertEquals(KeyShapePreset.PILL, KeyShapePreset.matchingPreset(16f))
    }

    @Test
    fun resolveKetomSurfaceTokens_propagatesKeyTouchAnimationsToggleWithoutAlteringContrast() {
        val scheme = darkColorScheme()
        val enabledTokens = resolveKetomSurfaceTokens(
            colorScheme = scheme,
            darkTheme = true,
            customTheme = KeyboardThemeConfig(),
            keyTouchAnimationsEnabled = true
        )
        val disabledTokens = resolveKetomSurfaceTokens(
            colorScheme = scheme,
            darkTheme = true,
            customTheme = KeyboardThemeConfig(),
            keyTouchAnimationsEnabled = false
        )

        assertTrue(enabledTokens.keyTouchAnimationsEnabled)
        assertFalse(disabledTokens.keyTouchAnimationsEnabled)
        assertEquals(enabledTokens.keycapStandard, disabledTokens.keycapStandard)
        assertEquals(enabledTokens.onKeycapStandard, disabledTokens.onKeycapStandard)
        assertEquals(enabledTokens.keycapPressed, disabledTokens.keycapPressed)
    }
}
