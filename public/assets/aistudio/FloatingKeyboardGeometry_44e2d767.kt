// =====================================================================================
// FloatingKeyboardGeometry.kt — NEW/REPLACEMENT (Phase 4). package: com.example.keyboard
// Pure Kotlin (no Android/Compose deps) so it is unit-testable and allocation-light per drag frame.
//
// IMPORTANT: KetomKeyboardDeck.kt already calls FloatingKeyboardGeometry / FloatingResizeCorner, but that
// source was not in the Project. This file defines EXACTLY the API the Deck uses. If you already have a
// file that declares either type, DELETE it (or merge any extra public members you rely on) so there is a
// single declaration.
//
// COORDINATE CONVENTION (matches the Deck's `.offset {}` inside a BottomCenter viewport)
//   * Offsets are relative to the "home" position: wrapper centred horizontally, resting on the viewport bottom.
//   * offsetX > 0 moves right.  offsetY <= 0 moves UP (0 = resting on the bottom; positive is never allowed).
//   * "wrapper" = card + corner gutter on every side (extraChrome*Px = 2 * gutter).
//   * Stored settings from an older build that used another sign convention simply clamp to the nearest valid
//     position; they cannot crash or push the keyboard off-screen.
// =====================================================================================
package com.example.keyboard

import kotlin.math.max
import kotlin.math.min

internal enum class FloatingResizeCorner { TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }

internal data class FloatingDimensions(val widthDp: Float, val heightDp: Float)

internal data class FloatingOffset(val offsetX: Float, val offsetY: Float)

internal data class FloatingResizeResult(
    val widthDp: Float,
    val heightDp: Float,
    val offsetX: Float,
    val offsetY: Float
)

internal object FloatingKeyboardGeometry {
    const val MIN_PHONE_WIDTH_DP = 280f
    const val MIN_PHONE_HEIGHT_DP = 260f
    const val MIN_TABLET_WIDTH_DP = 420f
    const val MIN_TABLET_HEIGHT_DP = 290f

    /** Cap used when the viewport height is unbounded (never grow past a sane keyboard height). */
    const val MAX_HEIGHT_DP = 640f

    /** Key height floor. Minimum heights above are chosen so this floor is never hit (no size/height drift). */
    const val MIN_KEY_HEIGHT_DP = 28f

    /** Column padding in KetomDeckSurface when floating: 6dp top + 4dp bottom. */
    private const val DECK_VERTICAL_PADDING_DP = 10f

    private fun minWidth(isTablet: Boolean) = if (isTablet) MIN_TABLET_WIDTH_DP else MIN_PHONE_WIDTH_DP
    private fun minHeight(isTablet: Boolean) = if (isTablet) MIN_TABLET_HEIGHT_DP else MIN_PHONE_HEIGHT_DP

    private fun Float.finiteOr(fallback: Float) = if (isNaN()) fallback else this

    fun clampDimensions(
        widthDp: Float,
        heightDp: Float,
        availableWidthDp: Float,
        availableHeightDp: Float,
        isTabletScreenWidth: Boolean
    ): FloatingDimensions {
        val maxW = availableWidthDp.finiteOr(MIN_PHONE_WIDTH_DP)
        val maxH = min(availableHeightDp.finiteOr(MAX_HEIGHT_DP), MAX_HEIGHT_DP)
        val minW = min(minWidth(isTabletScreenWidth), maxW)
        val minH = min(minHeight(isTabletScreenWidth), maxH)
        return FloatingDimensions(
            widthDp = widthDp.finiteOr(minW).coerceIn(minW, maxW),
            heightDp = heightDp.finiteOr(minH).coerceIn(minH, maxH)
        )
    }

    fun clampOffset(
        offsetX: Float,
        offsetY: Float,
        viewportWidthPx: Float,
        viewportHeightPx: Float,
        wrapperWidthPx: Float,
        wrapperHeightPx: Float
    ): FloatingOffset {
        val maxX = ((viewportWidthPx - wrapperWidthPx) / 2f).finiteOr(0f).coerceAtLeast(0f)
        val minY = if (viewportHeightPx.isFinite()) {
            -(viewportHeightPx - wrapperHeightPx).coerceAtLeast(0f)
        } else {
            0f
        }
        return FloatingOffset(
            offsetX = offsetX.finiteOr(0f).coerceIn(-maxX, maxX),
            offsetY = offsetY.finiteOr(0f).coerceIn(minY, 0f)
        )
    }

