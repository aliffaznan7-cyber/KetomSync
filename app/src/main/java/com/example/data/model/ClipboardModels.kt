package com.example.data.model

import androidx.compose.runtime.Immutable
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

enum class ClipboardCategory(val wireValue: String, val label: String) {
    LINK("link", "Links"),
    CODE("code", "Code"),
    ADDRESS("address", "Addresses"),
    TEXT("text", "Plain Text");

    companion object {
        fun fromWire(value: String?): ClipboardCategory =
            entries.firstOrNull { it.wireValue == value } ?: TEXT
    }
}

enum class RetentionPolicy(val wireValue: String, val label: String, val durationMillis: Long?) {
    ONE_HOUR("1h", "1 Hour", 3_600_000L),
    TWENTY_FOUR_HOURS("24h", "24 Hours", 86_400_000L),
    SEVEN_DAYS("7d", "7 Days", 604_800_000L),
    NEVER("never", "Never", null);

    companion object {
        fun fromWire(value: String?): RetentionPolicy =
            entries.firstOrNull { it.wireValue == value } ?: TWENTY_FOUR_HOURS
    }
}

enum class UndoAutoClearPolicy(
    val wireValue: String,
    val label: String,
    val shortLabel: String,
    val durationMillis: Long?
) {
    OFF("off", "Off", "Off", null),
    FIVE_MINUTES("5m", "5 min", "5m", 5L * 60_000L),
    TEN_MINUTES("10m", "10 min", "10m", 10L * 60_000L),
    FIFTEEN_MINUTES("15m", "15 min", "15m", 15L * 60_000L);

    companion object {
        fun fromWire(value: String?): UndoAutoClearPolicy =
            entries.firstOrNull { it.wireValue == value } ?: FIVE_MINUTES
    }
}

enum class DeviceType(val wireValue: String, val label: String) {
    PHONE("phone", "Phone"),
    TABLET("tablet", "Tablet");

    companion object {
        fun fromWire(value: String?): DeviceType =
            entries.firstOrNull { it.wireValue == value } ?: PHONE
    }
}

enum class SnippetCategory(val wireValue: String, val label: String) {
    MACRO("macro", "Macro"),
    REPLY("reply", "Quick Reply"),
    CODE("code", "Code"),
    TEMPLATE("template", "Template");

    companion object {
        fun fromWire(value: String?): SnippetCategory =
            entries.firstOrNull { it.wireValue == value } ?: MACRO
    }
}

enum class ThemeMode(val wireValue: String, val label: String) {
    SYSTEM("system", "System"),
    LIGHT("light", "Light"),
    DARK("dark", "Dark");

    companion object {
        fun fromWire(value: String?): ThemeMode =
            entries.firstOrNull { it.wireValue == value } ?: SYSTEM
    }
}

enum class KeyboardLayoutMode(val wireValue: String, val label: String) {
    STANDARD("standard", "Full Width"),
    ONE_HANDED_LEFT("one_handed_left", "One-Handed Left (75%)"),
    ONE_HANDED_RIGHT("one_handed_right", "One-Handed Right (75%)"),
    FLOATING("floating", "Floating Resizable");

    companion object {
        fun fromWire(value: String?): KeyboardLayoutMode =
            entries.firstOrNull { it.wireValue == value } ?: STANDARD
    }
}

const val MIN_KEYBOARD_HEIGHT_SCALE = 0.85f
const val MAX_KEYBOARD_HEIGHT_SCALE = 1.35f
const val DEFAULT_KEYBOARD_HEIGHT_SCALE = 1.0f

fun clampKeyboardHeightScale(scale: Float): Float =
    scale.coerceIn(MIN_KEYBOARD_HEIGHT_SCALE, MAX_KEYBOARD_HEIGHT_SCALE)

enum class KeyboardHeightPreset(
    val wireValue: String,
    val label: String,
    val shortLabel: String,
    val scale: Float
) {
    COMPACT("compact", "Compact", "Small", 0.88f),
    STANDARD("standard", "Default", "Std", 1.00f),
    TALL("tall", "Tall", "Tall", 1.14f),
    EXTRA_TALL("extra_tall", "Extra Tall", "XL", 1.28f);

    companion object {
        fun matchingPreset(scale: Float, tolerance: Float = 0.025f): KeyboardHeightPreset? =
            entries.firstOrNull { kotlin.math.abs(it.scale - scale) <= tolerance }

        fun fromScaleNearest(scale: Float): KeyboardHeightPreset =
            entries.minByOrNull { kotlin.math.abs(it.scale - scale) } ?: STANDARD

        fun nextPreset(currentScale: Float): KeyboardHeightPreset {
            val matched = matchingPreset(currentScale)
            if (matched != null) {
                val idx = entries.indexOf(matched)
                return entries[(idx + 1) % entries.size]
            }
            val nextHigher = entries.firstOrNull { it.scale > currentScale + 0.025f }
            return nextHigher ?: COMPACT
        }
    }
}

const val MIN_KEY_CORNER_RADIUS_DP = 0f
const val MAX_KEY_CORNER_RADIUS_DP = 18f

fun clampKeyCornerRadiusDp(radiusDp: Float): Float =
    radiusDp.coerceIn(MIN_KEY_CORNER_RADIUS_DP, MAX_KEY_CORNER_RADIUS_DP)

enum class KeyShapePreset(
    val wireValue: String,
    val label: String,
    val cornerRadiusDp: Float?
) {
    ADAPTIVE("adaptive", "Adaptive", null),
    SHARP("sharp", "Sharp", 4f),
    ROUNDED("rounded", "Rounded", 10f),
    PILL("pill", "Soft Pill", 16f);

    companion object {
        fun matchingPreset(cornerRadiusDp: Float?, tolerance: Float = 0.4f): KeyShapePreset? {
            if (cornerRadiusDp == null) return ADAPTIVE
            return entries.firstOrNull { preset ->
                val target = preset.cornerRadiusDp ?: return@firstOrNull false
                kotlin.math.abs(target - cornerRadiusDp) <= tolerance
            }
        }
    }
}

@Immutable
data class KeyboardThemeConfig(
    val keyboardBackgroundArgb: Int? = null,
    val letterKeyArgb: Int? = null,
    val modifierKeyArgb: Int? = null,
    val accentArgb: Int? = null,
    val keyCornerRadiusDp: Float? = null,
    val showKeyBorder: Boolean = false,
    val showNumberHints: Boolean = true
) {
    val hasCustomPaletteOverrides: Boolean
        get() = keyboardBackgroundArgb != null ||
            letterKeyArgb != null ||
            modifierKeyArgb != null ||
            accentArgb != null

    val hasAnyCustomOverride: Boolean
        get() = hasCustomPaletteOverrides ||
            keyCornerRadiusDp != null ||
            showKeyBorder ||
            !showNumberHints
}

@IgnoreExtraProperties
data class FirestoreClipboardEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val content: String = "",
    val category: String = ClipboardCategory.TEXT.wireValue,
    @get:PropertyName("isPinned") @set:PropertyName("isPinned")
    var isPinned: Boolean = false,
    val deviceName: String = "",
    val deviceType: String = DeviceType.PHONE.wireValue,
    val retentionPolicy: String = RetentionPolicy.TWENTY_FOUR_HOURS.wireValue,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class FirestoreSnippet(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val shortcut: String = "",
    val body: String = "",
    val category: String = SnippetCategory.MACRO.wireValue,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class FirestoreDevice(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceName: String = "",
    val deviceType: String = DeviceType.PHONE.wireValue,
    val modelName: String = "",
    val syncEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
