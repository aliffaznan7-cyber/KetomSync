package com.example.keyboard

import androidx.compose.runtime.Immutable

/**
 * Corner identifier for floating keyboard resize handles.
 */
enum class FloatingResizeCorner {
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT
}

@Immutable
data class FloatingDimensionsDp(
    val widthDp: Float,
    val heightDp: Float
)

@Immutable
data class FloatingOffsetPx(
    val offsetX: Float,
    val offsetY: Float
)

@Immutable
data class FloatingResizeResult(
    val widthDp: Float,
    val heightDp: Float,
    val offsetX: Float,
    val offsetY: Float
)

/**
 * Pure, deterministic geometry math for free-form floating keyboard positioning and
 * four-corner resizing across phone and tablet viewports.
 */
object FloatingKeyboardGeometry {
    const val MIN_PHONE_WIDTH_DP = 280f
    const val MIN_TABLET_WIDTH_DP = 360f
    const val MAX_WIDTH_DP = 720f

    const val MIN_PHONE_HEIGHT_DP = 210f
    const val MIN_TABLET_HEIGHT_DP = 230f
    const val MAX_HEIGHT_DP = 460f

    fun minWidthDp(isTabletScreenWidth: Boolean): Float =
        if (isTabletScreenWidth) MIN_TABLET_WIDTH_DP else MIN_PHONE_WIDTH_DP

    fun maxWidthDp(availableWidthDp: Float, isTabletScreenWidth: Boolean): Float {
        val minW = minWidthDp(isTabletScreenWidth)
        return (availableWidthDp - 16f).coerceIn(minW, MAX_WIDTH_DP)
    }

    fun minHeightDp(isTabletScreenWidth: Boolean): Float =
        if (isTabletScreenWidth) MIN_TABLET_HEIGHT_DP else MIN_PHONE_HEIGHT_DP

    fun maxHeightDp(availableHeightDp: Float, isTabletScreenWidth: Boolean): Float {
        val minH = minHeightDp(isTabletScreenWidth)
        return if (availableHeightDp.isFinite() && availableHeightDp > 0f) {
            (availableHeightDp - 12f).coerceIn(minH, MAX_HEIGHT_DP)
        } else {
            MAX_HEIGHT_DP
        }
    }

    fun clampDimensions(
        widthDp: Float,
        heightDp: Float,
        availableWidthDp: Float,
        availableHeightDp: Float,
        isTabletScreenWidth: Boolean
    ): FloatingDimensionsDp {
        val minW = minWidthDp(isTabletScreenWidth)
        val maxW = maxWidthDp(availableWidthDp, isTabletScreenWidth)
        val minH = minHeightDp(isTabletScreenWidth)
        val maxH = maxHeightDp(availableHeightDp, isTabletScreenWidth)
        return FloatingDimensionsDp(
            widthDp = widthDp.coerceIn(minW, maxW),
            heightDp = heightDp.coerceIn(minH, maxH)
        )
    }

    /**
     * Clamps [offsetX] and [offsetY] (px relative to Alignment.BottomCenter inside the safe
     * inset viewport) so the floating keyboard moves freely left/right and up/down without
     * clipping off-screen or slipping under system bars.
     */
    fun clampOffset(
        offsetX: Float,
        offsetY: Float,
        viewportWidthPx: Float,
        viewportHeightPx: Float,
        wrapperWidthPx: Float,
        wrapperHeightPx: Float,
        edgeMarginPx: Float = 0f
    ): FloatingOffsetPx {
        val halfSlackX = ((viewportWidthPx - wrapperWidthPx) * 0.5f - edgeMarginPx).coerceAtLeast(0f)
        val clampedX = offsetX.coerceIn(-halfSlackX, halfSlackX)

        val clampedY = if (viewportHeightPx.isFinite() && viewportHeightPx > 0f && wrapperHeightPx > 0f) {
            val minY = -(viewportHeightPx - wrapperHeightPx - edgeMarginPx).coerceAtLeast(0f)
            offsetY.coerceIn(minY, 0f)
        } else {
            offsetY.coerceIn(-1600f, 0f)
        }
        return FloatingOffsetPx(offsetX = clampedX, offsetY = clampedY)
    }

