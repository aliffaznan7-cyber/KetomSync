package com.example.ui.screens

import android.os.Build
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.auth.GoogleAuthHelper
import com.example.data.model.KeyShapePreset
import com.example.data.model.KeyboardHeightPreset
import com.example.data.model.KeyboardLayoutMode
import com.example.data.model.KeyboardThemeConfig
import com.example.data.model.MAX_KEYBOARD_HEIGHT_SCALE
import com.example.data.model.MAX_KEY_CORNER_RADIUS_DP
import com.example.data.model.MIN_KEYBOARD_HEIGHT_SCALE
import com.example.data.model.MIN_KEY_CORNER_RADIUS_DP
import com.example.data.model.RetentionPolicy
import com.example.data.model.ThemeMode
import com.example.data.model.UndoAutoClearPolicy
import com.example.data.model.clampKeyCornerRadiusDp
import com.example.data.util.HapticFeedbackHelper
import com.example.keyboard.OtpNotificationAccessHelper
import com.example.ui.theme.KetomAccentSwatches
import com.example.ui.theme.KetomBackgroundSwatches
import com.example.ui.theme.KetomColorSwatch
import com.example.ui.theme.KetomCuratedThemePresets
import com.example.ui.theme.KetomLetterKeySwatches
import com.example.ui.theme.KetomModifierKeySwatches
import com.example.ui.theme.KetomSurfaceTokens
import com.example.ui.theme.accessibleOnColor
import com.example.ui.theme.formatArgbHex
import com.example.ui.theme.minimumKeyboardContrastRatio
import com.example.ui.theme.rememberKetomColorScheme
import com.example.ui.theme.resolveKetomSurfaceTokens
import com.example.ui.viewmodel.KetomViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlin.math.abs
import kotlin.math.roundToInt

private data class HapticIntensityPreset(
    val id: String,
    val label: String,
    val strength: Float,
    val durationMs: Int
)

