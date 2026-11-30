package com.example.keyboard

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.captionBar
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.mandatorySystemGestures
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Height
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.TabletAndroid
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.SnippetFolder
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.ClipboardEntity
import com.example.data.local.KetomSettings
import com.example.data.local.SnippetEntity
import com.example.data.model.ClipboardCategory
import com.example.data.model.DEFAULT_KEYBOARD_HEIGHT_SCALE
import com.example.data.model.KeyboardHeightPreset
import com.example.data.model.KeyboardLayoutMode
import com.example.data.model.UndoAutoClearPolicy
import com.example.data.model.clampKeyboardHeightScale
import com.example.data.util.ClipboardCategorizer
import com.example.ui.theme.KetomSurfaceTokens
import com.example.ui.theme.LocalKetomTokens
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

internal enum class KeyboardFormFactor {
    PHONE_COMPACT,
    TABLET_PORTRAIT,
    TABLET_LANDSCAPE
}

@Immutable
internal data class AdaptiveKeyboardMetrics(
    val formFactor: KeyboardFormFactor,
    val isTablet: Boolean,
    val heightScale: Float,
    val keyHeight: Dp,
    val colGap: Dp,
    val rowGap: Dp,
    val row2Inset: Dp,
    val deckHorizontalPadding: Dp,
    val deckBottomPadding: Dp,
    val keyCornerRadius: Dp,
    val charFontSize: TextUnit,
    val modifierFontSize: TextUnit,
    val spacebarFontSize: TextUnit,
    val glyphScale: Float,
    val utilityStripHeight: Dp,
    val utilityButtonSize: Dp,
    val predictionStripHeight: Dp,
    val predictionFontSize: TextUnit,
    val emojiColumns: Int,
    val emojiCellSize: Dp,
    val emojiFontSize: TextUnit,
    val charSwipeStepDp: Dp,
    val hintFontSize: TextUnit,
    val numberFlickThresholdDp: Dp,
    val pullDownThresholdDp: Dp
) {
    fun withKeyHeight(targetKeyHeight: Dp): AdaptiveKeyboardMetrics {
        if (targetKeyHeight == keyHeight) return this
        val ratio = (targetKeyHeight.value / keyHeight.value.coerceAtLeast(1f)).coerceIn(0.65f, 1.35f)
        val factor = (0.70f + 0.30f * ratio).coerceIn(0.84f, 1.15f)
        val maxFlick = (targetKeyHeight.value * 0.40f).dp
        val maxPull = (targetKeyHeight.value * 0.62f).dp
        return copy(
            keyHeight = targetKeyHeight,
            numberFlickThresholdDp = (numberFlickThresholdDp.value * factor).dp
                .coerceIn(13.dp, maxOf(13.dp, minOf(23.dp, maxFlick))),
            pullDownThresholdDp = (pullDownThresholdDp.value * factor).dp
                .coerceIn(18.dp, maxOf(18.dp, minOf(35.dp, maxPull)))
        )
    }
}

internal fun computeAdaptiveMetrics(
    availableWidth: Dp,
    boundedHeight: Dp?,
    isTabletWidth: Boolean = availableWidth >= 600.dp,
    phoneHeightScale: Float = DEFAULT_KEYBOARD_HEIGHT_SCALE,
    tabletHeightScale: Float = DEFAULT_KEYBOARD_HEIGHT_SCALE
): AdaptiveKeyboardMetrics {
    val formFactor = when {
        availableWidth >= 880.dp -> KeyboardFormFactor.TABLET_LANDSCAPE
        availableWidth >= 600.dp -> KeyboardFormFactor.TABLET_PORTRAIT
        else -> KeyboardFormFactor.PHONE_COMPACT
    }
    val appliedScale = clampKeyboardHeightScale(
        if (isTabletWidth) tabletHeightScale else phoneHeightScale
    )

    val base = when (formFactor) {
        KeyboardFormFactor.PHONE_COMPACT -> AdaptiveKeyboardMetrics(
            formFactor = formFactor,
            isTablet = false,
            heightScale = appliedScale,
            keyHeight = 48.dp,
            colGap = 4.dp,
            rowGap = 6.dp,
            row2Inset = 14.dp,
            deckHorizontalPadding = 6.dp,
            deckBottomPadding = 8.dp,
            keyCornerRadius = 10.dp,
            charFontSize = 18.sp,
            modifierFontSize = 14.sp,
            spacebarFontSize = 12.sp,
            glyphScale = 1.0f,
            utilityStripHeight = 40.dp,
            utilityButtonSize = 36.dp,
            predictionStripHeight = 36.dp,
            predictionFontSize = 14.sp,
            emojiColumns = if (availableWidth >= 400.dp) 8 else 7,
            emojiCellSize = 42.dp,
            emojiFontSize = 24.sp,
            charSwipeStepDp = 12.dp,
            hintFontSize = 9.5.sp,
            numberFlickThresholdDp = 16.dp,
            pullDownThresholdDp = 24.dp
        )

        KeyboardFormFactor.TABLET_PORTRAIT -> AdaptiveKeyboardMetrics(
            formFactor = formFactor,
            isTablet = true,
            heightScale = appliedScale,
            keyHeight = 64.dp,
            colGap = 8.dp,
            rowGap = 8.dp,
            row2Inset = 22.dp,
            deckHorizontalPadding = 14.dp,
            deckBottomPadding = 10.dp,
            keyCornerRadius = 12.dp,
            charFontSize = 21.sp,
            modifierFontSize = 15.sp,
            spacebarFontSize = 13.sp,
            glyphScale = 1.18f,
            utilityStripHeight = 46.dp,
            utilityButtonSize = 40.dp,
            predictionStripHeight = 42.dp,
            predictionFontSize = 16.sp,
            emojiColumns = 10,
            emojiCellSize = 52.dp,
            emojiFontSize = 28.sp,
            charSwipeStepDp = 13.dp,
            hintFontSize = 11.sp,
            numberFlickThresholdDp = 18.dp,
            pullDownThresholdDp = 28.dp
        )

        KeyboardFormFactor.TABLET_LANDSCAPE -> {
            val isExtraWide = availableWidth >= 1080.dp
            AdaptiveKeyboardMetrics(
                formFactor = formFactor,
                isTablet = true,
                heightScale = appliedScale,
                keyHeight = if (isExtraWide) 68.dp else 66.dp,
                colGap = if (isExtraWide) 12.dp else 10.dp,
                rowGap = 9.dp,
                row2Inset = (availableWidth * 0.025f).coerceIn(24.dp, 36.dp),
                deckHorizontalPadding = (availableWidth * 0.02f).coerceIn(18.dp, 34.dp),
                deckBottomPadding = 12.dp,
                keyCornerRadius = 13.dp,
                charFontSize = if (isExtraWide) 22.sp else 21.sp,
                modifierFontSize = 16.sp,
                spacebarFontSize = 14.sp,
                glyphScale = 1.28f,
                utilityStripHeight = 48.dp,
                utilityButtonSize = 42.dp,
                predictionStripHeight = 44.dp,
                predictionFontSize = 16.sp,
                emojiColumns = if (isExtraWide) 14 else 12,
                emojiCellSize = 56.dp,
                emojiFontSize = 30.sp,
                charSwipeStepDp = 14.dp,
                hintFontSize = 11.5.sp,
                numberFlickThresholdDp = 20.dp,
                pullDownThresholdDp = 30.dp
            )
        }
    }

    val scaledKeyHeight = (base.keyHeight.value * appliedScale).dp
    val rowGapMultiplier = (1f + (appliedScale - 1f) * 0.35f).coerceIn(0.85f, 1.25f)
    val fontFactor = (1f + (appliedScale - 1f) * 0.28f).coerceIn(0.92f, 1.15f)
    val scaled = base.copy(
        keyHeight = scaledKeyHeight,
        rowGap = (base.rowGap.value * rowGapMultiplier).dp,
        charFontSize = (base.charFontSize.value * fontFactor).sp,
        modifierFontSize = (base.modifierFontSize.value * fontFactor.coerceIn(0.94f, 1.12f)).sp,
        spacebarFontSize = (base.spacebarFontSize.value * fontFactor.coerceIn(0.94f, 1.10f)).sp,
        glyphScale = base.glyphScale * fontFactor.coerceIn(0.93f, 1.14f),
        hintFontSize = (base.hintFontSize.value * fontFactor.coerceIn(0.94f, 1.10f)).sp
    )

    // In constrained multi-window / split-screen containers, prevent overflowing available vertical space
    val heightAdjusted = if (boundedHeight != null && boundedHeight > 0.dp) {
        val overhead = scaled.utilityStripHeight + scaled.predictionStripHeight +
            scaled.rowGap * 3 + scaled.deckBottomPadding + 24.dp
        val maxPermittedKeyHeight = ((boundedHeight - overhead) / 4f).coerceAtLeast(36.dp)
        if (maxPermittedKeyHeight < scaled.keyHeight) {
            scaled.copy(keyHeight = maxPermittedKeyHeight)
        } else {
            scaled
        }
    } else {
        scaled
    }

    // Keep Q–P pull-down number flick and burst pull-down thresholds aligned to the final key height
    val effectiveScale = (heightAdjusted.keyHeight.value / base.keyHeight.value).coerceIn(0.75f, 1.40f)
    val flickFactor = (0.60f + 0.40f * effectiveScale).coerceIn(0.84f, 1.16f)
    val maxFlickDp = (heightAdjusted.keyHeight.value * 0.40f).dp
    val alignedFlickDp = (base.numberFlickThresholdDp.value * flickFactor).dp
        .coerceIn(13.dp, maxOf(13.dp, minOf(23.dp, maxFlickDp)))
    val maxPullDownDp = (heightAdjusted.keyHeight.value * 0.62f).dp
    val alignedPullDownDp = (base.pullDownThresholdDp.value * flickFactor).dp
        .coerceIn(18.dp, maxOf(18.dp, minOf(35.dp, maxPullDownDp)))

    return heightAdjusted.copy(
        numberFlickThresholdDp = alignedFlickDp,
        pullDownThresholdDp = alignedPullDownDp
    )
}

private enum class MatrixKeyKind {
    CHAR,
    SHIFT,
    SYMBOL_SUB_LAYER,
    BACKSPACE,
    SYMBOLS_TOGGLE,
    EMOJI_TOGGLE,
    SPACEBAR,
    ENTER
}

@Immutable
private data class MatrixKeySpec(
    val id: String,
    val rawValue: String,
    val label: String,
    val kind: MatrixKeyKind,
    val weight: Float,
    val shiftedLabel: String? = null,
    val secondaryHint: String? = null
)

@Immutable
private data class LaidOutKey(
    val spec: MatrixKeySpec,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    fun contains(x: Float, y: Float): Boolean = x in left..right && y in top..bottom
}

@Immutable
private data class KeyGesturePopup(
    val left: Float,
    val right: Float,
    val top: Float,
    val primaryText: String,
    val badgeText: String
)

@Immutable
private data class GlideTrailNode(
    val x: Float,
    val y: Float,
    val uptimeMillis: Long
)

private class PopupTextLayoutCache {
    var lastPrimary: String? = null
    var lastBadge: String? = null
    var primaryLayout: TextLayoutResult? = null
    var badgeLayout: TextLayoutResult? = null
}

private class PointerGestureSession(
    val key: MatrixKeySpec,
    val laidOutKey: LaidOutKey,
    var lastX: Float,
    var lastY: Float,
    val downTimeMillis: Long,
    var totalDragX: Float = 0f,
    var totalDragY: Float = 0f,
    var stepAccumulator: Float = 0f,
    var isSpaceDragging: Boolean = false,
    var isBackspaceSwipingHorizontal: Boolean = false,
    var isGliding: Boolean = false,
    val glidePoints: ArrayList<GlidePoint> = ArrayList(48),
    var initialCommittedText: String = "",
    var activeCharValue: String = key.rawValue,
    var didCommitAlternateNumber: Boolean = false,
    var isPullDownActive: Boolean = false,
    var consumedSpaceTap: Boolean = false,
    var isReleased: Boolean = false,
    var longPressJob: Job? = null,
    var pullDownJob: Job? = null
)

private const val KEY_PRESS_IN_MS = 28
private const val KEY_PRESS_OUT_MS = 125
private const val KEY_PRESS_DOWN_SCALE = 0.94f

/**
 * Coordinates per-key GPU touch animations (`0f -> 1f` on touch-down, `1f -> 0f` on release/cancel)
 * without triggering recompositions or layout passes across the key matrix.
 * Uses [CoroutineStart.UNDISPATCHED] so press feedback appears on the exact ACTION_DOWN frame.
 */
private class KeyPressAnimationCoordinator(
    private val scope: CoroutineScope
) {
    private val pointerToKey = HashMap<Long, String>(8)
    private val keyPressCounts = HashMap<String, Int>(12)
    private val animatables = HashMap<String, Animatable<Float, AnimationVector1D>>(48)
    private val activeJobs = HashMap<String, Job>(48)

    fun animatableFor(keyId: String): Animatable<Float, AnimationVector1D> =
        animatables.getOrPut(keyId) { Animatable(0f) }

    fun onPointerDown(pointerId: Long, keyId: String, animationsEnabled: Boolean) {
        val previousKey = pointerToKey.put(pointerId, keyId)
        if (previousKey != null && previousKey != keyId) {
            decrementAndMaybeRelease(previousKey, animationsEnabled)
        }
        if (previousKey != keyId) {
            incrementAndPress(keyId, animationsEnabled)
        }
    }

    fun onPointerMoveKey(pointerId: Long, keyId: String, animationsEnabled: Boolean) {
        val previousKey = pointerToKey[pointerId]
        if (previousKey == keyId) return
        pointerToKey[pointerId] = keyId
        if (previousKey != null) {
            decrementAndMaybeRelease(previousKey, animationsEnabled)
        }
        incrementAndPress(keyId, animationsEnabled)
    }

    fun onPointerUp(pointerId: Long, animationsEnabled: Boolean) {
        val keyId = pointerToKey.remove(pointerId) ?: return
        decrementAndMaybeRelease(keyId, animationsEnabled)
    }

    fun releaseAll(animationsEnabled: Boolean) {
        if (pointerToKey.isEmpty() && keyPressCounts.isEmpty()) return
        val keysToRelease = keyPressCounts.keys.toList()
        pointerToKey.clear()
        keyPressCounts.clear()
        for (keyId in keysToRelease) {
            startReleaseAnimation(keyId, animationsEnabled)
        }
    }

    fun cancelAll() {
        pointerToKey.clear()
        keyPressCounts.clear()
        for (job in activeJobs.values) {
            job.cancel()
        }
        activeJobs.clear()
    }

    private fun incrementAndPress(keyId: String, animationsEnabled: Boolean) {
        val nextCount = (keyPressCounts[keyId] ?: 0) + 1
        keyPressCounts[keyId] = nextCount
        if (nextCount == 1) {
            startPressAnimation(keyId, animationsEnabled)
        }
    }

    private fun decrementAndMaybeRelease(keyId: String, animationsEnabled: Boolean) {
        val current = keyPressCounts[keyId] ?: 0
        if (current <= 1) {
            keyPressCounts.remove(keyId)
            startReleaseAnimation(keyId, animationsEnabled)
        } else {
            keyPressCounts[keyId] = current - 1
        }
    }

    private fun startPressAnimation(keyId: String, animationsEnabled: Boolean) {
        activeJobs.remove(keyId)?.cancel()
        val anim = animatableFor(keyId)
        activeJobs[keyId] = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            if (animationsEnabled) {
                if (anim.value < 0.65f) {
                    anim.snapTo(0.65f)
                }
                anim.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = KEY_PRESS_IN_MS, easing = LinearOutSlowInEasing)
                )
            } else {
                anim.snapTo(1f)
            }
        }
    }

    private fun startReleaseAnimation(keyId: String, animationsEnabled: Boolean) {
        activeJobs.remove(keyId)?.cancel()
        val anim = animatables[keyId] ?: return
        activeJobs[keyId] = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            if (animationsEnabled) {
                anim.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = KEY_PRESS_OUT_MS, easing = FastOutSlowInEasing)
                )
            } else {
                anim.snapTo(0f)
            }
        }
    }
}

@Composable
private fun rememberKetomPressProgress(
    pressed: Boolean,
    animationsEnabled: Boolean
): State<Float> {
    if (!animationsEnabled) {
        return remember(pressed) { mutableFloatStateOf(if (pressed) 1f else 0f) }
    }
    return animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = if (pressed) {
            tween(durationMillis = KEY_PRESS_IN_MS, easing = LinearOutSlowInEasing)
        } else {
            tween(durationMillis = KEY_PRESS_OUT_MS, easing = FastOutSlowInEasing)
        },
        label = "ketom_press_progress"
    )
}

private fun Modifier.ketomPressGraphicsLayer(
    pressProgress: State<Float>,
    animationsEnabled: Boolean,
    pressedScale: Float = KEY_PRESS_DOWN_SCALE,
    pressSinkPx: Float = 0f
): Modifier = graphicsLayer {
    if (animationsEnabled) {
        val p = pressProgress.value
        if (p > 0.0001f) {
            val scale = 1f - ((1f - pressedScale) * p)
            scaleX = scale
            scaleY = scale
            translationY = pressSinkPx * p
        } else {
            scaleX = 1f
            scaleY = 1f
            translationY = 0f
        }
    } else {
        scaleX = 1f
        scaleY = 1f
        translationY = 0f
    }
}

/**
 * Fires [onDown] immediately on ACTION_DOWN (`awaitFirstDown`) with zero click/release delay
 * and drives an immediate visual pressed highlight.
 */
private fun Modifier.onTouchDownAction(
    key: Any? = Unit,
    onPressedChange: (Boolean) -> Unit = {},
    onDown: () -> Unit
): Modifier = pointerInput(key) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        down.consume()
        onPressedChange(true)
        onDown()
        try {
            while (true) {
                val event = awaitPointerEvent()
                val tracked = event.changes.firstOrNull { it.id == down.id } ?: break
                if (tracked.changedToUpIgnoreConsumed() || !tracked.pressed) {
                    break
                }
            }
        } finally {
            onPressedChange(false)
        }
    }
}

/**
 * Scroll-safe low-latency tap modifier for items inside LazyRow / LazyColumn / LazyVerticalGrid:
 * highlights immediately on ACTION_DOWN without Material ripple lag and triggers
 * immediately on release if not dragged into a scroll gesture.
 */
private fun Modifier.onScrollSafeInstantTap(
    key: Any? = Unit,
    touchSlopPx: Float,
    onPressedChange: (Boolean) -> Unit = {},
    onTap: () -> Unit
): Modifier = pointerInput(key, touchSlopPx) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        onPressedChange(true)
        var cancelledByDragOrConsume = false
        try {
            while (true) {
                val event = awaitPointerEvent()
                val tracked = event.changes.firstOrNull { it.id == down.id }
                if (tracked == null || tracked.changedToUpIgnoreConsumed() || !tracked.pressed) {
                    break
                }
                val distSq = (tracked.position - down.position).getDistanceSquared()
                if (tracked.isConsumed || distSq > touchSlopPx * touchSlopPx) {
                    cancelledByDragOrConsume = true
                    onPressedChange(false)
                    break
                }
            }
        } finally {
            onPressedChange(false)
        }
        if (!cancelledByDragOrConsume) {
            onTap()
        }
    }
}

/**
 * Zero-ripple-delay tap + long-press modifier for prediction chips:
 * highlights immediately on ACTION_DOWN, triggers [onLongPress] when held beyond
 * [longPressTimeoutMs], or triggers [onTap] on release.
 */
private fun Modifier.onInstantTapOrLongPress(
    key: Any? = Unit,
    touchSlopPx: Float,
    longPressTimeoutMs: Long,
    onPressedChange: (Boolean) -> Unit = {},
    onTap: () -> Unit,
    onLongPress: () -> Unit
): Modifier = pointerInput(key, touchSlopPx, longPressTimeoutMs) {
    coroutineScope {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            onPressedChange(true)
            var longPressed = false
            var cancelled = false
            val longPressJob = launch {
                delay(longPressTimeoutMs)
                longPressed = true
                onPressedChange(false)
                onLongPress()
            }
            try {
                while (true) {
                    val event = awaitPointerEvent()
                    val tracked = event.changes.firstOrNull { it.id == down.id }
                    if (tracked == null || tracked.changedToUpIgnoreConsumed() || !tracked.pressed) {
                        break
                    }
                    val distSq = (tracked.position - down.position).getDistanceSquared()
                    if (tracked.isConsumed || distSq > touchSlopPx * touchSlopPx) {
                        cancelled = true
                        break
                    }
                }
            } finally {
                longPressJob.cancel()
                onPressedChange(false)
            }
            if (!cancelled && !longPressed) {
                onTap()
            }
        }
    }
}

