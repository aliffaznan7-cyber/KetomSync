// FloatingKeyboardGeometryTest.kt — NEW (Phase 4). Location: app/src/test/java/com/example/keyboard/
// Assumes JUnit4 (testImplementation "junit:junit:4.13.2") — verify it is already in your build.
package com.example.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FloatingKeyboardGeometryTest {
    private val G = FloatingKeyboardGeometry
    private val eps = 0.01f

    private fun resize(corner: FloatingResizeCorner, dx: Float, dy: Float) = G.resizeFromCorner(
        corner = corner, deltaXPx = dx, deltaYPx = dy, density = 1f,
        currentWidthDp = 400f, currentHeightDp = 300f, currentOffsetX = 0f, currentOffsetY = 0f,
        extraChromeWidthPx = 0f, extraChromeHeightPx = 0f,
        viewportWidthPx = 1000f, viewportHeightPx = 800f, isTabletScreenWidth = false
    )

    @Test fun clampOffsetKeepsWrapperInsideViewport() {
        val o = G.clampOffset(999f, -999f, 1000f, 800f, 400f, 300f)
        assertEquals(300f, o.offsetX, eps)
        assertEquals(-500f, o.offsetY, eps)
        assertEquals(0f, G.clampOffset(0f, 50f, 1000f, 800f, 400f, 300f).offsetY, eps) // never below home line
    }

    @Test fun bottomRightKeepsTopLeftFixed() {
        val r = resize(FloatingResizeCorner.BOTTOM_RIGHT, 100f, -20f)
        assertEquals(500f, r.widthDp, eps)
        assertEquals(280f, r.heightDp, eps)
        assertEquals(50f, r.offsetX, eps)     // left edge stayed at -200
        assertEquals(-20f, r.offsetY, eps)    // top edge stayed at -300
    }

    @Test fun topLeftKeepsBottomRightFixed() {
        val r = resize(FloatingResizeCorner.TOP_LEFT, -50f, -40f)
        assertEquals(450f, r.widthDp, eps)
        assertEquals(340f, r.heightDp, eps)
        assertEquals(-25f, r.offsetX, eps)    // right edge stayed at +200
        assertEquals(0f, r.offsetY, eps)      // bottom stayed on the home line
    }

    @Test fun minimumSizeWinsAndIsDriftFree() {
        val r = resize(FloatingResizeCorner.BOTTOM_RIGHT, -5000f, -5000f)
        assertEquals(G.MIN_PHONE_WIDTH_DP, r.widthDp, eps)
        assertEquals(G.MIN_PHONE_HEIGHT_DP, r.heightDp, eps)
        // Same total delta from the same start always gives the same result (no accumulated drift).
        assertEquals(r, resize(FloatingResizeCorner.BOTTOM_RIGHT, -5000f, -5000f))
    }

    @Test fun cannotGrowPastViewport() {
        val r = resize(FloatingResizeCorner.TOP_RIGHT, 5000f, -5000f)
        assertTrue(r.widthDp <= 700f + eps)   // right edge stops at viewport edge: left0 = -200 -> w <= 500+200
        assertTrue(r.heightDp <= 800f + eps)
    }

    @Test fun keyHeightIsExactInverseOfDeckChrome() {
        // chrome = 10 + 40 + 36 + 2*4 + 3*6 + 24 = 136 -> (260-136)/4
        assertEquals(31f, G.computeFloatingKeyHeightDp(260f, 40f, 36f, 4f, 6f, 24f), eps)
    }
}