    /** Exact inverse of the Deck's vertical layout, so card height == floatingHeightDp (no drift on resize). */
    fun computeFloatingKeyHeightDp(
        floatingHeightDp: Float,
        utilityStripHeightDp: Float,
        predictionStripHeightDp: Float,
        stripGapDp: Float,
        rowGapDp: Float,
        bottomDragHandleHeightDp: Float
    ): Float {
        val chrome = DECK_VERTICAL_PADDING_DP +
            utilityStripHeightDp + predictionStripHeightDp +
            stripGapDp * 2f + rowGapDp * 3f + bottomDragHandleHeightDp
        return ((floatingHeightDp - chrome) / 4f).coerceAtLeast(MIN_KEY_HEIGHT_DP)
    }

    /**
     * Gboard-style resize: the corner opposite the dragged one stays fixed.
     * Pass the gesture-START geometry plus the TOTAL finger delta since the gesture began (not per-frame
     * deltas); the result is then drift-free: when the finger returns, the edge returns with it.
     */
    fun resizeFromCorner(
        corner: FloatingResizeCorner,
        deltaXPx: Float,
        deltaYPx: Float,
        density: Float,
        currentWidthDp: Float,
        currentHeightDp: Float,
        currentOffsetX: Float,
        currentOffsetY: Float,
        extraChromeWidthPx: Float,
        extraChromeHeightPx: Float,
        viewportWidthPx: Float,
        viewportHeightPx: Float,
        isTabletScreenWidth: Boolean
    ): FloatingResizeResult {
        val w0 = currentWidthDp * density + extraChromeWidthPx
        val h0 = currentHeightDp * density + extraChromeHeightPx
        val left0 = currentOffsetX - w0 / 2f
        val right0 = currentOffsetX + w0 / 2f
        val bottom0 = currentOffsetY
        val top0 = bottom0 - h0

        val movesLeft = corner == FloatingResizeCorner.TOP_LEFT || corner == FloatingResizeCorner.BOTTOM_LEFT
        val movesTop = corner == FloatingResizeCorner.TOP_LEFT || corner == FloatingResizeCorner.TOP_RIGHT

        val minWpx = minWidth(isTabletScreenWidth) * density + extraChromeWidthPx
        val minHpx = minHeight(isTabletScreenWidth) * density + extraChromeHeightPx
        val absMaxHpx = MAX_HEIGHT_DP * density + extraChromeHeightPx

        val halfViewport = viewportWidthPx / 2f
        val roomW = if (movesLeft) right0 + halfViewport else halfViewport - left0
        val roomH = if (movesTop) {
            if (viewportHeightPx.isFinite()) bottom0 + viewportHeightPx else absMaxHpx
        } else {
            -top0 // bottom edge may not sink below the home line
        }
        val maxWpx = max(minWpx, roomW)
        val maxHpx = max(minHpx, min(roomH, absMaxHpx))

        val reqW = if (movesLeft) w0 - deltaXPx else w0 + deltaXPx
        val reqH = if (movesTop) h0 - deltaYPx else h0 + deltaYPx
        val w = reqW.finiteOr(w0).coerceIn(minWpx, maxWpx)
        val h = reqH.finiteOr(h0).coerceIn(minHpx, maxHpx)

        val centerX = if (movesLeft) right0 - w / 2f else left0 + w / 2f
        val bottom = if (movesTop) bottom0 else top0 + h
        val safe = clampOffset(centerX, bottom, viewportWidthPx, viewportHeightPx, w, h)

        return FloatingResizeResult(
            widthDp = (w - extraChromeWidthPx) / density,
            heightDp = (h - extraChromeHeightPx) / density,
            offsetX = safe.offsetX,
            offsetY = safe.offsetY
        )
    }
}
