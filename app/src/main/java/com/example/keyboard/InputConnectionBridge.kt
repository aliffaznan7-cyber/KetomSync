package com.example.keyboard

import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection

interface InputConnectionBridge {
    fun commitText(text: String)
    fun getTextBeforeCursor(length: Int): String
    fun getTextAfterCursor(length: Int): String
    fun getSelectedText(): String?
    fun setSelectionOffsets(beforeCursorLength: Int, selectionCharCount: Int)
    fun clearSelectionToEnd()
    fun deleteSurroundingText(beforeLength: Int, afterLength: Int)
    fun deleteSurroundingTextFast(beforeLength: Int, afterLength: Int, checkSelection: Boolean) {
        deleteSurroundingText(beforeLength, afterLength)
    }
    fun replaceTextBeforeCursor(deleteLength: Int, newText: String)
    fun moveCursorBy(deltaChars: Int): Boolean
    fun beginCursorMoveSession() {}
    fun endCursorMoveSession() {}
    fun beginSelectionSwipeSession() {}
    fun endSelectionSwipeSession() {}
    fun performEnterAction()
    fun highlightDeletedPreview(active: Boolean)
}

class AndroidInputConnectionBridge(
    private val inputConnectionProvider: () -> InputConnection?,
    private val editorInfoProvider: () -> EditorInfo?
) : InputConnectionBridge {

    private var currentTextLengthBeforeCursorSnapshot: Int = 0

    // Reused zero-allocation request object for ExtractedText queries
    private val extractedRequest = ExtractedTextRequest()

    // Cached session offsets to eliminate repeated getExtractedText IPC during drags/swipes
    private var cursorSessionActive: Boolean = false
    private var cachedCursorPos: Int = -1
    private var cachedCursorTextLen: Int = Int.MAX_VALUE

    private var swipeSessionActive: Boolean = false
    private var cachedSwipeAnchorPos: Int = -1

    override fun commitText(text: String) {
        val ic = inputConnectionProvider() ?: return
        // Single commitText is atomic in Android InputConnection; skip extra begin/endBatchEdit IPC
        ic.commitText(text, 1)
    }

    override fun getTextBeforeCursor(length: Int): String {
        val ic = inputConnectionProvider() ?: return ""
        return ic.getTextBeforeCursor(length, 0)?.toString() ?: ""
    }

    override fun getTextAfterCursor(length: Int): String {
        val ic = inputConnectionProvider() ?: return ""
        return ic.getTextAfterCursor(length, 0)?.toString() ?: ""
    }

    override fun getSelectedText(): String? {
        val ic = inputConnectionProvider() ?: return null
        return ic.getSelectedText(0)?.toString()
    }

    override fun beginSelectionSwipeSession() {
        swipeSessionActive = true
        cachedSwipeAnchorPos = -1
    }

    override fun endSelectionSwipeSession() {
        swipeSessionActive = false
        cachedSwipeAnchorPos = -1
    }

    override fun setSelectionOffsets(beforeCursorLength: Int, selectionCharCount: Int) {
        val ic = inputConnectionProvider() ?: return
        val cursorPos = if (swipeSessionActive && cachedSwipeAnchorPos >= 0) {
            cachedSwipeAnchorPos
        } else {
            val extracted = ic.getExtractedText(extractedRequest, 0)
            if (extracted != null) {
                val pos = maxOf(extracted.selectionStart, extracted.selectionEnd).coerceAtLeast(0)
                if (swipeSessionActive) {
                    cachedSwipeAnchorPos = pos
                }
                pos
            } else {
                -1
            }
        }

        if (cursorPos >= 0) {
            val start = (cursorPos - selectionCharCount.coerceAtLeast(0)).coerceAtLeast(0)
            ic.setSelection(start, cursorPos)
        } else {
            // Fallback using composing region highlight if ExtractedText isn't supported
            if (selectionCharCount <= 0) {
                ic.finishComposingText()
                currentTextLengthBeforeCursorSnapshot = 0
                return
            }
            val before = ic.getTextBeforeCursor(beforeCursorLength.coerceAtLeast(selectionCharCount), 0) ?: return
            val safeCount = selectionCharCount.coerceAtMost(before.length)
            currentTextLengthBeforeCursorSnapshot = safeCount
            ic.beginBatchEdit()
            ic.setComposingText(before.subSequence(before.length - safeCount, before.length), 1)
            ic.endBatchEdit()
        }
    }

    override fun clearSelectionToEnd() {
        val ic = inputConnectionProvider() ?: return
        if (swipeSessionActive && cachedSwipeAnchorPos >= 0) {
            ic.setSelection(cachedSwipeAnchorPos, cachedSwipeAnchorPos)
        } else {
            val extracted = ic.getExtractedText(extractedRequest, 0)
            if (extracted != null) {
                val end = extracted.selectionEnd.coerceAtLeast(0)
                ic.setSelection(end, end)
            } else {
                ic.finishComposingText()
            }
        }
        currentTextLengthBeforeCursorSnapshot = 0
    }

    override fun deleteSurroundingText(beforeLength: Int, afterLength: Int) {
        deleteSurroundingTextFast(beforeLength, afterLength, checkSelection = true)
    }

    override fun deleteSurroundingTextFast(
        beforeLength: Int,
        afterLength: Int,
        checkSelection: Boolean
    ) {
        val ic = inputConnectionProvider() ?: return
        if (!checkSelection) {
            // Fast path when controller already knows no selection exists: 1 Binder call instead of 4
            ic.deleteSurroundingText(beforeLength, afterLength)
            return
        }
        ic.beginBatchEdit()
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty() && beforeLength > 0 && afterLength == 0) {
            ic.commitText("", 1)
        } else {
            ic.deleteSurroundingText(beforeLength, afterLength)
        }
        ic.endBatchEdit()
    }

    override fun replaceTextBeforeCursor(deleteLength: Int, newText: String) {
        val ic = inputConnectionProvider() ?: return
        if (deleteLength <= 0) {
            ic.commitText(newText, 1)
            return
        }
        ic.beginBatchEdit()
        ic.deleteSurroundingText(deleteLength, 0)
        ic.commitText(newText, 1)
        ic.endBatchEdit()
    }

    override fun beginCursorMoveSession() {
        cursorSessionActive = true
        cachedCursorPos = -1
        cachedCursorTextLen = Int.MAX_VALUE
        val ic = inputConnectionProvider() ?: return
        val extracted = ic.getExtractedText(extractedRequest, 0)
        if (extracted != null) {
            cachedCursorPos = extracted.selectionEnd.coerceAtLeast(0)
            cachedCursorTextLen = extracted.text?.length ?: Int.MAX_VALUE
        }
    }

    override fun endCursorMoveSession() {
        cursorSessionActive = false
        cachedCursorPos = -1
        cachedCursorTextLen = Int.MAX_VALUE
    }

    override fun moveCursorBy(deltaChars: Int): Boolean {
        if (deltaChars == 0) return false
        val ic = inputConnectionProvider() ?: return false
        if (cursorSessionActive && cachedCursorPos >= 0) {
            val target = (cachedCursorPos + deltaChars).coerceIn(0, cachedCursorTextLen)
            if (target == cachedCursorPos) return false
            val moved = ic.setSelection(target, target)
            if (moved) {
                cachedCursorPos = target
            }
            return moved
        }
        val extracted = ic.getExtractedText(extractedRequest, 0)
        if (extracted != null) {
            val currentPos = extracted.selectionEnd.coerceAtLeast(0)
            val textLen = extracted.text?.length ?: Int.MAX_VALUE
            val target = (currentPos + deltaChars).coerceIn(0, textLen)
            if (cursorSessionActive) {
                cachedCursorPos = currentPos
                cachedCursorTextLen = textLen
            }
            if (target == currentPos) return false
            val moved = ic.setSelection(target, target)
            if (moved && cursorSessionActive) {
                cachedCursorPos = target
            }
            return moved
        }
        // Fallback via DPAD key events
        val keyCode = if (deltaChars < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
        val steps = kotlin.math.abs(deltaChars)
        repeat(steps) {
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        }
        return true
    }

    override fun performEnterAction() {
        val ic = inputConnectionProvider() ?: return
        val actionId = (editorInfoProvider()?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
        if (actionId != EditorInfo.IME_ACTION_NONE && actionId != EditorInfo.IME_ACTION_UNSPECIFIED) {
            ic.performEditorAction(actionId)
        } else {
            ic.commitText("\n", 1)
        }
    }

    override fun highlightDeletedPreview(active: Boolean) {
        // Visual highlight is rendered in keyboard status strip & keycap glow
    }
}