@Composable
fun KetomKeyboardDeck(
    controller: KetomKeyboardController,
    settings: KetomSettings,
    recentClips: List<ClipboardEntity>,
    snippets: List<SnippetEntity>,
    onToggleIncognito: () -> Unit,
    onCycleLayoutMode: () -> Unit,
    onFlipOneHandedSide: () -> Unit,
    onUpdateFloatingSize: (Float, Float) -> Unit,
    onUpdateFloatingOffset: (Float, Float) -> Unit,
    modifier: Modifier = Modifier,
    onSelectUndoAutoClearPolicy: (UndoAutoClearPolicy) -> Unit = {},
    onToggleUndoEnabled: (Boolean) -> Unit = {},
    onUpdateKeyboardHeightScale: (isTablet: Boolean, scale: Float) -> Unit = { _, _ -> },
    applyNavigationInsets: Boolean = false,
    decorBottomInsetPx: Int = 0,
    decorLeftInsetPx: Int = 0,
    decorRightInsetPx: Int = 0,
    decorTopInsetPx: Int = 0,
    onFloatingTouchableBoundsChanged: ((android.graphics.Rect) -> Unit)? = null
) {
    val phoneHeightScale by controller.phoneHeightScaleFlow.collectAsStateWithLifecycle()
    val tabletHeightScale by controller.tabletHeightScaleFlow.collectAsStateWithLifecycle()

    val tokens = LocalKetomTokens.current
    var showSnippetsDrawer by remember { mutableStateOf(false) }
    var promptingSnippet by remember { mutableStateOf<IndexedSnippetUiModel?>(null) }
    var activeSubPanel by remember { mutableStateOf(ActiveUtilitySubPanel.NONE) }

    // Isolated floating drag/resize state: avoids writing DataStore on every move frame
    // so dragging & corner resizing run at 60/120Hz with zero rubber-banding or key recomposition.
    var isFloatingGestureActive by remember { mutableStateOf(false) }
    var activeResizeCorner by remember { mutableStateOf<FloatingResizeCorner?>(null) }
    var isDraggingBottomHandle by remember { mutableStateOf(false) }
    val liveFloatingWidthDp = remember { mutableFloatStateOf(settings.floatingWidthDp) }
    val liveFloatingHeightDp = remember { mutableFloatStateOf(settings.floatingHeightDp) }
    val liveFloatingOffsetX = remember { mutableFloatStateOf(settings.floatingOffsetX) }
    val liveFloatingOffsetY = remember { mutableFloatStateOf(settings.floatingOffsetY) }

    LaunchedEffect(
        settings.floatingWidthDp,
        settings.floatingHeightDp,
        settings.floatingOffsetX,
        settings.floatingOffsetY,
        isFloatingGestureActive
    ) {
        if (!isFloatingGestureActive) {
            liveFloatingWidthDp.floatValue = settings.floatingWidthDp
            liveFloatingHeightDp.floatValue = settings.floatingHeightDp
            liveFloatingOffsetX.floatValue = settings.floatingOffsetX
            liveFloatingOffsetY.floatValue = settings.floatingOffsetY
        }
    }

    val autoCapEnabled = settings.autoCapitalize
    val incognitoMode = settings.incognitoMode
    val undoEnabled by controller.undoEnabledFlow.collectAsStateWithLifecycle()

    LaunchedEffect(settings.phoneKeyboardHeightScale, settings.tabletKeyboardHeightScale) {
        controller.setPhoneHeightScale(settings.phoneKeyboardHeightScale)
        controller.setTabletHeightScale(settings.tabletKeyboardHeightScale)
    }
    LaunchedEffect(settings.keyboardTheme) {
        controller.setThemeConfig(settings.keyboardTheme)
    }
    LaunchedEffect(settings.keyTouchAnimationsEnabled) {
        controller.setKeyTouchAnimationsEnabled(settings.keyTouchAnimationsEnabled)
    }

    // Offload clipboard formatting & snippet variable indexing off Main Thread (Dispatchers.Default)
    LaunchedEffect(recentClips) {
        controller.updateClipboardChipsAsync(recentClips)
    }
    LaunchedEffect(snippets) {
        controller.updateSnippetsIndexAsync(snippets)
    }

    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val topInsetDp = if (applyNavigationInsets) {
        val composeTopPx = maxOf(
            WindowInsets.statusBars.getTop(density),
            WindowInsets.displayCutout.getTop(density)
        )
        with(density) { maxOf(composeTopPx, decorTopInsetPx).toDp() }
    } else {
        0.dp
    }
    val bottomInsetDp = if (applyNavigationInsets) {
        val composeBottomPx = maxOf(
            WindowInsets.navigationBars.getBottom(density),
            WindowInsets.captionBar.getBottom(density),
            WindowInsets.mandatorySystemGestures.getBottom(density),
            WindowInsets.displayCutout.getBottom(density)
        )
        with(density) { maxOf(composeBottomPx, decorBottomInsetPx).toDp() }
    } else {
        0.dp
    }
    val leftInsetDp = if (applyNavigationInsets) {
        val composeLeftPx = maxOf(
            WindowInsets.navigationBars.getLeft(density, layoutDirection),
            WindowInsets.displayCutout.getLeft(density, layoutDirection)
        )
        with(density) { maxOf(composeLeftPx, decorLeftInsetPx).toDp() }
    } else {
        0.dp
    }
    val rightInsetDp = if (applyNavigationInsets) {
        val composeRightPx = maxOf(
            WindowInsets.navigationBars.getRight(density, layoutDirection),
            WindowInsets.displayCutout.getRight(density, layoutDirection)
        )
        with(density) { maxOf(composeRightPx, decorRightInsetPx).toDp() }
    } else {
        0.dp
    }
    val isFloating = settings.keyboardLayoutMode == KeyboardLayoutMode.FLOATING

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = leftInsetDp, end = rightInsetDp)
    ) {
        val availableWidth = maxWidth
        val isTabletScreenWidth = availableWidth >= 600.dp
        val boundedHeight = if (constraints.hasBoundedHeight) {
            (maxHeight - bottomInsetDp).coerceAtLeast(180.dp)
        } else null

        val floatingEdgeMarginDp = 6.dp
        val floatingCornerGutterDp = 12.dp
        val hasBoundedFloatingViewport = isFloating && constraints.hasBoundedHeight
        val floatingSafeHeightDp = if (hasBoundedFloatingViewport) {
            (maxHeight - topInsetDp - bottomInsetDp - floatingEdgeMarginDp * 2f).coerceAtLeast(210.dp)
        } else {
            null
        }
        val floatingMaxWidthAvailDp = (availableWidth.value - floatingCornerGutterDp.value * 2f)
            .coerceAtLeast(FloatingKeyboardGeometry.MIN_PHONE_WIDTH_DP)
        val floatingMaxHeightAvailDp = floatingSafeHeightDp?.let {
            (it.value - floatingCornerGutterDp.value * 2f).coerceAtLeast(FloatingKeyboardGeometry.MIN_PHONE_HEIGHT_DP)
        } ?: Float.POSITIVE_INFINITY

        val clampedFloatingDims = if (isFloating) {
            FloatingKeyboardGeometry.clampDimensions(
                widthDp = liveFloatingWidthDp.floatValue,
                heightDp = liveFloatingHeightDp.floatValue,
                availableWidthDp = floatingMaxWidthAvailDp,
                availableHeightDp = floatingMaxHeightAvailDp,
                isTabletScreenWidth = isTabletScreenWidth
            )
        } else null

        val effectiveFloatingWidthDp = clampedFloatingDims?.widthDp ?: settings.floatingWidthDp
        val effectiveFloatingHeightDp = clampedFloatingDims?.heightDp ?: settings.floatingHeightDp

        // Real-time adaptive metrics driven by BoxWithConstraints (adapts cleanly across
        // phones, tablets portrait/landscape, split-screen, and floating sizes)
        val effectiveSurfaceWidth = when (settings.keyboardLayoutMode) {
            KeyboardLayoutMode.FLOATING -> effectiveFloatingWidthDp.dp
            KeyboardLayoutMode.ONE_HANDED_LEFT,
            KeyboardLayoutMode.ONE_HANDED_RIGHT -> {
                if (isTabletScreenWidth) {
                    (availableWidth * 0.56f).coerceIn(380.dp, 560.dp)
                } else {
                    availableWidth * settings.oneHandedWidthFraction
                }
            }
            KeyboardLayoutMode.STANDARD -> availableWidth
        }

        val baseMetrics = remember(
            effectiveSurfaceWidth,
            boundedHeight,
            settings.keyboardLayoutMode,
            isTabletScreenWidth,
            phoneHeightScale,
            tabletHeightScale
        ) {
            computeAdaptiveMetrics(
                availableWidth = effectiveSurfaceWidth,
                boundedHeight = if (settings.keyboardLayoutMode == KeyboardLayoutMode.STANDARD) boundedHeight else null,
                isTabletWidth = isTabletScreenWidth,
                phoneHeightScale = phoneHeightScale,
                tabletHeightScale = tabletHeightScale
            )
        }

        val stripGapDp = if (baseMetrics.isTablet) 6.dp else 4.dp
        val floatingBottomHandleHeightDp = if (isTabletScreenWidth) 28.dp else 24.dp
        val metrics = if (isFloating) {
            val floatingKeyH = FloatingKeyboardGeometry.computeFloatingKeyHeightDp(
                floatingHeightDp = effectiveFloatingHeightDp,
                utilityStripHeightDp = baseMetrics.utilityStripHeight.value,
                predictionStripHeightDp = baseMetrics.predictionStripHeight.value,
                stripGapDp = stripGapDp.value,
                rowGapDp = baseMetrics.rowGap.value,
                bottomDragHandleHeightDp = floatingBottomHandleHeightDp.value
            ).dp
            baseMetrics.withKeyHeight(floatingKeyH)
        } else {
            baseMetrics
        }

        val matrixHeightDp = metrics.keyHeight * 4 + metrics.rowGap * 3
        val emojiPanelHeightDp = matrixHeightDp + metrics.predictionStripHeight + stripGapDp

        val onOtpTapStable = remember(controller, autoCapEnabled, incognitoMode) {
            {
                controller.onOtpTap(
                    autoCapEnabled = autoCapEnabled,
                    isIncognito = incognitoMode
                )
            }
        }
        val onDismissOtpStable = remember(controller) {
            { controller.dismissOtp() }
        }
        val onUndoTapStable = remember(controller, autoCapEnabled) {
            { controller.onUndoTap(autoCapEnabled) }
        }
        val onClipTapStable = remember(controller, autoCapEnabled) {
            { clip: ClipboardEntity ->
                controller.onClipChipTap(clip, autoCapEnabled)
            }
        }
        val onToggleEmojiStable = remember(controller) {
            {
                showSnippetsDrawer = false
                promptingSnippet = null
                controller.toggleEmojiLayer()
            }
        }
        val onToggleSnippetsStable = remember {
            {
                showSnippetsDrawer = !showSnippetsDrawer
                promptingSnippet = null
            }
        }
        val onSelectUndoPolicyStable = remember(controller, onSelectUndoAutoClearPolicy) {
            { policy: UndoAutoClearPolicy ->
                controller.setUndoAutoClearPolicy(policy)
                onSelectUndoAutoClearPolicy(policy)
            }
        }
        val onToggleUndoEnabledStable = remember(controller, onToggleUndoEnabled) {
            { enabled: Boolean ->
                controller.setUndoEnabled(enabled)
                onToggleUndoEnabled(enabled)
            }
        }
        val onUpdateHeightScaleStable = remember(
            controller,
            isTabletScreenWidth,
            onUpdateKeyboardHeightScale
        ) {
            { nextScale: Float ->
                val clamped = controller.setKeyboardHeightScale(isTabletScreenWidth, nextScale)
                onUpdateKeyboardHeightScale(isTabletScreenWidth, clamped)
            }
        }
        val onToggleSubPanelStable = remember {
            { target: ActiveUtilitySubPanel ->
                activeSubPanel = if (activeSubPanel == target) {
                    ActiveUtilitySubPanel.NONE
                } else {
                    target
                }
            }
        }
        val onCloseSubPanelStable = remember {
            { activeSubPanel = ActiveUtilitySubPanel.NONE }
        }
        val onDismissPromptStable = remember {
            { promptingSnippet = null }
        }
        val onInsertPromptSnippetStable = remember(controller, autoCapEnabled) {
            { expanded: String ->
                controller.pasteText(expanded, autoCapEnabled)
                promptingSnippet = null
                showSnippetsDrawer = false
            }
        }
        val onSelectSnippetStable = remember(controller, autoCapEnabled) {
            { indexed: IndexedSnippetUiModel ->
                if (indexed.variables.isEmpty()) {
                    controller.pasteText(indexed.snippet.body, autoCapEnabled)
                    showSnippetsDrawer = false
                } else {
                    promptingSnippet = indexed
                }
            }
        }
        val onCloseSnippetsDrawerStable = remember {
            { showSnippetsDrawer = false }
        }

        when (settings.keyboardLayoutMode) {
            KeyboardLayoutMode.FLOATING -> {
                val viewportWidthPx = with(density) { availableWidth.toPx() }
                val viewportHeightPx = floatingSafeHeightDp?.let { with(density) { it.toPx() } }
                    ?: Float.POSITIVE_INFINITY
                val cornerGutterPx = with(density) { floatingCornerGutterDp.toPx() }
                val extraChromeWidthPx = cornerGutterPx * 2f
                val extraChromeHeightPx = cornerGutterPx * 2f

                var measuredWrapperHeightPx by remember {
                    mutableFloatStateOf(
                        with(density) { (effectiveFloatingHeightDp + floatingCornerGutterDp.value * 2f).dp.toPx() }
                    )
                }
                var lastReportedBounds by remember { mutableStateOf<android.graphics.Rect?>(null) }
                val currentOnBoundsChanged by rememberUpdatedState(onFloatingTouchableBoundsChanged)
                val currentOnUpdateOffset by rememberUpdatedState(onUpdateFloatingOffset)
                val currentOnUpdateSize by rememberUpdatedState(onUpdateFloatingSize)

                val latestEffectiveWidthDp by rememberUpdatedState(effectiveFloatingWidthDp)
                val latestEffectiveHeightDp by rememberUpdatedState(effectiveFloatingHeightDp)
                val latestViewportW by rememberUpdatedState(viewportWidthPx)
                val latestViewportH by rememberUpdatedState(viewportHeightPx)
                val latestWrapperH by rememberUpdatedState(measuredWrapperHeightPx)
                val latestIsTablet by rememberUpdatedState(isTabletScreenWidth)

                val syncStartFloatingState = remember(density, extraChromeWidthPx) {
                    {
                        val wrapperW = latestEffectiveWidthDp * density.density + extraChromeWidthPx
                        val clamped = FloatingKeyboardGeometry.clampOffset(
                            offsetX = liveFloatingOffsetX.floatValue,
                            offsetY = liveFloatingOffsetY.floatValue,
                            viewportWidthPx = latestViewportW,
                            viewportHeightPx = latestViewportH,
                            wrapperWidthPx = wrapperW,
                            wrapperHeightPx = latestWrapperH
                        )
                        liveFloatingWidthDp.floatValue = latestEffectiveWidthDp
                        liveFloatingHeightDp.floatValue = latestEffectiveHeightDp
                        liveFloatingOffsetX.floatValue = clamped.offsetX
                        liveFloatingOffsetY.floatValue = clamped.offsetY
                    }
                }

                val onBottomDragStart = remember(syncStartFloatingState) {
                    {
                        syncStartFloatingState()
                        isFloatingGestureActive = true
                        isDraggingBottomHandle = true
                    }
                }
                val onBottomDragDelta = remember(density, extraChromeWidthPx) {
                    { dxPx: Float, dyPx: Float ->
                        val wrapperW = latestEffectiveWidthDp * density.density + extraChromeWidthPx
                        val clamped = FloatingKeyboardGeometry.clampOffset(
                            offsetX = liveFloatingOffsetX.floatValue + dxPx,
                            offsetY = liveFloatingOffsetY.floatValue + dyPx,
                            viewportWidthPx = latestViewportW,
                            viewportHeightPx = latestViewportH,
                            wrapperWidthPx = wrapperW,
                            wrapperHeightPx = latestWrapperH
                        )
                        liveFloatingOffsetX.floatValue = clamped.offsetX
                        liveFloatingOffsetY.floatValue = clamped.offsetY
                    }
                }
                val onBottomDragFinish = remember {
                    {
                        isDraggingBottomHandle = false
                        isFloatingGestureActive = false
                        currentOnUpdateOffset(
                            liveFloatingOffsetX.floatValue,
                            liveFloatingOffsetY.floatValue
                        )
                    }
                }

                val floatingViewportModifier = if (hasBoundedFloatingViewport) {
                    Modifier
                        .fillMaxWidth()
                        .height(maxHeight)
                        .padding(
                            top = topInsetDp + floatingEdgeMarginDp,
                            bottom = bottomInsetDp + floatingEdgeMarginDp
                        )
                } else {
                    Modifier
                        .fillMaxWidth()
                        .padding(bottom = bottomInsetDp + floatingEdgeMarginDp)
                }

                Box(
                    modifier = floatingViewportModifier,
                    contentAlignment = Alignment.BottomCenter
                ) {
                    val cornerTouchSize = if (isTabletScreenWidth) 48.dp else 42.dp

                    Box(
                        modifier = Modifier
                            .width(effectiveSurfaceWidth + floatingCornerGutterDp * 2)
                            .offset {
                                val wrapperW = with(density) { effectiveSurfaceWidth.toPx() } + extraChromeWidthPx
                                val clamped = FloatingKeyboardGeometry.clampOffset(
                                    offsetX = liveFloatingOffsetX.floatValue,
                                    offsetY = liveFloatingOffsetY.floatValue,
                                    viewportWidthPx = viewportWidthPx,
                                    viewportHeightPx = viewportHeightPx,
                                    wrapperWidthPx = wrapperW,
                                    wrapperHeightPx = measuredWrapperHeightPx
                                )
                                IntOffset(clamped.offsetX.roundToInt(), clamped.offsetY.roundToInt())
                            }
                            .onSizeChanged { measuredWrapperHeightPx = it.height.toFloat() }
                            .onGloballyPositioned { coords ->
                                val callback = currentOnBoundsChanged ?: return@onGloballyPositioned
                                val winBounds = coords.boundsInWindow()
                                val padPx = 4
                                val nextRect = android.graphics.Rect(
                                    floor(winBounds.left).toInt() - padPx,
                                    floor(winBounds.top).toInt() - padPx,
                                    ceil(winBounds.right).toInt() + padPx,
                                    ceil(winBounds.bottom).toInt() + padPx
                                )
                                if (lastReportedBounds != nextRect) {
                                    lastReportedBounds = nextRect
                                    callback(nextRect)
                                }
                            }
                    ) {
                        // Outer corner resize hit targets placed behind Surface in Z-order:
                        // touches along the outer 12dp gutter/corner brackets resize immediately
                        // while buttons & keys inside Surface keep top-most touch priority.
                        FloatingResizeCorner.entries.forEach { corner ->
                            val cornerAlignment = when (corner) {
                                FloatingResizeCorner.TOP_LEFT -> Alignment.TopStart
                                FloatingResizeCorner.TOP_RIGHT -> Alignment.TopEnd
                                FloatingResizeCorner.BOTTOM_LEFT -> Alignment.BottomStart
                                FloatingResizeCorner.BOTTOM_RIGHT -> Alignment.BottomEnd
                            }
                            FloatingCornerResizeZone(
                                corner = corner,
                                touchSize = cornerTouchSize,
                                modifier = Modifier.align(cornerAlignment),
                                onCornerDragStart = {
                                    syncStartFloatingState()
                                    isFloatingGestureActive = true
                                    activeResizeCorner = corner
                                },
                                onCornerDragDelta = { dxPx, dyPx ->
                                    val resized = FloatingKeyboardGeometry.resizeFromCorner(
                                        corner = corner,
                                        deltaXPx = dxPx,
                                        deltaYPx = dyPx,
                                        density = density.density,
                                        currentWidthDp = liveFloatingWidthDp.floatValue,
                                        currentHeightDp = liveFloatingHeightDp.floatValue,
                                        currentOffsetX = liveFloatingOffsetX.floatValue,
                                        currentOffsetY = liveFloatingOffsetY.floatValue,
                                        extraChromeWidthPx = extraChromeWidthPx,
                                        extraChromeHeightPx = extraChromeHeightPx,
                                        viewportWidthPx = latestViewportW,
                                        viewportHeightPx = latestViewportH,
                                        isTabletScreenWidth = latestIsTablet
                                    )
                                    liveFloatingWidthDp.floatValue = resized.widthDp
                                    liveFloatingHeightDp.floatValue = resized.heightDp
                                    liveFloatingOffsetX.floatValue = resized.offsetX
                                    liveFloatingOffsetY.floatValue = resized.offsetY
                                },
                                onCornerDragFinish = {
                                    activeResizeCorner = null
                                    isFloatingGestureActive = false
                                    currentOnUpdateSize(
                                        liveFloatingWidthDp.floatValue,
                                        liveFloatingHeightDp.floatValue
                                    )
                                    currentOnUpdateOffset(
                                        liveFloatingOffsetX.floatValue,
                                        liveFloatingOffsetY.floatValue
                                    )
                                }
                            )
                        }

                        KetomDeckSurface(
                            containerMod = Modifier
                                .padding(floatingCornerGutterDp)
                                .fillMaxWidth(),
                            controller = controller,
                            tokens = tokens,
                            isFloating = true,
                            metrics = metrics,
                            bottomInsetDp = bottomInsetDp,
                            isTabletScreenWidth = isTabletScreenWidth,
                            autoCapEnabled = autoCapEnabled,
                            incognitoMode = incognitoMode,
                            undoEnabled = undoEnabled,
                            showSnippetsDrawer = showSnippetsDrawer,
                            promptingSnippet = promptingSnippet,
                            activeSubPanel = activeSubPanel,
                            stripGapDp = stripGapDp,
                            emojiPanelHeightDp = emojiPanelHeightDp,
                            floatingBottomHandleHeightDp = floatingBottomHandleHeightDp,
                            isDraggingBottomHandle = isDraggingBottomHandle,
                            activeResizeCorner = activeResizeCorner,
                            floatingWidthDisplayDp = effectiveFloatingWidthDp.roundToInt(),
                            floatingHeightDisplayDp = effectiveFloatingHeightDp.roundToInt(),
                            onBottomHandleDragStart = onBottomDragStart,
                            onBottomHandleDragDelta = onBottomDragDelta,
                            onBottomHandleDragFinish = onBottomDragFinish,
                            onCycleLayoutMode = onCycleLayoutMode,
                            onToggleIncognito = onToggleIncognito,
                            onOtpTap = onOtpTapStable,
                            onDismissOtp = onDismissOtpStable,
                            onUndoTap = onUndoTapStable,
                            onClipTap = onClipTapStable,
                            onToggleEmoji = onToggleEmojiStable,
                            onToggleSnippets = onToggleSnippetsStable,
                            onSelectUndoPolicy = onSelectUndoPolicyStable,
                            onToggleUndoEnabled = onToggleUndoEnabledStable,
                            onUpdateHeightScale = onUpdateHeightScaleStable,
                            onToggleSubPanel = onToggleSubPanelStable,
                            onCloseSubPanel = onCloseSubPanelStable,
                            onDismissPrompt = onDismissPromptStable,
                            onInsertPromptSnippet = onInsertPromptSnippetStable,
                            onSelectSnippet = onSelectSnippetStable,
                            onCloseSnippetsDrawer = onCloseSnippetsDrawerStable
                        )

                        // Pure visual Gboard-style thick corner brackets drawn around the card perimeter
                        FloatingCornerBracketsOverlay(
                            gutterDp = floatingCornerGutterDp,
                            cardCornerRadiusDp = 20.dp,
                            isTablet = isTabletScreenWidth,
                            activeCorner = activeResizeCorner,
                            accentColor = tokens.syncAccent,
                            idleColor = tokens.onKeyboardDeckMuted.copy(alpha = 0.78f),
                            modifier = Modifier.matchParentSize()
                        )
                    }
                }
            }

            KeyboardLayoutMode.ONE_HANDED_LEFT,
            KeyboardLayoutMode.ONE_HANDED_RIGHT -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (settings.keyboardLayoutMode == KeyboardLayoutMode.ONE_HANDED_RIGHT) {
                        OneHandedGutterControls(
                            isRightDocked = true,
                            onFlipSide = onFlipOneHandedSide,
                            onExpandFull = onCycleLayoutMode,
                            modifier = Modifier
                                .weight(1f)
                                .padding(bottom = bottomInsetDp)
                        )
                    }
                    KetomDeckSurface(
                        containerMod = Modifier.width(effectiveSurfaceWidth),
                        controller = controller,
                        tokens = tokens,
                        isFloating = false,
                        metrics = metrics,
                        bottomInsetDp = bottomInsetDp,
                        isTabletScreenWidth = isTabletScreenWidth,
                        autoCapEnabled = autoCapEnabled,
                        incognitoMode = incognitoMode,
                        undoEnabled = undoEnabled,
                        showSnippetsDrawer = showSnippetsDrawer,
                        promptingSnippet = promptingSnippet,
                        activeSubPanel = activeSubPanel,
                        stripGapDp = stripGapDp,
                        emojiPanelHeightDp = emojiPanelHeightDp,
                        floatingBottomHandleHeightDp = floatingBottomHandleHeightDp,
                        isDraggingBottomHandle = false,
                        activeResizeCorner = null,
                        floatingWidthDisplayDp = effectiveFloatingWidthDp.roundToInt(),
                        floatingHeightDisplayDp = effectiveFloatingHeightDp.roundToInt(),
                        onBottomHandleDragStart = {},
                        onBottomHandleDragDelta = { _, _ -> },
                        onBottomHandleDragFinish = {},
                        onCycleLayoutMode = onCycleLayoutMode,
                        onToggleIncognito = onToggleIncognito,
                        onOtpTap = onOtpTapStable,
                        onDismissOtp = onDismissOtpStable,
                        onUndoTap = onUndoTapStable,
                        onClipTap = onClipTapStable,
                        onToggleEmoji = onToggleEmojiStable,
                        onToggleSnippets = onToggleSnippetsStable,
                        onSelectUndoPolicy = onSelectUndoPolicyStable,
                        onToggleUndoEnabled = onToggleUndoEnabledStable,
                        onUpdateHeightScale = onUpdateHeightScaleStable,
                        onToggleSubPanel = onToggleSubPanelStable,
                        onCloseSubPanel = onCloseSubPanelStable,
                        onDismissPrompt = onDismissPromptStable,
                        onInsertPromptSnippet = onInsertPromptSnippetStable,
                        onSelectSnippet = onSelectSnippetStable,
                        onCloseSnippetsDrawer = onCloseSnippetsDrawerStable
                    )
                    if (settings.keyboardLayoutMode == KeyboardLayoutMode.ONE_HANDED_LEFT) {
                        OneHandedGutterControls(
                            isRightDocked = false,
                            onFlipSide = onFlipOneHandedSide,
                            onExpandFull = onCycleLayoutMode,
                            modifier = Modifier
                                .weight(1f)
                                .padding(bottom = bottomInsetDp)
                        )
                    }
                }
            }

            KeyboardLayoutMode.STANDARD -> {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    KetomDeckSurface(
                        containerMod = Modifier.fillMaxWidth(),
                        controller = controller,
                        tokens = tokens,
                        isFloating = false,
                        metrics = metrics,
                        bottomInsetDp = bottomInsetDp,
                        isTabletScreenWidth = isTabletScreenWidth,
                        autoCapEnabled = autoCapEnabled,
                        incognitoMode = incognitoMode,
                        undoEnabled = undoEnabled,
                        showSnippetsDrawer = showSnippetsDrawer,
                        promptingSnippet = promptingSnippet,
                        activeSubPanel = activeSubPanel,
                        stripGapDp = stripGapDp,
                        emojiPanelHeightDp = emojiPanelHeightDp,
                        floatingBottomHandleHeightDp = floatingBottomHandleHeightDp,
                        isDraggingBottomHandle = false,
                        activeResizeCorner = null,
                        floatingWidthDisplayDp = effectiveFloatingWidthDp.roundToInt(),
                        floatingHeightDisplayDp = effectiveFloatingHeightDp.roundToInt(),
                        onBottomHandleDragStart = {},
                        onBottomHandleDragDelta = { _, _ -> },
                        onBottomHandleDragFinish = {},
                        onCycleLayoutMode = onCycleLayoutMode,
                        onToggleIncognito = onToggleIncognito,
                        onOtpTap = onOtpTapStable,
                        onDismissOtp = onDismissOtpStable,
                        onUndoTap = onUndoTapStable,
                        onClipTap = onClipTapStable,
                        onToggleEmoji = onToggleEmojiStable,
                        onToggleSnippets = onToggleSnippetsStable,
                        onSelectUndoPolicy = onSelectUndoPolicyStable,
                        onToggleUndoEnabled = onToggleUndoEnabledStable,
                        onUpdateHeightScale = onUpdateHeightScaleStable,
                        onToggleSubPanel = onToggleSubPanelStable,
                        onCloseSubPanel = onCloseSubPanelStable,
                        onDismissPrompt = onDismissPromptStable,
                        onInsertPromptSnippet = onInsertPromptSnippetStable,
                        onSelectSnippet = onSelectSnippetStable,
                        onCloseSnippetsDrawer = onCloseSnippetsDrawerStable
                    )
                }
            }
        }
    }
}

