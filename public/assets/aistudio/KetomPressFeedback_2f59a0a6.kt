// =====================================================================================
// KetomPressFeedback.kt  —  NEW FILE (Phase 2)
// package: com.example.keyboard   (same package as KetomKeyboardDeck.kt; change if yours differs)
//
// INTEGRATION MANIFEST
//   New file      : KetomPressFeedback.kt (this file)
//   Updated file  : KetomKeyboardDeck.kt  (see KetomKeyboardDeck_phase2_replacements.kt.txt)
//   Untouched     : KetomKeyboardController.kt (Phase 1 drop-in), PredictionEngine.kt, GlideTypingEngine.kt,
//                   InputConnectionBridge.kt, KetomSyncImeService.kt, Theme.kt, Color.kt
//
// CONTRACTS
//   * KetomPressAnim.setPressed(Boolean) is the ONLY entry point. Wire it into the existing pointer modifiers:
//         onPressedChange = anim::setPressed
//     Gesture logic (awaitFirstDown, slop, long-press, consume rules) is unchanged.
//   * Press progress (0f..1f) is read ONLY inside graphicsLayer {} and drawBehind {} lambdas.
//     => press/release never recomposes the parent and never triggers measure/layout.
//   * Press-in starts with CoroutineStart.UNDISPATCHED so the first visible frame is the ACTION_DOWN frame.
//   * Timings/easing match the key matrix (28 ms in, 125 ms out). Matrix keys keep using
//     KeyPressAnimationCoordinator in the Deck; this file is for strips, chips, emoji, buttons.
//   * Threading: everything here is UI-thread only and allocation-free per frame. No IO/compute.
//   * Behaviour note: pressed *text/icon tint* no longer lerps (those are composition-time colors);
//     only fill + scale + sink animate. Reading text color in draw would need custom text drawing.
// =====================================================================================
package com.example.keyboard

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val FEEDBACK_IN_MS = 28
private const val FEEDBACK_OUT_MS = 125
private const val FEEDBACK_MIN_START = 0.65f

/** Per-surface press progress holder. Not Compose state itself: [progress] is read only in draw/layer phases. */
@Stable
internal class KetomPressAnim(private val scope: CoroutineScope) {
    val progress = Animatable(0f)

    /** Plain field (not snapshot state); refreshed every composition by [rememberKetomPressAnim]. */
    var animationsEnabled: Boolean = true

    private var job: Job? = null

    fun setPressed(pressed: Boolean) {
        job?.cancel()
        val animate = animationsEnabled
        job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            if (pressed) {
                if (!animate) {
                    progress.snapTo(1f)
                } else {
                    if (progress.value < FEEDBACK_MIN_START) progress.snapTo(FEEDBACK_MIN_START)
                    progress.animateTo(1f, tween(FEEDBACK_IN_MS, easing = LinearOutSlowInEasing))
                }
            } else {
                if (!animate) {
                    progress.snapTo(0f)
                } else {
                    progress.animateTo(0f, tween(FEEDBACK_OUT_MS, easing = FastOutSlowInEasing))
                }
            }
        }
    }
}

@Composable
internal fun rememberKetomPressAnim(animationsEnabled: Boolean): KetomPressAnim {
    val scope = rememberCoroutineScope() // cancelled automatically when the surface leaves composition
    val anim = remember(scope) { KetomPressAnim(scope) }
    anim.animationsEnabled = animationsEnabled
    return anim
}

/** Scale + sink on the render thread layer. No layout/measure pass, neighbours never move. */
internal fun Modifier.ketomPressLayer(
    anim: KetomPressAnim,
    pressedScale: Float = 0.94f,
    pressSinkPx: Float = 0f
): Modifier = graphicsLayer {
    val p = anim.progress.value
    if (anim.animationsEnabled && p > 0.0001f) {
        val s = 1f - (1f - pressedScale) * p
        scaleX = s
        scaleY = s
        translationY = pressSinkPx * p
    } else {
        scaleX = 1f
        scaleY = 1f
        translationY = 0f
    }
}

/** Fill lerp (rest -> pressed) evaluated in the draw phase only. */
internal fun Modifier.ketomPressFill(
    anim: KetomPressAnim,
    rest: () -> Color,
    pressed: Color,
    shape: Shape
): Modifier = clip(shape).drawBehind {
    drawRect(lerp(rest(), pressed, anim.progress.value.coerceIn(0f, 1f)))
}

/**
 * Drop-in replacement for the `Surface(color = lerp(rest, pressed, progress.value), ...ketomPressGraphicsLayer)`
 * pattern. [restColor] may be a lambda reading a State (e.g. animateColorAsState) so it is read in draw too.
 */
@Composable
internal fun KetomPressSurface(
    anim: KetomPressAnim,
    restColor: () -> Color,
    pressedColor: Color,
    shape: Shape,
    modifier: Modifier = Modifier,
    pressedScale: Float = 0.94f,
    pressSinkPx: Float = 0f,
    border: BorderStroke? = null,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier
            .ketomPressLayer(anim, pressedScale, pressSinkPx)
            .ketomPressFill(anim, restColor, pressedColor, shape),
        shape = shape,
        color = Color.Transparent,
        border = border,
        content = content
    )
}

@Composable
internal fun KetomPressSurface(
    anim: KetomPressAnim,
    restColor: Color,
    pressedColor: Color,
    shape: Shape,
    modifier: Modifier = Modifier,
    pressedScale: Float = 0.94f,
    pressSinkPx: Float = 0f,
    border: BorderStroke? = null,
    content: @Composable () -> Unit
) {
    val provider = remember(restColor) { { restColor } }
    KetomPressSurface(
        anim = anim,
        restColor = provider,
        pressedColor = pressedColor,
        shape = shape,
        modifier = modifier,
        pressedScale = pressedScale,
        pressSinkPx = pressSinkPx,
        border = border,
        content = content
    )
}
