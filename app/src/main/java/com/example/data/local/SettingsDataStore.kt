package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.DEFAULT_KEYBOARD_HEIGHT_SCALE
import com.example.data.model.KeyboardLayoutMode
import com.example.data.model.KeyboardThemeConfig
import com.example.data.model.RetentionPolicy
import com.example.data.model.ThemeMode
import com.example.data.model.UndoAutoClearPolicy
import com.example.data.model.clampKeyCornerRadiusDp
import com.example.data.model.clampKeyboardHeightScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

private val Context.ketomPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ketomsync_preferences"
)

data class KetomSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColorEnabled: Boolean = true,
    val keyboardTheme: KeyboardThemeConfig = KeyboardThemeConfig(),
    val keyTouchAnimationsEnabled: Boolean = true,
    val hapticEnabled: Boolean = true,
    val hapticStrength: Float = 0.7f,
    val hapticDurationMs: Int = 14,
    val keyboardLayoutMode: KeyboardLayoutMode = KeyboardLayoutMode.STANDARD,
    val oneHandedWidthFraction: Float = 0.75f,
    val floatingWidthDp: Float = 360f,
    val floatingHeightDp: Float = 270f,
    val floatingOffsetX: Float = 24f,
    val floatingOffsetY: Float = -36f,
    val phoneKeyboardHeightScale: Float = DEFAULT_KEYBOARD_HEIGHT_SCALE,
    val tabletKeyboardHeightScale: Float = DEFAULT_KEYBOARD_HEIGHT_SCALE,
    val retentionPolicy: RetentionPolicy = RetentionPolicy.TWENTY_FOUR_HOURS,
    val undoEnabled: Boolean = true,
    val undoAutoClearPolicy: UndoAutoClearPolicy = UndoAutoClearPolicy.FIVE_MINUTES,
    val autoCapitalize: Boolean = true,
    val incognitoMode: Boolean = false,
    val crossDeviceSyncEnabled: Boolean = true
)