@Composable
private fun KetomDeckSurface(
    containerMod: Modifier,
    controller: KetomKeyboardController,
    tokens: KetomSurfaceTokens,
    isFloating: Boolean,
    metrics: AdaptiveKeyboardMetrics,
    bottomInsetDp: Dp,
    isTabletScreenWidth: Boolean,
    autoCapEnabled: Boolean,
    incognitoMode: Boolean,
    undoEnabled: Boolean,
    showSnippetsDrawer: Boolean,
    promptingSnippet: IndexedSnippetUiModel?,
    activeSubPanel: ActiveUtilitySubPanel,
    stripGapDp: Dp,
    emojiPanelHeightDp: Dp,
    floatingBottomHandleHeightDp: Dp,
    isDraggingBottomHandle: Boolean,
    activeResizeCorner: FloatingResizeCorner?,
    floatingWidthDisplayDp: Int,
    floatingHeightDisplayDp: Int,
    onBottomHandleDragStart: () -> Unit,
    onBottomHandleDragDelta: (Float, Float) -> Unit,
    onBottomHandleDragFinish: () -> Unit,
    onCycleLayoutMode: () -> Unit,
    onToggleIncognito: () -> Unit,
    onOtpTap: () -> Unit,
    onDismissOtp: () -> Unit,
    onUndoTap: () -> Unit,
    onClipTap: (ClipboardEntity) -> Unit,
    onToggleEmoji: () -> Unit,
    onToggleSnippets: () -> Unit,
    onSelectUndoPolicy: (UndoAutoClearPolicy) -> Unit,
    onToggleUndoEnabled: (Boolean) -> Unit,
    onUpdateHeightScale: (Float) -> Unit,
    onToggleSubPanel: (ActiveUtilitySubPanel) -> Unit,
    onCloseSubPanel: () -> Unit,
    onDismissPrompt: () -> Unit,
    onInsertPromptSnippet: (String) -> Unit,
    onSelectSnippet: (IndexedSnippetUiModel) -> Unit,
    onCloseSnippetsDrawer: () -> Unit
) {
    Surface(
        modifier = containerMod.testTag("ketom_keyboard_deck"),
        shape = if (isFloating) {
            RoundedCornerShape(20.dp)
        } else {
            RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)
        },
        color = tokens.keyboardDeck,
        tonalElevation = 6.dp,
        shadowElevation = if (isFloating) 12.dp else 4.dp,
        border = if (isFloating) {
            BorderStroke(
                width = 1.dp,
                color = if (activeResizeCorner != null || isDraggingBottomHandle) {
                    tokens.syncAccent.copy(alpha = 0.72f)
                } else {
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                }
            )
        } else null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = if (isFloating) 8.dp else metrics.deckHorizontalPadding,
                    end = if (isFloating) 8.dp else metrics.deckHorizontalPadding,
                    top = if (metrics.isTablet && !isFloating) 10.dp else 6.dp,
                    bottom = if (isFloating) 4.dp else metrics.deckBottomPadding + bottomInsetDp
                )
        ) {
            KeyboardUtilityAndClipboardStrip(
                controller = controller,
                undoEnabled = undoEnabled,
                incognitoMode = incognitoMode,
                showSnippetsDrawer = showSnippetsDrawer,
                activeSubPanel = activeSubPanel,
                metrics = metrics,
                onOtpTap = onOtpTap,
                onDismissOtp = onDismissOtp,
                onUndoTap = onUndoTap,
                onClipTap = onClipTap,
                onToggleEmoji = onToggleEmoji,
                onToggleSnippets = onToggleSnippets,
                onToggleIncognito = onToggleIncognito,
                onCycleLayoutMode = onCycleLayoutMode,
                onToggleUndoEnabled = onToggleUndoEnabled,
                onToggleSubPanel = onToggleSubPanel
            )

            Spacer(modifier = Modifier.height(stripGapDp))

            KeyboardDeckBody(
                controller = controller,
                autoCapEnabled = autoCapEnabled,
                isIncognito = incognitoMode,
                undoEnabled = undoEnabled,
                isTabletWidth = isTabletScreenWidth,
                activeSubPanel = activeSubPanel,
                metrics = metrics,
                stripGapDp = stripGapDp,
                emojiPanelHeightDp = emojiPanelHeightDp,
                showSnippetsDrawer = showSnippetsDrawer,
                promptingSnippet = promptingSnippet,
                onDismissPrompt = onDismissPrompt,
                onInsertPromptSnippet = onInsertPromptSnippet,
                onSelectSnippet = onSelectSnippet,
                onCloseSnippetsDrawer = onCloseSnippetsDrawer,
                onToggleUndoEnabled = onToggleUndoEnabled,
                onSelectUndoAutoClearPolicy = onSelectUndoPolicy,
                onUpdateHeightScale = onUpdateHeightScale,
                onCloseSubPanel = onCloseSubPanel
            )

            if (isFloating) {
                FloatingBottomDragHandle(
                    handleHeight = floatingBottomHandleHeightDp,
                    isTablet = isTabletScreenWidth,
                    isDragging = isDraggingBottomHandle,
                    isResizing = activeResizeCorner != null,
                    widthDp = floatingWidthDisplayDp,
                    heightDp = floatingHeightDisplayDp,
                    onDragStart = onBottomHandleDragStart,
                    onDragDelta = onBottomHandleDragDelta,
                    onDragFinish = onBottomHandleDragFinish
                )
            }
        }
    }
}

@Composable
private fun KeyboardPredictionStrip(
    controller: KetomKeyboardController,
    isIncognito: Boolean,
    metrics: AdaptiveKeyboardMetrics,
    onPredictionTap: (WordPrediction) -> Unit,
    onPredictionLongPress: (WordPrediction) -> Unit
) {
    val tokens = LocalKetomTokens.current
    val viewConfig = LocalViewConfiguration.current
    val touchSlopPx = viewConfig.touchSlop
    val longPressMs = viewConfig.longPressTimeoutMillis

    val predictions by controller.predictions.collectAsStateWithLifecycle()
    val isGliding by controller.isGlidingFlow.collectAsStateWithLifecycle()
    val removedWordNotice by controller.removedPredictionNoticeFlow.collectAsStateWithLifecycle()
    val isBackspaceRepeating by controller.isBackspaceRepeatingFlow.collectAsStateWithLifecycle()
    val visiblePredictions = remember(predictions) { predictions.take(3) }
    val currentOnTap by rememberUpdatedState(onPredictionTap)
    val currentOnLongPress by rememberUpdatedState(onPredictionLongPress)

    val stripCornerDp = (tokens.keyCornerRadiusDp ?: 12f).coerceIn(4f, 14f).dp
    val chipCornerDp = (tokens.keyCornerRadiusDp ?: 9f).coerceIn(4f, 12f).dp

    Surface(
        shape = RoundedCornerShape(stripCornerDp),
        color = tokens.keycapModifier.copy(alpha = 0.72f),
        border = if (tokens.showKeyBorder) BorderStroke(1.dp, tokens.keycapBorder) else null,
        modifier = Modifier
            .fillMaxWidth()
            .height(metrics.predictionStripHeight)
            .testTag("keyboard_prediction_strip")
    ) {
        when {
            removedWordNotice != null -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Removed \"$removedWordNotice\" from learned words",
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.syncAccent,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            visiblePredictions.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = if (isBackspaceRepeating) 0.55f else 1f },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = when {
                            isGliding -> "Gliding across keys..."
                            isIncognito -> "Incognito predictions (learning paused)"
                            else -> "Type or glide across keys for suggestions"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.onKeyboardDeckMuted,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            else -> {
                // Always allocate 3 fixed equal-width slots so candidate count changes never resize chips horizontally
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 4.dp, vertical = 3.dp)
                        .graphicsLayer { alpha = if (isBackspaceRepeating) 0.55f else 1f },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (metrics.isTablet) 8.dp else 4.dp)
                ) {
                    for (index in 0 until 3) {
                        val prediction = visiblePredictions.getOrNull(index)
                        if (prediction == null) {
                            Spacer(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                        } else {
                            var isPressed by remember(index) { mutableStateOf(false) }
                            val pressProgress = rememberKetomPressProgress(isPressed, tokens.keyTouchAnimationsEnabled)
                            val latestPrediction by rememberUpdatedState(prediction)
                            val isPrimary = index == 0
                            val restBg = when {
                                isPrimary && isGliding -> tokens.keycapAccent
                                isPrimary -> tokens.keycapStandard
                                else -> Color.Transparent
                            }

                            Surface(
                                shape = RoundedCornerShape(chipCornerDp),
                                color = lerp(restBg, tokens.keycapPressed, pressProgress.value),
                                border = if (tokens.showKeyBorder && isPrimary) {
                                    BorderStroke(1.dp, tokens.keycapBorder)
                                } else null,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                                    .ketomPressGraphicsLayer(
                                        pressProgress = pressProgress,
                                        animationsEnabled = tokens.keyTouchAnimationsEnabled,
                                        pressedScale = 0.96f
                                    )
                                    .testTag("prediction_chip_$index")
                                    .semantics {
                                        contentDescription = "Suggested word ${prediction.displayWord}. Hold to remove."
                                    }
                                    .onInstantTapOrLongPress(
                                        key = index,
                                        touchSlopPx = touchSlopPx,
                                        longPressTimeoutMs = longPressMs,
                                        onPressedChange = { isPressed = it },
                                        onTap = { currentOnTap(latestPrediction) },
                                        onLongPress = { currentOnLongPress(latestPrediction) }
                                    )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    if (isPrimary && isGliding) {
                                        Box(
                                            modifier = Modifier
                                                .padding(end = 5.dp)
                                                .size(if (metrics.isTablet) 7.dp else 6.dp)
                                                .clip(CircleShape)
                                                .background(tokens.onKeycapAccent)
                                        )
                                    } else if (prediction.isLearned && !isIncognito) {
                                        Icon(
                                            imageVector = Icons.Default.AutoAwesome,
                                            contentDescription = null,
                                            tint = if (isPrimary) {
                                                tokens.syncAccent
                                            } else {
                                                tokens.onKeyboardDeckMuted
                                            },
                                            modifier = Modifier
                                                .padding(end = 4.dp)
                                                .size(if (metrics.isTablet) 13.dp else 11.dp)
                                        )
                                    }
                                    Text(
                                        text = prediction.displayWord,
                                        fontSize = metrics.predictionFontSize,
                                        fontWeight = if (isPrimary) FontWeight.SemiBold else FontWeight.Medium,
                                        color = when {
                                            isPressed -> tokens.onKeycapPressed
                                            isPrimary && isGliding -> tokens.onKeycapAccent
                                            isPrimary -> tokens.onKeycapStandard
                                            else -> tokens.onKeyboardDeckMuted
                                        },
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyboardEmojiPickerPanel(
    recentEmojis: List<String>,
    panelHeight: Dp,
    metrics: AdaptiveKeyboardMetrics,
    isIncognito: Boolean,
    onEmojiTap: (String) -> Unit,
    onBackToTyping: () -> Unit,
    onBackspaceDown: () -> Unit,
    onBackspaceUp: () -> Unit
) {
    val tokens = LocalKetomTokens.current
    val touchSlopPx = LocalViewConfiguration.current.touchSlop
    var selectedCategory by remember { mutableStateOf(EmojiCategory.SMILEYS) }
    var backspacePressed by remember { mutableStateOf(false) }
    var abcPressed by remember { mutableStateOf(false) }

    val currentOnEmojiTap by rememberUpdatedState(onEmojiTap)
    val currentOnBack by rememberUpdatedState(onBackToTyping)
    val currentOnBackspaceDown by rememberUpdatedState(onBackspaceDown)
    val currentOnBackspaceUp by rememberUpdatedState(onBackspaceUp)

    val displayedItems = remember(selectedCategory, recentEmojis) {
        EmojiCatalog.itemsForCategory(selectedCategory, recentEmojis)
    }

    val footerHeight = if (metrics.isTablet) 46.dp else 40.dp
    val categoryBarHeight = if (metrics.isTablet) 42.dp else 36.dp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(panelHeight)
            .testTag("ketom_emoji_picker"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Category Tabs
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .height(categoryBarHeight),
            horizontalArrangement = Arrangement.spacedBy(if (metrics.isTablet) 8.dp else 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(EmojiCategory.entries, key = { it.id }) { category ->
                val isSelected = selectedCategory == category
                var tabPressed by remember { mutableStateOf(false) }
                val tabPressProgress = rememberKetomPressProgress(tabPressed, tokens.keyTouchAnimationsEnabled)
                val tabRestColor = if (isSelected) tokens.keycapAccent else tokens.keycapModifier.copy(alpha = 0.65f)

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = lerp(tabRestColor, tokens.keycapPressed, tabPressProgress.value),
                    modifier = Modifier
                        .height(categoryBarHeight)
                        .ketomPressGraphicsLayer(
                            pressProgress = tabPressProgress,
                            animationsEnabled = tokens.keyTouchAnimationsEnabled,
                            pressedScale = 0.94f
                        )
                        .testTag("emoji_tab_${category.id}")
                        .onScrollSafeInstantTap(
                            key = category.id,
                            touchSlopPx = touchSlopPx,
                            onPressedChange = { tabPressed = it },
                            onTap = { selectedCategory = category }
                        )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = if (metrics.isTablet) 14.dp else 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = category.iconGlyph,
                            fontSize = if (metrics.isTablet) 18.sp else 16.sp
                        )
                        if (metrics.isTablet || isSelected) {
                            Text(
                                text = category.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (isSelected) {
                                    tokens.onKeycapAccent
                                } else {
                                    tokens.onKeyboardDeckMuted
                                }
                            )
                        }
                    }
                }
            }
        }

        // Scrollable Emoji Grid
        LazyVerticalGrid(
            columns = GridCells.Fixed(metrics.emojiColumns),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("emoji_grid"),
            contentPadding = PaddingValues(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(if (metrics.isTablet) 6.dp else 2.dp),
            verticalArrangement = Arrangement.spacedBy(if (metrics.isTablet) 6.dp else 4.dp)
        ) {
            items(
                items = displayedItems,
                key = { "${it.category.id}_${it.symbol}" }
            ) { item ->
                var cellPressed by remember { mutableStateOf(false) }
                val cellPressProgress = rememberKetomPressProgress(cellPressed, tokens.keyTouchAnimationsEnabled)

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = lerp(Color.Transparent, tokens.keycapPressed, cellPressProgress.value),
                    modifier = Modifier
                        .height(metrics.emojiCellSize)
                        .ketomPressGraphicsLayer(
                            pressProgress = cellPressProgress,
                            animationsEnabled = tokens.keyTouchAnimationsEnabled,
                            pressedScale = 0.88f
                        )
                        .testTag("emoji_cell_${item.symbol}")
                        .semantics { contentDescription = item.label }
                        .onScrollSafeInstantTap(
                            key = item.symbol,
                            touchSlopPx = touchSlopPx,
                            onPressedChange = { cellPressed = it },
                            onTap = { currentOnEmojiTap(item.symbol) }
                        )
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = item.symbol,
                            fontSize = metrics.emojiFontSize
                        )
                    }
                }
            }
        }

        // Bottom Emoji Action Footer: [ABC] | status | [Backspace]
        val footerShape = RoundedCornerShape((tokens.keyCornerRadiusDp ?: 10f).coerceIn(4f, 14f).dp)
        val footerBorder = if (tokens.showKeyBorder) BorderStroke(1.dp, tokens.keycapBorder) else null
        val abcPressProgress = rememberKetomPressProgress(abcPressed, tokens.keyTouchAnimationsEnabled)
        val backspacePressProgress = rememberKetomPressProgress(backspacePressed, tokens.keyTouchAnimationsEnabled)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(footerHeight),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                shape = footerShape,
                color = lerp(tokens.keycapModifier, tokens.keycapPressed, abcPressProgress.value),
                border = footerBorder,
                modifier = Modifier
                    .height(footerHeight)
                    .ketomPressGraphicsLayer(
                        pressProgress = abcPressProgress,
                        animationsEnabled = tokens.keyTouchAnimationsEnabled,
                        pressedScale = 0.94f
                    )
                    .testTag("emoji_back_to_abc")
                    .onTouchDownAction(
                        onPressedChange = { abcPressed = it },
                        onDown = { currentOnBack() }
                    )
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = if (metrics.isTablet) 22.dp else 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "ABC",
                        fontSize = metrics.modifierFontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = lerp(tokens.onKeycapModifier, tokens.onKeycapPressed, abcPressProgress.value)
                    )
                }
            }

            Text(
                text = when {
                    selectedCategory == EmojiCategory.RECENT && recentEmojis.isEmpty() ->
                        "Popular picks${if (isIncognito) " • Incognito" else ""}"
                    selectedCategory == EmojiCategory.RECENT ->
                        "Recent (${recentEmojis.size})${if (isIncognito) " • Incognito" else ""}"
                    else ->
                        "${selectedCategory.label}${if (isIncognito) " • Incognito" else ""}"
                },
                style = MaterialTheme.typography.labelMedium,
                color = tokens.onKeyboardDeckMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Surface(
                shape = footerShape,
                color = lerp(tokens.keycapModifier, tokens.keycapPressed, backspacePressProgress.value),
                border = footerBorder,
                modifier = Modifier
                    .height(footerHeight)
                    .width(if (metrics.isTablet) 72.dp else 56.dp)
                    .ketomPressGraphicsLayer(
                        pressProgress = backspacePressProgress,
                        animationsEnabled = tokens.keyTouchAnimationsEnabled,
                        pressedScale = 0.94f
                    )
                    .testTag("emoji_backspace_button")
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            backspacePressed = true
                            currentOnBackspaceDown()
                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val tracked = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (tracked.changedToUpIgnoreConsumed() || !tracked.pressed) {
                                        break
                                    }
                                }
                            } finally {
                                backspacePressed = false
                                currentOnBackspaceUp()
                            }
                        }
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Backspace,
                        contentDescription = "Delete character or emoji",
                        tint = lerp(tokens.onKeycapModifier, tokens.onKeycapPressed, backspacePressProgress.value),
                        modifier = Modifier.size(if (metrics.isTablet) 22.dp else 19.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingBottomDragHandle(
    handleHeight: Dp,
    isTablet: Boolean,
    isDragging: Boolean,
    isResizing: Boolean,
    widthDp: Int,
    heightDp: Int,
    onDragStart: () -> Unit,
    onDragDelta: (Float, Float) -> Unit,
    onDragFinish: () -> Unit
) {
    val tokens = LocalKetomTokens.current
    val currentOnStart by rememberUpdatedState(onDragStart)
    val currentOnDelta by rememberUpdatedState(onDragDelta)
    val currentOnFinish by rememberUpdatedState(onDragFinish)
    var handleCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    val pillColor by animateColorAsState(
        targetValue = if (isDragging) {
            tokens.syncAccent
        } else {
            tokens.onKeyboardDeckMuted.copy(alpha = 0.62f)
        },
        animationSpec = tween(durationMillis = 100),
        label = "floating_bottom_drag_pill_color"
    )
    val pillScale by animateFloatAsState(
        targetValue = if (isDragging) 1.12f else 1f,
        animationSpec = tween(durationMillis = 90),
        label = "floating_bottom_drag_pill_scale"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(handleHeight),
        contentAlignment = Alignment.Center
    ) {
        // Centered drag strip below spacebar; leaves outer bottom corners free for resize handles
        Box(
            modifier = Modifier
                .fillMaxWidth(0.72f)
                .fillMaxHeight()
                .semantics { contentDescription = "Drag bar to move floating keyboard" }
                .testTag("floating_bottom_drag_handle")
                .onGloballyPositioned { handleCoords = it }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        currentOnStart()
                        var lastRootPos = handleCoords?.localToRoot(down.position) ?: down.position
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val tracked = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (tracked.changedToUpIgnoreConsumed() || !tracked.pressed) {
                                    break
                                }
                                val currRootPos = handleCoords?.localToRoot(tracked.position) ?: tracked.position
                                val dx = currRootPos.x - lastRootPos.x
                                val dy = currRootPos.y - lastRootPos.y
                                lastRootPos = currRootPos
                                if (dx != 0f || dy != 0f) {
                                    currentOnDelta(dx, dy)
                                }
                                tracked.consume()
                            }
                        } finally {
                            currentOnFinish()
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .width(if (isTablet) 60.dp else 48.dp)
                    .height(if (isTablet) 5.dp else 4.5.dp)
                    .graphicsLayer {
                        scaleX = pillScale
                        scaleY = pillScale
                    }
                    .clip(CircleShape)
                    .background(pillColor)
            )
        }

        if (isResizing) {
            Text(
                text = "$widthDp×$heightDp",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = tokens.syncAccent,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 10.dp)
            )
        }
    }
}

