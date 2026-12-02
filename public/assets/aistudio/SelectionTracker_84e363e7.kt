// =====================================================================================
// SelectionTracker.kt — NEW (Phase 3). package: com.example.keyboard
// Pure Kotlin, no Android deps. MAIN THREAD ONLY (same thread as controller edits and onUpdateSelection).
//
// Contract
//   reset(selEnd)            : new field / IME shown. selEnd = EditorInfo.initialSelEnd (or -1 if unknown).
//   onOwnEdit(delta)         : controller changed text before cursor by `delta` UTF-16 units (+typed, -deleted).
//   onSystemSelection(s, e)  : from InputMethodService.onUpdateSelection(newSelStart, newSelEnd).
//                              Returns true ONLY when the cursor moved for a reason other than our own edits.
// Failure mode is safe: an edit path that forgets onOwnEdit just causes an extra cache invalidation,
// never a stale cache.
// =====================================================================================
package com.example.keyboard

internal class SelectionTracker {
    private var expected = UNKNOWN
    private val queue = IntArray(CAPACITY)
    private var head = 0
    private var size = 0

    fun reset(selEnd: Int) {
        head = 0
        size = 0
        expected = if (selEnd < 0) UNKNOWN else selEnd
    }

    fun onOwnEdit(delta: Int) {
        if (expected == UNKNOWN || delta == 0) return
        expected = (expected + delta).coerceAtLeast(0)
        if (size == CAPACITY) {
            head = (head + 1) % CAPACITY
            size--
        }
        queue[(head + size) % CAPACITY] = expected
        size++
    }

    fun onSystemSelection(newSelStart: Int, newSelEnd: Int): Boolean {
        if (newSelEnd < 0) return false
        if (expected == UNKNOWN) {
            reset(newSelEnd) // first report is only a baseline
            return false
        }
        for (i in 0 until size) {
            if (queue[(head + i) % CAPACITY] == newSelEnd) {
                // Consume this and all older expectations so stale entries can't mask a later real jump.
                head = (head + i + 1) % CAPACITY
                size -= i + 1
                return false
            }
        }
        if (newSelEnd == expected) return false // redundant callback (e.g. composing-region change)
        reset(newSelEnd)
        return true
    }

    private companion object {
        const val UNKNOWN = -1
        const val CAPACITY = 16
    }
}