    /**
     * Computes exact floating keyboard height overhead (px in dp) for [KetomDeckSurface]
     * so 4 key rows + utility/prediction strips + bottom drag handle match [floatingHeightDp].
     */
    fun computeFloatingKeyHeightDp(
        floatingHeightDp: Float,
        utilityStripHeightDp: Float,
        predictionStripHeightDp: Float,
        stripGapDp: Float,
        rowGapDp: Float,
        bottomDragHandleHeightDp: Float
    ): Float {
        val fixedOverhead = 6f + // top surface padding
            utilityStripHeightDp +
            stripGapDp * 2f +
            predictionStripHeightDp +
            rowGapDp * 3f +
            bottomDragHandleHeightDp +
            4f // bottom surface padding
        return ((floatingHeightDp - fixedOverhead) / 4f).coerceIn(34f, 76f)
    }

    /**
     * Resizes from any of the 4 outer corners while keeping the opposite corner visually anchored
     * on screen, clamped safely within size and viewport bounds.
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
        isTabletScreenWidth: Boolean,
        edgeMarginPx: Float = 0f
    ): FloatingResizeResult {
        val safeDensity = density.coerceAtLeast(0.5f)
        val availWidthDp = ((viewportWidthPx - extraChromeWidthPx).coerceAtLeast(0f)) / safeDensity
        val availHeightDp = if (viewportHeightPx.isFinite() && viewportHeightPx > 0f) {
            ((viewportHeightPx - extraChromeHeightPx).coerceAtLeast(0f)) / safeDensity
        } else {
            MAX_HEIGHT_DP + 16f
        }

        val dxDp = deltaXPx / safeDensity
        val dyDp = deltaYPx / safeDensity

        val rawWidthDp = when (corner) {
            FloatingResizeCorner.TOP_RIGHT,
            FloatingResizeCorner.BOTTOM_RIGHT -> currentWidthDp + dxDp
            FloatingResizeCorner.TOP_LEFT,
            FloatingResizeCorner.BOTTOM_LEFT -> currentWidthDp - dxDp
        }
        val rawHeightDp = when (corner) {
            FloatingResizeCorner.BOTTOM_LEFT,
            FloatingResizeCorner.BOTTOM_RIGHT -> currentHeightDp + dyDp
            FloatingResizeCorner.TOP_LEFT,
            FloatingResizeCorner.TOP_RIGHT -> currentHeightDp - dyDp
        }

        val clampedDims = clampDimensions(
            widthDp = rawWidthDp,
            heightDp = rawHeightDp,
            availableWidthDp = availWidthDp,
            availableHeightDp = availHeightDp,
            isTabletScreenWidth = isTabletScreenWidth
        )

        val actualDeltaWidthPx = (clampedDims.widthDp - currentWidthDp) * safeDensity
        val actualDeltaHeightPx = (clampedDims.heightDp - currentHeightDp) * safeDensity

        // Pin the opposite horizontal edge under Alignment.BottomCenter
        val adjustedOffsetX = when (corner) {
            FloatingResizeCorner.TOP_RIGHT,
            FloatingResizeCorner.BOTTOM_RIGHT -> currentOffsetX + actualDeltaWidthPx * 0.5f
            FloatingResizeCorner.TOP_LEFT,
            FloatingResizeCorner.BOTTOM_LEFT -> currentOffsetX - actualDeltaWidthPx * 0.5f
        }
        // Pin the opposite vertical edge under Alignment.BottomCenter:
        // Bottom corner resize moves bottom edge by +actualDeltaHeightPx to pin top edge;
        // Top corner resize keeps bottom edge anchored so top edge grows upward.
        val adjustedOffsetY = when (corner) {
            FloatingResizeCorner.BOTTOM_LEFT,
            FloatingResizeCorner.BOTTOM_RIGHT -> currentOffsetY + actualDeltaHeightPx
            FloatingResizeCorner.TOP_LEFT,
            FloatingResizeCorner.TOP_RIGHT -> currentOffsetY
        }

        val newWrapperWidthPx = clampedDims.widthDp * safeDensity + extraChromeWidthPx
        val newWrapperHeightPx = clampedDims.heightDp * safeDensity + extraChromeHeightPx
        val clampedPos = clampOffset(
            offsetX = adjustedOffsetX,
            offsetY = adjustedOffsetY,
            viewportWidthPx = viewportWidthPx,
            viewportHeightPx = viewportHeightPx,
            wrapperWidthPx = newWrapperWidthPx,
            wrapperHeightPx = newWrapperHeightPx,
            edgeMarginPx = edgeMarginPx
        )

        return FloatingResizeResult(
            widthDp = clampedDims.widthDp,
            heightDp = clampedDims.heightDp,
            offsetX = clampedPos.offsetX,
            offsetY = clampedPos.offsetY
        )
    }
}