@Composable
private fun FloatingCornerResizeZone(
    corner: FloatingResizeCorner,
    touchSize: Dp,
    modifier: Modifier = Modifier,
    onCornerDragStart: () -> Unit,
    onCornerDragDelta: (Float, Float) -> Unit,
    onCornerDragFinish: () -> Unit
) {
    val currentOnStart by rememberUpdatedState(onCornerDragStart)
    val currentOnDelta by rememberUpdatedState(onCornerDragDelta)
    val currentOnFinish by rememberUpdatedState(onCornerDragFinish)
    var zoneCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    Box(
        modifier = modifier
            .size(touchSize)
            .semantics { contentDescription = "Drag corner to resize floating keyboard" }
            .testTag("floating_resize_${corner.name.lowercase()}")
            .onGloballyPositioned { zoneCoords = it }
            .pointerInput(corner) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    currentOnStart()
                    var lastRootPos = zoneCoords?.localToRoot(down.position) ?: down.position
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val tracked = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (tracked.changedToUpIgnoreConsumed() || !tracked.pressed) {
                                break
                            }
                            val currRootPos = zoneCoords?.localToRoot(tracked.position) ?: tracked.position
                            val dx = currRootPos.x - lastRootPos.x
                            val dy = currRootPos.y - lastRootPos.y
                            lastRootPos = currRootPos
                            if (dx != 0f || dy != 0f) {
                                currentOnDelta(dx, dy)
                            }
                            tracked.consume()
                        }
                    } finally {
                        currentOnFinish()
                    }
                }
            }
    )
}

@Composable
private fun FloatingCornerBracketsOverlay(
    gutterDp: Dp,
    cardCornerRadiusDp: Dp,
    isTablet: Boolean,
    activeCorner: FloatingResizeCorner?,
    accentColor: Color,
    idleColor: Color,
    modifier: Modifier = Modifier
) {
    val reusablePath = remember { Path() }
    Canvas(modifier = modifier) {
        val gutterPx = gutterDp.toPx()
        val gapPx = 3.dp.toPx()
        val inset = (gutterPx - gapPx).coerceAtLeast(2.dp.toPx())
        val left = inset
        val top = inset
        val right = size.width - inset
        val bottom = size.height - inset
        if (right <= left || bottom <= top) return@Canvas

        val radius = ((cardCornerRadiusDp + 3.dp).toPx())
            .coerceAtMost((right - left) * 0.28f)
            .coerceAtMost((bottom - top) * 0.28f)
        val arm = (if (isTablet) 14.dp else 10.dp).toPx()
        val baseStroke = (if (isTablet) 4.dp else 3.2.dp).toPx()
        val activeStroke = (if (isTablet) 5.dp else 4.dp).toPx()

        fun drawCornerBracket(corner: FloatingResizeCorner) {
            val isActive = activeCorner == corner
            val color = if (isActive) accentColor else idleColor
            val strokePx = if (isActive) activeStroke else baseStroke
            reusablePath.reset()
            when (corner) {
                FloatingResizeCorner.TOP_LEFT -> {
                    reusablePath.moveTo(left, top + radius + arm)
                    reusablePath.lineTo(left, top + radius)
                    reusablePath.quadraticTo(left, top, left + radius, top)
                    reusablePath.lineTo(left + radius + arm, top)
                }
                FloatingResizeCorner.TOP_RIGHT -> {
                    reusablePath.moveTo(right - radius - arm, top)
                    reusablePath.lineTo(right - radius, top)
                    reusablePath.quadraticTo(right, top, right, top + radius)
                    reusablePath.lineTo(right, top + radius + arm)
                }
                FloatingResizeCorner.BOTTOM_LEFT -> {
                    reusablePath.moveTo(left, bottom - radius - arm)
                    reusablePath.lineTo(left, bottom - radius)
                    reusablePath.quadraticTo(left, bottom, left + radius, bottom)
                    reusablePath.lineTo(left + radius + arm, bottom)
                }
                FloatingResizeCorner.BOTTOM_RIGHT -> {
                    reusablePath.moveTo(right - radius - arm, bottom)
                    reusablePath.lineTo(right - radius, bottom)
                    reusablePath.quadraticTo(right, bottom, right, bottom - radius)
                    reusablePath.lineTo(right, bottom - radius - arm)
                }
            }
            drawPath(
                path = reusablePath,
                color = color,
                style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        drawCornerBracket(FloatingResizeCorner.TOP_LEFT)
        drawCornerBracket(FloatingResizeCorner.TOP_RIGHT)
        drawCornerBracket(FloatingResizeCorner.BOTTOM_LEFT)
        drawCornerBracket(FloatingResizeCorner.BOTTOM_RIGHT)
    }
}

@Composable
private fun OneHandedGutterControls(
    isRightDocked: Boolean,
    onFlipSide: () -> Unit,
    onExpandFull: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalKetomTokens.current
    var flipPressed by remember { mutableStateOf(false) }
    var expandPressed by remember { mutableStateOf(false) }
    val flipPressProgress = rememberKetomPressProgress(flipPressed, tokens.keyTouchAnimationsEnabled)
    val expandPressProgress = rememberKetomPressProgress(expandPressed, tokens.keyTouchAnimationsEnabled)
    val currentOnFlip by rememberUpdatedState(onFlipSide)
    val currentOnExpand by rememberUpdatedState(onExpandFull)

    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = lerp(MaterialTheme.colorScheme.surfaceVariant, tokens.keycapPressed, flipPressProgress.value),
            modifier = Modifier
                .size(48.dp)
                .ketomPressGraphicsLayer(
                    pressProgress = flipPressProgress,
                    animationsEnabled = tokens.keyTouchAnimationsEnabled,
                    pressedScale = 0.92f
                )
                .testTag("one_handed_flip_button")
                .onTouchDownAction(
                    onPressedChange = { flipPressed = it },
                    onDown = { currentOnFlip() }
                )
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = if (isRightDocked) "←" else "→",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Surface(
            shape = CircleShape,
            color = lerp(MaterialTheme.colorScheme.surfaceVariant, tokens.keycapPressed, expandPressProgress.value),
            modifier = Modifier
                .size(48.dp)
                .ketomPressGraphicsLayer(
                    pressProgress = expandPressProgress,
                    animationsEnabled = tokens.keyTouchAnimationsEnabled,
                    pressedScale = 0.92f
                )
                .testTag("one_handed_expand_button")
                .onTouchDownAction(
                    onPressedChange = { expandPressed = it },
                    onDown = { currentOnExpand() }
                )
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.OpenInFull,
                    contentDescription = "Cycle keyboard layout",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

private enum class ActiveUtilitySubPanel {
    NONE,
    UNDO_FLOOR,
    HEIGHT_SCALE
}

/**
 * Isolated deck body so Undo Floor / Height Scale overlays fit strictly inside the existing
 * fixed-height [metrics.predictionStripHeight] band with zero IME height change or bounce.
 */
@Composable
private fun KeyboardDeckBody(
    controller: KetomKeyboardController,
    autoCapEnabled: Boolean,
    isIncognito: Boolean,
    undoEnabled: Boolean,
    isTabletWidth: Boolean,
    activeSubPanel: ActiveUtilitySubPanel,
    metrics: AdaptiveKeyboardMetrics,
    stripGapDp: Dp,
    emojiPanelHeightDp: Dp,
    showSnippetsDrawer: Boolean,
    promptingSnippet: IndexedSnippetUiModel?,
    onDismissPrompt: () -> Unit,
    onInsertPromptSnippet: (String) -> Unit,
    onSelectSnippet: (IndexedSnippetUiModel) -> Unit,
    onCloseSnippetsDrawer: () -> Unit,
    onToggleUndoEnabled: (Boolean) -> Unit,
    onSelectUndoAutoClearPolicy: (UndoAutoClearPolicy) -> Unit,
    onUpdateHeightScale: (Float) -> Unit,
    onCloseSubPanel: () -> Unit
) {
    val layer by controller.layerFlow.collectAsStateWithLifecycle()

    val onSearchQueryChangedStable = remember(controller) {
        { query: String -> controller.filterSnippetsAsync(query) }
    }
    val onEmojiTapStable = remember(controller, autoCapEnabled, isIncognito) {
        { symbol: String ->
            controller.onEmojiTap(
                emoji = symbol,
                autoCapEnabled = autoCapEnabled,
                isIncognito = isIncognito
            )
        }
    }
    val onBackToTypingStable = remember(controller) {
        { controller.openTypingLayerFromEmoji() }
    }
    val onBackspaceDownStable = remember(controller, autoCapEnabled) {
        { controller.onBackspacePressDown(autoCapEnabled) }
    }
    val onBackspaceUpStable = remember(controller, autoCapEnabled) {
        { controller.onBackspaceRelease(autoCapEnabled) }
    }
    val onPredictionTapStable = remember(controller, autoCapEnabled, isIncognito) {
        { prediction: WordPrediction ->
            controller.onPredictionTap(
                prediction = prediction,
                autoCapEnabled = autoCapEnabled,
                isIncognito = isIncognito
            )
        }
    }
    val onPredictionLongPressStable = remember(controller, autoCapEnabled, isIncognito) {
        { prediction: WordPrediction ->
            controller.onPredictionLongPressRemove(
                word = prediction.word,
                autoCapEnabled = autoCapEnabled,
                isIncognito = isIncognito
            )
        }
    }

    Box(modifier = Modifier.fillMaxWidth()) {
        when {
            promptingSnippet != null -> {
                SnippetVariablePromptPanel(
                    indexedSnippet = promptingSnippet,
                    panelHeight = emojiPanelHeightDp,
                    onCancel = onDismissPrompt,
                    onInsert = onInsertPromptSnippet
                )
            }

            showSnippetsDrawer -> {
                val filteredSnippets by controller.filteredSnippets.collectAsStateWithLifecycle()
                KeyboardSnippetsDrawer(
                    snippets = filteredSnippets,
                    drawerHeight = emojiPanelHeightDp,
                    onSearchQueryChanged = onSearchQueryChangedStable,
                    onSelectSnippet = onSelectSnippet,
                    onClose = onCloseSnippetsDrawer
                )
            }

            layer == KeyboardLayer.EMOJI -> {
                val recentEmojis by controller.recentEmojis.collectAsStateWithLifecycle()
                KeyboardEmojiPickerPanel(
                    recentEmojis = recentEmojis,
                    panelHeight = emojiPanelHeightDp,
                    metrics = metrics,
                    isIncognito = isIncognito,
                    onEmojiTap = onEmojiTapStable,
                    onBackToTyping = onBackToTypingStable,
                    onBackspaceDown = onBackspaceDownStable,
                    onBackspaceUp = onBackspaceUpStable
                )
            }

            else -> {
                Column(modifier = Modifier.fillMaxWidth()) {
                    KeyboardPredictionStrip(
                        controller = controller,
                        isIncognito = isIncognito,
                        metrics = metrics,
                        onPredictionTap = onPredictionTapStable,
                        onPredictionLongPress = onPredictionLongPressStable
                    )

                    Spacer(modifier = Modifier.height(stripGapDp))

                    KeyboardKeyMatrix(
                        controller = controller,
                        layer = layer,
                        autoCapEnabled = autoCapEnabled,
                        isIncognito = isIncognito,
                        metrics = metrics
                    )
                }
            }
        }

        // Fixed-height in-place sub-panel overlay: cross-fades directly over the prediction strip band
        // without changing IME vertical height or triggering WindowManager resize bounce.
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(metrics.predictionStripHeight)
        ) {
            UndoFloorDurationBar(
                visible = activeSubPanel == ActiveUtilitySubPanel.UNDO_FLOOR,
                undoEnabled = undoEnabled,
                controller = controller,
                metrics = metrics,
                onToggleUndoEnabled = onToggleUndoEnabled,
                onSelectPolicy = onSelectUndoAutoClearPolicy,
                onClose = onCloseSubPanel,
                modifier = Modifier.matchParentSize()
            )
            KeyboardHeightScaleBar(
                visible = activeSubPanel == ActiveUtilitySubPanel.HEIGHT_SCALE,
                isTabletWidth = isTabletWidth,
                controller = controller,
                metrics = metrics,
                onUpdateHeightScale = onUpdateHeightScale,
                onClose = onCloseSubPanel,
                modifier = Modifier.matchParentSize()
            )
        }
    }
}

@Composable
private fun UndoFloorDurationBar(
    visible: Boolean,
    undoEnabled: Boolean,
    controller: KetomKeyboardController,
    metrics: AdaptiveKeyboardMetrics,
    onToggleUndoEnabled: (Boolean) -> Unit,
    onSelectPolicy: (UndoAutoClearPolicy) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalKetomTokens.current
    val selectedPolicy by controller.undoAutoClearPolicyFlow.collectAsStateWithLifecycle()
    val currentOnToggleUndo by rememberUpdatedState(onToggleUndoEnabled)
    val currentOnSelectPolicy by rememberUpdatedState(onSelectPolicy)
    val currentOnClose by rememberUpdatedState(onClose)

    val togglePillWidth = if (metrics.isTablet) 58.dp else 44.dp
    val closeButtonSize = (metrics.predictionStripHeight - 6.dp).coerceIn(28.dp, 36.dp)

    AnimatedVisibility(
        visible = visible,
        modifier = modifier.clipToBounds(),
        enter = fadeIn(animationSpec = tween(durationMillis = 110, easing = FastOutSlowInEasing)),
        exit = fadeOut(animationSpec = tween(durationMillis = 90, easing = FastOutSlowInEasing))
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = tokens.keyboardDeck,
            modifier = Modifier.fillMaxSize()
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = tokens.keycapModifier.copy(alpha = 0.90f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)),
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("keyboard_undo_timer_picker")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = if (metrics.isTablet) 6.dp else 4.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (metrics.isTablet) 6.dp else 4.dp)
                ) {
                    // Direct Undo On/Off toggle right alongside Undo Floor controls (fixed dimensions = zero jitter)
                    var undoSwitchPressed by remember { mutableStateOf(false) }
                    val undoSwitchPressProgress = rememberKetomPressProgress(undoSwitchPressed, tokens.keyTouchAnimationsEnabled)
                    val switchBg by animateColorAsState(
                        targetValue = when {
                            undoSwitchPressed -> tokens.keycapPressed
                            undoEnabled -> tokens.keycapAccent
                            else -> tokens.keycapStandard
                        },
                        animationSpec = tween(durationMillis = 100),
                        label = "undo_floor_switch_bg"
                    )
                    val switchBorder by animateColorAsState(
                        targetValue = if (undoEnabled) {
                            tokens.syncAccent
                        } else {
                            tokens.keycapBorder
                        },
                        animationSpec = tween(durationMillis = 100),
                        label = "undo_floor_switch_border"
                    )
                    val switchTextColor by animateColorAsState(
                        targetValue = if (undoEnabled) {
                            tokens.onKeycapAccent
                        } else {
                            tokens.onKeycapStandard
                        },
                        animationSpec = tween(durationMillis = 100),
                        label = "undo_floor_switch_text"
                    )

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = switchBg,
                        border = BorderStroke(1.dp, switchBorder),
                        modifier = Modifier
                            .width(togglePillWidth)
                            .fillMaxHeight()
                            .ketomPressGraphicsLayer(
                                pressProgress = undoSwitchPressProgress,
                                animationsEnabled = tokens.keyTouchAnimationsEnabled,
                                pressedScale = 0.94f
                            )
                            .testTag("keyboard_undo_floor_enabled_toggle")
                            .onTouchDownAction(
                                key = "undo_floor_enable",
                                onPressedChange = { undoSwitchPressed = it },
                                onDown = { currentOnToggleUndo(!undoEnabled) }
                            )
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (undoEnabled) "On" else "Off",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFeatureSettings = "tnum"
                                ),
                                fontWeight = FontWeight.Bold,
                                color = switchTextColor,
                                maxLines = 1,
                                softWrap = false,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    if (metrics.isTablet) {
                        Icon(
                            imageVector = Icons.Default.Schedule,
                            contentDescription = null,
                            tint = tokens.syncAccent,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Floor:",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.onKeyboardDeckMuted,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    UndoAutoClearPolicy.entries.forEach { policy ->
                        val isSelected = selectedPolicy == policy
                        var optionPressed by remember { mutableStateOf(false) }
                        val optionPressProgress = rememberKetomPressProgress(optionPressed, tokens.keyTouchAnimationsEnabled)

                        val bgColor by animateColorAsState(
                            targetValue = when {
                                optionPressed -> tokens.keycapPressed
                                isSelected -> tokens.keycapAccent
                                else -> tokens.keycapStandard
                            },
                            animationSpec = tween(durationMillis = 100),
                            label = "undo_floor_bg_${policy.wireValue}"
                        )
                        val borderColor by animateColorAsState(
                            targetValue = if (isSelected) {
                                tokens.syncAccent
                            } else {
                                tokens.keycapBorder
                            },
                            animationSpec = tween(durationMillis = 100),
                            label = "undo_floor_border_${policy.wireValue}"
                        )
                        val contentColor by animateColorAsState(
                            targetValue = if (isSelected) {
                                tokens.onKeycapAccent
                            } else {
                                tokens.onKeycapStandard
                            },
                            animationSpec = tween(durationMillis = 100),
                            label = "undo_floor_text_${policy.wireValue}"
                        )

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = bgColor,
                            border = BorderStroke(1.dp, borderColor),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .graphicsLayer {
                                    alpha = if (undoEnabled) 1f else 0.52f
                                    if (tokens.keyTouchAnimationsEnabled) {
                                        val s = 1f - 0.05f * optionPressProgress.value
                                        scaleX = s
                                        scaleY = s
                                    }
                                }
                                .testTag("keyboard_undo_timer_${policy.wireValue}")
                                .onTouchDownAction(
                                    key = policy.wireValue,
                                    onPressedChange = { optionPressed = it },
                                    onDown = { currentOnSelectPolicy(policy) }
                                )
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = policy.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFeatureSettings = "tnum"
                                    ),
                                    fontWeight = FontWeight.SemiBold,
                                    color = contentColor,
                                    maxLines = 1,
                                    softWrap = false,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    var closePressed by remember { mutableStateOf(false) }
                    val closePressProgress = rememberKetomPressProgress(closePressed, tokens.keyTouchAnimationsEnabled)
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = lerp(tokens.keycapStandard, tokens.keycapPressed, closePressProgress.value),
                        border = BorderStroke(1.dp, tokens.keycapBorder),
                        modifier = Modifier
                            .size(closeButtonSize)
                            .ketomPressGraphicsLayer(
                                pressProgress = closePressProgress,
                                animationsEnabled = tokens.keyTouchAnimationsEnabled,
                                pressedScale = 0.92f
                            )
                            .testTag("keyboard_undo_timer_close")
                            .onTouchDownAction(
                                key = "undo_floor_close",
                                onPressedChange = { closePressed = it },
                                onDown = { currentOnClose() }
                            )
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close undo timer options",
                                tint = tokens.onKeycapStandard,
                                modifier = Modifier.size(if (metrics.isTablet) 16.dp else 14.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UndoFloorToggleChip(
    controller: KetomKeyboardController,
    showPicker: Boolean,
    metrics: AdaptiveKeyboardMetrics,
    onTogglePicker: () -> Unit
) {
    val tokens = LocalKetomTokens.current
    val selectedPolicy by controller.undoAutoClearPolicyFlow.collectAsStateWithLifecycle()
    val currentOnToggle by rememberUpdatedState(onTogglePicker)
    var undoTimerPressed by remember { mutableStateOf(false) }
    val pressProgress = rememberKetomPressProgress(undoTimerPressed, tokens.keyTouchAnimationsEnabled)

    val chipHeight = metrics.utilityButtonSize
    // Fixed width prevents 2-char ("5m") vs 3-char ("10m", "15m", "Off") shifts in the strip
    val chipWidth = if (metrics.isTablet) 64.dp else 54.dp

    val bgColor by animateColorAsState(
        targetValue = when {
            undoTimerPressed -> tokens.keycapPressed
            showPicker -> tokens.keycapAccent
            else -> tokens.keycapModifier
        },
        animationSpec = tween(durationMillis = 100),
        label = "undo_floor_toggle_bg"
    )
    val contentTint = if (showPicker) tokens.onKeycapAccent else tokens.onKeycapModifier

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
        border = if (tokens.showKeyBorder) BorderStroke(1.dp, tokens.keycapBorder) else null,
        modifier = Modifier
            .width(chipWidth)
            .height(chipHeight)
            .ketomPressGraphicsLayer(
                pressProgress = pressProgress,
                animationsEnabled = tokens.keyTouchAnimationsEnabled,
                pressedScale = 0.94f
            )
            .testTag("keyboard_undo_timer_toggle")
            .onTouchDownAction(
                onPressedChange = { undoTimerPressed = it },
                onDown = { currentOnToggle() }
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Default.Schedule,
                contentDescription = "Configure undo auto-clear timer",
                tint = contentTint,
                modifier = Modifier.size(if (metrics.isTablet) 14.dp else 12.dp)
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = selectedPolicy.shortLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFeatureSettings = "tnum"
                ),
                fontWeight = FontWeight.SemiBold,
                color = contentTint,
                maxLines = 1,
                softWrap = false,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun KeyboardHeightScaleBar(
    visible: Boolean,
    isTabletWidth: Boolean,
    controller: KetomKeyboardController,
    metrics: AdaptiveKeyboardMetrics,
    onUpdateHeightScale: (Float) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalKetomTokens.current
    val currentScale by (
        if (isTabletWidth) controller.tabletHeightScaleFlow else controller.phoneHeightScaleFlow
        ).collectAsStateWithLifecycle()
    val currentOnUpdate by rememberUpdatedState(onUpdateHeightScale)
    val currentOnClose by rememberUpdatedState(onClose)

    val stepButtonSize = (metrics.predictionStripHeight - 6.dp).coerceIn(28.dp, 36.dp)
    val scalePct = (currentScale * 100f).roundToInt()
    val matchedPreset = KeyboardHeightPreset.matchingPreset(currentScale)

    AnimatedVisibility(
        visible = visible,
        modifier = modifier.clipToBounds(),
        enter = fadeIn(animationSpec = tween(durationMillis = 110, easing = FastOutSlowInEasing)),
        exit = fadeOut(animationSpec = tween(durationMillis = 90, easing = FastOutSlowInEasing))
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = tokens.keyboardDeck,
            modifier = Modifier.fillMaxSize()
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = tokens.keycapModifier.copy(alpha = 0.90f),
                border = BorderStroke(1.dp, tokens.keycapBorder),
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("keyboard_height_scale_picker")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = if (metrics.isTablet) 6.dp else 4.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (metrics.isTablet) 6.dp else 3.dp)
                ) {
                    Row(
                        modifier = Modifier.width(if (metrics.isTablet) 58.dp else 42.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (metrics.isTablet) {
                            Icon(
                                imageVector = Icons.Default.TabletAndroid,
                                contentDescription = "Tablet keyboard height",
                                tint = tokens.syncAccent,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = "$scalePct%",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFeatureSettings = "tnum"
                            ),
                            fontWeight = FontWeight.Bold,
                            color = tokens.onKeycapModifier,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    var minusPressed by remember { mutableStateOf(false) }
                    val minusPressProgress = rememberKetomPressProgress(minusPressed, tokens.keyTouchAnimationsEnabled)
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = lerp(tokens.keycapStandard, tokens.keycapPressed, minusPressProgress.value),
                        border = BorderStroke(1.dp, tokens.keycapBorder),
                        modifier = Modifier
                            .size(stepButtonSize)
                            .ketomPressGraphicsLayer(
                                pressProgress = minusPressProgress,
                                animationsEnabled = tokens.keyTouchAnimationsEnabled,
                                pressedScale = 0.92f
                            )
                            .testTag("keyboard_height_step_down")
                            .onTouchDownAction(
                                key = "height_minus",
                                onPressedChange = { minusPressed = it },
                                onDown = {
                                    val next = (((currentScale - 0.05f) * 20f).roundToInt() / 20f)
                                    currentOnUpdate(clampKeyboardHeightScale(next))
                                }
                            )
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Remove,
                                contentDescription = "Decrease keyboard height",
                                tint = tokens.onKeycapStandard,
                                modifier = Modifier.size(if (metrics.isTablet) 16.dp else 14.dp)
                            )
                        }
                    }

                    KeyboardHeightPreset.entries.forEach { preset ->
                        val isSelected = matchedPreset == preset
                        var optionPressed by remember { mutableStateOf(false) }
                        val optionPressProgress = rememberKetomPressProgress(optionPressed, tokens.keyTouchAnimationsEnabled)

                        val bgColor by animateColorAsState(
                            targetValue = when {
                                optionPressed -> tokens.keycapPressed
                                isSelected -> tokens.keycapAccent
                                else -> tokens.keycapStandard
                            },
                            animationSpec = tween(durationMillis = 100),
                            label = "height_preset_bg_${preset.wireValue}"
                        )
                        val borderColor by animateColorAsState(
                            targetValue = if (isSelected) {
                                tokens.syncAccent
                            } else {
                                tokens.keycapBorder
                            },
                            animationSpec = tween(durationMillis = 100),
                            label = "height_preset_border_${preset.wireValue}"
                        )
                        val contentColor by animateColorAsState(
                            targetValue = if (isSelected) {
                                tokens.onKeycapAccent
                            } else {
                                tokens.onKeycapStandard
                            },
                            animationSpec = tween(durationMillis = 100),
                            label = "height_preset_text_${preset.wireValue}"
                        )

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = bgColor,
                            border = BorderStroke(1.dp, borderColor),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .ketomPressGraphicsLayer(
                                    pressProgress = optionPressProgress,
                                    animationsEnabled = tokens.keyTouchAnimationsEnabled,
                                    pressedScale = 0.95f
                                )
                                .testTag("keyboard_height_preset_${preset.wireValue}")
                                .onTouchDownAction(
                                    key = preset.wireValue,
                                    onPressedChange = { optionPressed = it },
                                    onDown = { currentOnUpdate(preset.scale) }
                                )
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (metrics.isTablet) preset.label else preset.shortLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFeatureSettings = "tnum"
                                    ),
                                    fontWeight = FontWeight.SemiBold,
                                    color = contentColor,
                                    maxLines = 1,
                                    softWrap = false,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    var plusPressed by remember { mutableStateOf(false) }
                    val plusPressProgress = rememberKetomPressProgress(plusPressed, tokens.keyTouchAnimationsEnabled)
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = lerp(tokens.keycapStandard, tokens.keycapPressed, plusPressProgress.value),
                        border = BorderStroke(1.dp, tokens.keycapBorder),
                        modifier = Modifier
                            .size(stepButtonSize)
                            .ketomPressGraphicsLayer(
                                pressProgress = plusPressProgress,
                                animationsEnabled = tokens.keyTouchAnimationsEnabled,
                                pressedScale = 0.92f
                            )
                            .testTag("keyboard_height_step_up")
                            .onTouchDownAction(
                                key = "height_plus",
                                onPressedChange = { plusPressed = it },
                                onDown = {
                                    val next = (((currentScale + 0.05f) * 20f).roundToInt() / 20f)
                                    currentOnUpdate(clampKeyboardHeightScale(next))
                                }
                            )
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Increase keyboard height",
                                tint = tokens.onKeycapStandard,
                                modifier = Modifier.size(if (metrics.isTablet) 16.dp else 14.dp)
                            )
                        }
                    }

                    var closePressed by remember { mutableStateOf(false) }
                    val heightCloseProgress = rememberKetomPressProgress(closePressed, tokens.keyTouchAnimationsEnabled)
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = lerp(tokens.keycapStandard, tokens.keycapPressed, heightCloseProgress.value),
                        border = BorderStroke(1.dp, tokens.keycapBorder),
                        modifier = Modifier
                            .size(stepButtonSize)
                            .ketomPressGraphicsLayer(
                                pressProgress = heightCloseProgress,
                                animationsEnabled = tokens.keyTouchAnimationsEnabled,
                                pressedScale = 0.92f
                            )
                            .testTag("keyboard_height_scale_close")
                            .onTouchDownAction(
                                key = "height_scale_close",
                                onPressedChange = { closePressed = it },
                                onDown = { currentOnClose() }
                            )
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close keyboard height options",
                                tint = tokens.onKeycapStandard,
                                modifier = Modifier.size(if (metrics.isTablet) 16.dp else 14.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyboardUtilityAndClipboardStrip(
    controller: KetomKeyboardController,
    undoEnabled: Boolean,
    incognitoMode: Boolean,
    showSnippetsDrawer: Boolean,
    activeSubPanel: ActiveUtilitySubPanel,
    metrics: AdaptiveKeyboardMetrics,
    onOtpTap: () -> Unit,
    onDismissOtp: () -> Unit,
    onUndoTap: () -> Unit,
    onClipTap: (ClipboardEntity) -> Unit,
    onToggleEmoji: () -> Unit,
    onToggleSnippets: () -> Unit,
    onToggleIncognito: () -> Unit,
    onCycleLayoutMode: () -> Unit,
    onToggleUndoEnabled: (Boolean) -> Unit = {},
    onToggleSubPanel: (ActiveUtilitySubPanel) -> Unit = {}
) {
    val tokens = LocalKetomTokens.current
    val touchSlopPx = LocalViewConfiguration.current.touchSlop
    val buttonSize = metrics.utilityButtonSize
    val chipHeight = metrics.utilityButtonSize
    val stripGap = if (metrics.isTablet) 8.dp else 4.dp

    val currentOnToggleSnippets by rememberUpdatedState(onToggleSnippets)
    val currentOnToggleIncognito by rememberUpdatedState(onToggleIncognito)
    val currentOnCycleLayoutMode by rememberUpdatedState(onCycleLayoutMode)
    val currentOnToggleUndoEnabled by rememberUpdatedState(onToggleUndoEnabled)
    val currentOnToggleSubPanel by rememberUpdatedState(onToggleSubPanel)

    val showUndoTimerPicker = activeSubPanel == ActiveUtilitySubPanel.UNDO_FLOOR
    val showHeightPicker = activeSubPanel == ActiveUtilitySubPanel.HEIGHT_SCALE

    var undoTogglePressed by remember { mutableStateOf(false) }
    var snippetsPressed by remember { mutableStateOf(false) }
    var incognitoPressed by remember { mutableStateOf(false) }
    var heightTogglePressed by remember { mutableStateOf(false) }
    var layoutCyclePressed by remember { mutableStateOf(false) }

    // Fixed-height Top Bar: in-place status overlays never shift vertical keyboard height
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(metrics.utilityStripHeight)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(stripGap)
        ) {
            OtpQuickChipSlot(
                controller = controller,
                chipHeight = chipHeight,
                metrics = metrics,
                onOtpTap = onOtpTap,
                onDismissOtp = onDismissOtp
            )

            val onToggleUndoPickerStable = remember {
                { currentOnToggleSubPanel(ActiveUtilitySubPanel.UNDO_FLOOR) }
            }

            if (undoEnabled || showUndoTimerPicker) {
                UndoControlsSlot(
                    controller = controller,
                    undoEnabled = undoEnabled,
                    chipHeight = chipHeight,
                    showUndoTimerPicker = showUndoTimerPicker,
                    metrics = metrics,
                    onUndoTap = onUndoTap,
                    onTogglePicker = onToggleUndoPickerStable
                )
            }

            if (incognitoMode) {
                val incognitoBadgePress = rememberKetomPressProgress(incognitoPressed, tokens.keyTouchAnimationsEnabled)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = lerp(tokens.incognitoAccent.copy(alpha = 0.2f), tokens.incognitoAccent.copy(alpha = 0.35f), incognitoBadgePress.value),
                    border = BorderStroke(1.dp, tokens.incognitoAccent.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .height(chipHeight)
                        .ketomPressGraphicsLayer(
                            pressProgress = incognitoBadgePress,
                            animationsEnabled = tokens.keyTouchAnimationsEnabled,
                            pressedScale = 0.94f
                        )
                        .testTag("keyboard_incognito_badge")
                        .onTouchDownAction(
                            onPressedChange = { incognitoPressed = it },
                            onDown = { currentOnToggleIncognito() }
                        )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = if (metrics.isTablet) 12.dp else 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.VisibilityOff,
                            contentDescription = "Incognito active",
                            tint = tokens.incognitoAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Incognito",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.incognitoAccent
                        )
                    }
                }
            }

            // Center slot keeps ClipboardQuickChipsRow mounted and overlays word-delete pill in-place
            UtilityCenterClipboardOrDeleteSlot(
                controller = controller,
                chipHeight = chipHeight,
                touchSlopPx = touchSlopPx,
                metrics = metrics,
                onClipTap = onClipTap,
                modifier = Modifier
                    .weight(1f)
                    .height(chipHeight)
            )

            // Emoji Picker toggle button (isolated layer collection)
            EmojiLayerToggleButton(
                controller = controller,
                buttonSize = buttonSize,
                metrics = metrics,
                onToggleEmoji = onToggleEmoji
            )

            // Snippets & Macros button
            val snippetsPress = rememberKetomPressProgress(snippetsPressed, tokens.keyTouchAnimationsEnabled)
            val snippetsRestBg = if (showSnippetsDrawer) tokens.keycapAccent else tokens.keycapModifier
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = lerp(snippetsRestBg, tokens.keycapPressed, snippetsPress.value),
                border = if (tokens.showKeyBorder) BorderStroke(1.dp, tokens.keycapBorder) else null,
                modifier = Modifier
                    .size(buttonSize)
                    .ketomPressGraphicsLayer(
                        pressProgress = snippetsPress,
                        animationsEnabled = tokens.keyTouchAnimationsEnabled,
                        pressedScale = 0.92f
                    )
                    .testTag("keyboard_snippets_button")
                    .onTouchDownAction(
                        onPressedChange = { snippetsPressed = it },
                        onDown = { currentOnToggleSnippets() }
                    )
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.SnippetFolder,
                        contentDescription = "Snippets and macros",
                        tint = if (showSnippetsDrawer) tokens.onKeycapAccent else tokens.onKeycapModifier,
                        modifier = Modifier.size(if (metrics.isTablet) 20.dp else 18.dp)
                    )
                }
            }

            // Incognito toggle icon
            if (!incognitoMode) {
                val incogPress = rememberKetomPressProgress(incognitoPressed, tokens.keyTouchAnimationsEnabled)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = lerp(tokens.keycapModifier, tokens.keycapPressed, incogPress.value),
                    border = if (tokens.showKeyBorder) BorderStroke(1.dp, tokens.keycapBorder) else null,
                    modifier = Modifier
                        .size(buttonSize)
                        .ketomPressGraphicsLayer(
                            pressProgress = incogPress,
                            animationsEnabled = tokens.keyTouchAnimationsEnabled,
                            pressedScale = 0.92f
                        )
                        .testTag("keyboard_incognito_toggle")
                        .onTouchDownAction(
                            onPressedChange = { incognitoPressed = it },
                            onDown = { currentOnToggleIncognito() }
                        )
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.VisibilityOff,
                            contentDescription = "Enable incognito mode",
                            tint = tokens.onKeycapModifier,
                            modifier = Modifier.size(if (metrics.isTablet) 19.dp else 17.dp)
                        )
                    }
                }
            }

            // Direct fixed-size Undo On/Off toggle button in the utility strip (zero layout jitter)
            val undoTogglePress = rememberKetomPressProgress(undoTogglePressed, tokens.keyTouchAnimationsEnabled)
            val undoToggleBg by animateColorAsState(
                targetValue = when {
                    undoTogglePressed -> tokens.keycapPressed
                    undoEnabled -> tokens.keycapAccent
                    else -> tokens.keycapModifier.copy(alpha = 0.6f)
                },
                animationSpec = tween(durationMillis = 100),
                label = "utility_undo_toggle_bg"
            )
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = undoToggleBg,
                border = if (!undoEnabled || tokens.showKeyBorder) {
                    BorderStroke(1.dp, tokens.keycapBorder)
                } else null,
                modifier = Modifier
                    .size(buttonSize)
                    .ketomPressGraphicsLayer(
                        pressProgress = undoTogglePress,
                        animationsEnabled = tokens.keyTouchAnimationsEnabled,
                        pressedScale = 0.92f
                    )
                    .testTag("keyboard_undo_enabled_toggle")
                    .onTouchDownAction(
                        onPressedChange = { undoTogglePressed = it },
                        onDown = { currentOnToggleUndoEnabled(!undoEnabled) }
                    )
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Undo,
                        contentDescription = if (undoEnabled) "Disable Undo feature" else "Enable Undo feature",
                        tint = if (undoEnabled) {
                            tokens.onKeycapAccent
                        } else {
                            tokens.onKeycapModifier.copy(alpha = 0.50f)
                        },
                        modifier = Modifier.size(if (metrics.isTablet) 19.dp else 17.dp)
                    )
                }
            }

            // Keyboard Height / Size Scale bar toggle button (fixed size = zero layout jitter)
            val heightTogglePress = rememberKetomPressProgress(heightTogglePressed, tokens.keyTouchAnimationsEnabled)
            val heightToggleBg by animateColorAsState(
                targetValue = when {
                    heightTogglePressed -> tokens.keycapPressed
                    showHeightPicker -> tokens.keycapAccent
                    else -> tokens.keycapModifier
                },
                animationSpec = tween(durationMillis = 100),
                label = "utility_height_toggle_bg"
            )
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = heightToggleBg,
                border = if (tokens.showKeyBorder) BorderStroke(1.dp, tokens.keycapBorder) else null,
                modifier = Modifier
                    .size(buttonSize)
                    .ketomPressGraphicsLayer(
                        pressProgress = heightTogglePress,
                        animationsEnabled = tokens.keyTouchAnimationsEnabled,
                        pressedScale = 0.92f
                    )
                    .testTag("keyboard_height_toggle")
                    .onTouchDownAction(
                        onPressedChange = { heightTogglePressed = it },
                        onDown = { currentOnToggleSubPanel(ActiveUtilitySubPanel.HEIGHT_SCALE) }
                    )
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Height,
                        contentDescription = "Adjust keyboard height",
                        tint = if (showHeightPicker) {
                            tokens.onKeycapAccent
                        } else {
                            tokens.onKeycapModifier
                        },
                        modifier = Modifier.size(if (metrics.isTablet) 19.dp else 17.dp)
                    )
                }
            }

            // Layout mode cycle (Full / 1H Left / 1H Right / Floating)
            val layoutCyclePress = rememberKetomPressProgress(layoutCyclePressed, tokens.keyTouchAnimationsEnabled)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = lerp(tokens.keycapModifier, tokens.keycapPressed, layoutCyclePress.value),
                border = if (tokens.showKeyBorder) BorderStroke(1.dp, tokens.keycapBorder) else null,
                modifier = Modifier
                    .size(buttonSize)
                    .ketomPressGraphicsLayer(
                        pressProgress = layoutCyclePress,
                        animationsEnabled = tokens.keyTouchAnimationsEnabled,
                        pressedScale = 0.92f
                    )
                    .testTag("keyboard_layout_cycle_button")
                    .onTouchDownAction(
                        onPressedChange = { layoutCyclePressed = it },
                        onDown = { currentOnCycleLayoutMode() }
                    )
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.AspectRatio,
                        contentDescription = "Switch keyboard layout mode",
                        tint = tokens.onKeycapModifier,
                        modifier = Modifier.size(if (metrics.isTablet) 19.dp else 17.dp)
                    )
                }
            }
        }

        // In-place full-width overlay during active swipe-select or spacebar cursor drag (zero vertical height jump)
        UtilityGestureDragOverlay(
            controller = controller,
            modifier = Modifier.matchParentSize()
        )
    }
}