class SettingsDataStore(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val CUSTOM_BG_ARGB = intPreferencesKey("custom_theme_bg_argb")
        val CUSTOM_LETTER_ARGB = intPreferencesKey("custom_theme_letter_argb")
        val CUSTOM_MODIFIER_ARGB = intPreferencesKey("custom_theme_modifier_argb")
        val CUSTOM_ACCENT_ARGB = intPreferencesKey("custom_theme_accent_argb")
        val KEY_CORNER_RADIUS_DP = floatPreferencesKey("custom_theme_corner_radius_dp")
        val SHOW_KEY_BORDER = booleanPreferencesKey("custom_theme_show_key_border")
        val SHOW_NUMBER_HINTS = booleanPreferencesKey("custom_theme_show_number_hints")
        val KEY_TOUCH_ANIMATIONS_ENABLED = booleanPreferencesKey("key_touch_animations_enabled")
        val HAPTIC_ENABLED = booleanPreferencesKey("haptic_enabled")
        val HAPTIC_STRENGTH = floatPreferencesKey("haptic_strength")
        val HAPTIC_DURATION_MS = intPreferencesKey("haptic_duration_ms")
        val LAYOUT_MODE = stringPreferencesKey("keyboard_layout_mode")
        val ONE_HANDED_FRACTION = floatPreferencesKey("one_handed_fraction")
        val FLOATING_WIDTH_DP = floatPreferencesKey("floating_width_dp")
        val FLOATING_HEIGHT_DP = floatPreferencesKey("floating_height_dp")
        val FLOATING_OFFSET_X = floatPreferencesKey("floating_offset_x")
        val FLOATING_OFFSET_Y = floatPreferencesKey("floating_offset_y")
        val PHONE_HEIGHT_SCALE = floatPreferencesKey("phone_keyboard_height_scale")
        val TABLET_HEIGHT_SCALE = floatPreferencesKey("tablet_keyboard_height_scale")
        val RETENTION_POLICY = stringPreferencesKey("retention_policy")
        val UNDO_ENABLED = booleanPreferencesKey("undo_enabled")
        val UNDO_AUTO_CLEAR = stringPreferencesKey("undo_auto_clear_policy")
        val AUTO_CAPITALIZE = booleanPreferencesKey("auto_capitalize")
        val INCOGNITO_MODE = booleanPreferencesKey("incognito_mode")
        val CROSS_DEVICE_SYNC = booleanPreferencesKey("cross_device_sync")
    }

    val settingsFlow: Flow<KetomSettings> = context.ketomPrefsDataStore.data.map { prefs ->
        KetomSettings(
            themeMode = ThemeMode.fromWire(prefs[Keys.THEME_MODE]),
            dynamicColorEnabled = prefs[Keys.DYNAMIC_COLOR] ?: true,
            keyboardTheme = KeyboardThemeConfig(
                keyboardBackgroundArgb = prefs[Keys.CUSTOM_BG_ARGB],
                letterKeyArgb = prefs[Keys.CUSTOM_LETTER_ARGB],
                modifierKeyArgb = prefs[Keys.CUSTOM_MODIFIER_ARGB],
                accentArgb = prefs[Keys.CUSTOM_ACCENT_ARGB],
                keyCornerRadiusDp = prefs[Keys.KEY_CORNER_RADIUS_DP]?.let(::clampKeyCornerRadiusDp),
                showKeyBorder = prefs[Keys.SHOW_KEY_BORDER] ?: false,
                showNumberHints = prefs[Keys.SHOW_NUMBER_HINTS] ?: true
            ),
            keyTouchAnimationsEnabled = prefs[Keys.KEY_TOUCH_ANIMATIONS_ENABLED] ?: true,
            hapticEnabled = prefs[Keys.HAPTIC_ENABLED] ?: true,
            hapticStrength = (prefs[Keys.HAPTIC_STRENGTH] ?: 0.7f).coerceIn(0.1f, 1.0f),
            hapticDurationMs = (prefs[Keys.HAPTIC_DURATION_MS] ?: 14).coerceIn(1, 50),
            keyboardLayoutMode = KeyboardLayoutMode.fromWire(prefs[Keys.LAYOUT_MODE]),
            oneHandedWidthFraction = (prefs[Keys.ONE_HANDED_FRACTION] ?: 0.75f).coerceIn(0.65f, 0.85f),
            floatingWidthDp = (prefs[Keys.FLOATING_WIDTH_DP] ?: 360f).coerceIn(280f, 720f),
            floatingHeightDp = (prefs[Keys.FLOATING_HEIGHT_DP] ?: 270f).coerceIn(210f, 460f),
            floatingOffsetX = prefs[Keys.FLOATING_OFFSET_X] ?: 24f,
            floatingOffsetY = prefs[Keys.FLOATING_OFFSET_Y] ?: -36f,
            phoneKeyboardHeightScale = clampKeyboardHeightScale(
                prefs[Keys.PHONE_HEIGHT_SCALE] ?: DEFAULT_KEYBOARD_HEIGHT_SCALE
            ),
            tabletKeyboardHeightScale = clampKeyboardHeightScale(
                prefs[Keys.TABLET_HEIGHT_SCALE] ?: DEFAULT_KEYBOARD_HEIGHT_SCALE
            ),
            retentionPolicy = RetentionPolicy.fromWire(prefs[Keys.RETENTION_POLICY]),
            undoEnabled = prefs[Keys.UNDO_ENABLED] ?: true,
            undoAutoClearPolicy = UndoAutoClearPolicy.fromWire(prefs[Keys.UNDO_AUTO_CLEAR]),
            autoCapitalize = prefs[Keys.AUTO_CAPITALIZE] ?: true,
            incognitoMode = prefs[Keys.INCOGNITO_MODE] ?: false,
            crossDeviceSyncEnabled = prefs[Keys.CROSS_DEVICE_SYNC] ?: true
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        withContext(Dispatchers.IO) {
            context.ketomPrefsDataStore.edit { it[Keys.THEME_MODE] = mode.wireValue }
        }
    }

    suspend fun setDynamicColorEnabled(enabled: Boolean) {
        withContext(Dispatchers.IO) {
            context.ketomPrefsDataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
        }
    }

    suspend fun setCustomKeyboardBackgroundColor(argb: Int?) {
        withContext(Dispatchers.IO) {
            context.ketomPrefsDataStore.edit { prefs ->
                if (argb == null) prefs.remove(Keys.CUSTOM_BG_ARGB) else prefs[Keys.CUSTOM_BG_ARGB] = argb
            }
        }
    }

    suspend fun setCustomLetterKeyColor(argb: Int?) {
        withContext(Dispatchers.IO) {
            context.ketomPrefsDataStore.edit { prefs ->
                if (argb == null) prefs.remove(Keys.CUSTOM_LETTER_ARGB) else prefs[Keys.CUSTOM_LETTER_ARGB] = argb
            }
        }
    }

    suspend fun setCustomModifierKeyColor(argb: Int?) {
        withContext(Dispatchers.IO) {
            context.ketomPrefsDataStore.edit { prefs ->
                if (argb == null) prefs.remove(Keys.CUSTOM_MODIFIER_ARGB) else prefs[Keys.CUSTOM_MODIFIER_ARGB] = argb
            }
        }
    }

    suspend fun setCustomAccentColor(argb: Int?) {
        withContext(Dispatchers.IO) {
            context.ketomPrefsDataStore.edit { prefs ->
                if (argb == null) prefs.remove(Keys.CUSTOM_ACCENT_ARGB) else prefs[Keys.CUSTOM_ACCENT_ARGB] = argb
            }
        }
    }

    suspend fun setKeyCornerRadiusDp(radiusDp: Float?) {
        withContext(Dispatchers.IO) {
            context.ketomPrefsDataStore.edit { prefs ->
                if (radiusDp == null) {
                    prefs.remove(Keys.KEY_CORNER_RADIUS_DP)
                } else {
                    prefs[Keys.KEY_CORNER_RADIUS_DP] = clampKeyCornerRadiusDp(radiusDp)
                }
            }
        }
    }

    suspend fun setShowKeyBorder(enabled: Boolean) {
        withContext(Dispatchers.IO) {
            context.ketomPrefsDataStore.edit { it[Keys.SHOW_KEY_BORDER] = enabled }
        }
    }

    suspend fun setShowNumberHints(visible: Boolean) {
        withContext(Dispatchers.IO) {
            context.ketomPrefsDataStore.edit { it[Keys.SHOW_NUMBER_HINTS] = visible }
        }
    }

    suspend fun applyKeyboardThemeConfig(config: KeyboardThemeConfig) {
        withContext(Dispatchers.IO) {
            context.ketomPrefsDataStore.edit { prefs ->
                if (config.keyboardBackgroundArgb == null) {
                    prefs.remove(Keys.CUSTOM_BG_ARGB)
                } else {
                    prefs[Keys.CUSTOM_BG_ARGB] = config.keyboardBackgroundArgb
                }
                if (config.letterKeyArgb == null) {
                    prefs.remove(Keys.CUSTOM_LETTER_ARGB)
                } else {
                    prefs[Keys.CUSTOM_LETTER_ARGB] = config.letterKeyArgb
                }
                if (config.modifierKeyArgb == null) {
                    prefs.remove(Keys.CUSTOM_MODIFIER_ARGB)
                } else {
                    prefs[Keys.CUSTOM_MODIFIER_ARGB] = config.modifierKeyArgb
                }
                if (config.accentArgb == null) {
                    prefs.remove(Keys.CUSTOM_ACCENT_ARGB)
                } else {
                    prefs[Keys.CUSTOM_ACCENT_ARGB] = config.accentArgb
                }
                if (config.keyCornerRadiusDp == null) {
                    prefs.remove(Keys.KEY_CORNER_RADIUS_DP)
                } else {
                    prefs[Keys.KEY_CORNER_RADIUS_DP] = clampKeyCornerRadiusDp(config.keyCornerRadiusDp)
                }
                prefs[Keys.SHOW_KEY_BORDER] = config.showKeyBorder
                prefs[Keys.SHOW_NUMBER_HINTS] = config.showNumberHints
            }
        }
    }

    suspend fun resetKeyboardThemeToDefault() {
        withContext(Dispatchers.IO) {
            context.ketomPrefsDataStore.edit { prefs ->
                prefs[Keys.THEME_MODE] = ThemeMode.SYSTEM.wireValue
                prefs[Keys.DYNAMIC_COLOR] = true
                prefs.remove(Keys.CUSTOM_BG_ARGB)
                prefs.remove(Keys.CUSTOM_LETTER_ARGB)
                prefs.remove(Keys.CUSTOM_MODIFIER_ARGB)
                prefs.remove(Keys.CUSTOM_ACCENT_ARGB)
                prefs.remove(Keys.KEY_CORNER_RADIUS_DP)
                prefs[Keys.SHOW_KEY_BORDER] = false
                prefs[Keys.SHOW_NUMBER_HINTS] = true
            }
        }
    }

    suspend fun setKeyTouchAnimationsEnabled(enabled: Boolean) {
        withContext(Dispatchers.IO) {
            context.ketomPrefsDataStore.edit { it[Keys.KEY_TOUCH_ANIMATIONS_ENABLED] = enabled }
        }
    }

    suspend fun setHapticEnabled(enabled: Boolean) {
        context.ketomPrefsDataStore.edit { it[Keys.HAPTIC_ENABLED] = enabled }
    }

    suspend fun setHapticStrength(strength: Float) {
        context.ketomPrefsDataStore.edit { it[Keys.HAPTIC_STRENGTH] = strength.coerceIn(0.1f, 1.0f) }
    }

    suspend fun setHapticDurationMs(durationMs: Int) {
        context.ketomPrefsDataStore.edit { it[Keys.HAPTIC_DURATION_MS] = durationMs.coerceIn(1, 50) }
    }

    suspend fun setHapticConfig(enabled: Boolean, strength: Float, durationMs: Int) {
        context.ketomPrefsDataStore.edit {
            it[Keys.HAPTIC_ENABLED] = enabled
            it[Keys.HAPTIC_STRENGTH] = strength.coerceIn(0.1f, 1.0f)
            it[Keys.HAPTIC_DURATION_MS] = durationMs.coerceIn(1, 50)
        }
    }

    suspend fun setKeyboardLayoutMode(mode: KeyboardLayoutMode) {
        context.ketomPrefsDataStore.edit { it[Keys.LAYOUT_MODE] = mode.wireValue }
    }

    suspend fun setFloatingDimensions(widthDp: Float, heightDp: Float) {
        context.ketomPrefsDataStore.edit {
            it[Keys.FLOATING_WIDTH_DP] = widthDp.coerceIn(280f, 720f)
            it[Keys.FLOATING_HEIGHT_DP] = heightDp.coerceIn(210f, 460f)
        }
    }

    suspend fun setFloatingOffset(offsetX: Float, offsetY: Float) {
        context.ketomPrefsDataStore.edit {
            it[Keys.FLOATING_OFFSET_X] = offsetX
            it[Keys.FLOATING_OFFSET_Y] = offsetY
        }
    }

    suspend fun setPhoneKeyboardHeightScale(scale: Float) {
        context.ketomPrefsDataStore.edit {
            it[Keys.PHONE_HEIGHT_SCALE] = clampKeyboardHeightScale(scale)
        }
    }

    suspend fun setTabletKeyboardHeightScale(scale: Float) {
        context.ketomPrefsDataStore.edit {
            it[Keys.TABLET_HEIGHT_SCALE] = clampKeyboardHeightScale(scale)
        }
    }

    suspend fun setKeyboardHeightScale(isTablet: Boolean, scale: Float) {
        if (isTablet) {
            setTabletKeyboardHeightScale(scale)
        } else {
            setPhoneKeyboardHeightScale(scale)
        }
    }

    suspend fun setRetentionPolicy(policy: RetentionPolicy) {
        context.ketomPrefsDataStore.edit { it[Keys.RETENTION_POLICY] = policy.wireValue }
    }

    suspend fun setUndoEnabled(enabled: Boolean) {
        context.ketomPrefsDataStore.edit { it[Keys.UNDO_ENABLED] = enabled }
    }

    suspend fun setUndoAutoClearPolicy(policy: UndoAutoClearPolicy) {
        context.ketomPrefsDataStore.edit { it[Keys.UNDO_AUTO_CLEAR] = policy.wireValue }
    }

    suspend fun setAutoCapitalize(enabled: Boolean) {
        context.ketomPrefsDataStore.edit { it[Keys.AUTO_CAPITALIZE] = enabled }
    }

    suspend fun setIncognitoMode(enabled: Boolean) {
        context.ketomPrefsDataStore.edit { it[Keys.INCOGNITO_MODE] = enabled }
    }

    suspend fun setCrossDeviceSyncEnabled(enabled: Boolean) {
        context.ketomPrefsDataStore.edit { it[Keys.CROSS_DEVICE_SYNC] = enabled }
    }
}
