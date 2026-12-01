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

/**
 * Per-surface press progress holder for strips, chips, emoji cells, and utility buttons.
 * [progress] is read exclusively in draw/graphicsLayer phases so press/release never
 * recomposes the parent or triggers measure/layout passes.
 */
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
    val scope = rememberCoroutineScope()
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