@Composable
private fun OtpQuickChipSlot(
    controller: KetomKeyboardController,
    chipHeight: Dp,
    metrics: AdaptiveKeyboardMetrics,
    onOtpTap: () -> Unit,
    onDismissOtp: () -> Unit
) {
    val otp = controller.detectedOtp.collectAsStateWithLifecycle().value ?: return
    val tokens = LocalKetomTokens.current
    val currentOnOtpTap by rememberUpdatedState(onOtpTap)
    val currentOnDismissOtp by rememberUpdatedState(onDismissOtp)
    var otpPressed by remember { mutableStateOf(false) }
    var otpDismissPressed by remember { mutableStateOf(false) }
    val otpPressProgress = rememberKetomPressProgress(otpPressed, tokens.keyTouchAnimationsEnabled)

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = lerp(tokens.keycapAccent, tokens.keycapPressed, otpPressProgress.value),
        border = BorderStroke(1.dp, tokens.syncAccent.copy(alpha = 0.65f)),
        modifier = Modifier
            .height(chipHeight)
            .ketomPressGraphicsLayer(
                pressProgress = otpPressProgress,
                animationsEnabled = tokens.keyTouchAnimationsEnabled,
                pressedScale = 0.95f
            )
            .testTag("keyboard_otp_chip")
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier
                    .height(chipHeight)
                    .onTouchDownAction(
                        key = otp.code,
                        onPressedChange = { otpPressed = it },
                        onDown = { currentOnOtpTap() }
                    )
                    .padding(
                        start = if (metrics.isTablet) 12.dp else 9.dp,
                        end = if (metrics.isTablet) 8.dp else 6.dp
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Pin,
                    contentDescription = "Verification code detected",
                    tint = tokens.onKeycapAccent,
                    modifier = Modifier.size(if (metrics.isTablet) 17.dp else 15.dp)
                )
                Text(
                    text = "Paste ${otp.code}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = tokens.onKeycapAccent,
                    maxLines = 1
                )
            }
            val otpDismissProgress = rememberKetomPressProgress(otpDismissPressed, tokens.keyTouchAnimationsEnabled)
            Surface(
                shape = CircleShape,
                color = lerp(Color.Transparent, tokens.onKeycapAccent.copy(alpha = 0.22f), otpDismissProgress.value),
                modifier = Modifier
                    .padding(end = 4.dp)
                    .size(if (metrics.isTablet) 28.dp else 24.dp)
                    .ketomPressGraphicsLayer(
                        pressProgress = otpDismissProgress,
                        animationsEnabled = tokens.keyTouchAnimationsEnabled,
                        pressedScale = 0.90f
                    )
                    .testTag("keyboard_otp_dismiss")
                    .onTouchDownAction(
                        key = "dismiss_${otp.code}",
                        onPressedChange = { otpDismissPressed = it },
                        onDown = { currentOnDismissOtp() }
                    )
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Dismiss verification code",
                        tint = tokens.onKeycapAccent,
                        modifier = Modifier.size(if (metrics.isTablet) 15.dp else 13.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun UndoControlsSlot(
    controller: KetomKeyboardController,
    undoEnabled: Boolean,
    chipHeight: Dp,
    showUndoTimerPicker: Boolean,
    metrics: AdaptiveKeyboardMetrics,
    onUndoTap: () -> Unit,
    onTogglePicker: () -> Unit
) {
    val undoBufferCount by controller.undoBufferCountFlow.collectAsStateWithLifecycle()
    val showUndoAction = undoEnabled && undoBufferCount > 0
    if (!showUndoAction && !showUndoTimerPicker) return

    val tokens = LocalKetomTokens.current
    val currentOnUndo by rememberUpdatedState(onUndoTap)
    var undoPressed by remember { mutableStateOf(false) }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        if (showUndoAction) {
            val undoPressProgress = rememberKetomPressProgress(undoPressed, tokens.keyTouchAnimationsEnabled)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = lerp(tokens.keycapAccent, tokens.keycapPressed, undoPressProgress.value),
                modifier = Modifier
                    .height(chipHeight)
                    .ketomPressGraphicsLayer(
                        pressProgress = undoPressProgress,
                        animationsEnabled = tokens.keyTouchAnimationsEnabled,
                        pressedScale = 0.94f
                    )
                    .testTag("keyboard_undo_button")
                    .onTouchDownAction(
                        onPressedChange = { undoPressed = it },
                        onDown = { currentOnUndo() }
                    )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = if (metrics.isTablet) 12.dp else 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Undo,
                        contentDescription = "Undo deletion",
                        tint = tokens.onKeycapAccent,
                        modifier = Modifier.size(if (metrics.isTablet) 18.dp else 16.dp)
                    )
                    // Fixed width prevents 1-digit (9) -> 2-digit (10) width jitter in adjacent chips
                    Text(
                        text = "$undoBufferCount",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFeatureSettings = "tnum"
                        ),
                        color = tokens.onKeycapAccent,
                        maxLines = 1,
                        softWrap = false,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.width(if (metrics.isTablet) 22.dp else 18.dp)
                    )
                }
            }
        }

        UndoFloorToggleChip(
            controller = controller,
            showPicker = showUndoTimerPicker,
            metrics = metrics,
            onTogglePicker = onTogglePicker
        )
    }
}

