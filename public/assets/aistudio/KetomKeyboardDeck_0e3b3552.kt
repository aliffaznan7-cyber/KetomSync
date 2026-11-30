package com.example.keyboard

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.material.icons.filled.DragIndicator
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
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
import com.example.ui.theme.LocalKetomTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

internal enum class KeyboardFormFactor {
    PHONE_COMPACT,
    TABLET_PORTRAIT,
    TABLET_LANDSCAPE
}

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

private data class MatrixKeySpec(
    val id: String,
    val rawValue: String,
    val label: String,
    val kind: MatrixKeyKind,
    val weight: Float,
    val secondaryHint: String? = null
)

private data class LaidOutKey(
    val spec: MatrixKeySpec,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    fun contains(x: Float, y: Float): Boolean = x in left..right && y in top..bottom
}

private data class KeyGesturePopup(
    val left: Float,
    val right: Float,
    val top: Float,
    val primaryText: String,
    val badgeText: String
)

private data class GlideTrailNode(
    val x: Float,
    val y: Float,
    val uptimeMillis: Long
)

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
    decorRightInsetPx: Int = 0
) {
    val phoneHeightScale by controller.phoneHeightScaleFlow.collectAsStateWithLifecycle()
    val tabletHeightScale by controller.tabletHeightScaleFlow.collectAsStateWithLifecycle()

    val tokens = LocalKetomTokens.current
    var showSnippetsDrawer by remember { mutableStateOf(false) }
    var promptingSnippet by remember { mutableStateOf<IndexedSnippetUiModel?>(null) }
    var lastShiftTapMillis by remember { mutableLongStateOf(0L) }

    val autoCapEnabled = settings.autoCapitalize
    val incognitoMode = settings.incognitoMode
    val floatingHeightDp = settings.floatingHeightDp

    LaunchedEffect(settings.phoneKeyboardHeightScale, settings.tabletKeyboardHeightScale) {
        controller.setPhoneHeightScale(settings.phoneKeyboardHeightScale)
        controller.setTabletHeightScale(settings.tabletKeyboardHeightScale)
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

        // Real-time adaptive metrics driven by BoxWithConstraints (adapts cleanly across
        // phones, Xiaomi Pad 7 portrait/landscape, and split-screen modes)
        val effectiveSurfaceWidth = when (settings.keyboardLayoutMode) {
            KeyboardLayoutMode.FLOATING -> {
                val minFloatingW = if (isTabletScreenWidth) 400f else 280f
                val maxFloatingW = (availableWidth.value - 24f).coerceAtLeast(minFloatingW)
                settings.floatingWidthDp.coerceIn(minFloatingW, maxFloatingW).dp
            }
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

        val metrics = remember(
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

        val deckAlignment = when (settings.keyboardLayoutMode) {
            KeyboardLayoutMode.ONE_HANDED_LEFT -> Alignment.BottomStart
            KeyboardLayoutMode.ONE_HANDED_RIGHT -> Alignment.BottomEnd
            KeyboardLayoutMode.FLOATING -> Alignment.BottomCenter
            KeyboardLayoutMode.STANDARD -> Alignment.BottomCenter
        }

        val matrixHeightDp = metrics.keyHeight * 4 + metrics.rowGap * 3
        val stripGapDp = if (metrics.isTablet) 6.dp else 4.dp
        val emojiPanelHeightDp = matrixHeightDp + metrics.predictionStripHeight + stripGapDp

        val deckContent: @Composable (Modifier) -> Unit = { containerMod ->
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
                    BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                } else null
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = if (isFloating) 8.dp else metrics.deckHorizontalPadding,
                            end = if (isFloating) 8.dp else metrics.deckHorizontalPadding,
                            top = if (metrics.isTablet && !isFloating) 10.dp else 6.dp,
                            bottom = if (isFloating) 6.dp else metrics.deckBottomPadding + bottomInsetDp
                        )
                ) {
                    if (isFloating) {
                        val maxDragX = with(density) { (availableWidth * 0.45f).toPx() }.coerceAtLeast(220f)
                        FloatingHandleBar(
                            onDrag = { dx, dy ->
                                onUpdateFloatingOffset(
                                    (settings.floatingOffsetX + dx).coerceIn(-maxDragX, maxDragX),
                                    (settings.floatingOffsetY + dy).coerceIn(-420f, 80f)
                                )
                            },
                            onExitFloating = onCycleLayoutMode
                        )
                    }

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

                    KeyboardUtilityAndClipboardStrip(
                        controller = controller,
                        incognitoMode = incognitoMode,
                        showSnippetsDrawer = showSnippetsDrawer,
                        isTabletWidth = isTabletScreenWidth,
                        metrics = metrics,
                        onOtpTap = onOtpTapStable,
                        onDismissOtp = onDismissOtpStable,
                        onUndoTap = onUndoTapStable,
                        onClipTap = onClipTapStable,
                        onToggleEmoji = onToggleEmojiStable,
                        onToggleSnippets = onToggleSnippetsStable,
                        onToggleIncognito = onToggleIncognito,
                        onCycleLayoutMode = onCycleLayoutMode,
                        onSelectUndoAutoClearPolicy = onSelectUndoPolicyStable,
                        onToggleUndoEnabled = onToggleUndoEnabledStable,
                        onUpdateHeightScale = onUpdateHeightScaleStable
                    )

                    Spacer(modifier = Modifier.height(stripGapDp))

                    val onUpdateShiftTapMillisStable = remember {
                        { ts: Long -> lastShiftTapMillis = ts }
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

                    KeyboardDeckBody(
                        controller = controller,
                        autoCapEnabled = autoCapEnabled,
                        isIncognito = incognitoMode,
                        metrics = metrics,
                        isFloating = isFloating,
                        floatingHeightDp = floatingHeightDp,
                        stripGapDp = stripGapDp,
                        emojiPanelHeightDp = emojiPanelHeightDp,
                        showSnippetsDrawer = showSnippetsDrawer,
                        promptingSnippet = promptingSnippet,
                        lastShiftTapMillis = lastShiftTapMillis,
                        onUpdateShiftTapMillis = onUpdateShiftTapMillisStable,
                        onDismissPrompt = onDismissPromptStable,
                        onInsertPromptSnippet = onInsertPromptSnippetStable,
                        onSelectSnippet = onSelectSnippetStable,
                        onCloseSnippetsDrawer = onCloseSnippetsDrawerStable
                    )

                    if (isFloating) {
                        val maxFloatingW = (availableWidth.value - 24f).coerceAtLeast(560f)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            val localDensity = LocalDensity.current
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .pointerInput(settings.floatingWidthDp, settings.floatingHeightDp, maxFloatingW) {
                                        detectDragGestures { change, dragAmount ->
                                            change.consume()
                                            val dW = with(localDensity) { dragAmount.x.toDp().value }
                                            val dH = with(localDensity) { dragAmount.y.toDp().value }
                                            onUpdateFloatingSize(
                                                (settings.floatingWidthDp + dW).coerceIn(280f, maxFloatingW),
                                                (settings.floatingHeightDp + dH).coerceIn(220f, 440f)
                                            )
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AspectRatio,
                                    contentDescription = "Resize floating keyboard",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "${effectiveSurfaceWidth.value.roundToInt()}dp",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        when (settings.keyboardLayoutMode) {
            KeyboardLayoutMode.FLOATING -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = bottomInsetDp + 6.dp),
                    contentAlignment = deckAlignment
                ) {
                    deckContent(
                        Modifier
                            .offset {
                                IntOffset(
                                    settings.floatingOffsetX.roundToInt(),
                                    settings.floatingOffsetY.roundToInt()
                                )
                            }
                            .width(effectiveSurfaceWidth)
                    )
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
                    deckContent(Modifier.width(effectiveSurfaceWidth))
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
                    deckContent(Modifier.fillMaxWidth())
                }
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

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = tokens.keycapModifier.copy(alpha = 0.72f),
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
                        color = MaterialTheme.colorScheme.primary,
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
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                            val latestPrediction by rememberUpdatedState(prediction)
                            val isPrimary = index == 0

                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = when {
                                    isPressed -> tokens.keycapPressed
                                    isPrimary && isGliding -> MaterialTheme.colorScheme.primaryContainer
                                    isPrimary -> tokens.keycapStandard
                                    else -> Color.Transparent
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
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
                                                .background(tokens.syncAccent)
                                        )
                                    } else if (prediction.isLearned && !isIncognito) {
                                        Icon(
                                            imageVector = Icons.Default.AutoAwesome,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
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
                                            isPrimary && isGliding -> MaterialTheme.colorScheme.onPrimaryContainer
                                            isPrimary -> MaterialTheme.colorScheme.onSurface
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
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

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = when {
                        tabPressed -> tokens.keycapPressed
                        isSelected -> MaterialTheme.colorScheme.primaryContainer
                        else -> tokens.keycapModifier.copy(alpha = 0.65f)
                    },
                    modifier = Modifier
                        .height(categoryBarHeight)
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
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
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

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (cellPressed) tokens.keycapPressed else Color.Transparent,
                    modifier = Modifier
                        .height(metrics.emojiCellSize)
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(footerHeight),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (abcPressed) tokens.keycapPressed else tokens.keycapModifier,
                modifier = Modifier
                    .height(footerHeight)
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
                        color = MaterialTheme.colorScheme.onSurface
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
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (backspacePressed) tokens.keycapPressed else tokens.keycapModifier,
                modifier = Modifier
                    .height(footerHeight)
                    .width(if (metrics.isTablet) 72.dp else 56.dp)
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
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(if (metrics.isTablet) 22.dp else 19.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingHandleBar(
    onDrag: (Float, Float) -> Unit,
    onExitFloating: () -> Unit
) {
    var dockPressed by remember { mutableStateOf(false) }
    val currentOnExitFloating by rememberUpdatedState(onExitFloating)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp)
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDrag(dragAmount.x, dragAmount.y)
                }
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Default.DragIndicator,
                contentDescription = "Drag floating keyboard",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "Floating Keyboard",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = if (dockPressed) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
            },
            modifier = Modifier.onTouchDownAction(
                onPressedChange = { dockPressed = it },
                onDown = { currentOnExitFloating() }
            )
        ) {
            Icon(
                imageVector = Icons.Default.OpenInFull,
                contentDescription = "Dock keyboard",
                modifier = Modifier
                    .padding(4.dp)
                    .size(14.dp),
                tint = MaterialTheme.colorScheme.onSurface
            )
        }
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
    val currentOnFlip by rememberUpdatedState(onFlipSide)
    val currentOnExpand by rememberUpdatedState(onExpandFull)

    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = if (flipPressed) tokens.keycapPressed else MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .size(48.dp)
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
            color = if (expandPressed) tokens.keycapPressed else MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .size(48.dp)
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

/**
 * Isolated deck body so Undo Floor / utility strip toggles never recompose
 * the prediction strip or low-latency Canvas key matrix.
 */
@Composable
private fun KeyboardDeckBody(
    controller: KetomKeyboardController,
    autoCapEnabled: Boolean,
    isIncognito: Boolean,
    metrics: AdaptiveKeyboardMetrics,
    isFloating: Boolean,
    floatingHeightDp: Float,
    stripGapDp: Dp,
    emojiPanelHeightDp: Dp,
    showSnippetsDrawer: Boolean,
    promptingSnippet: IndexedSnippetUiModel?,
    lastShiftTapMillis: Long,
    onUpdateShiftTapMillis: (Long) -> Unit,
    onDismissPrompt: () -> Unit,
    onInsertPromptSnippet: (String) -> Unit,
    onSelectSnippet: (IndexedSnippetUiModel) -> Unit,
    onCloseSnippetsDrawer: () -> Unit
) {
    val layer by controller.layerFlow.collectAsStateWithLifecycle()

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
                onSearchQueryChanged = { query ->
                    controller.filterSnippetsAsync(query)
                },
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
                onEmojiTap = { symbol ->
                    controller.onEmojiTap(
                        emoji = symbol,
                        autoCapEnabled = autoCapEnabled,
                        isIncognito = isIncognito
                    )
                },
                onBackToTyping = { controller.openTypingLayerFromEmoji() },
                onBackspaceDown = { controller.onBackspacePressDown(autoCapEnabled) },
                onBackspaceUp = { controller.onBackspaceRelease(autoCapEnabled) }
            )
        }

        else -> {
            KeyboardPredictionStrip(
                controller = controller,
                isIncognito = isIncognito,
                metrics = metrics,
                onPredictionTap = { prediction ->
                    controller.onPredictionTap(
                        prediction = prediction,
                        autoCapEnabled = autoCapEnabled,
                        isIncognito = isIncognito
                    )
                },
                onPredictionLongPress = { prediction ->
                    controller.onPredictionLongPressRemove(
                        word = prediction.word,
                        autoCapEnabled = autoCapEnabled,
                        isIncognito = isIncognito
                    )
                }
            )

            Spacer(modifier = Modifier.height(stripGapDp))

            val effectiveMetrics = if (isFloating) {
                val floatingKeyH = ((floatingHeightDp - 116f) / 4f).coerceIn(36f, 76f).dp
                metrics.withKeyHeight(floatingKeyH)
            } else {
                metrics
            }

            KeyboardKeyMatrix(
                controller = controller,
                layer = layer,
                autoCapEnabled = autoCapEnabled,
                isIncognito = isIncognito,
                metrics = effectiveMetrics,
                lastShiftTapMillis = lastShiftTapMillis,
                onUpdateShiftTapMillis = onUpdateShiftTapMillis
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
    onSelectPolicy: (UndoAutoClearPolicy) -> Unit
) {
    val tokens = LocalKetomTokens.current
    val selectedPolicy by controller.undoAutoClearPolicyFlow.collectAsStateWithLifecycle()
    val currentOnToggleUndo by rememberUpdatedState(onToggleUndoEnabled)
    val currentOnSelectPolicy by rememberUpdatedState(onSelectPolicy)

    val barHeight = if (metrics.isTablet) 52.dp else 44.dp
    val optionHeight = if (metrics.isTablet) 40.dp else 34.dp
    val togglePillWidth = if (metrics.isTablet) 68.dp else 56.dp

    AnimatedVisibility(
        visible = visible,
        modifier = Modifier
            .fillMaxWidth()
            .clipToBounds(),
        enter = fadeIn(animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing)) +
            expandVertically(
                animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
                expandFrom = Alignment.Top,
                clip = true
            ),
        exit = fadeOut(animationSpec = tween(durationMillis = 110, easing = FastOutSlowInEasing)) +
            shrinkVertically(
                animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
                shrinkTowards = Alignment.Top,
                clip = true
            )
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = tokens.keycapModifier.copy(alpha = 0.85f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)),
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight)
                .testTag("keyboard_undo_timer_picker")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                // Direct Undo On/Off toggle right alongside Undo Floor controls (fixed dimensions = zero jitter)
                var undoSwitchPressed by remember { mutableStateOf(false) }
                val switchBg by animateColorAsState(
                    targetValue = when {
                        undoSwitchPressed -> tokens.keycapPressed
                        undoEnabled -> MaterialTheme.colorScheme.primaryContainer
                        else -> tokens.keycapStandard
                    },
                    animationSpec = tween(durationMillis = 100),
                    label = "undo_floor_switch_bg"
                )
                val switchBorder by animateColorAsState(
                    targetValue = if (undoEnabled) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                    },
                    animationSpec = tween(durationMillis = 100),
                    label = "undo_floor_switch_border"
                )
                val switchTextColor by animateColorAsState(
                    targetValue = if (undoEnabled) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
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
                        .height(optionHeight)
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

                Icon(
                    imageVector = Icons.Default.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(if (metrics.isTablet) 16.dp else 14.dp)
                )
                Text(
                    text = "Floor:",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
                UndoAutoClearPolicy.entries.forEach { policy ->
                    val isSelected = selectedPolicy == policy
                    var optionPressed by remember { mutableStateOf(false) }

                    val bgColor by animateColorAsState(
                        targetValue = when {
                            optionPressed -> tokens.keycapPressed
                            isSelected -> MaterialTheme.colorScheme.primaryContainer
                            else -> tokens.keycapStandard
                        },
                        animationSpec = tween(durationMillis = 100),
                        label = "undo_floor_bg_${policy.wireValue}"
                    )
                    val borderColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                        },
                        animationSpec = tween(durationMillis = 100),
                        label = "undo_floor_border_${policy.wireValue}"
                    )
                    val contentColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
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
                            .height(optionHeight)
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

    val chipHeight = metrics.utilityButtonSize
    // Fixed width prevents 2-char ("5m") vs 3-char ("10m", "15m", "Off") shifts in the strip
    val chipWidth = if (metrics.isTablet) 64.dp else 54.dp

    val bgColor by animateColorAsState(
        targetValue = when {
            undoTimerPressed -> tokens.keycapPressed
            showPicker -> MaterialTheme.colorScheme.secondaryContainer
            else -> tokens.keycapModifier
        },
        animationSpec = tween(durationMillis = 100),
        label = "undo_floor_toggle_bg"
    )

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
        modifier = Modifier
            .width(chipWidth)
            .height(chipHeight)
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
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(if (metrics.isTablet) 14.dp else 12.dp)
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = selectedPolicy.shortLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFeatureSettings = "tnum"
                ),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
    onUpdateHeightScale: (Float) -> Unit
) {
    val tokens = LocalKetomTokens.current
    val currentScale by (
        if (isTabletWidth) controller.tabletHeightScaleFlow else controller.phoneHeightScaleFlow
        ).collectAsStateWithLifecycle()
    val currentOnUpdate by rememberUpdatedState(onUpdateHeightScale)

    val barHeight = if (metrics.isTablet) 52.dp else 44.dp
    val optionHeight = if (metrics.isTablet) 40.dp else 34.dp
    val stepButtonSize = optionHeight
    val scalePct = (currentScale * 100f).roundToInt()
    val matchedPreset = KeyboardHeightPreset.matchingPreset(currentScale)

    AnimatedVisibility(
        visible = visible,
        modifier = Modifier
            .fillMaxWidth()
            .clipToBounds(),
        enter = fadeIn(animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing)) +
            expandVertically(
                animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
                expandFrom = Alignment.Top,
                clip = true
            ),
        exit = fadeOut(animationSpec = tween(durationMillis = 110, easing = FastOutSlowInEasing)) +
            shrinkVertically(
                animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
                shrinkTowards = Alignment.Top,
                clip = true
            )
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = tokens.keycapModifier.copy(alpha = 0.85f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)),
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight)
                .testTag("keyboard_height_scale_picker")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier.width(if (metrics.isTablet) 64.dp else 54.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = if (isTabletWidth) Icons.Default.TabletAndroid else Icons.Default.PhoneAndroid,
                        contentDescription = if (isTabletWidth) "Tablet keyboard height" else "Phone keyboard height",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(if (metrics.isTablet) 15.dp else 13.dp)
                    )
                    Text(
                        text = "$scalePct%",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFeatureSettings = "tnum"
                        ),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                var minusPressed by remember { mutableStateOf(false) }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (minusPressed) tokens.keycapPressed else tokens.keycapStandard,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                    modifier = Modifier
                        .size(stepButtonSize)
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
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(if (metrics.isTablet) 17.dp else 15.dp)
                        )
                    }
                }

                KeyboardHeightPreset.entries.forEach { preset ->
                    val isSelected = matchedPreset == preset
                    var optionPressed by remember { mutableStateOf(false) }

                    val bgColor by animateColorAsState(
                        targetValue = when {
                            optionPressed -> tokens.keycapPressed
                            isSelected -> MaterialTheme.colorScheme.primaryContainer
                            else -> tokens.keycapStandard
                        },
                        animationSpec = tween(durationMillis = 100),
                        label = "height_preset_bg_${preset.wireValue}"
                    )
                    val borderColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                        },
                        animationSpec = tween(durationMillis = 100),
                        label = "height_preset_border_${preset.wireValue}"
                    )
                    val contentColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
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
                            .height(optionHeight)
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
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (plusPressed) tokens.keycapPressed else tokens.keycapStandard,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                    modifier = Modifier
                        .size(stepButtonSize)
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
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(if (metrics.isTablet) 17.dp else 15.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyboardUtilityAndClipboardStrip(
    controller: KetomKeyboardController,
    incognitoMode: Boolean,
    showSnippetsDrawer: Boolean,
    isTabletWidth: Boolean,
    metrics: AdaptiveKeyboardMetrics,
    onOtpTap: () -> Unit,
    onDismissOtp: () -> Unit,
    onUndoTap: () -> Unit,
    onClipTap: (ClipboardEntity) -> Unit,
    onToggleEmoji: () -> Unit,
    onToggleSnippets: () -> Unit,
    onToggleIncognito: () -> Unit,
    onCycleLayoutMode: () -> Unit,
    onSelectUndoAutoClearPolicy: (UndoAutoClearPolicy) -> Unit = {},
    onToggleUndoEnabled: (Boolean) -> Unit = {},
    onUpdateHeightScale: (Float) -> Unit = {}
) {
    val tokens = LocalKetomTokens.current
    val touchSlopPx = LocalViewConfiguration.current.touchSlop
    val buttonSize = metrics.utilityButtonSize
    val chipHeight = metrics.utilityButtonSize
    val stripGap = if (metrics.isTablet) 8.dp else 4.dp

    val currentOnToggleSnippets by rememberUpdatedState(onToggleSnippets)
    val currentOnToggleIncognito by rememberUpdatedState(onToggleIncognito)
    val currentOnCycleLayoutMode by rememberUpdatedState(onCycleLayoutMode)
    val currentOnSelectUndoPolicy by rememberUpdatedState(onSelectUndoAutoClearPolicy)
    val currentOnToggleUndoEnabled by rememberUpdatedState(onToggleUndoEnabled)
    val currentOnUpdateHeightScale by rememberUpdatedState(onUpdateHeightScale)

    val undoEnabled by controller.undoEnabledFlow.collectAsStateWithLifecycle()

    var undoTogglePressed by remember { mutableStateOf(false) }
    var showUndoTimerPicker by remember { mutableStateOf(false) }
    var showHeightPicker by remember { mutableStateOf(false) }
    var snippetsPressed by remember { mutableStateOf(false) }
    var incognitoPressed by remember { mutableStateOf(false) }
    var heightTogglePressed by remember { mutableStateOf(false) }
    var layoutCyclePressed by remember { mutableStateOf(false) }

    LaunchedEffect(undoEnabled) {
        if (!undoEnabled) {
            showUndoTimerPicker = false
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // Inline Undo Floor duration + Undo On/Off bar (isolated state + fixed height = zero jitter)
        UndoFloorDurationBar(
            visible = undoEnabled && showUndoTimerPicker,
            undoEnabled = undoEnabled,
            controller = controller,
            metrics = metrics,
            onToggleUndoEnabled = { next ->
                currentOnToggleUndoEnabled(next)
            },
            onSelectPolicy = { policy ->
                currentOnSelectUndoPolicy(policy)
                showUndoTimerPicker = false
            }
        )

        // Inline Keyboard Height / Size Scale bar (isolated Phone/Tablet state + fixed height = zero jitter)
        KeyboardHeightScaleBar(
            visible = showHeightPicker,
            isTabletWidth = isTabletWidth,
            controller = controller,
            metrics = metrics,
            onUpdateHeightScale = { nextScale ->
                currentOnUpdateHeightScale(nextScale)
            }
        )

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

                if (undoEnabled) {
                    UndoControlsSlot(
                        controller = controller,
                        chipHeight = chipHeight,
                        showUndoTimerPicker = showUndoTimerPicker,
                        metrics = metrics,
                        onUndoTap = onUndoTap,
                        onTogglePicker = {
                            val next = !showUndoTimerPicker
                            showUndoTimerPicker = next
                            if (next) showHeightPicker = false
                        }
                    )
                }

                if (incognitoMode) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (incognitoPressed) {
                            tokens.incognitoAccent.copy(alpha = 0.35f)
                        } else {
                            tokens.incognitoAccent.copy(alpha = 0.2f)
                        },
                        border = BorderStroke(1.dp, tokens.incognitoAccent.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .height(chipHeight)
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
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = when {
                        snippetsPressed -> tokens.keycapPressed
                        showSnippetsDrawer -> MaterialTheme.colorScheme.primaryContainer
                        else -> tokens.keycapModifier
                    },
                    modifier = Modifier
                        .size(buttonSize)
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
                            tint = if (showSnippetsDrawer) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(if (metrics.isTablet) 20.dp else 18.dp)
                        )
                    }
                }

                // Incognito toggle icon
                if (!incognitoMode) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (incognitoPressed) tokens.keycapPressed else tokens.keycapModifier,
                        modifier = Modifier
                            .size(buttonSize)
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
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(if (metrics.isTablet) 19.dp else 17.dp)
                            )
                        }
                    }
                }

                // Direct fixed-size Undo On/Off toggle button in the utility strip (zero layout jitter)
                val undoToggleBg by animateColorAsState(
                    targetValue = when {
                        undoTogglePressed -> tokens.keycapPressed
                        undoEnabled -> MaterialTheme.colorScheme.secondaryContainer
                        else -> tokens.keycapModifier.copy(alpha = 0.6f)
                    },
                    animationSpec = tween(durationMillis = 100),
                    label = "utility_undo_toggle_bg"
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = undoToggleBg,
                    border = if (!undoEnabled) {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    } else null,
                    modifier = Modifier
                        .size(buttonSize)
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
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                            },
                            modifier = Modifier.size(if (metrics.isTablet) 19.dp else 17.dp)
                        )
                    }
                }

                // Keyboard Height / Size Scale bar toggle button (fixed size = zero layout jitter)
                val heightToggleBg by animateColorAsState(
                    targetValue = when {
                        heightTogglePressed -> tokens.keycapPressed
                        showHeightPicker -> MaterialTheme.colorScheme.secondaryContainer
                        else -> tokens.keycapModifier
                    },
                    animationSpec = tween(durationMillis = 100),
                    label = "utility_height_toggle_bg"
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = heightToggleBg,
                    modifier = Modifier
                        .size(buttonSize)
                        .testTag("keyboard_height_toggle")
                        .onTouchDownAction(
                            onPressedChange = { heightTogglePressed = it },
                            onDown = {
                                val next = !showHeightPicker
                                showHeightPicker = next
                                if (next) showUndoTimerPicker = false
                            }
                        )
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Height,
                            contentDescription = "Adjust keyboard height",
                            tint = if (showHeightPicker) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(if (metrics.isTablet) 19.dp else 17.dp)
                        )
                    }
                }

                // Layout mode cycle (Full / 1H Left / 1H Right / Floating)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (layoutCyclePressed) tokens.keycapPressed else tokens.keycapModifier,
                    modifier = Modifier
                        .size(buttonSize)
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
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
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

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (otpPressed) tokens.keycapPressed else MaterialTheme.colorScheme.primaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
        modifier = Modifier
            .height(chipHeight)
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
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(if (metrics.isTablet) 17.dp else 15.dp)
                )
                Text(
                    text = "Paste ${otp.code}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1
                )
            }
            Surface(
                shape = CircleShape,
                color = if (otpDismissPressed) {
                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.22f)
                } else {
                    Color.Transparent
                },
                modifier = Modifier
                    .padding(end = 4.dp)
                    .size(if (metrics.isTablet) 28.dp else 24.dp)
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
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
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
    chipHeight: Dp,
    showUndoTimerPicker: Boolean,
    metrics: AdaptiveKeyboardMetrics,
    onUndoTap: () -> Unit,
    onTogglePicker: () -> Unit
) {
    val undoBufferCount by controller.undoBufferCountFlow.collectAsStateWithLifecycle()
    if (undoBufferCount <= 0) return

    val tokens = LocalKetomTokens.current
    val currentOnUndo by rememberUpdatedState(onUndoTap)
    var undoPressed by remember { mutableStateOf(false) }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (undoPressed) tokens.keycapPressed else MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier
                .height(chipHeight)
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
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(if (metrics.isTablet) 18.dp else 16.dp)
                )
                // Fixed width prevents 1-digit (9) -> 2-digit (10) width jitter in adjacent chips
                Text(
                    text = "$undoBufferCount",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(if (metrics.isTablet) 22.dp else 18.dp)
                )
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
    val lastDeletedPreview by controller.lastDeletedPreviewFlow.collectAsStateWithLifecycle()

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
                            color = MaterialTheme.colorScheme.onSurface,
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

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = when {
            emojiPressed -> tokens.keycapPressed
            isEmojiActive -> MaterialTheme.colorScheme.primaryContainer
            else -> tokens.keycapModifier
        },
        modifier = Modifier
            .size(buttonSize)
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
                tint = if (isEmojiActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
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
                MaterialTheme.colorScheme.secondaryContainer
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
                    color = MaterialTheme.colorScheme.onSurface,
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
                    modifier = Modifier
                        .height(chipHeight)
                        .animateItem()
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
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (chipPressed) tokens.keycapPressed else tokens.keycapStandard,
                    border = BorderStroke(
                        1.dp,
                        if (chip.entity.isPinned) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                    ),
                    modifier = Modifier
                        .height(chipHeight)
                        .animateItem()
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
                            color = MaterialTheme.colorScheme.onSurface,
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
@Composable
private fun KeyboardKeyMatrix(
    controller: KetomKeyboardController,
    layer: KeyboardLayer,
    autoCapEnabled: Boolean,
    isIncognito: Boolean,
    metrics: AdaptiveKeyboardMetrics,
    lastShiftTapMillis: Long,
    onUpdateShiftTapMillis: (Long) -> Unit
) {
    val shiftMode by controller.shiftModeFlow.collectAsStateWithLifecycle()
    val isBackspaceHighlighted by controller.isBackspaceHighlightedFlow.collectAsStateWithLifecycle()
    val isSpacebarCursorActive by controller.isSpacebarCursorActiveFlow.collectAsStateWithLifecycle()
    val tokens = LocalKetomTokens.current
    val colorScheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val viewConfig = LocalViewConfiguration.current
    val textMeasurer = rememberTextMeasurer()
    val gestureScope = rememberCoroutineScope()

    val rowGapPx = with(density) { metrics.rowGap.toPx() }
    val colGapPx = with(density) { metrics.colGap.toPx() }
    val row2InsetPx = with(density) { metrics.row2Inset.toPx() }
    val cornerRadiusPx = with(density) { metrics.keyCornerRadius.toPx() }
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

    // Pointer-id -> keyId map & popup/trail states read strictly inside Canvas draw scopes (zero recomposition)
    val pressedKeyIds = remember { mutableStateMapOf<Long, String>() }
    val activeKeyPopup = remember { mutableStateOf<KeyGesturePopup?>(null) }
    val glideTrailNodes = remember { ArrayList<GlideTrailNode>(64) }
    val glideTrailVersion = remember { mutableLongStateOf(0L) }
    val glideTrailAlpha = remember { Animatable(0f) }
    var glideFadeJob by remember { mutableStateOf<Job?>(null) }
    val trailOuterStrokePx = remember(density) { with(density) { 10.dp.toPx() } }
    val trailInnerStrokePx = remember(density) { with(density) { 4.5.dp.toPx() } }
    val trailHeadRadiusPx = remember(density) { with(density) { 6.5.dp.toPx() } }

    val rowSpecs = remember(layer, shiftMode, metrics.isTablet) {
        buildKeyMatrixSpecs(layer = layer, shiftMode = shiftMode, isTablet = metrics.isTablet)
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

        val onSurfaceColor = colorScheme.onSurface
        val onSurfaceVariantColor = colorScheme.onSurfaceVariant
        val onPrimaryContainerColor = colorScheme.onPrimaryContainer
        val primaryContainerColor = colorScheme.primaryContainer
        val secondaryContainerColor = colorScheme.secondaryContainer
        val secondaryBorderColor = colorScheme.secondary
        val primaryBorderColor = colorScheme.primary

        val charTextStyle = remember(onSurfaceColor, metrics.charFontSize) {
            TextStyle(
                color = onSurfaceColor,
                fontSize = metrics.charFontSize,
                fontWeight = FontWeight.Medium
            )
        }
        val hintTextStyle = remember(onSurfaceVariantColor, metrics.hintFontSize) {
            TextStyle(
                color = onSurfaceVariantColor.copy(alpha = 0.65f),
                fontSize = metrics.hintFontSize,
                fontWeight = FontWeight.SemiBold
            )
        }
        val modifierTextStyle = remember(onSurfaceColor, metrics.modifierFontSize) {
            TextStyle(
                color = onSurfaceColor,
                fontSize = metrics.modifierFontSize,
                fontWeight = FontWeight.SemiBold
            )
        }
        val spacebarTextStyle = remember(onSurfaceVariantColor, metrics.spacebarFontSize) {
            TextStyle(
                color = onSurfaceVariantColor,
                fontSize = metrics.spacebarFontSize,
                fontWeight = FontWeight.Medium
            )
        }
        val popupPrimaryStyle = remember(onPrimaryContainerColor, metrics.charFontSize) {
            TextStyle(
                color = onPrimaryContainerColor,
                fontSize = (metrics.charFontSize.value + 3f).sp,
                fontWeight = FontWeight.Bold
            )
        }
        val popupBadgeStyle = remember(primaryBorderColor, metrics.hintFontSize) {
            TextStyle(
                color = primaryBorderColor,
                fontSize = metrics.hintFontSize,
                fontWeight = FontWeight.Bold
            )
        }

        val measuredLabels = remember(
            laidOutKeys,
            charTextStyle,
            modifierTextStyle,
            spacebarTextStyle,
            isSpacebarCursorActive
        ) {
            val map = HashMap<String, TextLayoutResult>(laidOutKeys.size)
            laidOutKeys.forEach { item ->
                when (item.spec.kind) {
                    MatrixKeyKind.CHAR -> {
                        map[item.spec.id] = textMeasurer.measure(item.spec.label, charTextStyle)
                    }
                    MatrixKeyKind.SYMBOL_SUB_LAYER, MatrixKeyKind.SYMBOLS_TOGGLE -> {
                        map[item.spec.id] = textMeasurer.measure(item.spec.label, modifierTextStyle)
                    }
                    MatrixKeyKind.SPACEBAR -> {
                        val label = if (isSpacebarCursorActive) "◄  cursor  ►" else "KetomSync"
                        map[item.spec.id] = textMeasurer.measure(label, spacebarTextStyle)
                    }
                    else -> Unit
                }
            }
            map
        }

        val measuredHintLabels = remember(laidOutKeys, hintTextStyle) {
            val map = HashMap<String, TextLayoutResult>(10)
            laidOutKeys.forEach { item ->
                val hint = item.spec.secondaryHint ?: return@forEach
                map[item.spec.id] = textMeasurer.measure(hint, hintTextStyle)
            }
            map
        }

        val latestLaidOutKeys by rememberUpdatedState(laidOutKeys)
        val latestGlideGeometry by rememberUpdatedState(glideGeometry)
        val latestAutoCap by rememberUpdatedState(autoCapEnabled)
        val latestIncognito by rememberUpdatedState(isIncognito)
        val latestLastShiftTapMillis by rememberUpdatedState(lastShiftTapMillis)
        val latestOnUpdateShiftTapMillis by rememberUpdatedState(onUpdateShiftTapMillis)
        val latestCharStepPx by rememberUpdatedState(charSwipeStepPx)
        val latestNumberFlickPx by rememberUpdatedState(numberFlickThresholdPx)
        val latestPullDownThresholdPx by rememberUpdatedState(pullDownThresholdPx)

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(totalHeightDp)
                .semantics { contentDescription = "KetomSync adaptive low-latency keyboard key matrix" }
                .testTag("ketom_keyboard_matrix")
                .pointerInput(spaceStepPx, touchSlopPx) {
                    awaitEachGesture {
                        val firstDown = awaitFirstDown(requireUnconsumed = false)
                        val activePointers = HashMap<Long, PointerGestureSession>(4)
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
                            pressedKeyIds[pid] = hit.spec.id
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
                                    val nextTs = controller.onShiftTap(latestLastShiftTapMillis, now)
                                    latestOnUpdateShiftTapMillis(nextTs)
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
                                        pressedKeyIds.remove(pid)
                                        if (activePointers.isEmpty()) {
                                            activeKeyPopup.value = null
                                        }
                                        if (session.isGliding) {
                                            val lastNode = session.glidePoints.lastOrNull()
                                            if (lastNode == null ||
                                                hypot(change.position.x - lastNode.x, change.position.y - lastNode.y) >= 2f
                                            ) {
                                                session.glidePoints.add(
                                                    GlidePoint(change.position.x, change.position.y, change.uptimeMillis)
                                                )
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
                                            if (lastNode == null ||
                                                hypot(change.position.x - lastNode.x, change.position.y - lastNode.y) >= 4f
                                            ) {
                                                session.glidePoints.add(
                                                    GlidePoint(change.position.x, change.position.y, change.uptimeMillis)
                                                )
                                                glideTrailNodes.add(
                                                    GlideTrailNode(change.position.x, change.position.y, change.uptimeMillis)
                                                )
                                                glideTrailVersion.longValue++
                                            }
                                            val hoveredKey = findNearestKey(latestLaidOutKeys, change.position.x, change.position.y)
                                            if (hoveredKey != null) {
                                                pressedKeyIds[pid] = hoveredKey.spec.id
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
                                            val totalDist = hypot(session.totalDragX, session.totalDragY)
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
                                                totalDist >= glideMinDist && (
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
                                                gestureScope.launch { glideTrailAlpha.snapTo(1f) }
                                                glideTrailNodes.add(
                                                    GlideTrailNode(change.position.x, change.position.y, change.uptimeMillis)
                                                )
                                                glideTrailVersion.longValue++
                                                hoveredKey?.let { pressedKeyIds[pid] = it.spec.id }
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
                            activePointers.forEach { (pid, session) ->
                                session.isReleased = true
                                session.longPressJob?.cancel()
                                session.pullDownJob?.cancel()
                                pressedKeyIds.remove(pid)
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
            val corner = CornerRadius(cornerRadiusPx, cornerRadiusPx)
            val shadowColor = Color.Black.copy(alpha = 0.14f)

            for (i in laidOutKeys.indices) {
                val item = laidOutKeys[i]
                val spec = item.spec
                val isPressed = pressedKeyIds.containsValue(spec.id)
                val keyW = item.right - item.left
                val keyH = item.bottom - item.top

                val bgColor = when (spec.kind) {
                    MatrixKeyKind.BACKSPACE -> when {
                        isBackspaceHighlighted -> tokens.deleteHighlight.copy(alpha = 0.35f)
                        isPressed -> tokens.keycapPressed
                        else -> tokens.keycapModifier
                    }
                    MatrixKeyKind.SPACEBAR -> when {
                        isSpacebarCursorActive -> secondaryContainerColor
                        isPressed -> tokens.keycapPressed
                        else -> tokens.keycapStandard
                    }
                    MatrixKeyKind.ENTER -> if (isPressed) tokens.keycapPressed else primaryContainerColor
                    MatrixKeyKind.SHIFT -> when {
                        isPressed -> tokens.keycapPressed
                        shiftMode != ShiftMode.LOWERCASE -> primaryContainerColor
                        else -> tokens.keycapModifier
                    }
                    MatrixKeyKind.SYMBOL_SUB_LAYER -> when {
                        isPressed -> tokens.keycapPressed
                        layer == KeyboardLayer.SYMBOLS_2 -> primaryContainerColor
                        else -> tokens.keycapModifier
                    }
                    MatrixKeyKind.SYMBOLS_TOGGLE -> when {
                        isPressed -> tokens.keycapPressed
                        layer != KeyboardLayer.ALPHA -> primaryContainerColor
                        else -> tokens.keycapModifier
                    }
                    MatrixKeyKind.EMOJI_TOGGLE -> if (isPressed) tokens.keycapPressed else tokens.keycapModifier
                    MatrixKeyKind.CHAR -> if (isPressed) tokens.keycapPressed else tokens.keycapStandard
                }

                // Subtle 1dp bottom shadow bevel
                drawRoundRect(
                    color = shadowColor,
                    topLeft = Offset(item.left, item.top + shadowOffsetPx),
                    size = Size(keyW, keyH),
                    cornerRadius = corner
                )

                // Keycap surface
                drawRoundRect(
                    color = bgColor,
                    topLeft = Offset(item.left, item.top),
                    size = Size(keyW, keyH),
                    cornerRadius = corner
                )

                // Highlight borders (Backspace word delete / Spacebar cursor drag)
                if (spec.kind == MatrixKeyKind.BACKSPACE && isBackspaceHighlighted) {
                    drawRoundRect(
                        color = tokens.deleteHighlight,
                        topLeft = Offset(item.left, item.top),
                        size = Size(keyW, keyH),
                        cornerRadius = corner,
                        style = Stroke(width = borderStrokePx)
                    )
                } else if (spec.kind == MatrixKeyKind.SPACEBAR && isSpacebarCursorActive) {
                    drawRoundRect(
                        color = secondaryBorderColor,
                        topLeft = Offset(item.left, item.top),
                        size = Size(keyW, keyH),
                        cornerRadius = corner,
                        style = Stroke(width = borderStrokePx)
                    )
                }

                val centerX = (item.left + item.right) * 0.5f
                val centerY = (item.top + item.bottom) * 0.5f

                when (spec.kind) {
                    MatrixKeyKind.SHIFT -> {
                        val tint = if (shiftMode != ShiftMode.LOWERCASE) onPrimaryContainerColor else onSurfaceColor
                        drawShiftGlyph(
                            cx = centerX,
                            cy = centerY,
                            isCapsLock = shiftMode == ShiftMode.CAPS_LOCK,
                            color = tint,
                            strokeWidth = iconStrokePx,
                            scale = metrics.glyphScale
                        )
                    }
                    MatrixKeyKind.BACKSPACE -> {
                        val tint = if (isBackspaceHighlighted) tokens.deleteHighlight else onSurfaceColor
                        drawBackspaceGlyph(
                            cx = centerX,
                            cy = centerY,
                            color = tint,
                            strokeWidth = iconStrokePx,
                            scale = metrics.glyphScale
                        )
                    }
                    MatrixKeyKind.ENTER -> {
                        drawEnterGlyph(
                            cx = centerX,
                            cy = centerY,
                            color = onPrimaryContainerColor,
                            strokeWidth = iconStrokePx,
                            scale = metrics.glyphScale
                        )
                    }
                    MatrixKeyKind.EMOJI_TOGGLE -> {
                        drawEmojiGlyph(
                            cx = centerX,
                            cy = centerY,
                            color = onSurfaceColor,
                            strokeWidth = iconStrokePx,
                            scale = metrics.glyphScale
                        )
                    }
                    else -> {
                        val layoutResult = measuredLabels[spec.id]
                        if (layoutResult != null) {
                            drawText(
                                textLayoutResult = layoutResult,
                                topLeft = Offset(
                                    x = centerX - layoutResult.size.width * 0.5f,
                                    y = centerY - layoutResult.size.height * 0.5f
                                )
                            )
                        }
                        val hintResult = measuredHintLabels[spec.id]
                        if (hintResult != null) {
                            drawText(
                                textLayoutResult = hintResult,
                                topLeft = Offset(
                                    x = item.right - hintResult.size.width - hintPaddingX,
                                    y = item.top + hintPaddingY
                                )
                            )
                        }
                    }
                }
            }

            // Floating number / fast-burst popup indicator above the active key
            val popup = activeKeyPopup.value
            if (popup != null) {
                val primaryLayout = textMeasurer.measure(popup.primaryText, popupPrimaryStyle)
                val badgeLayout = textMeasurer.measure(popup.badgeText, popupBadgeStyle)
                val contentW = maxOf(primaryLayout.size.width, badgeLayout.size.width).toFloat()
                val popupW = maxOf(contentW + popupPadHPx * 2f, (popup.right - popup.left) * 1.15f)
                val popupH = primaryLayout.size.height + badgeLayout.size.height + popupPadVPx * 2f
                val targetLeft = ((popup.left + popup.right) * 0.5f - popupW * 0.5f)
                    .coerceIn(4f, (size.width - popupW - 4f).coerceAtLeast(4f))
                val targetTop = popup.top - popupH - popupGapPx
                val popupCorner = CornerRadius(popupCornerPx, popupCornerPx)

                drawRoundRect(
                    color = shadowColor,
                    topLeft = Offset(targetLeft, targetTop + shadowOffsetPx * 2f),
                    size = Size(popupW, popupH),
                    cornerRadius = popupCorner
                )
                drawRoundRect(
                    color = primaryContainerColor,
                    topLeft = Offset(targetLeft, targetTop),
                    size = Size(popupW, popupH),
                    cornerRadius = popupCorner
                )
                drawRoundRect(
                    color = primaryBorderColor,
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
        }

        // Zero-recomposition glide trail overlay (reads glideTrailVersion + glideTrailAlpha only in DrawScope)
        Canvas(modifier = Modifier.matchParentSize()) {
            val version = glideTrailVersion.longValue
            val alpha = glideTrailAlpha.value
            if (version >= 0L && alpha > 0.01f && glideTrailNodes.size >= 2) {
                val path = Path().apply {
                    val first = glideTrailNodes[0]
                    moveTo(first.x, first.y)
                    for (i in 1 until glideTrailNodes.size) {
                        val prev = glideTrailNodes[i - 1]
                        val curr = glideTrailNodes[i]
                        val midX = (prev.x + curr.x) * 0.5f
                        val midY = (prev.y + curr.y) * 0.5f
                        quadraticTo(prev.x, prev.y, midX, midY)
                    }
                    val last = glideTrailNodes[glideTrailNodes.size - 1]
                    lineTo(last.x, last.y)
                }
                drawPath(
                    path = path,
                    color = tokens.syncAccent.copy(alpha = 0.24f * alpha),
                    style = Stroke(
                        width = trailOuterStrokePx,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
                drawPath(
                    path = path,
                    color = tokens.syncAccent.copy(alpha = 0.88f * alpha),
                    style = Stroke(
                        width = trailInnerStrokePx,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
                val tip = glideTrailNodes[glideTrailNodes.size - 1]
                drawCircle(
                    color = primaryBorderColor.copy(alpha = 0.92f * alpha),
                    radius = trailHeadRadiusPx,
                    center = Offset(tip.x, tip.y)
                )
            }
        }
    }
}

private const val LONG_PRESS_NUMBER_DELAY_MS = 280L
private const val PULL_DOWN_HOLD_MIN_MS = 105L

private val TOP_ROW_DIGIT_HINTS = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")

private fun buildKeyMatrixSpecs(
    layer: KeyboardLayer,
    shiftMode: ShiftMode,
    isTablet: Boolean
): List<List<MatrixKeySpec>> {
    fun formatLabel(ch: String): String {
        if (layer != KeyboardLayer.ALPHA || ch.length != 1 || !ch[0].isLetter()) return ch
        return if (shiftMode == ShiftMode.LOWERCASE) ch.lowercase() else ch.uppercase()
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
        MatrixKeySpec("r1_$ch", ch, formatLabel(ch), MatrixKeyKind.CHAR, 1f, secondaryHint = digitHint)
    }
    val row2 = row2Chars.map { ch ->
        MatrixKeySpec("r2_$ch", ch, formatLabel(ch), MatrixKeyKind.CHAR, 1f)
    }

    val row3Left = if (layer == KeyboardLayer.ALPHA || layer == KeyboardLayer.EMOJI) {
        MatrixKeySpec("key_shift", "", "", MatrixKeyKind.SHIFT, sideModWeight)
    } else {
        val label = if (layer == KeyboardLayer.SYMBOLS_1) "=\\<" else "?123"
        MatrixKeySpec("key_sub_layer", "", label, MatrixKeyKind.SYMBOL_SUB_LAYER, sideModWeight)
    }
    val row3Center = row3Chars.map { ch ->
        MatrixKeySpec("r3_$ch", ch, formatLabel(ch), MatrixKeyKind.CHAR, 1f)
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
    scale: Float
) {
    val u = 1.dp.toPx() * scale
    val yOffset = if (isCapsLock) -1.5f * u else 0f
    val path = Path().apply {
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
    scale: Float
) {
    val u = 1.dp.toPx() * scale
    val outline = Path().apply {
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
    scale: Float
) {
    val u = 1.dp.toPx() * scale
    val stem = Path().apply {
        moveTo(cx + 7f * u, cy - 5f * u)
        lineTo(cx + 7f * u, cy + 2f * u)
        lineTo(cx - 7f * u, cy + 2f * u)
    }
    drawPath(
        path = stem,
        color = color,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    val arrowHead = Path().apply {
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
    val touchSlopPx = LocalViewConfiguration.current.touchSlop
    var query by remember { mutableStateOf("") }
    var closePressed by remember { mutableStateOf(false) }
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
                color = if (closePressed) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
                modifier = Modifier
                    .size(36.dp)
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
                val currentSelect by rememberUpdatedState(onSelectSnippet)

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (itemPressed) {
                        MaterialTheme.colorScheme.surfaceVariant
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("drawer_snippet_${snippet.id}")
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