private val hapticIntensityPresets = listOf(
    HapticIntensityPreset("light", "Light", 0.35f, 8),
    HapticIntensityPreset("balanced", "Balanced", 0.70f, 14),
    HapticIntensityPreset("crisp", "Crisp", 0.88f, 18),
    HapticIntensityPreset("heavy", "Heavy", 1.00f, 26)
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: KetomViewModel,
    onSignedOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val haptics = remember(context) { HapticFeedbackHelper(context) }
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val userEmail = Firebase.auth.currentUser?.email ?: "Signed in"
    var isOtpListenerEnabled by remember {
        mutableStateOf(OtpNotificationAccessHelper.isNotificationAccessEnabled(context))
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        isOtpListenerEnabled = OtpNotificationAccessHelper.isNotificationAccessEnabled(context)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Appearance & Dynamic Coloring + Keyboard Theme Customizer
        item {
            val keyboardTheme = settings.keyboardTheme
            val (activeScheme, isDarkScheme) = rememberKetomColorScheme(
                themeMode = settings.themeMode,
                dynamicColor = settings.dynamicColorEnabled
            )
            val previewTokens = remember(
                activeScheme,
                isDarkScheme,
                keyboardTheme,
                settings.keyTouchAnimationsEnabled
            ) {
                resolveKetomSurfaceTokens(
                    colorScheme = activeScheme,
                    darkTheme = isDarkScheme,
                    customTheme = keyboardTheme,
                    keyTouchAnimationsEnabled = settings.keyTouchAnimationsEnabled
                )
            }

            SettingsSectionCard(
                icon = Icons.Default.ColorLens,
                title = "Appearance & Keyboard Theme",
                modifier = Modifier.widthIn(max = 820.dp)
            ) {
                Text(
                    text = "Theme Synchronization",
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { viewModel.setThemeMode(mode) },
                            label = { Text(mode.label) }
                        )
                    }
                }
                SettingsToggleRow(
                    title = "Android Wallpaper Dynamic Color",
                    subtitle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        "Adapt keyboard and companion surfaces to Material You wallpaper"
                    } else {
                        "Requires Android 12+ (uses KetomSync palette on older OS)"
                    },
                    checked = settings.dynamicColorEnabled,
                    onCheckedChange = viewModel::setDynamicColor,
                    testTag = "dynamic_color_switch"
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                KeyboardThemePreviewCard(
                    tokens = previewTokens,
                    showNumberHints = keyboardTheme.showNumberHints
                )

                Text(
                    text = "Quick Keyboard Presets",
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !keyboardTheme.hasAnyCustomOverride && settings.dynamicColorEnabled,
                        onClick = viewModel::resetKeyboardThemeToDefault,
                        label = { Text("Default / Dynamic") },
                        modifier = Modifier.testTag("theme_preset_default")
                    )
                    KetomCuratedThemePresets.forEach { preset ->
                        FilterChip(
                            selected = keyboardTheme == preset.config,
                            onClick = { viewModel.applyKeyboardThemePreset(preset.config) },
                            label = { Text(preset.label) },
                            modifier = Modifier.testTag("theme_preset_${preset.id}")
                        )
                    }
                }

                ThemeColorChannelRow(
                    title = "Keyboard Background",
                    selectedArgb = keyboardTheme.keyboardBackgroundArgb,
                    autoFallbackArgb = previewTokens.keyboardDeck.toArgb(),
                    swatches = KetomBackgroundSwatches,
                    onSelectArgb = viewModel::setCustomKeyboardBackgroundColor,
                    testTagPrefix = "theme_bg"
                )
                ThemeColorChannelRow(
                    title = "Letter Keys",
                    selectedArgb = keyboardTheme.letterKeyArgb,
                    autoFallbackArgb = previewTokens.keycapStandard.toArgb(),
                    swatches = KetomLetterKeySwatches,
                    onSelectArgb = viewModel::setCustomLetterKeyColor,
                    testTagPrefix = "theme_letter"
                )
                ThemeColorChannelRow(
                    title = "Action & Modifier Keys (⇧ ⌫ ↵ ?123)",
                    selectedArgb = keyboardTheme.modifierKeyArgb,
                    autoFallbackArgb = previewTokens.keycapModifier.toArgb(),
                    swatches = KetomModifierKeySwatches,
                    onSelectArgb = viewModel::setCustomModifierKeyColor,
                    testTagPrefix = "theme_modifier"
                )
                ThemeColorChannelRow(
                    title = "Accent & Active Gesture Color",
                    selectedArgb = keyboardTheme.accentArgb,
                    autoFallbackArgb = previewTokens.syncAccent.toArgb(),
                    swatches = KetomAccentSwatches,
                    onSelectArgb = viewModel::setCustomAccentColor,
                    testTagPrefix = "theme_accent"
                )

                KeyShapeRadiusControl(
                    cornerRadiusDp = keyboardTheme.keyCornerRadiusDp,
                    onRadiusChange = viewModel::setKeyCornerRadiusDp
                )

                SettingsToggleRow(
                    title = "Subtle Keycap Borders",
                    subtitle = "Add a crisp contrast-aware outline around every keycap",
                    checked = keyboardTheme.showKeyBorder,
                    onCheckedChange = viewModel::setShowKeyBorder,
                    testTag = "show_key_border_switch"
                )
                SettingsToggleRow(
                    title = "Show Q–P Number Hints",
                    subtitle = "Display 1–0 superscript hints on the top row (pull-down gesture always stays active)",
                    checked = keyboardTheme.showNumberHints,
                    onCheckedChange = viewModel::setShowNumberHints,
                    testTag = "show_number_hints_switch"
                )
                SettingsToggleRow(
                    title = "Key Touch Animations",
                    subtitle = "Smooth scale and highlight transitions on key presses using GPU graphicsLayer",
                    checked = settings.keyTouchAnimationsEnabled,
                    onCheckedChange = viewModel::setKeyTouchAnimationsEnabled,
                    testTag = "key_touch_animations_switch"
                )

                OutlinedButton(
                    onClick = viewModel::resetKeyboardThemeToDefault,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reset_keyboard_theme_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.RestartAlt,
                        contentDescription = null,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                    Text("Reset to Default / Dynamic")
                }
            }
        }

        // Tactile & Haptic Intensity Controls (Saved via DataStore -> Applied in KetomKeyboardController)
        item {
            SettingsSectionCard(
                icon = Icons.Default.Vibration,
                title = "Haptic Intensity & Tactile Feel",
                modifier = Modifier.widthIn(max = 820.dp)
            ) {
                SettingsToggleRow(
                    title = "Keypress & Gesture Haptics",
                    subtitle = "Vibrate on key taps, backspace word delete, and 12dp cursor steps",
                    checked = settings.hapticEnabled,
                    onCheckedChange = { enabled ->
                        viewModel.setHapticEnabled(enabled)
                        if (enabled) {
                            haptics.pulse(true, settings.hapticStrength, settings.hapticDurationMs)
                        }
                    },
                    testTag = "haptics_switch"
                )
                Text(
                    text = "Intensity Presets",
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    hapticIntensityPresets.forEach { preset ->
                        val isSelected = settings.hapticEnabled &&
                            abs(settings.hapticStrength - preset.strength) < 0.03f &&
                            settings.hapticDurationMs == preset.durationMs
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                viewModel.applyHapticPreset(preset.strength, preset.durationMs)
                                haptics.pulse(true, preset.strength, preset.durationMs)
                            },
                            label = { Text(preset.label) },
                            modifier = Modifier.testTag("haptic_preset_${preset.id}")
                        )
                    }
                }
                Column {
                    val strengthPct = (settings.hapticStrength * 100).roundToInt()
                    val intensityDescriptor = when {
                        !settings.hapticEnabled -> "Off"
                        strengthPct < 40 -> "Light"
                        strengthPct < 75 -> "Balanced"
                        strengthPct < 95 -> "Firm"
                        else -> "Max"
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Keypress Intensity", style = MaterialTheme.typography.labelLarge)
                        Text(
                            "$strengthPct% • $intensityDescriptor",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = settings.hapticStrength,
                        onValueChange = viewModel::setHapticStrength,
                        onValueChangeFinished = {
                            haptics.pulse(
                                enabled = settings.hapticEnabled,
                                strength = settings.hapticStrength,
                                durationMs = settings.hapticDurationMs
                            )
                        },
                        valueRange = 0.1f..1.0f,
                        enabled = settings.hapticEnabled,
                        modifier = Modifier.testTag("haptic_strength_slider")
                    )
                }
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Pulse Duration (1–50 ms)", style = MaterialTheme.typography.labelLarge)
                        Text(
                            "${settings.hapticDurationMs} ms",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = settings.hapticDurationMs.toFloat(),
                        onValueChange = { viewModel.setHapticDurationMs(it.roundToInt().coerceIn(1, 50)) },
                        onValueChangeFinished = {
                            haptics.pulse(
                                enabled = settings.hapticEnabled,
                                strength = settings.hapticStrength,
                                durationMs = settings.hapticDurationMs
                            )
                        },
                        valueRange = 1f..50f,
                        steps = 48,
                        enabled = settings.hapticEnabled,
                        modifier = Modifier.testTag("haptic_duration_slider")
                    )
                }
                HapticKeyPreviewRow(
                    enabled = settings.hapticEnabled,
                    strength = settings.hapticStrength,
                    durationMs = settings.hapticDurationMs,
                    haptics = haptics
                )
            }
        }

        // Ergonomics & Input Layout
        item {
            SettingsSectionCard(
                icon = Icons.Default.Keyboard,
                title = "Keyboard Mode & Typing",
                modifier = Modifier.widthIn(max = 820.dp)
            ) {
                Text(
                    text = "Keyboard Geometry (Phone / Tablet)",
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KeyboardLayoutMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.keyboardLayoutMode == mode,
                            onClick = { viewModel.setKeyboardLayoutMode(mode) },
                            label = { Text(mode.label) }
                        )
                    }
                }
                SettingsToggleRow(
                    title = "Auto-Capitalization",
                    subtitle = "Capitalize at sentence start and after full stop + space",
                    checked = settings.autoCapitalize,
                    onCheckedChange = viewModel::setAutoCapitalize,
                    testTag = "autocap_switch"
                )
                KeyboardHeightScaleControlGroup(
                    title = "Phone Keyboard Height (< 600 dp)",
                    baseKeyHeightDp = 48,
                    scale = settings.phoneKeyboardHeightScale,
                    onScaleChange = viewModel::setPhoneKeyboardHeightScale,
                    testTagPrefix = "phone_height"
                )
                KeyboardHeightScaleControlGroup(
                    title = "Tablet Keyboard Height (≥ 600 dp)",
                    baseKeyHeightDp = 64,
                    scale = settings.tabletKeyboardHeightScale,
                    onScaleChange = viewModel::setTabletKeyboardHeightScale,
                    testTagPrefix = "tablet_height"
                )
                SettingsToggleRow(
                    title = "Undo History Button",
                    subtitle = "Record deletions in memory and show the quick Undo chip on the keyboard",
                    checked = settings.undoEnabled,
                    onCheckedChange = viewModel::setUndoEnabled,
                    testTag = "undo_enabled_switch"
                )
                Text(
                    text = "Undo Floor Duration (Auto-Clear)",
                    style = MaterialTheme.typography.labelLarge
                )
                Text(
                    text = when {
                        !settings.undoEnabled ->
                            "Undo recording is turned off; existing undo history stays cleared"
                        settings.undoAutoClearPolicy == UndoAutoClearPolicy.OFF ->
                            "Keep up to 50 undo entries until manually undone"
                        else ->
                            "Automatically clear Undo history ${settings.undoAutoClearPolicy.label} after your last undo action"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    minLines = 2
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    UndoAutoClearPolicy.entries.forEach { policy ->
                        val isSelected = settings.undoAutoClearPolicy == policy
                        androidx.compose.material3.FilterChip(
                            enabled = settings.undoEnabled,
                            selected = isSelected,
                            onClick = { viewModel.setUndoAutoClearPolicy(policy) },
                            border = androidx.compose.material3.FilterChipDefaults.filterChipBorder(
                                enabled = settings.undoEnabled,
                                selected = isSelected,
                                borderWidth = 1.dp,
                                selectedBorderWidth = 1.dp
                            ),
                            label = {
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = androidx.compose.ui.Alignment.Center
                                ) {
                                    Text(
                                        text = policy.label,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontFeatureSettings = "tnum"
                                        ),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            },
                            modifier = Modifier
                                .width(78.dp)
                                .height(36.dp)
                                .testTag("undo_autoclear_${policy.wireValue}")
                        )
                    }
                }
            }
        }

        // Privacy, Retention & Account
        item {
            SettingsSectionCard(
                icon = Icons.Default.PrivacyTip,
                title = "Privacy, Retention & Sync Account",
                modifier = Modifier.widthIn(max = 820.dp)
            ) {
                Text(
                    text = "Unpinned Clipboard Retention",
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RetentionPolicy.entries.forEach { policy ->
                        FilterChip(
                            selected = settings.retentionPolicy == policy,
                            onClick = { viewModel.setRetentionPolicy(policy) },
                            label = { Text(policy.label) }
                        )
                    }
                }
                SettingsToggleRow(
                    title = "Cross-Device Cloud Sync",
                    subtitle = "Sync clipboard chips and macros across Pixel 9 Pro & Xiaomi Pad 7",
                    checked = settings.crossDeviceSyncEnabled,
                    onCheckedChange = viewModel::setCrossDeviceSyncEnabled,
                    testTag = "cloud_sync_switch"
                )
                SettingsToggleRow(
                    title = "Incognito Mode",
                    subtitle = "Pause cloud sync, avoid learning, and clear ephemeral session on exit",
                    checked = settings.incognitoMode,
                    onCheckedChange = viewModel::setIncognitoMode,
                    testTag = "incognito_switch"
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 10.dp)
                        ) {
                            Text("Notification OTP Auto-Detect", style = MaterialTheme.typography.labelLarge)
                            Text(
                                text = if (isOtpListenerEnabled) {
                                    "Active • SMS, WhatsApp & email codes surface in-memory (2m TTL)"
                                } else {
                                    "Optional • Detect incoming OTP notifications without READ_SMS"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isOtpListenerEnabled) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        Button(
                            onClick = { OtpNotificationAccessHelper.openNotificationListenerSettings(context) },
                            modifier = Modifier.testTag("otp_notification_access_button")
                        ) {
                            Text(if (isOtpListenerEnabled) "Manage" else "Enable")
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Google Sync Account", style = MaterialTheme.typography.labelLarge)
                            Text(
                                text = userEmail,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = {
                                GoogleAuthHelper.signOut(
                                    credentialManager = credentialManager,
                                    scope = scope,
                                    onSignOutComplete = onSignedOut
                                )
                            },
                            modifier = Modifier.testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 6.dp)
                            )
                            Text("Sign Out")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge
                )
            }
            content()
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun HapticKeyPreviewRow(
    enabled: Boolean,
    strength: Float,
    durationMs: Int,
    haptics: HapticFeedbackHelper
) {
    val currentEnabled by rememberUpdatedState(enabled)
    val currentStrength by rememberUpdatedState(strength)
    val currentDurationMs by rememberUpdatedState(durationMs)
    val keys = remember {
        listOf(
            "Q" to 1.0f,
            "W" to 1.0f,
            "Space" to 0.85f,
            "⌫" to 0.85f,
            "↵" to 1.1f
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "Tap keys to test keypress feel",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            keys.forEach { (label, multiplier) ->
                var isPressed by remember { mutableStateOf(false) }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = when {
                        !enabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                        isPressed -> MaterialTheme.colorScheme.primaryContainer
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .weight(if (label == "Space") 1.8f else 1f)
                        .height(44.dp)
                        .testTag("haptic_preview_key_$label")
                        .pointerInput(label) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                down.consume()
                                isPressed = true
                                haptics.pulse(
                                    enabled = currentEnabled,
                                    strength = currentStrength,
                                    durationMs = currentDurationMs,
                                    multiplier = multiplier
                                )
                                try {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (change.changedToUpIgnoreConsumed() || !change.pressed) break
                                    }
                                } finally {
                                    isPressed = false
                                }
                            }
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (enabled) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KeyboardHeightScaleControlGroup(
    title: String,
    baseKeyHeightDp: Int,
    scale: Float,
    onScaleChange: (Float) -> Unit,
    testTagPrefix: String
) {
    val pct = (scale * 100f).roundToInt()
    val resolvedRowDp = (baseKeyHeightDp * scale).roundToInt()
    val matchedPreset = KeyboardHeightPreset.matchingPreset(scale)
    val descriptor = matchedPreset?.label ?: "Custom"

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, style = MaterialTheme.typography.labelLarge)
            Text(
                text = "$descriptor • $resolvedRowDp dp ($pct%)",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.primary
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KeyboardHeightPreset.entries.forEach { preset ->
                FilterChip(
                    selected = matchedPreset == preset,
                    onClick = { onScaleChange(preset.scale) },
                    label = {
                        Text(
                            text = preset.label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFeatureSettings = "tnum"
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                    },
                    modifier = Modifier
                        .height(36.dp)
                        .testTag("${testTagPrefix}_preset_${preset.wireValue}")
                )
            }
        }
        Slider(
            value = scale.coerceIn(MIN_KEYBOARD_HEIGHT_SCALE, MAX_KEYBOARD_HEIGHT_SCALE),
            onValueChange = { raw ->
                val snapped = (raw * 100f).roundToInt() / 100f
                onScaleChange(snapped)
            },
            valueRange = MIN_KEYBOARD_HEIGHT_SCALE..MAX_KEYBOARD_HEIGHT_SCALE,
            modifier = Modifier.testTag("${testTagPrefix}_slider")
        )
    }
}

@Composable
private fun KeyboardThemePreviewCard(
    tokens: KetomSurfaceTokens,
    showNumberHints: Boolean
) {
    val contrastRatio = remember(tokens) { minimumKeyboardContrastRatio(tokens) }
    val contrastGrade = when {
        contrastRatio >= 7.0f -> "AAA"
        contrastRatio >= 4.5f -> "AA"
        else -> "Check"
    }
    val cornerDp = (tokens.keyCornerRadiusDp ?: 10f).coerceIn(0f, 16f).dp
    val keyBorder = if (tokens.showKeyBorder) BorderStroke(1.dp, tokens.keycapBorder) else null

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = tokens.keyboardDeck,
        border = BorderStroke(1.dp, tokens.keycapBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("keyboard_theme_preview_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Live Keyboard Preview",
                    style = MaterialTheme.typography.labelLarge,
                    color = tokens.onKeyboardDeck
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = tokens.keycapAccent
                ) {
                    Text(
                        text = "$contrastGrade • ${String.format("%.1f", contrastRatio)}:1",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = tokens.onKeycapAccent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("Q" to "1", "W" to "2", "E" to "3", "R" to "4", "T" to "5").forEach { (letter, hint) ->
                    var isPreviewPressed by remember { mutableStateOf(false) }
                    val pressProgress by animateFloatAsState(
                        targetValue = if (isPreviewPressed) 1f else 0f,
                        animationSpec = if (isPreviewPressed) {
                            tween(durationMillis = 28, easing = LinearOutSlowInEasing)
                        } else {
                            tween(durationMillis = 125, easing = FastOutSlowInEasing)
                        },
                        label = "theme_preview_key_$letter"
                    )
                    val animAmount = if (tokens.keyTouchAnimationsEnabled) pressProgress else if (isPreviewPressed) 1f else 0f

                    Surface(
                        shape = RoundedCornerShape(cornerDp),
                        color = lerp(tokens.keycapStandard, tokens.keycapPressed, animAmount),
                        border = keyBorder,
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .graphicsLayer {
                                if (tokens.keyTouchAnimationsEnabled) {
                                    val s = 1f - 0.06f * pressProgress
                                    scaleX = s
                                    scaleY = s
                                    translationY = 1.dp.toPx() * pressProgress
                                }
                            }
                            .pointerInput(letter) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    down.consume()
                                    isPreviewPressed = true
                                    try {
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                            if (change.changedToUpIgnoreConsumed() || !change.pressed) break
                                        }
                                    } finally {
                                        isPreviewPressed = false
                                    }
                                }
                            }
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            if (showNumberHints) {
                                Text(
                                    text = hint,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tokens.numberHintText,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 2.dp, end = 4.dp)
                                )
                            }
                            Text(
                                text = letter,
                                style = MaterialTheme.typography.titleMedium,
                                color = lerp(tokens.onKeycapStandard, tokens.onKeycapPressed, animAmount),
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(cornerDp),
                    color = tokens.keycapModifier,
                    border = keyBorder,
                    modifier = Modifier
                        .weight(1.2f)
                        .height(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("?123", style = MaterialTheme.typography.labelMedium, color = tokens.onKeycapModifier)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(cornerDp),
                    color = tokens.keycapStandard,
                    border = keyBorder,
                    modifier = Modifier
                        .weight(2.6f)
                        .height(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "KetomSync",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.onKeycapStandard.copy(alpha = 0.72f)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(cornerDp),
                    color = tokens.keycapModifier,
                    border = keyBorder,
                    modifier = Modifier
                        .weight(1.0f)
                        .height(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("⌫", style = MaterialTheme.typography.labelLarge, color = tokens.onKeycapModifier)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(cornerDp),
                    color = tokens.keycapAccent,
                    border = keyBorder,
                    modifier = Modifier
                        .weight(1.2f)
                        .height(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("↵", style = MaterialTheme.typography.labelLarge, color = tokens.onKeycapAccent)
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeColorChannelRow(
    title: String,
    selectedArgb: Int?,
    autoFallbackArgb: Int,
    swatches: List<KetomColorSwatch>,
    onSelectArgb: (Int?) -> Unit,
    testTagPrefix: String
) {
    var showCustomDialog by remember { mutableStateOf(false) }
    val displayArgb = selectedArgb ?: autoFallbackArgb

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, style = MaterialTheme.typography.labelLarge)
            Text(
                text = if (selectedArgb == null) "Auto • ${formatArgbHex(displayArgb)}" else formatArgbHex(selectedArgb),
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.primary
            )
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            item(key = "auto") {
                FilterChip(
                    selected = selectedArgb == null,
                    onClick = { onSelectArgb(null) },
                    label = { Text("Auto") },
                    modifier = Modifier
                        .height(36.dp)
                        .testTag("${testTagPrefix}_auto")
                )
            }
            items(swatches, key = { it.name }) { swatch ->
                val isSelected = selectedArgb == swatch.argb
                val swatchColor = Color(swatch.argb)
                val checkTint = accessibleOnColor(swatchColor)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .padding(5.dp)
                        .clip(CircleShape)
                        .background(swatchColor)
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                            },
                            shape = CircleShape
                        )
                        .semantics { contentDescription = "$title color ${swatch.name}" }
                        .testTag("${testTagPrefix}_swatch_${swatch.name.lowercase().replace(' ', '_')}")
                        .clickable { onSelectArgb(swatch.argb) }
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Selected",
                            tint = checkTint,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            item(key = "custom_picker") {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .size(48.dp)
                        .padding(5.dp)
                        .testTag("${testTagPrefix}_custom_picker")
                        .clickable { showCustomDialog = true }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Palette,
                            contentDescription = "Custom RGB color for $title",
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }

    if (showCustomDialog) {
        CustomRgbColorPickerDialog(
            title = title,
            initialArgb = displayArgb,
            onDismiss = { showCustomDialog = false },
            onApply = { chosenArgb ->
                onSelectArgb(chosenArgb)
                showCustomDialog = false
            }
        )
    }
}

@Composable
private fun CustomRgbColorPickerDialog(
    title: String,
    initialArgb: Int,
    onDismiss: () -> Unit,
    onApply: (Int) -> Unit
) {
    val initColor = Color(initialArgb)
    var red by remember(initialArgb) { mutableIntStateOf((initColor.red * 255f).roundToInt().coerceIn(0, 255)) }
    var green by remember(initialArgb) { mutableIntStateOf((initColor.green * 255f).roundToInt().coerceIn(0, 255)) }
    var blue by remember(initialArgb) { mutableIntStateOf((initColor.blue * 255f).roundToInt().coerceIn(0, 255)) }

    val previewColor = Color(red = red / 255f, green = green / 255f, blue = blue / 255f, alpha = 1f)
    val previewOnColor = accessibleOnColor(previewColor)
    val previewArgb = previewColor.toArgb()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom $title") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = previewColor,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "Sample Aa • ${formatArgbHex(previewArgb)}",
                            style = MaterialTheme.typography.titleMedium,
                            color = previewOnColor
                        )
                    }
                }
                RgbChannelSlider("Red", red, Color(0xFFEF4444)) { red = it }
                RgbChannelSlider("Green", green, Color(0xFF22C55E)) { green = it }
                RgbChannelSlider("Blue", blue, Color(0xFF3B82F6)) { blue = it }
            }
        },
        confirmButton = {
            Button(onClick = { onApply(previewArgb) }) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun RgbChannelSlider(
    label: String,
    value: Int,
    tint: Color,
    onValueChange: (Int) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = tint)
            Text(
                text = value.toString(),
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
            )
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onValueChange(it.roundToInt().coerceIn(0, 255)) },
            valueRange = 0f..255f
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KeyShapeRadiusControl(
    cornerRadiusDp: Float?,
    onRadiusChange: (Float?) -> Unit
) {
    val matchedPreset = KeyShapePreset.matchingPreset(cornerRadiusDp)
    val effectiveValue = cornerRadiusDp ?: 10f

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Key Shape & Corner Radius", style = MaterialTheme.typography.labelLarge)
            Text(
                text = if (cornerRadiusDp == null) {
                    "Adaptive"
                } else {
                    "${cornerRadiusDp.roundToInt()} dp"
                },
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.primary
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KeyShapePreset.entries.forEach { preset ->
                FilterChip(
                    selected = matchedPreset == preset,
                    onClick = { onRadiusChange(preset.cornerRadiusDp) },
                    label = { Text(preset.label) },
                    modifier = Modifier
                        .height(36.dp)
                        .testTag("key_shape_${preset.wireValue}")
                )
            }
        }
        Slider(
            value = clampKeyCornerRadiusDp(effectiveValue),
            onValueChange = { raw ->
                onRadiusChange(clampKeyCornerRadiusDp(raw.roundToInt().toFloat()))
            },
            valueRange = MIN_KEY_CORNER_RADIUS_DP..MAX_KEY_CORNER_RADIUS_DP,
            modifier = Modifier.testTag("key_corner_radius_slider")
        )
    }
}
