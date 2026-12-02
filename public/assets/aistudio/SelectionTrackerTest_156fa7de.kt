// SelectionTrackerTest.kt — NEW (Phase 3). Location: app/src/test/java/com/example/keyboard/
// Assumes JUnit4 (testImplementation "junit:junit:4.13.2") — verify it is already in your build.
package com.example.keyboard

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SelectionTrackerTest {
    @Test fun typingIsNotExternal_evenWhenCallbacksLag() {
        val t = SelectionTracker().apply { reset(5) }
        t.onOwnEdit(1); t.onOwnEdit(1); t.onOwnEdit(1) // expected 6,7,8
        assertFalse(t.onSystemSelection(6, 6))
        assertFalse(t.onSystemSelection(7, 7))
        assertFalse(t.onSystemSelection(8, 8))
    }

    @Test fun coalescedCallbackIsOurs() {
        val t = SelectionTracker().apply { reset(0) }
        t.onOwnEdit(1); t.onOwnEdit(1)
        assertFalse(t.onSystemSelection(2, 2))
    }

    @Test fun tapToMoveIsExternal() {
        val t = SelectionTracker().apply { reset(10) }
        assertTrue(t.onSystemSelection(3, 3))
        assertFalse(t.onSystemSelection(3, 3)) // redundant callback after rebase
    }

    @Test fun staleExpectationsCannotMaskLaterJump() {
        val t = SelectionTracker().apply { reset(5) }
        t.onOwnEdit(1); t.onOwnEdit(-1) // expected 6 then 5
        assertFalse(t.onSystemSelection(5, 5)) // consumes 6 and 5
        assertTrue(t.onSystemSelection(6, 6))  // real jump to an old expected value
    }

    @Test fun unknownBaselineNeverReportsExternal() {
        val t = SelectionTracker().apply { reset(-1) }
        assertFalse(t.onSystemSelection(4, 4))
    }
}
