// =====================================================================================
// PrivateFieldDetector.kt — NEW (Phase 3). package: com.example.keyboard
// True for password-style fields and fields that set IME_FLAG_NO_PERSONALIZED_LEARNING.
// Used by KetomSyncImeService.onStartInput -> controller.setForcedIncognito(...).
// =====================================================================================
package com.example.keyboard

import android.os.Build
import android.text.InputType
import android.view.inputmethod.EditorInfo

internal object PrivateFieldDetector {
    fun isPrivate(info: EditorInfo?): Boolean {
        if (info == null) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            (info.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0
        ) {
            return true
        }
        val type = info.inputType
        val variation = type and InputType.TYPE_MASK_VARIATION
        return when (type and InputType.TYPE_MASK_CLASS) {
            InputType.TYPE_CLASS_TEXT ->
                variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                    variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                    variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
            InputType.TYPE_CLASS_NUMBER -> variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
            else -> false
        }
    }
}