@Composable
private fun UtilityCenterClipboardOrDeleteSlot(
    controller: KetomKeyboardController,
    chipHeight: Dp,
    touchSlopPx: Float,
    metrics: AdaptiveKeyboardMetrics,
    onClipTap: (ClipboardEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalKetomTokens.current
    val isWordDeleteHighlight by controller.isWordDeleteHighlightFlow.collectAsStateWithLifecycle()

    Box(
        modifier = modifier,
        contentAlignment = Alignment.CenterStart
    ) {
        ClipboardQuickChipsRow(
            controller = controller,
            chipHeight = chipHeight,
            touchSlopPx = touchSlopPx,
            metrics = metrics,
            onClipTap = onClipTap,
            modifier = Modifier.fillMaxSize()
        )

        if (isWordDeleteHighlight) {
            val lastDeletedPreview by controller.lastDeletedPreviewFlow.collectAsStateWithLifecycle()
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = tokens.keyboardDeck,
                modifier = Modifier.fillMaxSize()
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = tokens.deleteHighlight.copy(alpha = 0.22f),
                    border = BorderStroke(1.dp, tokens.deleteHighlight.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = "Deleted \"${lastDeletedPreview ?: ""}\"",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.onKeyboardDeck,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmojiLayerToggleButton(
    controller: KetomKeyboardController,
    buttonSize: Dp,
    metrics: AdaptiveKeyboardMetrics,
    onToggleEmoji: () -> Unit
) {
    val tokens = LocalKetomTokens.current
    val layer by controller.layerFlow.collectAsStateWithLifecycle()
    val isEmojiActive = layer == KeyboardLayer.EMOJI
    val currentOnToggleEmoji by rememberUpdatedState(onToggleEmoji)
    var emojiPressed by remember { mutableStateOf(false) }
    val emojiPressProgress = rememberKetomPressProgress(emojiPressed, tokens.keyTouchAnimationsEnabled)
    val emojiRestBg = if (isEmojiActive) tokens.keycapAccent else tokens.keycapModifier

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = lerp(emojiRestBg, tokens.keycapPressed, emojiPressProgress.value),
        border = if (tokens.showKeyBorder) BorderStroke(1.dp, tokens.keycapBorder) else null,
        modifier = Modifier
            .size(buttonSize)
            .ketomPressGraphicsLayer(
                pressProgress = emojiPressProgress,
                animationsEnabled = tokens.keyTouchAnimationsEnabled,
                pressedScale = 0.92f
            )
            .testTag("keyboard_emoji_button")
            .onTouchDownAction(
                onPressedChange = { emojiPressed = it },
                onDown = { currentOnToggleEmoji() }
            )
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (isEmojiActive) Icons.Filled.Keyboard else Icons.Outlined.EmojiEmotions,
                contentDescription = if (isEmojiActive) "Back to keyboard" else "Open emoji picker",
                tint = if (isEmojiActive) tokens.onKeycapAccent else tokens.onKeycapModifier,
                modifier = Modifier.size(if (metrics.isTablet) 20.dp else 18.dp)
            )
        }
    }
}

@Composable
private fun UtilityGestureDragOverlay(
    controller: KetomKeyboardController,
    modifier: Modifier = Modifier
) {
    val swipeSelectedCharCount by controller.swipeSelectedCharCountFlow.collectAsStateWithLifecycle()
    val isSpacebarCursorActive by controller.isSpacebarCursorActiveFlow.collectAsStateWithLifecycle()
    if (swipeSelectedCharCount <= 0 && !isSpacebarCursorActive) return

    val cursorDeltaIndicator by controller.cursorDeltaIndicatorFlow.collectAsStateWithLifecycle()
    val tokens = LocalKetomTokens.current

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = tokens.keyboardDeck,
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (swipeSelectedCharCount > 0) {
                tokens.deleteHighlight.copy(alpha = 0.22f)
            } else {
                tokens.keycapAccent
            },
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = if (swipeSelectedCharCount > 0) {
                        "Selecting $swipeSelectedCharCount char(s) — release to delete"
                    } else {
                        "Cursor move ${if (cursorDeltaIndicator >= 0) "+" else ""}$cursorDeltaIndicator"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (swipeSelectedCharCount > 0) tokens.onKeyboardDeck else tokens.onKeycapAccent,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ClipboardQuickChipsRow(
    controller: KetomKeyboardController,
    chipHeight: Dp,
    touchSlopPx: Float,
    metrics: AdaptiveKeyboardMetrics,
    onClipTap: (ClipboardEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalKetomTokens.current
    val clipChips by controller.clipChips.collectAsStateWithLifecycle()
    val currentClipTap by rememberUpdatedState(onClipTap)

    LazyRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(if (metrics.isTablet) 8.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        contentPadding = PaddingValues(horizontal = 2.dp)
    ) {
        if (clipChips.isEmpty()) {
            item(key = "clip_ready_placeholder") {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = tokens.keycapModifier.copy(alpha = 0.7f),
                    border = if (tokens.showKeyBorder) BorderStroke(1.dp, tokens.keycapBorder) else null,
                    modifier = Modifier
                        .height(chipHeight)
                        .testTag("clipboard_sync_ready_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Sync,
                            contentDescription = null,
                            tint = tokens.syncAccent,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Clipboard sync ready",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.onKeyboardDeckMuted,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        } else {
            items(
                items = clipChips,
                key = { "${it.entity.id}_${it.entity.updatedAtMillis}_${it.entity.content.hashCode()}" }
            ) { chip ->
                var chipPressed by remember(chip.entity.id, chip.entity.updatedAtMillis) {
                    mutableStateOf(false)
                }
                val chipPressProgress = rememberKetomPressProgress(chipPressed, tokens.keyTouchAnimationsEnabled)

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = lerp(tokens.keycapStandard, tokens.keycapPressed, chipPressProgress.value),
                    border = BorderStroke(
                        1.dp,
                        if (chip.entity.isPinned) tokens.syncAccent.copy(alpha = 0.65f)
                        else tokens.keycapBorder
                    ),
                    modifier = Modifier
                        .height(chipHeight)
                        .ketomPressGraphicsLayer(
                            pressProgress = chipPressProgress,
                            animationsEnabled = tokens.keyTouchAnimationsEnabled,
                            pressedScale = 0.95f
                        )
                        .testTag("clipboard_chip_${chip.entity.id}")
                        .onScrollSafeInstantTap(
                            key = "${chip.entity.id}_${chip.entity.updatedAtMillis}",
                            touchSlopPx = touchSlopPx,
                            onPressedChange = { chipPressed = it },
                            onTap = { currentClipTap(chip.entity) }
                        )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = if (metrics.isTablet) 14.dp else 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = when (chip.category) {
                                ClipboardCategory.LINK -> Icons.Default.Link
                                ClipboardCategory.CODE -> Icons.Default.Code
                                ClipboardCategory.ADDRESS -> Icons.Default.LocationOn
                                ClipboardCategory.TEXT ->
                                    if (chip.isTabletSource) Icons.Default.TabletAndroid else Icons.Default.PhoneAndroid
                            },
                            contentDescription = chip.category.label,
                            tint = tokens.syncAccent,
                            modifier = Modifier.size(if (metrics.isTablet) 15.dp else 13.dp)
                        )
                        Text(
                            text = chip.previewText,
                            style = if (chip.category == ClipboardCategory.CODE) {
                                MaterialTheme.typography.labelSmall
                            } else {
                                MaterialTheme.typography.labelMedium
                            },
                            color = lerp(tokens.onKeycapStandard, tokens.onKeycapPressed, chipPressProgress.value),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Adaptive single-Canvas keyboard key matrix:
 * - Dynamically scales keycap height (48.dp phone -> 64–68.dp tablet), font sizes
 *   (18.sp -> 21–22.sp), horizontal spacing (4.dp -> 8–12.dp), and glyph proportions
 *   for both portrait and landscape orientations.
 * - Multi-touch `awaitEachGesture { awaitFirstDown() }` triggers keystrokes, haptics,
 *   and keycap highlights immediately on ACTION_DOWN.
 */
private const val SPACEBAR_CURSOR_LABEL_KEY = "__spacebar_cursor_label__"
private const val MAX_GLIDE_TRAIL_NODES = 64

@Composable
private fun KeyboardKeyMatrix(
    controller: KetomKeyboardController,
    layer: KeyboardLayer,
    autoCapEnabled: Boolean,
    isIncognito: Boolean,
    metrics: AdaptiveKeyboardMetrics
) {
    // Collect ShiftMode as State<ShiftMode> without reading .value during composition so
    // SHIFT_ONCE -> LOWERCASE transitions only invalidate keycap Canvas DrawScope (zero recomposition/re-layout).
    val shiftModeState: State<ShiftMode> = controller.shiftModeFlow.collectAsStateWithLifecycle()
    val isBackspaceHighlightedState: State<Boolean> = controller.isBackspaceHighlightedFlow.collectAsStateWithLifecycle()
    val isSpacebarCursorActiveState: State<Boolean> = controller.isSpacebarCursorActiveFlow.collectAsStateWithLifecycle()
    // Read visual toggles & corner radius inside DrawScope/graphicsLayer so toggling never invalidates key layout
    val showNumberHintsState: State<Boolean> = controller.showNumberHintsFlow.collectAsStateWithLifecycle()
    val showKeyBorderState: State<Boolean> = controller.showKeyBorderFlow.collectAsStateWithLifecycle()
    val customCornerRadiusDpState: State<Float?> = controller.keyCornerRadiusDpFlow.collectAsStateWithLifecycle()
    val keyTouchAnimationsEnabledState: State<Boolean> = controller.keyTouchAnimationsEnabledFlow.collectAsStateWithLifecycle()
    var lastShiftTapMillis by remember { mutableLongStateOf(0L) }
    val tokens = LocalKetomTokens.current
    val density = LocalDensity.current
    val viewConfig = LocalViewConfiguration.current
    val textMeasurer = rememberTextMeasurer()
    val gestureScope = rememberCoroutineScope()
    val keyPressAnimator = remember(gestureScope) { KeyPressAnimationCoordinator(gestureScope) }
    DisposableEffect(keyPressAnimator) {
        onDispose { keyPressAnimator.cancelAll() }
    }

    val rowGapPx = with(density) { metrics.rowGap.toPx() }
    val colGapPx = with(density) { metrics.colGap.toPx() }
    val row2InsetPx = with(density) { metrics.row2Inset.toPx() }
    val defaultCornerRadiusPx = with(density) { metrics.keyCornerRadius.toPx() }
    val shadowOffsetPx = remember(density) { with(density) { 1.dp.toPx() } }
    val borderStrokePx = remember(density) { with(density) { 1.dp.toPx() } }
    val iconStrokePx = with(density) { (1.8f * metrics.glyphScale).dp.toPx() }
    val keyHeightPx = with(density) { metrics.keyHeight.toPx() }
    val charSwipeStepPx = with(density) { metrics.charSwipeStepDp.toPx() }
    val numberFlickThresholdPx = with(density) { metrics.numberFlickThresholdDp.toPx() }
    val pullDownThresholdPx = with(density) { metrics.pullDownThresholdDp.toPx() }
    val spaceStepPx = remember(density) { with(density) { 12.dp.toPx() } }
    val touchSlopPx = viewConfig.touchSlop
    val hintPaddingX = remember(density) { with(density) { 4.5.dp.toPx() } }
    val hintPaddingY = remember(density) { with(density) { 2.5.dp.toPx() } }
    val popupGapPx = remember(density) { with(density) { 6.dp.toPx() } }
    val popupPadHPx = remember(density) { with(density) { 14.dp.toPx() } }
    val popupPadVPx = remember(density) { with(density) { 6.dp.toPx() } }
    val popupCornerPx = remember(density) { with(density) { 12.dp.toPx() } }

    val totalHeightDp = metrics.keyHeight * 4 + metrics.rowGap * 3

    // Popup/trail states & keyPressAnimator driven strictly inside GPU graphicsLayer + Canvas draw scopes (zero recomposition)
    val activeKeyPopup = remember { mutableStateOf<KeyGesturePopup?>(null) }
    val popupLayoutCache = remember { PopupTextLayoutCache() }
    val reusableGlidePath = remember { Path() }
    val activePointers = remember { HashMap<Long, PointerGestureSession>(4) }
    val glideTrailNodes = remember { ArrayList<GlideTrailNode>(MAX_GLIDE_TRAIL_NODES) }
    val glideTrailVersion = remember { mutableLongStateOf(0L) }
    val glideTrailAlpha = remember { Animatable(0f) }
    var glideFadeJob by remember { mutableStateOf<Job?>(null) }
    val trailOuterStrokePx = remember(density) { with(density) { 10.dp.toPx() } }
    val trailInnerStrokePx = remember(density) { with(density) { 4.5.dp.toPx() } }
    val trailHeadRadiusPx = remember(density) { with(density) { 6.5.dp.toPx() } }

    val rowSpecs = remember(layer, metrics.isTablet) {
        buildKeyMatrixSpecs(layer = layer, isTablet = metrics.isTablet)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(totalHeightDp)
    ) {
        val widthPx = with(density) { maxWidth.toPx() }

        val laidOutKeys = remember(rowSpecs, widthPx, keyHeightPx, rowGapPx, colGapPx, row2InsetPx, layer) {
            layoutKeyMatrix(
                rowSpecs = rowSpecs,
                totalWidthPx = widthPx,
                keyHeightPx = keyHeightPx,
                rowGapPx = rowGapPx,
                colGapPx = colGapPx,
                row2HorizontalInsetPx = if (layer == KeyboardLayer.ALPHA) row2InsetPx else 0f
            )
        }

        val glideGeometry = remember(laidOutKeys, layer) {
            if (layer != KeyboardLayer.ALPHA) {
                null
            } else {
                val keyMap = HashMap<Char, GlideKeyCoordinate>(26)
                var sumW = 0f
                var sumH = 0f
                for (item in laidOutKeys) {
                    if (item.spec.kind == MatrixKeyKind.CHAR &&
                        item.spec.rawValue.length == 1 &&
                        item.spec.rawValue[0].isLetter()
                    ) {
                        val w = item.right - item.left
                        val h = item.bottom - item.top
                        val ch = item.spec.rawValue[0].lowercaseChar()
                        keyMap[ch] = GlideKeyCoordinate(
                            letter = ch,
                            centerX = (item.left + item.right) * 0.5f,
                            centerY = (item.top + item.bottom) * 0.5f,
                            width = w,
                            height = h
                        )
                        sumW += w
                        sumH += h
                    }
                }
                if (keyMap.isEmpty()) {
                    null
                } else {
                    GlideKeyboardGeometry(
                        keys = keyMap,
                        avgKeyWidth = sumW / keyMap.size,
                        avgKeyHeight = sumH / keyMap.size
                    )
                }
            }
        }

        val onStandardColor = tokens.onKeycapStandard
        val onModifierColor = tokens.onKeycapModifier
        val numberHintColor = tokens.numberHintText
        val onAccentColor = tokens.onKeycapAccent
        val accentContainerColor = tokens.keycapAccent
        val accentStrokeColor = tokens.syncAccent

        val charTextStyle = remember(onStandardColor, metrics.charFontSize) {
            TextStyle(
                color = onStandardColor,
                fontSize = metrics.charFontSize,
                fontWeight = FontWeight.Medium
            )
        }
        val hintTextStyle = remember(numberHintColor, metrics.hintFontSize) {
            TextStyle(
                color = numberHintColor,
                fontSize = metrics.hintFontSize,
                fontWeight = FontWeight.SemiBold
            )
        }
        val modifierTextStyle = remember(onModifierColor, metrics.modifierFontSize) {
            TextStyle(
                color = onModifierColor,
                fontSize = metrics.modifierFontSize,
                fontWeight = FontWeight.SemiBold
            )
        }
        val spacebarTextStyle = remember(onStandardColor, metrics.spacebarFontSize) {
            TextStyle(
                color = onStandardColor.copy(alpha = 0.72f),
                fontSize = metrics.spacebarFontSize,
                fontWeight = FontWeight.Medium
            )
        }
        val popupPrimaryStyle = remember(onAccentColor, metrics.charFontSize) {
            TextStyle(
                color = onAccentColor,
                fontSize = (metrics.charFontSize.value + 3f).sp,
                fontWeight = FontWeight.Bold
            )
        }
        val popupBadgeStyle = remember(onAccentColor, metrics.hintFontSize) {
            TextStyle(
                color = onAccentColor.copy(alpha = 0.85f),
                fontSize = metrics.hintFontSize,
                fontWeight = FontWeight.Bold
            )
        }

        val measuredLabelsLower = remember(
            rowSpecs,
            charTextStyle,
            modifierTextStyle,
            spacebarTextStyle
        ) {
            val map = HashMap<String, TextLayoutResult>(40)
            for (row in rowSpecs) {
                for (spec in row) {
                    when (spec.kind) {
                        MatrixKeyKind.CHAR -> {
                            map[spec.id] = textMeasurer.measure(spec.label, charTextStyle)
                        }
                        MatrixKeyKind.SYMBOL_SUB_LAYER, MatrixKeyKind.SYMBOLS_TOGGLE -> {
                            map[spec.id] = textMeasurer.measure(spec.label, modifierTextStyle)
                        }
                        MatrixKeyKind.SPACEBAR -> {
                            map[spec.id] = textMeasurer.measure("KetomSync", spacebarTextStyle)
                            map[SPACEBAR_CURSOR_LABEL_KEY] = textMeasurer.measure("◄  cursor  ►", spacebarTextStyle)
                        }
                        else -> Unit
                    }
                }
            }
            map
        }

        val measuredLabelsUpper = remember(rowSpecs, charTextStyle) {
            val map = HashMap<String, TextLayoutResult>(26)
            for (row in rowSpecs) {
                for (spec in row) {
                    val shifted = spec.shiftedLabel
                    if (spec.kind == MatrixKeyKind.CHAR && shifted != null) {
                        map[spec.id] = textMeasurer.measure(shifted, charTextStyle)
                    }
                }
            }
            map
        }

        val measuredHintLabels = remember(rowSpecs, hintTextStyle) {
            val map = HashMap<String, TextLayoutResult>(10)
            for (row in rowSpecs) {
                for (spec in row) {
                    val hint = spec.secondaryHint ?: continue
                    map[spec.id] = textMeasurer.measure(hint, hintTextStyle)
                }
            }
            map
        }

        val latestLaidOutKeys by rememberUpdatedState(laidOutKeys)
        val latestGlideGeometry by rememberUpdatedState(glideGeometry)
        val latestAutoCap by rememberUpdatedState(autoCapEnabled)
        val latestIncognito by rememberUpdatedState(isIncognito)
        val latestCharStepPx by rememberUpdatedState(charSwipeStepPx)
        val latestNumberFlickPx by rememberUpdatedState(numberFlickThresholdPx)
        val latestPullDownThresholdPx by rememberUpdatedState(pullDownThresholdPx)
        val latestKeyTouchAnimations by rememberUpdatedState(keyTouchAnimationsEnabledState.value)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(totalHeightDp)
                .semantics { contentDescription = "KetomSync adaptive low-latency keyboard key matrix" }
                .testTag("ketom_keyboard_matrix")
                .pointerInput(spaceStepPx, touchSlopPx) {
                    awaitEachGesture {
                        val firstDown = awaitFirstDown(requireUnconsumed = false)
                        activePointers.clear()
                        var activeGlidePointerId: Long? = null

                        fun activatePullDown(
                            pid: Long,
                            session: PointerGestureSession,
                            change: PointerInputChange?
                        ) {
                            if (session.isPullDownActive || session.isReleased) return
                            if (session.isSpaceDragging || session.isBackspaceSwipingHorizontal) return
                            session.isPullDownActive = true
                            session.longPressJob?.cancel()
                            change?.consume()

                            when (session.key.kind) {
                                MatrixKeyKind.CHAR -> {
                                    val targetChar = session.activeCharValue
                                    activeKeyPopup.value = KeyGesturePopup(
                                        left = session.laidOutKey.left,
                                        right = session.laidOutKey.right,
                                        top = session.laidOutKey.top,
                                        primaryText = targetChar.uppercase(),
                                        badgeText = "FAST"
                                    )
                                    session.pullDownJob = gestureScope.launch {
                                        var intervalMs = 64L
                                        while (!session.isReleased && session.isPullDownActive && activePointers.containsKey(pid)) {
                                            controller.onKeyBurstRepeatStep(
                                                rawLabel = targetChar,
                                                autoCapEnabled = latestAutoCap,
                                                isIncognito = latestIncognito
                                            )
                                            delay(intervalMs)
                                            intervalMs = (intervalMs - 4L).coerceAtLeast(36L)
                                        }
                                    }
                                }
                                MatrixKeyKind.SPACEBAR -> {
                                    session.consumedSpaceTap = true
                                    val acceptedWord = controller.onSpacebarPullDownQuickAction(
                                        autoCapEnabled = latestAutoCap,
                                        isIncognito = latestIncognito
                                    )
                                    if (acceptedWord != null) {
                                        activeKeyPopup.value = KeyGesturePopup(
                                            left = session.laidOutKey.left,
                                            right = session.laidOutKey.right,
                                            top = session.laidOutKey.top,
                                            primaryText = acceptedWord.take(12),
                                            badgeText = "ACCEPT"
                                        )
                                    } else {
                                        activeKeyPopup.value = KeyGesturePopup(
                                            left = session.laidOutKey.left,
                                            right = session.laidOutKey.right,
                                            top = session.laidOutKey.top,
                                            primaryText = "SPACE",
                                            badgeText = "FAST"
                                        )
                                        session.pullDownJob = gestureScope.launch {
                                            delay(85L)
                                            while (!session.isReleased && session.isPullDownActive && activePointers.containsKey(pid)) {
                                                controller.onSpacebarTapCommit(
                                                    autoCapEnabled = latestAutoCap,
                                                    isIncognito = latestIncognito
                                                )
                                                delay(68L)
                                            }
                                        }
                                    }
                                }
                                MatrixKeyKind.ENTER -> {
                                    activeKeyPopup.value = KeyGesturePopup(
                                        left = session.laidOutKey.left,
                                        right = session.laidOutKey.right,
                                        top = session.laidOutKey.top,
                                        primaryText = "↵",
                                        badgeText = "FAST"
                                    )
                                    session.pullDownJob = gestureScope.launch {
                                        while (!session.isReleased && session.isPullDownActive && activePointers.containsKey(pid)) {
                                            controller.onEnterTap(latestAutoCap, latestIncognito)
                                            delay(95L)
                                        }
                                    }
                                }
                                MatrixKeyKind.BACKSPACE -> {
                                    activeKeyPopup.value = KeyGesturePopup(
                                        left = session.laidOutKey.left,
                                        right = session.laidOutKey.right,
                                        top = session.laidOutKey.top,
                                        primaryText = "⌫",
                                        badgeText = "FAST"
                                    )
                                    session.pullDownJob = gestureScope.launch {
                                        while (!session.isReleased && session.isPullDownActive && activePointers.containsKey(pid)) {
                                            val deleted = controller.onBackspaceTurboPullDownStep(latestAutoCap)
                                            if (!deleted) break
                                            delay(46L)
                                        }
                                    }
                                }
                                else -> Unit
                            }
                        }

                        fun handlePointerDown(change: PointerInputChange) {
                            val keysSnapshot = latestLaidOutKeys
                            val hit = findNearestKey(keysSnapshot, change.position.x, change.position.y) ?: return
                            val pid = change.id.value
                            keyPressAnimator.onPointerDown(pid, hit.spec.id, latestKeyTouchAnimations)
                            val session = PointerGestureSession(
                                key = hit.spec,
                                laidOutKey = hit,
                                lastX = change.position.x,
                                lastY = change.position.y,
                                downTimeMillis = change.uptimeMillis
                            )
                            activePointers[pid] = session
                            change.consume()

                            val autoCap = latestAutoCap
                            val incognito = latestIncognito
                            // Immediate ACTION_DOWN execution (zero release delay)
                            when (hit.spec.kind) {
                                MatrixKeyKind.CHAR -> {
                                    if (hit.spec.rawValue.length == 1 &&
                                        hit.spec.rawValue[0].isLetter() &&
                                        latestGlideGeometry != null
                                    ) {
                                        session.glidePoints.add(
                                            GlidePoint(change.position.x, change.position.y, change.uptimeMillis)
                                        )
                                        if (activeGlidePointerId == null) {
                                            glideFadeJob?.cancel()
                                            glideTrailNodes.clear()
                                            glideTrailNodes.add(
                                                GlideTrailNode(change.position.x, change.position.y, change.uptimeMillis)
                                            )
                                        }
                                    }
                                    val committed = controller.onKeyTap(hit.spec.rawValue, autoCap, incognito)
                                    session.initialCommittedText = committed
                                    val mappedDigit = hit.spec.secondaryHint
                                    if (mappedDigit != null) {
                                        session.longPressJob = gestureScope.launch {
                                            delay(LONG_PRESS_NUMBER_DELAY_MS)
                                            if (!session.isReleased &&
                                                !session.didCommitAlternateNumber &&
                                                !session.isPullDownActive &&
                                                activePointers.containsKey(pid)
                                            ) {
                                                session.didCommitAlternateNumber = true
                                                session.activeCharValue = mappedDigit
                                                controller.onKeyLongPressAlternate(
                                                    replacedText = session.initialCommittedText,
                                                    alternateText = mappedDigit,
                                                    autoCapEnabled = latestAutoCap,
                                                    isIncognito = latestIncognito
                                                )
                                                activeKeyPopup.value = KeyGesturePopup(
                                                    left = hit.left,
                                                    right = hit.right,
                                                    top = hit.top,
                                                    primaryText = mappedDigit,
                                                    badgeText = "NUM"
                                                )
                                            }
                                        }
                                    }
                                }
                                MatrixKeyKind.SHIFT -> {
                                    val now = System.currentTimeMillis()
                                    lastShiftTapMillis = controller.onShiftTap(lastShiftTapMillis, now)
                                }
                                MatrixKeyKind.SYMBOL_SUB_LAYER -> {
                                    controller.cycleSymbolSubLayer()
                                }
                                MatrixKeyKind.SYMBOLS_TOGGLE -> {
                                    controller.toggleSymbolsLayer()
                                }
                                MatrixKeyKind.EMOJI_TOGGLE -> {
                                    controller.toggleEmojiLayer()
                                }
                                MatrixKeyKind.ENTER -> {
                                    controller.onEnterTap(autoCap, incognito)
                                }
                                MatrixKeyKind.BACKSPACE -> {
                                    controller.onBackspacePressDown(autoCap)
                                }
                                MatrixKeyKind.SPACEBAR -> {
                                    controller.onSpacebarTouchDown()
                                }
                            }
                        }

                        handlePointerDown(firstDown)

                        try {
                            while (activePointers.isNotEmpty()) {
                                val event = awaitPointerEvent()
                                val autoCap = latestAutoCap
                                val incognito = latestIncognito
                                val activeCharStepPx = latestCharStepPx
                                val activeNumberFlickPx = latestNumberFlickPx
                                val activePullDownPx = latestPullDownThresholdPx

                                for (change in event.changes) {
                                    val pid = change.id.value
                                    if (change.changedToDownIgnoreConsumed() && !activePointers.containsKey(pid)) {
                                        handlePointerDown(change)
                                        continue
                                    }

                                    val session = activePointers[pid] ?: continue
                                    if (change.changedToUpIgnoreConsumed() || !change.pressed) {
                                        session.isReleased = true
                                        session.longPressJob?.cancel()
                                        session.pullDownJob?.cancel()
                                        activePointers.remove(pid)
                                        keyPressAnimator.onPointerUp(pid, latestKeyTouchAnimations)
                                        if (activePointers.isEmpty()) {
                                            activeKeyPopup.value = null
                                        }
                                        if (session.isGliding) {
                                            val lastNode = session.glidePoints.lastOrNull()
                                            val shouldAppendEnd = if (lastNode == null) {
                                                true
                                            } else {
                                                val edx = change.position.x - lastNode.x
                                                val edy = change.position.y - lastNode.y
                                                (edx * edx + edy * edy) >= 4f
                                            }
                                            if (shouldAppendEnd) {
                                                session.glidePoints.add(
                                                    GlidePoint(change.position.x, change.position.y, change.uptimeMillis)
                                                )
                                                if (glideTrailNodes.size >= MAX_GLIDE_TRAIL_NODES) {
                                                    glideTrailNodes.removeAt(0)
                                                }
                                                glideTrailNodes.add(
                                                    GlideTrailNode(change.position.x, change.position.y, change.uptimeMillis)
                                                )
                                                glideTrailVersion.longValue++
                                            }
                                            val geom = latestGlideGeometry
                                            if (geom != null) {
                                                controller.onGlideComplete(
                                                    geometry = geom,
                                                    points = session.glidePoints,
                                                    autoCapEnabled = autoCap,
                                                    isIncognito = incognito
                                                )
                                            } else {
                                                controller.onGlideCancel(autoCap)
                                            }
                                            if (activeGlidePointerId == pid) {
                                                activeGlidePointerId = null
                                            }
                                            glideFadeJob?.cancel()
                                            glideFadeJob = gestureScope.launch {
                                                glideTrailAlpha.animateTo(0f, tween(durationMillis = 220))
                                                if (activeGlidePointerId == null) {
                                                    glideTrailNodes.clear()
                                                    glideTrailVersion.longValue++
                                                }
                                            }
                                            continue
                                        }
                                        when (session.key.kind) {
                                            MatrixKeyKind.BACKSPACE -> {
                                                controller.onBackspaceRelease(autoCap)
                                            }
                                            MatrixKeyKind.SPACEBAR -> {
                                                if (session.consumedSpaceTap) {
                                                    // Pull-down already accepted top prediction or burst space
                                                } else if (session.isSpaceDragging) {
                                                    controller.onSpacebarDragEnd(autoCap)
                                                } else {
                                                    controller.onSpacebarTapCommit(autoCap, incognito)
                                                }
                                            }
                                            else -> Unit // Already committed immediately on ACTION_DOWN
                                        }
                                        continue
                                    }

                                    val dx = change.position.x - session.lastX
                                    val dy = change.position.y - session.lastY
                                    session.lastX = change.position.x
                                    session.lastY = change.position.y

                                    if (dx != 0f || dy != 0f) {
                                        session.totalDragX += dx
                                        session.totalDragY += dy

                                        val activeGeometry = latestGlideGeometry
                                        if (session.isGliding) {
                                            change.consume()
                                            val lastNode = session.glidePoints.lastOrNull()
                                            val shouldAppendPoint = if (lastNode == null) {
                                                true
                                            } else {
                                                val pdx = change.position.x - lastNode.x
                                                val pdy = change.position.y - lastNode.y
                                                (pdx * pdx + pdy * pdy) >= 36f
                                            }
                                            if (shouldAppendPoint) {
                                                session.glidePoints.add(
                                                    GlidePoint(change.position.x, change.position.y, change.uptimeMillis)
                                                )
                                                if (glideTrailNodes.size >= MAX_GLIDE_TRAIL_NODES) {
                                                    glideTrailNodes.removeAt(0)
                                                }
                                                glideTrailNodes.add(
                                                    GlideTrailNode(change.position.x, change.position.y, change.uptimeMillis)
                                                )
                                                glideTrailVersion.longValue++
                                            }
                                            val hoveredKey = findNearestKey(latestLaidOutKeys, change.position.x, change.position.y)
                                            if (hoveredKey != null) {
                                                keyPressAnimator.onPointerMoveKey(pid, hoveredKey.spec.id, latestKeyTouchAnimations)
                                            }
                                            if (activeGeometry != null) {
                                                controller.onGlideTrajectoryUpdate(
                                                    geometry = activeGeometry,
                                                    points = session.glidePoints,
                                                    autoCapEnabled = autoCap
                                                )
                                            }
                                            continue
                                        }

                                        val mappedDigit = session.key.secondaryHint
                                        // Primary fast path (iPad-style pull-down flick on Q–P):
                                        // Zero hold delay — dragging down past threshold immediately replaces
                                        // the tentative letter with 1–0 before finger release.
                                        if (mappedDigit != null &&
                                            !session.didCommitAlternateNumber &&
                                            !session.isPullDownActive &&
                                            session.totalDragY > activeNumberFlickPx &&
                                            session.totalDragY > abs(session.totalDragX) * 1.35f
                                        ) {
                                            session.didCommitAlternateNumber = true
                                            session.longPressJob?.cancel()
                                            session.activeCharValue = mappedDigit
                                            change.consume()
                                            controller.onKeyFlickAlternate(
                                                replacedText = session.initialCommittedText,
                                                alternateText = mappedDigit,
                                                autoCapEnabled = autoCap,
                                                isIncognito = incognito
                                            )
                                            activeKeyPopup.value = KeyGesturePopup(
                                                left = session.laidOutKey.left,
                                                right = session.laidOutKey.right,
                                                top = session.laidOutKey.top,
                                                primaryText = mappedDigit,
                                                badgeText = "1–0"
                                            )
                                        }

                                        // Glide typing activation across letter keys (preserves Q–P flick & hold-pull-down)
                                        val isLetterCharKey = session.key.kind == MatrixKeyKind.CHAR &&
                                            session.key.rawValue.length == 1 &&
                                            session.key.rawValue[0].isLetter()
                                        if (isLetterCharKey &&
                                            activeGeometry != null &&
                                            activeGlidePointerId == null &&
                                            !session.didCommitAlternateNumber &&
                                            !session.isPullDownActive
                                        ) {
                                            val keyWidth = (session.laidOutKey.right - session.laidOutKey.left).coerceAtLeast(1f)
                                            val totalDistSq = session.totalDragX * session.totalDragX + session.totalDragY * session.totalDragY
                                            val glideMinDist = maxOf(touchSlopPx * 1.65f, keyWidth * 0.62f)
                                            val hoveredKey = findNearestKey(latestLaidOutKeys, change.position.x, change.position.y)
                                            val movedToDifferentLetterKey = hoveredKey != null &&
                                                hoveredKey.spec.id != session.key.id &&
                                                hoveredKey.spec.kind == MatrixKeyKind.CHAR &&
                                                hoveredKey.spec.rawValue.firstOrNull()?.isLetter() == true
                                            val isDownwardFlickOnDigitKey = mappedDigit != null &&
                                                session.totalDragY > abs(session.totalDragX) * 1.35f &&
                                                session.totalDragY > 0f
                                            val isPureDownwardBurstCandidate = mappedDigit == null &&
                                                session.totalDragY > abs(session.totalDragX) * 1.45f &&
                                                (change.uptimeMillis - session.downTimeMillis) >= PULL_DOWN_HOLD_MIN_MS

                                            val wantsGlide = !isDownwardFlickOnDigitKey &&
                                                !isPureDownwardBurstCandidate &&
                                                totalDistSq >= glideMinDist * glideMinDist && (
                                                    abs(session.totalDragX) >= keyWidth * 0.55f ||
                                                        session.totalDragY <= -touchSlopPx * 1.5f ||
                                                        (movedToDifferentLetterKey && session.totalDragY <= activePullDownPx * 1.15f)
                                                    )
                                            if (wantsGlide) {
                                                session.isGliding = true
                                                activeGlidePointerId = pid
                                                session.longPressJob?.cancel()
                                                session.pullDownJob?.cancel()
                                                activeKeyPopup.value = null
                                                controller.onGlideStart(
                                                    replacedInitialText = session.initialCommittedText,
                                                    autoCapEnabled = autoCap
                                                )
                                                session.initialCommittedText = ""
                                                session.glidePoints.add(
                                                    GlidePoint(change.position.x, change.position.y, change.uptimeMillis)
                                                )
                                                glideFadeJob?.cancel()
                                                gestureScope.launch(start = CoroutineStart.UNDISPATCHED) { glideTrailAlpha.snapTo(1f) }
                                                if (glideTrailNodes.size >= MAX_GLIDE_TRAIL_NODES) {
                                                    glideTrailNodes.removeAt(0)
                                                }
                                                glideTrailNodes.add(
                                                    GlideTrailNode(change.position.x, change.position.y, change.uptimeMillis)
                                                )
                                                glideTrailVersion.longValue++
                                                hoveredKey?.let {
                                                    keyPressAnimator.onPointerMoveKey(pid, it.spec.id, latestKeyTouchAnimations)
                                                }
                                                controller.onGlideTrajectoryUpdate(
                                                    geometry = activeGeometry,
                                                    points = session.glidePoints,
                                                    autoCapEnabled = autoCap
                                                )
                                                change.consume()
                                                continue
                                            }
                                        }

                                        // Cancel Q–P 280ms long-press fallback if finger drifts sideways away from key
                                        if (session.longPressJob?.isActive == true) {
                                            val keyWidth = session.laidOutKey.right - session.laidOutKey.left
                                            val cancelRadius = maxOf(touchSlopPx * 1.4f, keyWidth * 0.48f)
                                            if (abs(session.totalDragX) > cancelRadius ||
                                                session.totalDragY < -cancelRadius
                                            ) {
                                                session.longPressJob?.cancel()
                                            }
                                        }

                                        // Hold-and-pull-down detection for non-digit-flick keys (burst repeat / Spacebar / Enter / Backspace)
                                        val isPullDownSupported =
                                            (session.key.kind == MatrixKeyKind.CHAR && mappedDigit == null) ||
                                                session.key.kind == MatrixKeyKind.SPACEBAR ||
                                                session.key.kind == MatrixKeyKind.ENTER ||
                                                session.key.kind == MatrixKeyKind.BACKSPACE

                                        if (isPullDownSupported &&
                                            !session.isPullDownActive &&
                                            !session.isSpaceDragging &&
                                            !session.isBackspaceSwipingHorizontal &&
                                            session.totalDragY > activePullDownPx &&
                                            session.totalDragY > abs(session.totalDragX) * 1.25f
                                        ) {
                                            val elapsed = change.uptimeMillis - session.downTimeMillis
                                            if (elapsed >= PULL_DOWN_HOLD_MIN_MS) {
                                                activatePullDown(pid, session, change)
                                            } else if (session.pullDownJob == null) {
                                                val remainingHold = (PULL_DOWN_HOLD_MIN_MS - elapsed).coerceAtLeast(1L)
                                                session.pullDownJob = gestureScope.launch {
                                                    delay(remainingHold)
                                                    if (!session.isReleased &&
                                                        !session.isPullDownActive &&
                                                        !session.isSpaceDragging &&
                                                        !session.isBackspaceSwipingHorizontal &&
                                                        session.totalDragY > activePullDownPx &&
                                                        session.totalDragY > abs(session.totalDragX) * 1.25f &&
                                                        activePointers.containsKey(pid)
                                                    ) {
                                                        activatePullDown(pid, session, null)
                                                    }
                                                }
                                            }
                                        }

                                        if (dx != 0f && !session.isPullDownActive) {
                                            when (session.key.kind) {
                                                MatrixKeyKind.BACKSPACE -> {
                                                    val activationThresholdPx = maxOf(
                                                        touchSlopPx * 0.8f,
                                                        activeCharStepPx * 0.65f
                                                    )
                                                    if (abs(session.totalDragX) > activationThresholdPx &&
                                                        abs(session.totalDragX) >= abs(session.totalDragY)
                                                    ) {
                                                        session.isBackspaceSwipingHorizontal = true
                                                    }
                                                    controller.onBackspaceSwipeHorizontal(
                                                        accumulatedDragPx = session.totalDragX,
                                                        charStepWidthPx = activeCharStepPx,
                                                        activationThresholdPx = activationThresholdPx
                                                    )
                                                    if (abs(session.totalDragX) > activationThresholdPx * 0.6f) {
                                                        change.consume()
                                                    }
                                                }
                                                MatrixKeyKind.SPACEBAR -> {
                                                    if (!session.isSpaceDragging &&
                                                        abs(session.totalDragX) > touchSlopPx &&
                                                        abs(session.totalDragX) > abs(session.totalDragY)
                                                    ) {
                                                        session.isSpaceDragging = true
                                                        session.pullDownJob?.cancel()
                                                        controller.onSpacebarDragStart()
                                                    }
                                                    if (session.isSpaceDragging) {
                                                        change.consume()
                                                        session.stepAccumulator += dx
                                                        val steps = (session.stepAccumulator / spaceStepPx).toInt()
                                                        if (steps != 0) {
                                                            session.stepAccumulator -= steps * spaceStepPx
                                                            controller.onSpacebarCursorStep(steps)
                                                        }
                                                    }
                                                }
                                                else -> Unit
                                            }
                                        }
                                    }
                                }
                            }
                        } finally {
                            // Guarantee clean state and zero leaked jobs if pointer gesture is cancelled externally
                            var cancelledGlide = false
                            activePointers.forEach { (_, session) ->
                                session.isReleased = true
                                session.longPressJob?.cancel()
                                session.pullDownJob?.cancel()
                                if (session.isGliding) {
                                    cancelledGlide = true
                                } else if (session.key.kind == MatrixKeyKind.BACKSPACE) {
                                    controller.onBackspaceRelease(latestAutoCap)
                                } else if (session.key.kind == MatrixKeyKind.SPACEBAR &&
                                    session.isSpaceDragging &&
                                    !session.consumedSpaceTap
                                ) {
                                    controller.onSpacebarDragEnd(latestAutoCap)
                                }
                            }
                            keyPressAnimator.releaseAll(latestKeyTouchAnimations)
                            if (cancelledGlide) {
                                controller.onGlideCancel(latestAutoCap)
                                activeGlidePointerId = null
                                glideFadeJob?.cancel()
                                glideTrailNodes.clear()
                                glideTrailVersion.longValue++
                            }
                            activePointers.clear()
                            activeKeyPopup.value = null
                        }
                    }
                }
        ) {
            // Stationary 1dp shadow bevel under-layer so depressed keys visibly sink into their shadow
            Canvas(modifier = Modifier.matchParentSize()) {
                val targetCornerPx = customCornerRadiusDpState.value?.let { it.dp.toPx() } ?: defaultCornerRadiusPx
                val shadowColor = Color.Black.copy(alpha = 0.14f)
                for (i in laidOutKeys.indices) {
                    val item = laidOutKeys[i]
                    val keyW = item.right - item.left
                    val keyH = item.bottom - item.top
                    val effectiveCornerPx = minOf(targetCornerPx, minOf(keyW, keyH) * 0.48f)
                    drawRoundRect(
                        color = shadowColor,
                        topLeft = Offset(item.left, item.top + shadowOffsetPx),
                        size = Size(keyW, keyH),
                        cornerRadius = CornerRadius(effectiveCornerPx, effectiveCornerPx)
                    )
                }
            }

            // Fixed-placement Keycaps: each key reads only its own Animatable inside Modifier.graphicsLayer + DrawScope
            Layout(
                modifier = Modifier.matchParentSize(),
                content = {
                    for (i in laidOutKeys.indices) {
                        val item = laidOutKeys[i]
                        key(item.spec.id) {
                            val pressAnim = remember(item.spec.id, keyPressAnimator) {
                                keyPressAnimator.animatableFor(item.spec.id)
                            }
                            KeycapMatrixItem(
                                item = item,
                                pressAnim = pressAnim,
                                shiftModeState = shiftModeState,
                                layer = layer,
                                tokens = tokens,
                                isBackspaceHighlightedState = isBackspaceHighlightedState,
                                isSpacebarCursorActiveState = isSpacebarCursorActiveState,
                                showNumberHintsState = showNumberHintsState,
                                showKeyBorderState = showKeyBorderState,
                                customCornerRadiusDpState = customCornerRadiusDpState,
                                animationsEnabledState = keyTouchAnimationsEnabledState,
                                defaultCornerRadiusPx = defaultCornerRadiusPx,
                                shadowOffsetPx = shadowOffsetPx,
                                borderStrokePx = borderStrokePx,
                                iconStrokePx = iconStrokePx,
                                hintPaddingX = hintPaddingX,
                                hintPaddingY = hintPaddingY,
                                glyphScale = metrics.glyphScale,
                                measuredLowerLabel = measuredLabelsLower[item.spec.id],
                                measuredUpperLabel = measuredLabelsUpper[item.spec.id],
                                measuredSpacebarCursorLabel = if (item.spec.kind == MatrixKeyKind.SPACEBAR) {
                                    measuredLabelsLower[SPACEBAR_CURSOR_LABEL_KEY]
                                } else null,
                                measuredHintLabel = measuredHintLabels[item.spec.id]
                            )
                        }
                    }
                }
            ) { measurables, constraints ->
                val count = minOf(measurables.size, laidOutKeys.size)
                val placeables = ArrayList<Placeable>(count)
                for (i in 0 until count) {
                    val item = laidOutKeys[i]
                    val w = (item.right.roundToInt() - item.left.roundToInt()).coerceAtLeast(1)
                    val h = (item.bottom.roundToInt() - item.top.roundToInt()).coerceAtLeast(1)
                    placeables.add(measurables[i].measure(Constraints.fixed(w, h)))
                }
                layout(constraints.maxWidth, constraints.maxHeight) {
                    for (i in placeables.indices) {
                        val item = laidOutKeys[i]
                        placeables[i].place(item.left.roundToInt(), item.top.roundToInt())
                    }
                }
            }

            // Floating number/burst popup + glide trail overlay (drawn strictly in DrawScope above keys)
            Canvas(modifier = Modifier.matchParentSize()) {
                val popup = activeKeyPopup.value
                if (popup != null) {
                    val primaryLayout = if (popupLayoutCache.lastPrimary == popup.primaryText &&
                        popupLayoutCache.primaryLayout != null
                    ) {
                        popupLayoutCache.primaryLayout!!
                    } else {
                        textMeasurer.measure(popup.primaryText, popupPrimaryStyle).also {
                            popupLayoutCache.lastPrimary = popup.primaryText
                            popupLayoutCache.primaryLayout = it
                        }
                    }
                    val badgeLayout = if (popupLayoutCache.lastBadge == popup.badgeText &&
                        popupLayoutCache.badgeLayout != null
                    ) {
                        popupLayoutCache.badgeLayout!!
                    } else {
                        textMeasurer.measure(popup.badgeText, popupBadgeStyle).also {
                            popupLayoutCache.lastBadge = popup.badgeText
                            popupLayoutCache.badgeLayout = it
                        }
                    }
                    val contentW = maxOf(primaryLayout.size.width, badgeLayout.size.width).toFloat()
                    val popupW = maxOf(contentW + popupPadHPx * 2f, (popup.right - popup.left) * 1.15f)
                    val popupH = primaryLayout.size.height + badgeLayout.size.height + popupPadVPx * 2f
                    val targetLeft = ((popup.left + popup.right) * 0.5f - popupW * 0.5f)
                        .coerceIn(4f, (size.width - popupW - 4f).coerceAtLeast(4f))
                    val targetTop = popup.top - popupH - popupGapPx
                    val popupCorner = CornerRadius(popupCornerPx, popupCornerPx)

                    drawRoundRect(
                        color = Color.Black.copy(alpha = 0.14f),
                        topLeft = Offset(targetLeft, targetTop + shadowOffsetPx * 2f),
                        size = Size(popupW, popupH),
                        cornerRadius = popupCorner
                    )
                    drawRoundRect(
                        color = accentContainerColor,
                        topLeft = Offset(targetLeft, targetTop),
                        size = Size(popupW, popupH),
                        cornerRadius = popupCorner
                    )
                    drawRoundRect(
                        color = accentStrokeColor,
                        topLeft = Offset(targetLeft, targetTop),
                        size = Size(popupW, popupH),
                        cornerRadius = popupCorner,
                        style = Stroke(width = borderStrokePx * 1.5f)
                    )
                    drawText(
                        textLayoutResult = badgeLayout,
                        topLeft = Offset(
                            x = targetLeft + (popupW - badgeLayout.size.width) * 0.5f,
                            y = targetTop + popupPadVPx * 0.65f
                        )
                    )
                    drawText(
                        textLayoutResult = primaryLayout,
                        topLeft = Offset(
                            x = targetLeft + (popupW - primaryLayout.size.width) * 0.5f,
                            y = targetTop + popupPadVPx * 0.65f + badgeLayout.size.height
                        )
                    )
                }

                val version = glideTrailVersion.longValue
                val alpha = glideTrailAlpha.value
                if (version >= 0L && alpha > 0.01f && glideTrailNodes.size >= 2) {
                    reusableGlidePath.rewind()
                    val first = glideTrailNodes[0]
                    reusableGlidePath.moveTo(first.x, first.y)
                    for (i in 1 until glideTrailNodes.size) {
                        val prev = glideTrailNodes[i - 1]
                        val curr = glideTrailNodes[i]
                        val midX = (prev.x + curr.x) * 0.5f
                        val midY = (prev.y + curr.y) * 0.5f
                        reusableGlidePath.quadraticTo(prev.x, prev.y, midX, midY)
                    }
                    val last = glideTrailNodes[glideTrailNodes.size - 1]
                    reusableGlidePath.lineTo(last.x, last.y)

                    drawPath(
                        path = reusableGlidePath,
                        color = tokens.syncAccent.copy(alpha = 0.24f * alpha),
                        style = Stroke(
                            width = trailOuterStrokePx,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                    drawPath(
                        path = reusableGlidePath,
                        color = tokens.syncAccent.copy(alpha = 0.88f * alpha),
                        style = Stroke(
                            width = trailInnerStrokePx,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                    val tip = glideTrailNodes[glideTrailNodes.size - 1]
                    drawCircle(
                        color = accentStrokeColor.copy(alpha = 0.92f * alpha),
                        radius = trailHeadRadiusPx,
                        center = Offset(tip.x, tip.y)
                    )
                }
            }
        }
    }
}

@Composable
private fun KeycapMatrixItem(
    item: LaidOutKey,
    pressAnim: Animatable<Float, AnimationVector1D>,
    shiftModeState: State<ShiftMode>,
    layer: KeyboardLayer,
    tokens: KetomSurfaceTokens,
    isBackspaceHighlightedState: State<Boolean>,
    isSpacebarCursorActiveState: State<Boolean>,
    showNumberHintsState: State<Boolean>,
    showKeyBorderState: State<Boolean>,
    customCornerRadiusDpState: State<Float?>,
    animationsEnabledState: State<Boolean>,
    defaultCornerRadiusPx: Float,
    shadowOffsetPx: Float,
    borderStrokePx: Float,
    iconStrokePx: Float,
    hintPaddingX: Float,
    hintPaddingY: Float,
    glyphScale: Float,
    measuredLowerLabel: TextLayoutResult?,
    measuredUpperLabel: TextLayoutResult?,
    measuredSpacebarCursorLabel: TextLayoutResult?,
    measuredHintLabel: TextLayoutResult?
) {
    val spec = item.spec
    val reusableGlyphPath = remember(spec.kind) {
        if (spec.kind == MatrixKeyKind.SHIFT ||
            spec.kind == MatrixKeyKind.BACKSPACE ||
            spec.kind == MatrixKeyKind.ENTER
        ) {
            Path()
        } else {
            null
        }
    }
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val progress = pressAnim.value
                if (animationsEnabledState.value && progress > 0.0001f) {
                    val ratioX = (size.height / size.width.coerceAtLeast(1f)).coerceIn(0.25f, 1.0f)
                    scaleX = 1f - ((1f - KEY_PRESS_DOWN_SCALE) * ratioX * progress)
                    scaleY = 1f - ((1f - KEY_PRESS_DOWN_SCALE) * progress)
                    translationY = shadowOffsetPx * progress
                } else {
                    scaleX = 1f
                    scaleY = 1f
                    translationY = 0f
                }
            }
    ) {
        val keyW = size.width
        val keyH = size.height
        val targetCornerPx = customCornerRadiusDpState.value?.let { it.dp.toPx() } ?: defaultCornerRadiusPx
        val effectiveCornerPx = minOf(targetCornerPx, minOf(keyW, keyH) * 0.48f)
        val corner = CornerRadius(effectiveCornerPx, effectiveCornerPx)

        val rawProgress = pressAnim.value
        val progress = if (animationsEnabledState.value) {
            rawProgress.coerceIn(0f, 1f)
        } else if (rawProgress >= 0.5f) {
            1f
        } else {
            0f
        }

        val shiftMode = shiftModeState.value
        val isBackspaceHighlighted = spec.kind == MatrixKeyKind.BACKSPACE && isBackspaceHighlightedState.value
        val isSpacebarCursorActive = spec.kind == MatrixKeyKind.SPACEBAR && isSpacebarCursorActiveState.value
        val showNumberHints = showNumberHintsState.value
        val showKeyBorder = showKeyBorderState.value

        val isAccentActive = when (spec.kind) {
            MatrixKeyKind.ENTER -> true
            MatrixKeyKind.SHIFT -> shiftMode != ShiftMode.LOWERCASE
            MatrixKeyKind.SYMBOL_SUB_LAYER -> layer == KeyboardLayer.SYMBOLS_2
            MatrixKeyKind.SYMBOLS_TOGGLE -> layer != KeyboardLayer.ALPHA
            else -> false
        }

        val restBgColor = when (spec.kind) {
            MatrixKeyKind.BACKSPACE -> if (isBackspaceHighlighted) tokens.deleteHighlight.copy(alpha = 0.35f) else tokens.keycapModifier
            MatrixKeyKind.SPACEBAR -> if (isSpacebarCursorActive) tokens.keycapAccent else tokens.keycapStandard
            MatrixKeyKind.ENTER -> tokens.keycapAccent
            MatrixKeyKind.SHIFT -> if (shiftMode != ShiftMode.LOWERCASE) tokens.keycapAccent else tokens.keycapModifier
            MatrixKeyKind.SYMBOL_SUB_LAYER -> if (layer == KeyboardLayer.SYMBOLS_2) tokens.keycapAccent else tokens.keycapModifier
            MatrixKeyKind.SYMBOLS_TOGGLE -> if (layer != KeyboardLayer.ALPHA) tokens.keycapAccent else tokens.keycapModifier
            MatrixKeyKind.EMOJI_TOGGLE -> tokens.keycapModifier
            MatrixKeyKind.CHAR -> tokens.keycapStandard
        }

        val bgColor = if (isBackspaceHighlighted) {
            restBgColor
        } else {
            lerp(restBgColor, tokens.keycapPressed, progress)
        }

        drawRoundRect(
            color = bgColor,
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = corner
        )

        val activeBorderColor = when {
            isBackspaceHighlighted -> tokens.deleteHighlight
            isSpacebarCursorActive -> tokens.syncAccent
            showKeyBorder -> tokens.keycapBorder
            else -> Color.Unspecified
        }
        if (activeBorderColor != Color.Unspecified) {
            drawRoundRect(
                color = activeBorderColor,
                topLeft = Offset.Zero,
                size = size,
                cornerRadius = corner,
                style = Stroke(width = borderStrokePx)
            )
        }

        val centerX = keyW * 0.5f
        val centerY = keyH * 0.5f

        when (spec.kind) {
            MatrixKeyKind.SHIFT -> {
                val restTint = if (shiftMode != ShiftMode.LOWERCASE) tokens.onKeycapAccent else tokens.onKeycapModifier
                drawShiftGlyph(
                    cx = centerX,
                    cy = centerY,
                    isCapsLock = shiftMode == ShiftMode.CAPS_LOCK,
                    color = lerp(restTint, tokens.onKeycapPressed, progress),
                    strokeWidth = iconStrokePx,
                    scale = glyphScale,
                    reusablePath = reusableGlyphPath
                )
            }
            MatrixKeyKind.BACKSPACE -> {
                val tint = if (isBackspaceHighlighted) {
                    tokens.deleteHighlight
                } else {
                    lerp(tokens.onKeycapModifier, tokens.onKeycapPressed, progress)
                }
                drawBackspaceGlyph(
                    cx = centerX,
                    cy = centerY,
                    color = tint,
                    strokeWidth = iconStrokePx,
                    scale = glyphScale,
                    reusablePath = reusableGlyphPath
                )
            }
            MatrixKeyKind.ENTER -> {
                drawEnterGlyph(
                    cx = centerX,
                    cy = centerY,
                    color = lerp(tokens.onKeycapAccent, tokens.onKeycapPressed, progress),
                    strokeWidth = iconStrokePx,
                    scale = glyphScale,
                    reusablePath = reusableGlyphPath
                )
            }
            MatrixKeyKind.EMOJI_TOGGLE -> {
                drawEmojiGlyph(
                    cx = centerX,
                    cy = centerY,
                    color = lerp(tokens.onKeycapModifier, tokens.onKeycapPressed, progress),
                    strokeWidth = iconStrokePx,
                    scale = glyphScale
                )
            }
            else -> {
                val layoutResult = when {
                    isSpacebarCursorActive -> measuredSpacebarCursorLabel
                    shiftMode != ShiftMode.LOWERCASE && measuredUpperLabel != null -> measuredUpperLabel
                    else -> measuredLowerLabel
                }
                if (layoutResult != null) {
                    val restFg = when {
                        isSpacebarCursorActive -> tokens.onKeycapAccent
                        isAccentActive -> tokens.onKeycapAccent
                        spec.kind == MatrixKeyKind.SYMBOL_SUB_LAYER || spec.kind == MatrixKeyKind.SYMBOLS_TOGGLE -> tokens.onKeycapModifier
                        else -> tokens.onKeycapStandard
                    }
                    val overrideColor = when {
                        progress > 0.001f -> lerp(restFg, tokens.onKeycapPressed, progress)
                        isSpacebarCursorActive || isAccentActive -> tokens.onKeycapAccent
                        else -> Color.Unspecified
                    }
                    drawText(
                        textLayoutResult = layoutResult,
                        color = overrideColor,
                        topLeft = Offset(
                            x = centerX - layoutResult.size.width * 0.5f,
                            y = centerY - layoutResult.size.height * 0.5f
                        )
                    )
                }
                if (showNumberHints && measuredHintLabel != null) {
                    val hintOverride = if (progress > 0.001f) {
                        lerp(tokens.numberHintText, tokens.onKeycapPressed.copy(alpha = 0.72f), progress)
                    } else {
                        Color.Unspecified
                    }
                    drawText(
                        textLayoutResult = measuredHintLabel,
                        color = hintOverride,
                        topLeft = Offset(
                            x = keyW - measuredHintLabel.size.width - hintPaddingX,
                            y = hintPaddingY
                        )
                    )
                }
            }
        }
    }
}

private const val LONG_PRESS_NUMBER_DELAY_MS = 280L
private const val PULL_DOWN_HOLD_MIN_MS = 105L

private val TOP_ROW_DIGIT_HINTS = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")

private fun buildKeyMatrixSpecs(
    layer: KeyboardLayer,
    isTablet: Boolean
): List<List<MatrixKeySpec>> {
    fun shiftedAlphaLabel(ch: String): String? {
        if (layer != KeyboardLayer.ALPHA || ch.length != 1 || !ch[0].isLetter()) return null
        return ch.uppercase()
    }

    val row1Chars = when (layer) {
        KeyboardLayer.ALPHA, KeyboardLayer.EMOJI -> listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p")
        KeyboardLayer.SYMBOLS_1 -> listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
        KeyboardLayer.SYMBOLS_2 -> listOf("~", "`", "|", "•", "√", "π", "÷", "×", "¶", "Δ")
    }
    val row2Chars = when (layer) {
        KeyboardLayer.ALPHA, KeyboardLayer.EMOJI -> listOf("a", "s", "d", "f", "g", "h", "j", "k", "l")
        KeyboardLayer.SYMBOLS_1 -> listOf("@", "#", "$", "_", "&", "-", "+", "(", ")", "/")
        KeyboardLayer.SYMBOLS_2 -> listOf("£", "¢", "€", "¥", "^", "°", "=", "{", "}", "\\")
    }
    val row3Chars = when (layer) {
        KeyboardLayer.ALPHA, KeyboardLayer.EMOJI -> listOf("z", "x", "c", "v", "b", "n", "m")
        KeyboardLayer.SYMBOLS_1 -> listOf("*", "\"", "'", ":", ";", "!", "?")
        KeyboardLayer.SYMBOLS_2 -> listOf("%", "©", "®", "™", "✓", "[", "]")
    }

    val sideModWeight = if (isTablet) 1.35f else 1.45f
    val spaceWeight = if (isTablet) 4.4f else 4.0f

    val row1 = row1Chars.mapIndexed { idx, ch ->
        val digitHint = if (layer == KeyboardLayer.ALPHA) TOP_ROW_DIGIT_HINTS.getOrNull(idx) else null
        MatrixKeySpec(
            id = "r1_$ch",
            rawValue = ch,
            label = ch,
            kind = MatrixKeyKind.CHAR,
            weight = 1f,
            shiftedLabel = shiftedAlphaLabel(ch),
            secondaryHint = digitHint
        )
    }
    val row2 = row2Chars.map { ch ->
        MatrixKeySpec(
            id = "r2_$ch",
            rawValue = ch,
            label = ch,
            kind = MatrixKeyKind.CHAR,
            weight = 1f,
            shiftedLabel = shiftedAlphaLabel(ch)
        )
    }

    val row3Left = if (layer == KeyboardLayer.ALPHA || layer == KeyboardLayer.EMOJI) {
        MatrixKeySpec("key_shift", "", "", MatrixKeyKind.SHIFT, sideModWeight)
    } else {
        val label = if (layer == KeyboardLayer.SYMBOLS_1) "=\\<" else "?123"
        MatrixKeySpec("key_sub_layer", "", label, MatrixKeyKind.SYMBOL_SUB_LAYER, sideModWeight)
    }
    val row3Center = row3Chars.map { ch ->
        MatrixKeySpec(
            id = "r3_$ch",
            rawValue = ch,
            label = ch,
            kind = MatrixKeyKind.CHAR,
            weight = 1f,
            shiftedLabel = shiftedAlphaLabel(ch)
        )
    }
    val row3Right = MatrixKeySpec("key_backspace", "", "", MatrixKeyKind.BACKSPACE, sideModWeight)
    val row3 = listOf(row3Left) + row3Center + listOf(row3Right)

    val row4 = listOf(
        MatrixKeySpec(
            id = "key_symbols",
            rawValue = "",
            label = if (layer == KeyboardLayer.ALPHA || layer == KeyboardLayer.EMOJI) "?123" else "ABC",
            kind = MatrixKeyKind.SYMBOLS_TOGGLE,
            weight = 1.25f
        ),
        MatrixKeySpec("r4_comma", ",", ",", MatrixKeyKind.CHAR, 0.85f),
        MatrixKeySpec("key_emoji", "", "", MatrixKeyKind.EMOJI_TOGGLE, 0.9f),
        MatrixKeySpec("key_spacebar", " ", "KetomSync", MatrixKeyKind.SPACEBAR, spaceWeight),
        MatrixKeySpec("r4_period", ".", ".", MatrixKeyKind.CHAR, 0.85f),
        MatrixKeySpec("key_enter", "\n", "", MatrixKeyKind.ENTER, sideModWeight)
    )

    return listOf(row1, row2, row3, row4)
}

private fun layoutKeyMatrix(
    rowSpecs: List<List<MatrixKeySpec>>,
    totalWidthPx: Float,
    keyHeightPx: Float,
    rowGapPx: Float,
    colGapPx: Float,
    row2HorizontalInsetPx: Float
): List<LaidOutKey> {
    if (totalWidthPx <= 0f || keyHeightPx <= 0f) return emptyList()
    val result = ArrayList<LaidOutKey>(37)

    for (rowIndex in rowSpecs.indices) {
        val row = rowSpecs[rowIndex]
        val horizontalInset = if (rowIndex == 1) row2HorizontalInsetPx else 0f
        val usableWidth = (totalWidthPx - horizontalInset * 2f - colGapPx * (row.size - 1)).coerceAtLeast(1f)
        val totalWeight = row.sumOf { it.weight.toDouble() }.toFloat().coerceAtLeast(1f)
        val top = rowIndex * (keyHeightPx + rowGapPx)
        val bottom = top + keyHeightPx

        var x = horizontalInset
        for (key in row) {
            val w = usableWidth * (key.weight / totalWeight)
            result.add(
                LaidOutKey(
                    spec = key,
                    left = x,
                    top = top,
                    right = x + w,
                    bottom = bottom
                )
            )
            x += w + colGapPx
        }
    }
    return result
}

private fun findNearestKey(keys: List<LaidOutKey>, x: Float, y: Float): LaidOutKey? {
    if (keys.isEmpty()) return null
    for (i in keys.indices) {
        val k = keys[i]
        if (k.contains(x, y)) return k
    }
    // Snap across inter-key spacing gaps to the nearest keycap edge
    var best: LaidOutKey? = null
    var bestDistSq = Float.MAX_VALUE
    for (i in keys.indices) {
        val k = keys[i]
        val clampedX = x.coerceIn(k.left, k.right)
        val clampedY = y.coerceIn(k.top, k.bottom)
        val dx = x - clampedX
        val dy = y - clampedY
        val distSq = dx * dx + dy * dy
        if (distSq < bestDistSq) {
            bestDistSq = distSq
            best = k
        }
    }
    return best
}

private fun DrawScope.drawShiftGlyph(
    cx: Float,
    cy: Float,
    isCapsLock: Boolean,
    color: Color,
    strokeWidth: Float,
    scale: Float,
    reusablePath: Path? = null
) {
    val u = 1.dp.toPx() * scale
    val yOffset = if (isCapsLock) -1.5f * u else 0f
    val path = (reusablePath?.apply { rewind() } ?: Path()).apply {
        moveTo(cx, cy - 8f * u + yOffset)
        lineTo(cx + 8f * u, cy + 0.5f * u + yOffset)
        lineTo(cx + 3.6f * u, cy + 0.5f * u + yOffset)
        lineTo(cx + 3.6f * u, cy + 7f * u + yOffset)
        lineTo(cx - 3.6f * u, cy + 7f * u + yOffset)
        lineTo(cx - 3.6f * u, cy + 0.5f * u + yOffset)
        lineTo(cx - 8f * u, cy + 0.5f * u + yOffset)
        close()
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    if (isCapsLock) {
        drawLine(
            color = color,
            start = Offset(cx - 5f * u, cy + 9f * u),
            end = Offset(cx + 5f * u, cy + 9f * u),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawBackspaceGlyph(
    cx: Float,
    cy: Float,
    color: Color,
    strokeWidth: Float,
    scale: Float,
    reusablePath: Path? = null
) {
    val u = 1.dp.toPx() * scale
    val outline = (reusablePath?.apply { rewind() } ?: Path()).apply {
        moveTo(cx - 9.5f * u, cy)
        lineTo(cx - 4.2f * u, cy - 6.5f * u)
        lineTo(cx + 9f * u, cy - 6.5f * u)
        lineTo(cx + 9f * u, cy + 6.5f * u)
        lineTo(cx - 4.2f * u, cy + 6.5f * u)
        close()
    }
    drawPath(
        path = outline,
        color = color,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    val crossOffset = 2.8f * u
    val crossCenterX = cx + 2f * u
    drawLine(
        color = color,
        start = Offset(crossCenterX - crossOffset, cy - crossOffset),
        end = Offset(crossCenterX + crossOffset, cy + crossOffset),
        strokeWidth = strokeWidth,
        cap = StrokeCap.Round
    )
    drawLine(
        color = color,
        start = Offset(crossCenterX + crossOffset, cy - crossOffset),
        end = Offset(crossCenterX - crossOffset, cy + crossOffset),
        strokeWidth = strokeWidth,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawEnterGlyph(
    cx: Float,
    cy: Float,
    color: Color,
    strokeWidth: Float,
    scale: Float,
    reusablePath: Path? = null
) {
    val u = 1.dp.toPx() * scale
    val stem = (reusablePath?.apply { rewind() } ?: Path()).apply {
        moveTo(cx + 7f * u, cy - 5f * u)
        lineTo(cx + 7f * u, cy + 2f * u)
        lineTo(cx - 7f * u, cy + 2f * u)
    }
    drawPath(
        path = stem,
        color = color,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    val arrowHead = (reusablePath?.apply { rewind() } ?: Path()).apply {
        moveTo(cx - 3.2f * u, cy - 1.8f * u)
        lineTo(cx - 7f * u, cy + 2f * u)
        lineTo(cx - 3.2f * u, cy + 5.8f * u)
    }
    drawPath(
        path = arrowHead,
        color = color,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

private fun DrawScope.drawEmojiGlyph(
    cx: Float,
    cy: Float,
    color: Color,
    strokeWidth: Float,
    scale: Float
) {
    val u = 1.dp.toPx() * scale
    val radius = 8.2f * u
    drawCircle(
        color = color,
        radius = radius,
        center = Offset(cx, cy),
        style = Stroke(width = strokeWidth)
    )
    val eyeRadius = 1.15f * u
    drawCircle(color = color, radius = eyeRadius, center = Offset(cx - 2.8f * u, cy - 2.2f * u))
    drawCircle(color = color, radius = eyeRadius, center = Offset(cx + 2.8f * u, cy - 2.2f * u))
    drawArc(
        color = color,
        startAngle = 20f,
        sweepAngle = 140f,
        useCenter = false,
        topLeft = Offset(cx - 4.3f * u, cy - 2.2f * u),
        size = Size(8.6f * u, 6.2f * u),
        style = Stroke(width = strokeWidth * 0.9f, cap = StrokeCap.Round)
    )
}

@Composable
private fun KeyboardSnippetsDrawer(
    snippets: List<IndexedSnippetUiModel>,
    drawerHeight: Dp,
    onSearchQueryChanged: (String) -> Unit,
    onSelectSnippet: (IndexedSnippetUiModel) -> Unit,
    onClose: () -> Unit
) {
    val tokens = LocalKetomTokens.current
    val animEnabled = tokens.keyTouchAnimationsEnabled
    val touchSlopPx = LocalViewConfiguration.current.touchSlop
    var query by remember { mutableStateOf("") }
    var closePressed by remember { mutableStateOf(false) }
    val closeProgress = rememberKetomPressProgress(closePressed, animEnabled)
    val currentOnClose by rememberUpdatedState(onClose)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(drawerHeight)
            .padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Snippets & Prompted Macros",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Surface(
                shape = CircleShape,
                color = lerp(Color.Transparent, MaterialTheme.colorScheme.surfaceVariant, closeProgress.value),
                modifier = Modifier
                    .size(36.dp)
                    .ketomPressGraphicsLayer(
                        pressProgress = closeProgress,
                        animationsEnabled = animEnabled,
                        pressedScale = 0.92f
                    )
                    .onTouchDownAction(
                        onPressedChange = { closePressed = it },
                        onDown = { currentOnClose() }
                    )
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close snippets drawer",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = {
                query = it
                onSearchQueryChanged(it)
            },
            placeholder = { Text("Search snippets or /shortcut") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("drawer_snippet_search")
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(snippets, key = { it.snippet.id }) { indexed ->
                val snippet = indexed.snippet
                val vars = indexed.variables
                var itemPressed by remember { mutableStateOf(false) }
                val itemProgress = rememberKetomPressProgress(itemPressed, animEnabled)
                val currentSelect by rememberUpdatedState(onSelectSnippet)

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = lerp(
                        MaterialTheme.colorScheme.surface,
                        MaterialTheme.colorScheme.surfaceVariant,
                        itemProgress.value
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("drawer_snippet_${snippet.id}")
                        .ketomPressGraphicsLayer(
                            pressProgress = itemProgress,
                            animationsEnabled = animEnabled,
                            pressedScale = 0.985f
                        )
                        .onScrollSafeInstantTap(
                            key = snippet.id,
                            touchSlopPx = touchSlopPx,
                            onPressedChange = { itemPressed = it },
                            onTap = { currentSelect(indexed) }
                        )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = snippet.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = snippet.shortcut,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = snippet.body,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (vars.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = "${vars.size} var",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Default.ContentPaste,
                                contentDescription = "Insert snippet",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SnippetVariablePromptPanel(
    indexedSnippet: IndexedSnippetUiModel,
    panelHeight: Dp,
    onCancel: () -> Unit,
    onInsert: (String) -> Unit
) {
    val snippet = indexedSnippet.snippet
    val variables = indexedSnippet.variables
    val values = remember(snippet.id) { mutableStateMapOf<String, String>() }
    val coroutineScope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(panelHeight)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Expand ${snippet.shortcut}",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = snippet.title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(variables, key = { it }) { varName ->
                OutlinedTextField(
                    value = values[varName] ?: "",
                    onValueChange = { values[varName] = it },
                    label = { Text(varName) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("macro_var_input_$varName")
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.weight(1f)
            ) {
                Text("Cancel")
            }
            Button(
                onClick = {
                    val snapshotValues = values.toMap()
                    coroutineScope.launch {
                        val expanded = withContext(Dispatchers.Default) {
                            ClipboardCategorizer.expandTemplate(snippet.body, snapshotValues)
                        }
                        onInsert(expanded)
                    }
                },
                modifier = Modifier
                    .weight(1.4f)
                    .testTag("macro_insert_button")
            ) {
                Text("Insert Expanded")
            }
        }
    }
}
