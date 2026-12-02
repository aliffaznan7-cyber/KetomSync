/*
 * =====================================================================================
 * KetomSync — PHASE 1 INTEGRATION MANIFEST (typing lag / Main-thread bottlenecks)
 * =====================================================================================
 *
 * FILES TO UPDATE
 *   1. KetomKeyboardController.kt  -> drop-in full replacement (this file).
 *   No other file needs to change for Phase 1:
 *   KetomSyncImeService.kt, KetomKeyboardDeck.kt, PredictionEngine.kt, GlideTypingEngine.kt,
 *   InputConnectionBridge.kt, Theme.kt, Color.kt stay as-is.
 *
 * PUBLIC CONTRACT (unchanged)
 *   - Every public function name/signature and every exposed StateFlow is unchanged.
 *   - ONLY addition: optional LAST constructor parameter `mainDispatcherOverride`
 *     (default null -> Dispatchers.Main.immediate, resolved lazily). Existing callers that use
 *     named arguments (KetomSyncImeService) compile unchanged. Unit tests without a Main
 *     dispatcher should pass e.g. UnconfinedTestDispatcher via `mainDispatcherOverride`.
 *
 * THREADING CONTRACT
 *   - MAIN (Dispatchers.Main.immediate): all bridge/InputConnection calls, all updateUiState(...)
 *     calls, refreshPredictionsAsync(), commit of glide candidates, undo push, cache install after warm.
 *   - computeDispatcher: prediction worker (single), word recording
 *     (PredictionEngine.recordCommittedWord), word removal (removeLearnedWord), glide ranking,
 *     clip-chip / snippet preparation.
 *   - ioDispatcher: loadDictionary / recentEmoji load / bridge.getTextBeforeCursor for cache warm.
 *     Results are hopped back to MAIN before touching UI state or the prediction pipeline.
 *   - refreshPredictionsAsync() is MAIN-ONLY (it reads/writes the lastPrediction* fields unsynchronized).
 *
 * PREDICTION PIPELINE
 *   - Channel<PredictionRequest>(Channel.CONFLATED) + ONE worker coroutine on computeDispatcher.
 *     Newer requests replace queued older ones; the worker never queues behind itself.
 *   - Worker does NOT publish while isGliding (live glide candidates / 1-tap alternates stay intact).
 *   - Worker no longer writes KeyboardUiState (removes the cross-thread slice-flow overwrite race).
 *
 * currentWordPrefix
 *   - Still maintained (KeyboardUiState.currentWordPrefix) but now computed on MAIN from the cached
 *     tail with the same definition as PredictionEngine.extractContext(...).currentPrefix.
 *   - Verified: KetomKeyboardDeck.kt / KetomSyncImeService.kt do not read it. GREP the rest of the
 *     project (tests, other screens) for `currentWordPrefix` before deleting anything.
 *
 * @Volatile SAFETY
 *   - predictionsInvalidated: stays @Volatile (written from MAIN, compute and IO-hop coroutines).
 *   - lastPrediction* fields: MAIN-only now, intentionally not volatile.
 *   - lastGlideDispatchMs: now @Volatile (read/written by the glide scoring job and reset on MAIN).
 *
 * HAPTICS
 *   - Text/tap actions: bridge call first, haptic afterwards (haptic Binder IPC no longer delays commits).
 *   - Backspace hold / turbo repeat: haptics throttled to >= 45 ms apart.
 *
 * DICTIONARY CONTRACT (PredictionEngine / UserDictionary — unchanged in Phase 1)
 *   - recordCommittedWord / removeLearnedWord are now always invoked OFF Main. UserDictionary's
 *     internal `lock` already makes the data structures safe.
 *   - KNOWN (Phase 2): UserDictionary.scheduleBackgroundSave reads/writes `saveJob` outside `lock`;
 *     concurrent callers may leave a harmless duplicate save job. Fix in Phase 2.
 *
 * PRESERVED BEHAVIOR
 *   - Q-P flick/long-press digits, backspace hold / swipe-select / turbo pull-down, spacebar cursor
 *     drag + pull-down, glide typing + 1-tap alternates, emoji, OTP, clip chips: logic untouched.
 *   - Undo-delete toggle: pushToUndo / appendPendingBackspaceUndo remain gated by `undoEnabled`;
 *     setUndoEnabled / setUndoAutoClearPolicy unchanged.
 *
 * KNOWN LIMITS (deliberately left for Phase 3)
 *   - A commit that lands while the cache-warm IPC is in flight can still leave the cache stale
 *     (needs a cache epoch + onUpdateSelection).
 *   - A key tapped during the few ms of glide ranking can land before the glide word.
 * =====================================================================================
 */
// =====================================================================================
// PHASE 3 + 4 drop-in (supersedes Phase 1/3 files; all Phase 1 behaviour preserved). Search "Phase 3" / "Phase 4":
//   * Phase 4: destroy() now closes predictionRequests (was missing from the Phase 1/3 file)
//   * cacheEpoch: warmTextCacheAsync discards its snapshot if any cache mutation happened during the Binder read
//   * onSystemSelectionUpdate(...) + SelectionTracker: external cursor jumps invalidate/re-warm the text cache
//   * setForcedIncognito(...) + effectiveIncognito: private fields behave as incognito (default-arg paths)
//   * onImeShown(autoCap, initialSelEnd = -1): seeds SelectionTracker
// Requires new file SelectionTracker.kt (same package).
// =====================================================================================
package com.example.keyboard

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import com.example.data.local.ClipboardEntity
import com.example.data.local.KetomSettings
import com.example.data.local.SnippetEntity
import com.example.data.model.ClipboardCategory
import com.example.data.model.DEFAULT_KEYBOARD_HEIGHT_SCALE
import com.example.data.model.DeviceType
import com.example.data.model.KeyboardThemeConfig
import com.example.data.model.UndoAutoClearPolicy
import com.example.data.model.clampKeyCornerRadiusDp
import com.example.data.model.clampKeyboardHeightScale
import com.example.data.util.ClipboardCategorizer
import com.example.data.util.HapticFeedbackHelper
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.BreakIterator
import kotlin.math.roundToLong

enum class ShiftMode {
    LOWERCASE,
    SHIFT_ONCE,
    CAPS_LOCK
}

enum class KeyboardLayer {
    ALPHA,
    SYMBOLS_1,
    SYMBOLS_2,
    EMOJI
}

@Immutable
data class KeyboardUiState(
    val shiftMode: ShiftMode = ShiftMode.SHIFT_ONCE,
    val layer: KeyboardLayer = KeyboardLayer.ALPHA,
    val undoBufferCount: Int = 0,
    val lastDeletedPreview: String? = null,
    val isWordDeleteHighlight: Boolean = false,
    val swipeSelectedCharCount: Int = 0,
    val isSpacebarCursorActive: Boolean = false,
    val cursorDeltaIndicator: Int = 0,
    val currentWordPrefix: String = "",
    val removedPredictionNotice: String? = null,
    val undoEnabled: Boolean = true,
    val undoAutoClearPolicy: UndoAutoClearPolicy = UndoAutoClearPolicy.FIVE_MINUTES,
    val isGliding: Boolean = false
)

@Immutable
data class ClipChipUiModel(
    val entity: ClipboardEntity,
    val previewText: String,
    val category: ClipboardCategory,
    val isTabletSource: Boolean
)

@Immutable
data class IndexedSnippetUiModel(
    val snippet: SnippetEntity,
    val variables: List<String>
)

@Immutable
data class HapticConfig(
    val enabled: Boolean = true,
    val intensity: Float = 0.7f,
    val durationMs: Int = 14
)

/**
 * Low-latency stateful controller implementing KetomSync's Gboard-grade input,
 * zero-IPC preceding text caching, on-device word prediction & adaptive learning,
 * emoji mode switching + recent tracking, accelerated backspace, undo, spacebar cursor drag,
 * auto-capitalization, customizable haptic intensity, and background off-main-thread
 * snippet/clipboard indexing.
 *
 * Phase 1 threading model: bridge + UI state on Main, prediction/dictionary on [computeDispatcher],
 * store/cache loading on [ioDispatcher] (see manifest at top of file).
 */
@Stable
class KetomKeyboardController(
    private val bridge: InputConnectionBridge,
    private val scope: CoroutineScope,
    private val onHapticTick: (Float) -> Unit = {},
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val hapticHelper: HapticFeedbackHelper? = null,
    initialHapticConfig: HapticConfig = HapticConfig(),
    val predictionEngine: PredictionEngine = PredictionEngine(computeDispatcher = computeDispatcher),
    val recentEmojiStore: RecentEmojiStore = RecentEmojiStore(ioDispatcher = ioDispatcher),
    val otpSessionStore: OtpSessionStore = ProcessOtpBus.shared,
    val glideTypingEngine: GlideTypingEngine = GlideTypingEngine(
        dictionary = predictionEngine.dictionary,
        computeDispatcher = computeDispatcher
    ),
    initialUndoEnabled: Boolean = true,
    initialPhoneHeightScale: Float = DEFAULT_KEYBOARD_HEIGHT_SCALE,
    initialTabletHeightScale: Float = DEFAULT_KEYBOARD_HEIGHT_SCALE,
    initialThemeConfig: KeyboardThemeConfig = KeyboardThemeConfig(),
    initialKeyTouchAnimationsEnabled: Boolean = true,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val clipChipTtlMs: Long = DEFAULT_CLIP_CHIP_TTL_MS,
    /**
     * Optional override for the dispatcher used to hop results back to the Main thread.
     * null (default) -> Dispatchers.Main.immediate, resolved lazily so JVM unit tests that never
     * hop do not need a Main dispatcher installed.
     */
    private val mainDispatcherOverride: CoroutineDispatcher? = null
) {
    private val mainDispatcher: CoroutineDispatcher by lazy {
        mainDispatcherOverride ?: Dispatchers.Main.immediate
    }

    private val _state = MutableStateFlow(KeyboardUiState(undoEnabled = initialUndoEnabled))
    val state: StateFlow<KeyboardUiState> = _state.asStateFlow()

    // Focused, low-churn slices so unrelated typing/backspace ticks never recompose the entire keyboard
    private val _layerFlow = MutableStateFlow(KeyboardLayer.ALPHA)
    val layerFlow: StateFlow<KeyboardLayer> = _layerFlow.asStateFlow()

    private val _shiftModeFlow = MutableStateFlow(ShiftMode.SHIFT_ONCE)
    val shiftModeFlow: StateFlow<ShiftMode> = _shiftModeFlow.asStateFlow()

    private val _undoBufferCountFlow = MutableStateFlow(0)
    val undoBufferCountFlow: StateFlow<Int> = _undoBufferCountFlow.asStateFlow()

    private val _lastDeletedPreviewFlow = MutableStateFlow<String?>(null)
    val lastDeletedPreviewFlow: StateFlow<String?> = _lastDeletedPreviewFlow.asStateFlow()

    private val _isWordDeleteHighlightFlow = MutableStateFlow(false)
    val isWordDeleteHighlightFlow: StateFlow<Boolean> = _isWordDeleteHighlightFlow.asStateFlow()

    private val _swipeSelectedCharCountFlow = MutableStateFlow(0)
    val swipeSelectedCharCountFlow: StateFlow<Int> = _swipeSelectedCharCountFlow.asStateFlow()

    private val _isBackspaceHighlightedFlow = MutableStateFlow(false)
    val isBackspaceHighlightedFlow: StateFlow<Boolean> = _isBackspaceHighlightedFlow.asStateFlow()

    private val _isSpacebarCursorActiveFlow = MutableStateFlow(false)
    val isSpacebarCursorActiveFlow: StateFlow<Boolean> = _isSpacebarCursorActiveFlow.asStateFlow()

    private val _cursorDeltaIndicatorFlow = MutableStateFlow(0)
    val cursorDeltaIndicatorFlow: StateFlow<Int> = _cursorDeltaIndicatorFlow.asStateFlow()

    private val _removedPredictionNoticeFlow = MutableStateFlow<String?>(null)
    val removedPredictionNoticeFlow: StateFlow<String?> = _removedPredictionNoticeFlow.asStateFlow()

    private val _isGlidingFlow = MutableStateFlow(false)
    val isGlidingFlow: StateFlow<Boolean> = _isGlidingFlow.asStateFlow()

    private val _isBackspaceRepeatingFlow = MutableStateFlow(false)
    val isBackspaceRepeatingFlow: StateFlow<Boolean> = _isBackspaceRepeatingFlow.asStateFlow()

    private val _hapticConfig = MutableStateFlow(initialHapticConfig)
    val hapticConfig: StateFlow<HapticConfig> = _hapticConfig.asStateFlow()

    private val _undoEnabledFlow = MutableStateFlow(initialUndoEnabled)
    val undoEnabledFlow: StateFlow<Boolean> = _undoEnabledFlow.asStateFlow()

    private val _undoAutoClearPolicyFlow = MutableStateFlow(UndoAutoClearPolicy.FIVE_MINUTES)
    val undoAutoClearPolicyFlow: StateFlow<UndoAutoClearPolicy> = _undoAutoClearPolicyFlow.asStateFlow()

    private val _phoneHeightScaleFlow = MutableStateFlow(clampKeyboardHeightScale(initialPhoneHeightScale))
    val phoneHeightScaleFlow: StateFlow<Float> = _phoneHeightScaleFlow.asStateFlow()

    private val _tabletHeightScaleFlow = MutableStateFlow(clampKeyboardHeightScale(initialTabletHeightScale))
    val tabletHeightScaleFlow: StateFlow<Float> = _tabletHeightScaleFlow.asStateFlow()

    private val initialSanitizedTheme = sanitizeThemeConfig(initialThemeConfig)
    private val _themeConfigFlow = MutableStateFlow(initialSanitizedTheme)
    val themeConfigFlow: StateFlow<KeyboardThemeConfig> = _themeConfigFlow.asStateFlow()

    private val _showNumberHintsFlow = MutableStateFlow(initialSanitizedTheme.showNumberHints)
    val showNumberHintsFlow: StateFlow<Boolean> = _showNumberHintsFlow.asStateFlow()

    private val _showKeyBorderFlow = MutableStateFlow(initialSanitizedTheme.showKeyBorder)
    val showKeyBorderFlow: StateFlow<Boolean> = _showKeyBorderFlow.asStateFlow()

    private val _keyCornerRadiusDpFlow = MutableStateFlow(initialSanitizedTheme.keyCornerRadiusDp)
    val keyCornerRadiusDpFlow: StateFlow<Float?> = _keyCornerRadiusDpFlow.asStateFlow()

    private val _keyTouchAnimationsEnabledFlow = MutableStateFlow(initialKeyTouchAnimationsEnabled)
    val keyTouchAnimationsEnabledFlow: StateFlow<Boolean> = _keyTouchAnimationsEnabledFlow.asStateFlow()

    private val _predictions = MutableStateFlow<List<WordPrediction>>(emptyList())
    val predictions: StateFlow<List<WordPrediction>> = _predictions.asStateFlow()

    val recentEmojis: StateFlow<List<String>> = recentEmojiStore.recentEmojis

    val detectedOtp: StateFlow<DetectedOtp?> = otpSessionStore.activeOtp

    private val _clipChips = MutableStateFlow<List<ClipChipUiModel>>(emptyList())
    val clipChips: StateFlow<List<ClipChipUiModel>> = _clipChips.asStateFlow()

    private val _indexedSnippets = MutableStateFlow<List<IndexedSnippetUiModel>>(emptyList())
    val indexedSnippets: StateFlow<List<IndexedSnippetUiModel>> = _indexedSnippets.asStateFlow()

    private val _filteredSnippets = MutableStateFlow<List<IndexedSnippetUiModel>>(emptyList())
    val filteredSnippets: StateFlow<List<IndexedSnippetUiModel>> = _filteredSnippets.asStateFlow()

    // Backspace hold-to-repeat / pull-down batching state (flushed once on ACTION_UP)
    private val backspaceSessionLock = Any()
    private val pendingBackspaceUndo = StringBuilder()
    private var didWordHoldDeleteInSession = false
    private var didRepeatStepInSession = false
    private var lastHeldWordDeleted: String? = null
    @Volatile
    private var isBackspaceHoldActive = false

    /**
     * Single-writer contract: call from the Main thread only. It fans the new state out to the
     * focused slice flows; calling it concurrently from several threads can let a stale snapshot
     * overwrite a newer slice value.
     */
    private inline fun updateUiState(crossinline transform: (KeyboardUiState) -> KeyboardUiState) {
        val updated = _state.updateAndGet { transform(it) }
        if (_layerFlow.value != updated.layer) _layerFlow.value = updated.layer
        if (_shiftModeFlow.value != updated.shiftMode) _shiftModeFlow.value = updated.shiftMode
        if (_undoBufferCountFlow.value != updated.undoBufferCount) {
            _undoBufferCountFlow.value = updated.undoBufferCount
        }
        if (_lastDeletedPreviewFlow.value != updated.lastDeletedPreview) {
            _lastDeletedPreviewFlow.value = updated.lastDeletedPreview
        }
        if (_isWordDeleteHighlightFlow.value != updated.isWordDeleteHighlight) {
            _isWordDeleteHighlightFlow.value = updated.isWordDeleteHighlight
        }
        if (_swipeSelectedCharCountFlow.value != updated.swipeSelectedCharCount) {
            _swipeSelectedCharCountFlow.value = updated.swipeSelectedCharCount
        }
        val backspaceHighlighted = updated.isWordDeleteHighlight || updated.swipeSelectedCharCount > 0
        if (_isBackspaceHighlightedFlow.value != backspaceHighlighted) {
            _isBackspaceHighlightedFlow.value = backspaceHighlighted
        }
        if (_isSpacebarCursorActiveFlow.value != updated.isSpacebarCursorActive) {
            _isSpacebarCursorActiveFlow.value = updated.isSpacebarCursorActive
        }
        if (_cursorDeltaIndicatorFlow.value != updated.cursorDeltaIndicator) {
            _cursorDeltaIndicatorFlow.value = updated.cursorDeltaIndicator
        }
        if (_removedPredictionNoticeFlow.value != updated.removedPredictionNotice) {
            _removedPredictionNoticeFlow.value = updated.removedPredictionNotice
        }
        if (_isGlidingFlow.value != updated.isGliding) {
            _isGlidingFlow.value = updated.isGliding
        }
    }

    // 50-entry / 50-character undo buffer with configurable auto-clear timer
    private val undoLock = Any()
    private val undoStack = ArrayDeque<String>(MAX_UNDO_ITEMS)
    private var lastUndoActivityMillis: Long = 0L
    private var undoAutoClearPolicy: UndoAutoClearPolicy = UndoAutoClearPolicy.FIVE_MINUTES
    private var undoAutoClearJob: Job? = null
    @Volatile
    private var undoEnabled: Boolean = initialUndoEnabled

    // In-memory preceding text cache to eliminate per-keystroke getTextBeforeCursor() Binder IPC
    private val cacheLock = Any()
    private val precedingTextCache = StringBuilder(MAX_TEXT_CACHE_CHARS)
    @Volatile
    private var isCacheValid = false
    @Volatile
    private var cacheMayBeTruncated = false
    @Volatile
    private var possiblyHasSelection = true
    @Volatile
    private var isIncognitoActive = false

    // Phase 3: true while the focused field is private (password / NO_PERSONALIZED_LEARNING). Never persisted.
    @Volatile
    private var forcedIncognito = false
    private val effectiveIncognito: Boolean get() = isIncognitoActive || forcedIncognito

    // Phase 3: bumped (under cacheLock) on every preceding-text-cache mutation so a slow warm read
    // can never overwrite newer edits.
    private var cacheEpoch = 0L

    // Phase 3: Main-thread-only tracker that tells our own edits apart from external cursor jumps.
    private val selectionTracker = SelectionTracker()
    private var externalRefreshJob: Job? = null
    @Volatile
    private var previousTypingLayer: KeyboardLayer = KeyboardLayer.ALPHA

    private var backspaceHoldJob: Job? = null
    private var highlightResetJob: Job? = null
    private var removedNoticeJob: Job? = null
    private var chipPrepJob: Job? = null
    private var clipExpirationJob: Job? = null
    private var snippetPrepJob: Job? = null

    private data class DismissedClipRecord(
        val contentHash: Int,
        val normalizedContent: String,
        val clipUpdatedAtMillis: Long,
        val dismissedAtMillis: Long,
        val isIncognitoTransient: Boolean
    )

    private val clipDismissLock = Any()
    private val dismissedClipRecords = LinkedHashMap<String, DismissedClipRecord>(32)
    private var latestSourceClips: List<ClipboardEntity> = emptyList()

    // Conflated prediction pipeline: newest request wins; ONE worker on computeDispatcher.
    private class PredictionRequest(
        val tail: String,
        val shift: ShiftMode,
        val autoCap: Boolean
    )

    private val predictionRequests = Channel<PredictionRequest>(Channel.CONFLATED)
    private var predictionWorker: Job? = null

    private var glideScoringJob: Job? = null
    private var glideCommitJob: Job? = null
    private var cacheWarmJob: Job? = null
    private var settingsBindJob: Job? = null
    private var adaptiveLoadJob: Job? = null

    private var didHoldActionTrigger = false
    private var swipeSelectActive = false
    private var swipeSelectedUtf16Length = 0
    private var swipeLastGraphemeCount = 0

    // Coalescing 120Hz glide trajectory throttle state
    private val glideThrottleLock = Any()
    private var pendingGlideGeometry: GlideKeyboardGeometry? = null
    private var pendingGlideSnapshot: List<GlidePoint>? = null
    private var glideDirty: Boolean = false
    @Volatile
    private var lastGlideDispatchMs: Long = Long.MIN_VALUE / 4

    // Haptic throttle for backspace repeat (Main thread only)
    private var lastHapticMs: Long = 0L

    // Prediction deduplication state (MAIN thread only; see refreshPredictionsAsync)
    private var lastPredictionTail: String? = null
    private var lastPredictionShift: ShiftMode? = null
    private var lastPredictionAutoCap: Boolean = true
    @Volatile
    private var predictionsInvalidated: Boolean = true

    // Glide session context & 1-tap alternate candidate replacement state
    @Volatile
    private var glidePreviousWord: String? = null
    @Volatile
    private var glideContextWords: List<String> = emptyList()
    @Volatile
    private var glideCapitalizeFirst: Boolean = false
    @Volatile
    private var glideAllCaps: Boolean = false
    @Volatile
    private var lastScoredGlidePointCount: Int = 0
    @Volatile
    private var lastGlideSwapLength: Int = 0
    @Volatile
    private var lastGlideSwapPrefixSpace: Boolean = false
    @Volatile
    private var lastGlideSwapPrevWord: String? = null
    @Volatile
    private var lastGlideSwapContextWords: List<String> = emptyList()

    /**
     * Loads persisted learned words and recent emojis on [ioDispatcher] without
     * stalling the Main Thread, then hops to Main to refresh initial word predictions.
     */
    fun loadAdaptiveStoresAsync(autoCapEnabled: Boolean = true) {
        adaptiveLoadJob?.cancel()
        adaptiveLoadJob = scope.launch(ioDispatcher) {
            predictionEngine.loadDictionary()
            recentEmojiStore.loadFromPersistence()
            withContext(mainDispatcher) {
                predictionsInvalidated = true
                refreshPredictionsAsync(autoCapEnabled)
            }
        }
    }

    fun setIncognitoMode(enabled: Boolean) {
        val wasIncognito = isIncognitoActive
        isIncognitoActive = enabled
        // Clear any ephemeral OTP and transient incognito chips captured during incognito when exiting
        if (wasIncognito && !enabled) {
            otpSessionStore.clearOtp()
            clearTransientIncognitoClips()
        }
    }

    /**
     * Updates the active key-press haptic feedback intensity, duration, and enable state
     * applied by this controller on every key press and gesture.
     */
    fun updateHapticConfig(enabled: Boolean, intensity: Float, durationMs: Int) {
        _hapticConfig.value = HapticConfig(
            enabled = enabled,
            intensity = intensity.coerceIn(0f, 1.0f),
            durationMs = durationMs.coerceIn(1, 50)
        )
    }

    fun setPhoneHeightScale(scale: Float) {
        val clamped = clampKeyboardHeightScale(scale)
        if (_phoneHeightScaleFlow.value != clamped) {
            _phoneHeightScaleFlow.value = clamped
        }
    }

    fun setTabletHeightScale(scale: Float) {
        val clamped = clampKeyboardHeightScale(scale)
        if (_tabletHeightScaleFlow.value != clamped) {
            _tabletHeightScaleFlow.value = clamped
        }
    }

    fun setKeyboardHeightScale(isTablet: Boolean, scale: Float): Float {
        val clamped = clampKeyboardHeightScale(scale)
        if (isTablet) {
            setTabletHeightScale(clamped)
        } else {
            setPhoneHeightScale(clamped)
        }
        return clamped
    }

    fun stepKeyboardHeightScale(isTablet: Boolean, delta: Float): Float {
        val current = activeHeightScale(isTablet)
        val stepped = clampKeyboardHeightScale(((current + delta) * 20f).roundToLong() / 20f)
        return setKeyboardHeightScale(isTablet, stepped)
    }

    fun activeHeightScale(isTablet: Boolean): Float =
        if (isTablet) _tabletHeightScaleFlow.value else _phoneHeightScaleFlow.value

    private fun sanitizeThemeConfig(config: KeyboardThemeConfig): KeyboardThemeConfig =
        config.copy(
            keyCornerRadiusDp = config.keyCornerRadiusDp?.let(::clampKeyCornerRadiusDp)
        )

    /**
     * Caches user theme visual overrides in memory with idempotent slice emission
     * so typing, backspacing, and gestures never trigger I/O or unnecessary recompositions.
     */
    fun setThemeConfig(config: KeyboardThemeConfig) {
        val sanitized = sanitizeThemeConfig(config)
        if (_themeConfigFlow.value == sanitized) return
        _themeConfigFlow.value = sanitized
        if (_showNumberHintsFlow.value != sanitized.showNumberHints) {
            _showNumberHintsFlow.value = sanitized.showNumberHints
        }
        if (_showKeyBorderFlow.value != sanitized.showKeyBorder) {
            _showKeyBorderFlow.value = sanitized.showKeyBorder
        }
        if (_keyCornerRadiusDpFlow.value != sanitized.keyCornerRadiusDp) {
            _keyCornerRadiusDpFlow.value = sanitized.keyCornerRadiusDp
        }
    }

    fun resetThemeConfig() {
        setThemeConfig(KeyboardThemeConfig())
    }

    fun setKeyTouchAnimationsEnabled(enabled: Boolean) {
        if (_keyTouchAnimationsEnabledFlow.value != enabled) {
            _keyTouchAnimationsEnabledFlow.value = enabled
        }
    }

    /**
     * Binds controller haptic intensity, Undo settings, height scales, theme cache, and incognito mode directly
     * to a DataStore-backed [KetomSettings] flow so changes saved in Settings take effect immediately.
     */
    fun bindHapticSettings(settingsFlow: Flow<KetomSettings>) {
        settingsBindJob?.cancel()
        settingsBindJob = scope.launch {
            settingsFlow.collectLatest { settings ->
                isIncognitoActive = settings.incognitoMode
                setUndoEnabled(settings.undoEnabled)
                setUndoAutoClearPolicy(settings.undoAutoClearPolicy)
                setPhoneHeightScale(settings.phoneKeyboardHeightScale)
                setTabletHeightScale(settings.tabletKeyboardHeightScale)
                setThemeConfig(settings.keyboardTheme)
                setKeyTouchAnimationsEnabled(settings.keyTouchAnimationsEnabled)
                updateHapticConfig(
                    enabled = settings.hapticEnabled,
                    intensity = settings.hapticStrength,
                    durationMs = settings.hapticDurationMs
                )
            }
        }
    }

    /**
     * Enables or disables the Undo history feature.
     * Turning it off immediately clears the undo stack, stops recording new undo entries,
     * and hides the Undo chip without disturbing typing latency.
     */
    fun setUndoEnabled(enabled: Boolean) {
        if (undoEnabled == enabled &&
            _undoEnabledFlow.value == enabled &&
            _state.value.undoEnabled == enabled
        ) {
            return
        }
        undoEnabled = enabled
        if (_undoEnabledFlow.value != enabled) {
            _undoEnabledFlow.value = enabled
        }
        if (!enabled) {
            synchronized(undoLock) {
                clearUndoStackLocked()
            }
            synchronized(backspaceSessionLock) {
                pendingBackspaceUndo.setLength(0)
            }
            updateUiState { current ->
                if (current.undoEnabled || current.undoBufferCount > 0 || current.isWordDeleteHighlight) {
                    current.copy(
                        undoEnabled = false,
                        undoBufferCount = 0,
                        lastDeletedPreview = null,
                        isWordDeleteHighlight = false
                    )
                } else {
                    current
                }
            }
        } else {
            updateUiState { current ->
                if (!current.undoEnabled) current.copy(undoEnabled = true) else current
            }
        }
    }

    /**
     * Updates the Undo auto-clear duration policy (Off, 5m, 10m, 15m).
     * Immediately clears stale entries if the newly selected timeout has already elapsed,
     * or reschedules the single lightweight coroutine timer without leaking jobs.
     */
    fun setUndoAutoClearPolicy(policy: UndoAutoClearPolicy) {
        if (undoAutoClearPolicy == policy &&
            _undoAutoClearPolicyFlow.value == policy &&
            _state.value.undoAutoClearPolicy == policy
        ) {
            return
        }
        val now = clockMillis()
        var cleared = false
        synchronized(undoLock) {
            undoAutoClearPolicy = policy
            val duration = policy.durationMillis
            if (!undoEnabled || duration == null) {
                undoAutoClearJob?.cancel()
                undoAutoClearJob = null
            } else if (undoStack.isNotEmpty()) {
                if (lastUndoActivityMillis > 0L && (now - lastUndoActivityMillis) >= duration) {
                    clearUndoStackLocked()
                    cleared = true
                } else {
                    scheduleUndoAutoClearLocked(now)
                }
            }
        }
        if (_undoAutoClearPolicyFlow.value != policy) {
            _undoAutoClearPolicyFlow.value = policy
        }
        updateUiState { current ->
            when {
                cleared -> current.copy(
                    undoAutoClearPolicy = policy,
                    undoBufferCount = 0,
                    lastDeletedPreview = null
                )
                current.undoAutoClearPolicy != policy -> current.copy(
                    undoAutoClearPolicy = policy
                )
                else -> current
            }
        }
    }

    /**
     * Verifies whether the undo buffer has exceeded its configured auto-clear duration.
     * Safe to invoke on IME show, undo tap, or undo push without blocking typing.
     */
    fun checkUndoExpiration(): Boolean {
        if (!undoEnabled) return false
        val now = clockMillis()
        val expired = synchronized(undoLock) {
            val expiredNow = isUndoExpiredLocked(now)
            if (expiredNow) {
                clearUndoStackLocked()
            } else if (undoStack.isNotEmpty()) {
                scheduleUndoAutoClearLocked(now)
            }
            expiredNow
        }
        if (expired) {
            updateUiState { it.copy(undoBufferCount = 0, lastDeletedPreview = null) }
        }
        return expired
    }

    /**
     * Lifecycle hook when the IME window is shown: clears expired undo items and expired
     * quick-paste chips, invalidates stale preceding text cache, and warms cache off Main Thread.
     */
    fun onImeShown(autoCapEnabled: Boolean, initialSelEnd: Int = -1) {
        checkUndoExpiration()
        pruneExpiredClipChips()
        selectionTracker.reset(initialSelEnd)
        invalidateTextCache()
        warmTextCacheAsync(autoCapEnabled)
    }

    /**
     * Lifecycle hook when the IME window finishes or loses focus: cancels transient jobs,
     * ends active bridge gesture sessions, expires stale chips, flushes any active backspace
     * repeat batch, and clears transient incognito clips cleanly.
     */
    fun onImeFinished(isIncognito: Boolean = isIncognitoActive) {
        backspaceHoldJob?.cancel()
        backspaceHoldJob = null
        predictionWorker?.cancel()
        predictionWorker = null
        predictionRequests.tryReceive() // drop any queued request
        predictionsInvalidated = true   // force a fresh prediction pass on next show
        glideScoringJob?.cancel()
        glideScoringJob = null
        glideCommitJob?.cancel()
        glideCommitJob = null
        highlightResetJob?.cancel()
        highlightResetJob = null
        removedNoticeJob?.cancel()
        removedNoticeJob = null
        cacheWarmJob?.cancel()
        cacheWarmJob = null
        externalRefreshJob?.cancel()
        externalRefreshJob = null
        chipPrepJob?.cancel()
        chipPrepJob = null
        snippetPrepJob?.cancel()
        snippetPrepJob = null

        synchronized(glideThrottleLock) {
            pendingGlideGeometry = null
            pendingGlideSnapshot = null
            glideDirty = false
        }
        bridge.endCursorMoveSession()
        bridge.endSelectionSwipeSession()

        isBackspaceHoldActive = false
        didHoldActionTrigger = false
        swipeSelectActive = false
        swipeSelectedUtf16Length = 0
        swipeLastGraphemeCount = 0
        lastGlideSwapLength = 0
        lastScoredGlidePointCount = 0
        if (_isBackspaceRepeatingFlow.value) {
            _isBackspaceRepeatingFlow.value = false
        }
        flushPendingBackspaceUndo()
        updateUiState { current ->
            if (current.isGliding ||
                current.isWordDeleteHighlight ||
                current.swipeSelectedCharCount != 0 ||
                current.isSpacebarCursorActive ||
                current.cursorDeltaIndicator != 0 ||
                current.removedPredictionNotice != null
            ) {
                current.copy(
                    isGliding = false,
                    isWordDeleteHighlight = false,
                    swipeSelectedCharCount = 0,
                    isSpacebarCursorActive = false,
                    cursorDeltaIndicator = 0,
                    removedPredictionNotice = null
                )
            } else {
                current
            }
        }

        val now = clockMillis()
        synchronized(clipDismissLock) {
            clipExpirationJob?.cancel()
            clipExpirationJob = null
            pruneDismissedRecordsLocked(now)
            val current = _clipChips.value
            val remaining = current.filterNot { model ->
                val clip = model.entity
                isClipExpiredLocked(clip, now) || (isIncognito && clip.id < 0L)
            }
            if (remaining.size != current.size) {
                _clipChips.value = remaining
            }
            if (isIncognito) {
                latestSourceClips = latestSourceClips.filterNot { it.id < 0L }
                val iterator = dismissedClipRecords.entries.iterator()
                while (iterator.hasNext()) {
                    if (iterator.next().value.isIncognitoTransient) {
                        iterator.remove()
                    }
                }
            }
        }
    }

    /**
     * Full controller teardown when the owning IME Service or host view is destroyed.
     */
    fun destroy() {
        onImeFinished(isIncognito = isIncognitoActive)
        undoAutoClearJob?.cancel()
        undoAutoClearJob = null
        settingsBindJob?.cancel()
        settingsBindJob = null
        adaptiveLoadJob?.cancel()
        adaptiveLoadJob = null
        predictionEngine.dictionary.cancelPendingTasks()
        recentEmojiStore.cancelPendingTasks()
        // Phase 4: end the conflated prediction channel so a late worker can never outlive the controller.
        predictionRequests.close()
    }

    /**
     * Commits a tapped quick-paste chip into the active InputConnection while leaving the
     * system clipboard and saved clipboard history untouched, immediately dismissing the chip
     * and suppressing immediate re-surfacing until a genuinely newer clip is copied.
     */
    fun onClipChipTap(clip: ClipboardEntity, autoCapEnabled: Boolean) {
        pasteText(clip.content, autoCapEnabled)
        dismissClipChip(clip)
    }

    /**
     * Dismisses a quick-paste chip from the top bar and remembers its content hash + timestamp
     * so identical stale clipboard emissions do not re-surface the already-consumed chip.
     */
    fun dismissClipChip(clip: ClipboardEntity) {
        val now = clockMillis()
        synchronized(clipDismissLock) {
            recordClipDismissedLocked(clip, now)
            val current = _clipChips.value
            val remaining = current.filterNot { matchesClip(it.entity, clip) }
            if (remaining.size != current.size) {
                _clipChips.value = remaining
            }
            scheduleClipExpirationLocked(remaining.map { it.entity }, now)
        }
    }

    /**
     * Removes any transient quick-paste chips whose TTL or explicit retention has elapsed.
     */
    fun pruneExpiredClipChips() {
        val now = clockMillis()
        synchronized(clipDismissLock) {
            pruneDismissedRecordsLocked(now)
            val current = _clipChips.value
            if (current.isEmpty()) {
                clipExpirationJob?.cancel()
                clipExpirationJob = null
                return
            }
            val remaining = current.filterNot { isClipExpiredLocked(it.entity, now) }
            if (remaining.size != current.size) {
                _clipChips.value = remaining
            }
            scheduleClipExpirationLocked(remaining.map { it.entity }, now)
        }
    }

    /**
     * Precomputes clipboard chip display models off the Main Thread (Dispatchers.Default)
     * while filtering out already-consumed/dismissed items and TTL-expired transient chips.
     */
    fun updateClipboardChipsAsync(clips: List<ClipboardEntity>) {
        synchronized(clipDismissLock) {
            latestSourceClips = clips
        }
        chipPrepJob?.cancel()
        chipPrepJob = scope.launch(computeDispatcher) {
            val now = clockMillis()
            val candidateClips = synchronized(clipDismissLock) {
                filterActiveClipsLocked(clips, now).take(MAX_RECENT_CLIP_CHIPS)
            }
            val prepared = candidateClips.map { clip ->
                ClipChipUiModel(
                    entity = clip,
                    previewText = clip.content.replace('\n', ' ').take(24),
                    category = ClipboardCategory.fromWire(clip.category),
                    isTabletSource = clip.deviceType == DeviceType.TABLET.wireValue
                )
            }
            synchronized(clipDismissLock) {
                // Re-verify against any tap/dismiss that occurred while mapping on computeDispatcher
                val finalModels = prepared.filterNot { model ->
                    isClipSuppressedOrExpiredLocked(model.entity, now)
                }
                _clipChips.value = finalModels
                scheduleClipExpirationLocked(finalModels.map { it.entity }, now)
            }
        }
    }

    /**
     * Extracts template variables and applies optional search filtering off the Main Thread
     * (Dispatchers.Default) to avoid regex/allocation spikes while typing.
     */
    fun updateSnippetsIndexAsync(snippets: List<SnippetEntity>, query: String = "") {
        snippetPrepJob?.cancel()
        snippetPrepJob = scope.launch(computeDispatcher) {
            val indexed = snippets.map { snippet ->
                IndexedSnippetUiModel(
                    snippet = snippet,
                    variables = ClipboardCategorizer.extractTemplateVariables(snippet.body)
                )
            }
            _indexedSnippets.value = indexed
            _filteredSnippets.value = applySnippetFilter(indexed, query)
        }
    }

    /**
     * Filters pre-indexed snippets off the Main Thread.
     */
    fun filterSnippetsAsync(query: String) {
        val currentIndexed = _indexedSnippets.value
        snippetPrepJob?.cancel()
        snippetPrepJob = scope.launch(computeDispatcher) {
            _filteredSnippets.value = applySnippetFilter(currentIndexed, query)
        }
    }

    /**
     * Offloads background clipboard/history maintenance tasks to Dispatchers.IO
     * so active typing never competes with storage or sync IPC.
     */
    fun dispatchHistoryUpdateAsync(block: suspend () -> Unit) {
        scope.launch(ioDispatcher) {
            block()
        }
    }

    /**
     * Marks the in-memory preceding text cache stale (for example, after an external cursor jump
     * or switching target editor fields).
     */
    fun invalidateTextCache() {
        synchronized(cacheLock) {
            cacheEpoch++
            isCacheValid = false
            cacheMayBeTruncated = false
            possiblyHasSelection = true
            precedingTextCache.setLength(0)
        }
        predictionsInvalidated = true
    }

    /**
     * Warms the preceding text cache: the Binder read happens on [ioDispatcher], then the result is
     * installed and auto-capitalization / predictions are refreshed on Main so UI state keeps a
     * single writer thread.
     */
    fun warmTextCacheAsync(autoCapEnabled: Boolean) {
        cacheWarmJob?.cancel()
        val epochAtStart = synchronized(cacheLock) { cacheEpoch }
        cacheWarmJob = scope.launch(ioDispatcher) {
            val snapshot = bridge.getTextBeforeCursor(MAX_TEXT_CACHE_CHARS)
            withContext(mainDispatcher) {
                val installed = synchronized(cacheLock) {
                    if (cacheEpoch != epochAtStart) {
                        // A keystroke, invalidation or hydrate happened during the Binder read: snapshot is stale.
                        false
                    } else {
                        precedingTextCache.setLength(0)
                        precedingTextCache.append(snapshot)
                        isCacheValid = true
                        cacheMayBeTruncated = snapshot.length >= MAX_TEXT_CACHE_CHARS
                        possiblyHasSelection = true
                        true
                    }
                }
                if (!installed) return@withContext
                predictionsInvalidated = true
                if (autoCapEnabled && _state.value.shiftMode != ShiftMode.CAPS_LOCK) {
                    val shouldCap = shouldAutoCapitalize(snapshot)
                    updateUiState {
                        it.copy(shiftMode = if (shouldCap) ShiftMode.SHIFT_ONCE else ShiftMode.LOWERCASE)
                    }
                }
                refreshPredictionsAsync(autoCapEnabled)
            }
        }
    }

    /**
     * Phase 3: call from InputMethodService.onUpdateSelection (Main thread). Own edits are recognised by
     * [SelectionTracker]; anything else (tap-to-move cursor, app-side edit, paste elsewhere) invalidates the
     * preceding-text cache and, after a short debounce, re-warms it off Main.
     */
    fun onSystemSelectionUpdate(newSelStart: Int, newSelEnd: Int, autoCapEnabled: Boolean) {
        val external = selectionTracker.onSystemSelection(newSelStart, newSelEnd)
        if (newSelStart >= 0 && newSelEnd >= 0 && newSelStart != newSelEnd) {
            synchronized(cacheLock) { possiblyHasSelection = true }
        }
        if (!external) return
        invalidateTextCache()
        externalRefreshJob?.cancel()
        externalRefreshJob = scope.launch {
            delay(EXTERNAL_SELECTION_REFRESH_DEBOUNCE_MS)
            warmTextCacheAsync(autoCapEnabled)
        }
    }

    /**
     * Phase 3: forces incognito semantics (no learning, no recents) while a private field is focused,
     * without the exit side effects of [setIncognitoMode].
     */
    fun setForcedIncognito(forced: Boolean) {
        if (forcedIncognito == forced) return
        forcedIncognito = forced
        predictionsInvalidated = true
    }

    /**
     * Hydrates the preceding text cache from the bridge once and syncs auto-capitalization
     * and word predictions.
     */
    fun syncAutoCapitalization(autoCapEnabled: Boolean) {
        finishPendingBackspaceRepeatSessionIfActive()
        val before = hydratePrecedingTextCacheFromBridge(64)
        if (autoCapEnabled && _state.value.shiftMode != ShiftMode.CAPS_LOCK) {
            val shouldCap = shouldAutoCapitalize(before)
            updateUiState {
                it.copy(shiftMode = if (shouldCap) ShiftMode.SHIFT_ONCE else ShiftMode.LOWERCASE)
            }
        }
        refreshPredictionsAsync(autoCapEnabled)
    }

    fun onKeyTap(
        rawLabel: String,
        autoCapEnabled: Boolean,
        isIncognito: Boolean = effectiveIncognito
    ): String {
        finishPendingBackspaceRepeatSessionIfActive()
        lastGlideSwapLength = 0
        val currentState = _state.value
        val charToInsert = if (currentState.layer == KeyboardLayer.ALPHA &&
            rawLabel.length == 1 &&
            rawLabel[0].isLetter()
        ) {
            when (currentState.shiftMode) {
                ShiftMode.LOWERCASE -> rawLabel.lowercase()
                ShiftMode.SHIFT_ONCE, ShiftMode.CAPS_LOCK -> rawLabel.uppercase()
            }
        } else {
            rawLabel
        }

        // Learn word before punctuation / whitespace boundary if applicable
        if (charToInsert.length == 1 && isWordBoundaryChar(charToInsert[0])) {
            learnCompletedWordFromCache(isIncognito)
        }

        // Commit FIRST so the vibrator Binder call can never delay the character
        bridge.commitText(charToInsert)
        emitHaptic(1.0f)
        appendToPrecedingCache(charToInsert)

        if (currentState.layer == KeyboardLayer.ALPHA) {
            if (currentState.shiftMode == ShiftMode.SHIFT_ONCE) {
                updateUiState { it.copy(shiftMode = ShiftMode.LOWERCASE) }
            }
            if (charToInsert == " " || charToInsert == "\n") {
                syncAutoCapitalizationFromCache(autoCapEnabled)
            }
        }
        refreshPredictionsAsync(autoCapEnabled)
        return charToInsert
    }

    /**
     * Fast path for iPad-style pull-down / flick-to-type on Q–P keys:
     * immediately replaces the tentative ACTION_DOWN letter with the mapped digit (1–0)
     * before finger release without waiting on any long-press timer.
     */
    fun onKeyFlickAlternate(
        replacedText: String,
        alternateText: String,
        autoCapEnabled: Boolean,
        isIncognito: Boolean = effectiveIncognito
    ) {
        commitAlternateKeyReplacement(
            replacedText = replacedText,
            alternateText = alternateText,
            hapticMultiplier = 0.95f,
            autoCapEnabled = autoCapEnabled,
            isIncognito = isIncognito
        )
    }

    /**
     * Long-press fallback on Q–P keys: atomically replaces the tentative letter committed
     * on ACTION_DOWN with its mapped digit (1–0) without leaving an unwanted character behind.
     */
    fun onKeyLongPressAlternate(
        replacedText: String,
        alternateText: String,
        autoCapEnabled: Boolean,
        isIncognito: Boolean = effectiveIncognito
    ) {
        commitAlternateKeyReplacement(
            replacedText = replacedText,
            alternateText = alternateText,
            hapticMultiplier = 1.15f,
            autoCapEnabled = autoCapEnabled,
            isIncognito = isIncognito
        )
    }

    private fun commitAlternateKeyReplacement(
        replacedText: String,
        alternateText: String,
        hapticMultiplier: Float,
        autoCapEnabled: Boolean,
        isIncognito: Boolean
    ) {
        lastGlideSwapLength = 0
        bridge.replaceTextBeforeCursor(replacedText.length, alternateText)
        emitHaptic(hapticMultiplier)
        removeFromPrecedingCacheTail(replacedText.length)
        appendToPrecedingCache(alternateText)

        if (alternateText.length == 1 && isWordBoundaryChar(alternateText[0])) {
            learnCompletedWordFromCache(isIncognito)
        }
        if (autoCapEnabled && _state.value.shiftMode == ShiftMode.SHIFT_ONCE) {
            syncAutoCapitalizationFromCache(autoCapEnabled)
        }
        refreshPredictionsAsync(autoCapEnabled)
    }

    /**
     * Commits a fast burst-repeat character triggered by the hold-and-pull-down gesture.
     */
    fun onKeyBurstRepeatStep(
        rawLabel: String,
        autoCapEnabled: Boolean,
        isIncognito: Boolean = effectiveIncognito
    ) {
        lastGlideSwapLength = 0
        val currentState = _state.value
        val charToInsert = if (currentState.layer == KeyboardLayer.ALPHA &&
            rawLabel.length == 1 &&
            rawLabel[0].isLetter()
        ) {
            when (currentState.shiftMode) {
                ShiftMode.LOWERCASE -> rawLabel.lowercase()
                ShiftMode.SHIFT_ONCE, ShiftMode.CAPS_LOCK -> rawLabel.uppercase()
            }
        } else {
            rawLabel
        }

        if (charToInsert.length == 1 && isWordBoundaryChar(charToInsert[0])) {
            learnCompletedWordFromCache(isIncognito)
        }
        bridge.commitText(charToInsert)
        emitHaptic(0.35f)
        appendToPrecedingCache(charToInsert)

        if (currentState.layer == KeyboardLayer.ALPHA && currentState.shiftMode == ShiftMode.SHIFT_ONCE) {
            updateUiState { it.copy(shiftMode = ShiftMode.LOWERCASE) }
        }
        refreshPredictionsAsync(autoCapEnabled)
    }

    fun onEnterTap(
        autoCapEnabled: Boolean,
        isIncognito: Boolean = effectiveIncognito
    ) {
        finishPendingBackspaceRepeatSessionIfActive()
        lastGlideSwapLength = 0
        learnCompletedWordFromCache(isIncognito)
        bridge.performEnterAction()
        emitHaptic(1.1f)
        appendToPrecedingCache("\n")
        if (autoCapEnabled && _state.value.shiftMode != ShiftMode.CAPS_LOCK) {
            syncAutoCapitalizationFromCache(autoCapEnabled)
        }
        refreshPredictionsAsync(autoCapEnabled)
    }

    fun onShiftTap(lastTapMillis: Long, nowMillis: Long): Long {
        val isDoubleTap = (nowMillis - lastTapMillis) < 320L
        updateUiState { current ->
            val next = when {
                isDoubleTap -> ShiftMode.CAPS_LOCK
                current.shiftMode == ShiftMode.LOWERCASE -> ShiftMode.SHIFT_ONCE
                else -> ShiftMode.LOWERCASE
            }
            current.copy(shiftMode = next)
        }
        emitHaptic(1.0f)
        refreshPredictionsAsync(autoCapEnabled = true)
        return nowMillis
    }

    fun toggleSymbolsLayer() {
        updateUiState {
            val next = if (it.layer == KeyboardLayer.ALPHA) KeyboardLayer.SYMBOLS_1 else KeyboardLayer.ALPHA
            previousTypingLayer = next
            it.copy(layer = next)
        }
        emitHaptic(1.0f)
    }

    fun cycleSymbolSubLayer() {
        updateUiState {
            val next = if (it.layer == KeyboardLayer.SYMBOLS_1) KeyboardLayer.SYMBOLS_2 else KeyboardLayer.SYMBOLS_1
            previousTypingLayer = next
            it.copy(layer = next)
        }
        emitHaptic(1.0f)
    }

    fun toggleEmojiLayer() {
        updateUiState { current ->
            if (current.layer == KeyboardLayer.EMOJI) {
                val restore = if (previousTypingLayer == KeyboardLayer.EMOJI) KeyboardLayer.ALPHA else previousTypingLayer
                current.copy(layer = restore)
            } else {
                previousTypingLayer = current.layer
                current.copy(layer = KeyboardLayer.EMOJI)
            }
        }
        emitHaptic(1.0f)
    }

    fun openTypingLayerFromEmoji() {
        updateUiState { current ->
            val restore = if (previousTypingLayer == KeyboardLayer.EMOJI) KeyboardLayer.ALPHA else previousTypingLayer
            current.copy(layer = restore)
        }
        emitHaptic(1.0f)
    }

    fun onEmojiTap(
        emoji: String,
        autoCapEnabled: Boolean,
        isIncognito: Boolean = effectiveIncognito
    ) {
        finishPendingBackspaceRepeatSessionIfActive()
        lastGlideSwapLength = 0
        bridge.commitText(emoji)
        emitHaptic(0.95f)
        appendToPrecedingCache(emoji)
        recentEmojiStore.recordEmoji(emoji, isIncognito = isIncognito, scope = scope)
        syncAutoCapitalizationFromCache(autoCapEnabled)
        refreshPredictionsAsync(autoCapEnabled)
    }

    /**
     * Evaluates an incoming text payload (clipboard or notification) for a 4–8 digit OTP
     * strictly in memory. Never persists OTPs to disk, Room, or PredictionEngine.
     */
    fun publishOtpCandidate(rawText: String, source: OtpSource): String? {
        val code = OtpExtractor.extract(rawText) ?: return null
        otpSessionStore.publishOtp(code = code, source = source)
        return code
    }

    /**
     * Commits the active detected OTP directly to the target InputConnection, clears the chip
     * immediately after pasting, and never learns or records the OTP in user dictionaries.
     */
    fun onOtpTap(
        autoCapEnabled: Boolean,
        isIncognito: Boolean = effectiveIncognito
    ) {
        val otp = detectedOtp.value ?: return
        finishPendingBackspaceRepeatSessionIfActive()
        lastGlideSwapLength = 0
        bridge.commitText(otp.code)
        emitHaptic(1.0f)
        if (!isIncognito) {
            appendToPrecedingCache(otp.code)
        } else {
            invalidateTextCache()
        }
        otpSessionStore.clearOtp()
        syncAutoCapitalizationFromCache(autoCapEnabled)
        refreshPredictionsAsync(autoCapEnabled)
    }

    fun dismissOtp() {
        emitHaptic(0.65f)
        otpSessionStore.clearOtp()
    }

    fun onPredictionTap(
        prediction: WordPrediction,
        autoCapEnabled: Boolean,
        isIncognito: Boolean = effectiveIncognito
    ) {
        finishPendingBackspaceRepeatSessionIfActive()
        if (lastGlideSwapLength > 0) {
            val prefixSpace = if (lastGlideSwapPrefixSpace) " " else ""
            val replacement = "$prefixSpace${prediction.displayWord} "
            bridge.replaceTextBeforeCursor(lastGlideSwapLength, replacement)
            emitHaptic(0.95f)
            removeFromPrecedingCacheTail(lastGlideSwapLength)
            appendToPrecedingCache(replacement)
            lastGlideSwapLength = replacement.length

            recordCommittedWordAsync(
                word = prediction.word,
                previousWord = lastGlideSwapPrevWord,
                isIncognito = isIncognito,
                contextWords = lastGlideSwapContextWords
            )

            if (_state.value.shiftMode == ShiftMode.SHIFT_ONCE) {
                updateUiState { it.copy(shiftMode = ShiftMode.LOWERCASE) }
            }
            syncAutoCapitalizationFromCache(autoCapEnabled)
            return
        }

        val tail = getCachedTextBeforeCursor(PREDICTION_CONTEXT_CHARS)
        val ctx = PredictionEngine.extractContext(tail)

        if (ctx.currentPrefix.isNotEmpty()) {
            bridge.deleteSurroundingTextFast(ctx.currentPrefix.length, 0, checkSelection = possiblyHasSelection)
            removeFromPrecedingCacheTail(ctx.currentPrefix.length)
        }

        val textToCommit = "${prediction.displayWord} "
        bridge.commitText(textToCommit)
        emitHaptic(0.95f)
        appendToPrecedingCache(textToCommit)

        recordCommittedWordAsync(
            word = prediction.word,
            previousWord = ctx.previousWord,
            isIncognito = isIncognito,
            contextWords = ctx.contextWords
        )

        if (_state.value.shiftMode == ShiftMode.SHIFT_ONCE) {
            updateUiState { it.copy(shiftMode = ShiftMode.LOWERCASE) }
        }
        syncAutoCapitalizationFromCache(autoCapEnabled)
        refreshPredictionsAsync(autoCapEnabled)
    }

    /**
     * Begins a glide typing gesture: removes the tentative ACTION_DOWN character so
     * no stray letter remains, captures sentence/bigram context, and primes live candidate scoring.
     */
    fun onGlideStart(
        replacedInitialText: String,
        autoCapEnabled: Boolean
    ) {
        synchronized(glideThrottleLock) {
            pendingGlideGeometry = null
            pendingGlideSnapshot = null
            glideDirty = false
            lastGlideDispatchMs = Long.MIN_VALUE / 4
        }
        glideScoringJob?.cancel()
        glideCommitJob?.cancel()
        lastGlideSwapLength = 0
        lastScoredGlidePointCount = 0

        val startedUpper = replacedInitialText.firstOrNull()?.isUpperCase() == true
        if (replacedInitialText.isNotEmpty()) {
            bridge.deleteSurroundingTextFast(replacedInitialText.length, 0, checkSelection = false)
            removeFromPrecedingCacheTail(replacedInitialText.length)
        }

        val tail = getCachedTextBeforeCursor(PREDICTION_CONTEXT_CHARS)
        val ctx = PredictionEngine.extractContext(tail)
        glidePreviousWord = ctx.previousWord
        glideContextWords = ctx.contextWords
        glideAllCaps = _state.value.shiftMode == ShiftMode.CAPS_LOCK
        glideCapitalizeFirst = glideAllCaps || startedUpper || (autoCapEnabled && ctx.isSentenceStart)

        if (startedUpper && _state.value.shiftMode == ShiftMode.LOWERCASE) {
            updateUiState { it.copy(shiftMode = ShiftMode.SHIFT_ONCE, isGliding = true) }
        } else {
            updateUiState { it.copy(isGliding = true) }
        }
        emitHaptic(0.55f)
    }

    /**
     * Updates candidate predictions asynchronously on [computeDispatcher] while the user
     * glides across letter keys, coalescing 120Hz touch moves onto a steady cadence so
     * scoring never starves or churns allocations on the Main Thread.
     */
    fun onGlideTrajectoryUpdate(
        geometry: GlideKeyboardGeometry,
        points: List<GlidePoint>,
        autoCapEnabled: Boolean
    ) {
        if (points.size < 2) return
        val snapshot = ArrayList(points)
        val shouldLaunch = synchronized(glideThrottleLock) {
            if (glideScoringJob?.isActive == true) {
                pendingGlideGeometry = geometry
                pendingGlideSnapshot = snapshot
                glideDirty = true
                false
            } else {
                pendingGlideGeometry = geometry
                pendingGlideSnapshot = snapshot
                glideDirty = true
                true
            }
        }
        if (!shouldLaunch) return

        val prevWord = glidePreviousWord
        val capFirst = glideCapitalizeFirst
        val allCaps = glideAllCaps
        glideScoringJob = scope.launch(computeDispatcher) {
            while (true) {
                var currGeom: GlideKeyboardGeometry? = null
                var currPts: List<GlidePoint>? = null
                synchronized(glideThrottleLock) {
                    if (glideDirty && pendingGlideGeometry != null && pendingGlideSnapshot != null) {
                        currGeom = pendingGlideGeometry
                        currPts = pendingGlideSnapshot
                        pendingGlideGeometry = null
                        pendingGlideSnapshot = null
                        glideDirty = false
                    }
                }
                val geom = currGeom ?: break
                val pts = currPts ?: break

                val sinceLastMs = clockMillis() - lastGlideDispatchMs
                if (sinceLastMs in 0 until GLIDE_SCORING_INTERVAL_MS) {
                    delay(GLIDE_SCORING_INTERVAL_MS - sinceLastMs)
                    synchronized(glideThrottleLock) {
                        if (glideDirty && pendingGlideGeometry != null && pendingGlideSnapshot != null) {
                            currGeom = pendingGlideGeometry
                            currPts = pendingGlideSnapshot
                            pendingGlideGeometry = null
                            pendingGlideSnapshot = null
                            glideDirty = false
                        }
                    }
                }

                val evalGeom = currGeom ?: geom
                val evalPts = currPts ?: pts
                lastGlideDispatchMs = clockMillis()
                val ranked = glideTypingEngine.rankCandidates(
                    geometry = evalGeom,
                    trajectory = evalPts,
                    previousWord = prevWord,
                    capitalizeFirst = capFirst,
                    allCaps = allCaps,
                    limit = MAX_PREDICTIONS
                )
                lastScoredGlidePointCount = evalPts.size
                if (ranked.isNotEmpty()) {
                    _predictions.value = ranked
                }

                val hasPending = synchronized(glideThrottleLock) { glideDirty }
                if (!hasPending) break
            }
        }
    }

    /**
     * Finalizes the glide gesture on finger release: evaluates the complete trajectory off the
     * Main Thread (reusing pre-scored results when current), commits the top candidate cleanly
     * into [InputConnection] ON THE MAIN THREAD, records adaptive frequency/bigrams off-main
     * (unless [isIncognito]), and keeps alternate candidates available for instant 1-tap swap
     * in the suggestion strip.
     */
    fun onGlideComplete(
        geometry: GlideKeyboardGeometry,
        points: List<GlidePoint>,
        autoCapEnabled: Boolean,
        isIncognito: Boolean = effectiveIncognito
    ) {
        synchronized(glideThrottleLock) {
            pendingGlideGeometry = null
            pendingGlideSnapshot = null
            glideDirty = false
        }
        glideScoringJob?.cancel()
        glideCommitJob?.cancel()
        val snapshot = ArrayList(points)
        val prevWord = glidePreviousWord
        val capFirst = glideCapitalizeFirst
        val allCaps = glideAllCaps

        val cachedPredictions = _predictions.value
        if (lastScoredGlidePointCount == snapshot.size && cachedPredictions.isNotEmpty()) {
            commitGlideCandidates(
                ranked = cachedPredictions,
                previousWord = prevWord,
                autoCapEnabled = autoCapEnabled,
                isIncognito = isIncognito
            )
            return
        }

        glideCommitJob = scope.launch(computeDispatcher) {
            val ranked = glideTypingEngine.rankCandidates(
                geometry = geometry,
                trajectory = snapshot,
                previousWord = prevWord,
                capitalizeFirst = capFirst,
                allCaps = allCaps,
                limit = MAX_PREDICTIONS
            )
            // Ranking is off-main; the InputConnection commit + UI state must run on Main.
            // If this job is cancelled while ranking, withContext throws CancellationException
            // and no stray commit happens.
            withContext(mainDispatcher) {
                commitGlideCandidates(
                    ranked = ranked,
                    previousWord = prevWord,
                    autoCapEnabled = autoCapEnabled,
                    isIncognito = isIncognito
                )
            }
        }
    }

    fun onGlideCancel(autoCapEnabled: Boolean) {
        synchronized(glideThrottleLock) {
            pendingGlideGeometry = null
            pendingGlideSnapshot = null
            glideDirty = false
        }
        glideScoringJob?.cancel()
        glideCommitJob?.cancel()
        lastScoredGlidePointCount = 0
        lastGlideSwapLength = 0
        predictionsInvalidated = true
        updateUiState { it.copy(isGliding = false) }
        refreshPredictionsAsync(autoCapEnabled)
    }

    /**
     * MAIN THREAD ONLY. Commits the top glide candidate, then records the word off-main.
     */
    private fun commitGlideCandidates(
        ranked: List<WordPrediction>,
        previousWord: String?,
        autoCapEnabled: Boolean,
        isIncognito: Boolean
    ) {
        val top = ranked.firstOrNull()
        if (top == null) {
            updateUiState { it.copy(isGliding = false) }
            refreshPredictionsAsync(autoCapEnabled)
            return
        }

        val tail = readCacheTailForPrediction()
        val needsLeadingSpace = tail.isNotEmpty() && PredictionEngine.isWordChar(tail.last())
        val committedText = if (needsLeadingSpace) {
            " ${top.displayWord} "
        } else {
            "${top.displayWord} "
        }

        bridge.commitText(committedText)
        emitHaptic(0.95f)
        appendToPrecedingCache(committedText)
        pushToUndo(committedText) // still gated by undoEnabled inside pushToUndo

        val contextWords = glideContextWords
        recordCommittedWordAsync(
            word = top.word,
            previousWord = previousWord,
            isIncognito = isIncognito,
            contextWords = contextWords
        )

        lastGlideSwapLength = committedText.length
        lastGlideSwapPrefixSpace = needsLeadingSpace
        lastGlideSwapPrevWord = previousWord
        lastGlideSwapContextWords = contextWords
        lastScoredGlidePointCount = 0

        val nextShift = if (_state.value.shiftMode == ShiftMode.CAPS_LOCK) {
            ShiftMode.CAPS_LOCK
        } else {
            ShiftMode.LOWERCASE
        }
        updateUiState { it.copy(isGliding = false, shiftMode = nextShift) }
        _predictions.value = ranked
    }

    /**
     * Removes a learned word on [computeDispatcher] (it takes the dictionary lock), then hops
     * back to Main for the notice + prediction refresh.
     */
    fun onPredictionLongPressRemove(
        word: String,
        autoCapEnabled: Boolean = true,
        isIncognito: Boolean = effectiveIncognito
    ) {
        emitHaptic(0.75f)
        scope.launch(computeDispatcher) {
            val removed = predictionEngine.removeLearnedWord(
                word = word,
                isIncognito = isIncognito,
                scope = scope
            )
            withContext(mainDispatcher) {
                if (removed) {
                    predictionsInvalidated = true
                    removedNoticeJob?.cancel()
                    updateUiState { it.copy(removedPredictionNotice = word) }
                    removedNoticeJob = scope.launch {
                        delay(1600L)
                        updateUiState { it.copy(removedPredictionNotice = null) }
                    }
                }
                refreshPredictionsAsync(autoCapEnabled)
            }
        }
    }

    /**
     * MAIN THREAD ONLY. Cheap dedupe + enqueue; the actual ranking runs on the single
     * conflated prediction worker on [computeDispatcher].
     */
    fun refreshPredictionsAsync(autoCapEnabled: Boolean = true) {
        // Defer prediction recomputation during continuous Backspace repeat to avoid strip jitter
        if (_isBackspaceRepeatingFlow.value) return
        val tail = readCacheTailForPrediction()
        val shiftSnapshot = _state.value.shiftMode
        if (!predictionsInvalidated &&
            tail == lastPredictionTail &&
            shiftSnapshot == lastPredictionShift &&
            autoCapEnabled == lastPredictionAutoCap
        ) {
            return
        }
        lastPredictionTail = tail
        lastPredictionShift = shiftSnapshot
        lastPredictionAutoCap = autoCapEnabled
        predictionsInvalidated = false

        // currentWordPrefix kept for API compatibility; computed on Main from the cached tail
        // (same definition as PredictionEngine.extractContext(...).currentPrefix).
        val prefixNow = trailingWordPrefix(tail)
        if (_state.value.currentWordPrefix != prefixNow) {
            updateUiState { it.copy(currentWordPrefix = prefixNow) }
        }

        ensurePredictionWorker()
        predictionRequests.trySend(PredictionRequest(tail, shiftSnapshot, autoCapEnabled))
    }

    private fun ensurePredictionWorker() {
        if (predictionWorker?.isActive == true) return
        predictionWorker = scope.launch(computeDispatcher) {
            for (req in predictionRequests) {
                val ctx = PredictionEngine.extractContext(req.tail)
                val capitalizeFirst = req.autoCap &&
                    (ctx.isSentenceStart || req.shift != ShiftMode.LOWERCASE)
                val ranked = predictionEngine.predict(
                    prefix = ctx.currentPrefix,
                    previousWord = ctx.previousWord,
                    capitalizeFirst = capitalizeFirst,
                    limit = MAX_PREDICTIONS,
                    contextWords = ctx.contextWords,
                    paragraphContextWords = ctx.paragraphContextWords
                )
                // Don't overwrite live glide candidates / 1-tap alternates
                if (_isGlidingFlow.value) continue
                _predictions.value = ranked
            }
        }
    }

    private fun trailingWordPrefix(tail: String): String {
        var idx = tail.length
        while (idx > 0 && PredictionEngine.isWordChar(tail[idx - 1])) idx--
        return if (idx < tail.length) tail.substring(idx) else ""
    }

    fun onBackspacePressDown(autoCapEnabled: Boolean) {
        lastGlideSwapLength = 0
        didHoldActionTrigger = false
        swipeSelectActive = false
        swipeSelectedUtf16Length = 0
        swipeLastGraphemeCount = 0
        isBackspaceHoldActive = true
        if (_isBackspaceRepeatingFlow.value) {
            _isBackspaceRepeatingFlow.value = false
        }
        synchronized(backspaceSessionLock) {
            pendingBackspaceUndo.setLength(0)
            didWordHoldDeleteInSession = false
            didRepeatStepInSession = false
            lastHeldWordDeleted = null
        }

        backspaceHoldJob?.cancel()
        backspaceHoldJob = scope.launch {
            // Phase 1: 300-600 ms hold -> delete preceding word into batched session buffer (deferred undo/UI)
            delay(360L)
            if (swipeSelectActive || !isBackspaceHoldActive) return@launch
            didHoldActionTrigger = true
            _isBackspaceRepeatingFlow.value = true
            deletePrecedingWordDeferred()

            // Phase 2: Past 600 ms -> accelerated character deletion (10 chars/s -> 35 chars/s over 1.5s)
            // Batches undo and defers predictions/auto-cap/highlights until release to prevent UI jitter.
            delay(240L)
            val accelStart = System.currentTimeMillis()
            while (!swipeSelectActive && isBackspaceHoldActive) {
                val deleted = deleteSingleUnicodeCharDeferred()
                if (!deleted) break
                val elapsed = (System.currentTimeMillis() - accelStart).coerceAtLeast(0L)
                val progress = (elapsed.toFloat() / 1500f).coerceIn(0f, 1f)
                // Ramp from 10 chars/s (100ms) up to ~35 chars/s (~28ms)
                val rate = 10f + (25f * progress)
                val delayMs = (1000f / rate).roundToLong().coerceIn(28L, 100L)
                delay(delayMs)
            }
        }
    }

    fun onBackspaceRelease(autoCapEnabled: Boolean) {
        backspaceHoldJob?.cancel()
        backspaceHoldJob = null
        isBackspaceHoldActive = false
        if (_isBackspaceRepeatingFlow.value) {
            _isBackspaceRepeatingFlow.value = false
        }

        if (swipeSelectActive) {
            flushPendingBackspaceUndo()
            val selectedUtf16Count = swipeSelectedUtf16Length
            if (selectedUtf16Count > 0) {
                val selectedText = bridge.getSelectedText()
                    ?: getCachedTextBeforeCursor(selectedUtf16Count)
                if (selectedText.isNotEmpty()) {
                    // Delete active selection directly via commitText("", 1) inside bridge
                    bridge.deleteSurroundingTextFast(selectedText.length, 0, checkSelection = true)
                    removeFromPrecedingCacheTail(selectedText.length)
                    pushToUndo(selectedText)
                    triggerWordHighlight(selectedText)
                    emitHaptic(1.2f)
                } else {
                    bridge.clearSelectionToEnd()
                }
            } else {
                bridge.clearSelectionToEnd()
            }
            bridge.endSelectionSwipeSession()
            possiblyHasSelection = false
            swipeSelectActive = false
            swipeSelectedUtf16Length = 0
            swipeLastGraphemeCount = 0
            updateUiState { it.copy(swipeSelectedCharCount = 0) }
            syncAutoCapitalizationFromCache(autoCapEnabled)
            refreshPredictionsAsync(autoCapEnabled)
            return
        }

        if (!didHoldActionTrigger) {
            deleteSingleUnicodeChar(autoCapEnabled)
        } else {
            // Flush batched hold-to-repeat / turbo deletion ONCE on release (zero mid-hold jitter)
            val wordOnlyHold: Boolean
            val wordPreview: String?
            synchronized(backspaceSessionLock) {
                wordOnlyHold = didWordHoldDeleteInSession && !didRepeatStepInSession
                wordPreview = lastHeldWordDeleted
                didWordHoldDeleteInSession = false
                didRepeatStepInSession = false
                lastHeldWordDeleted = null
            }
            flushPendingBackspaceUndo()
            if (wordOnlyHold && !wordPreview.isNullOrEmpty()) {
                triggerWordHighlight(wordPreview)
            }
            syncAutoCapitalizationFromCache(autoCapEnabled)
            refreshPredictionsAsync(autoCapEnabled)
        }
        didHoldActionTrigger = false
    }

    /**
     * Swipe left from Backspace: selects characters one-by-one using live InputConnection
     * selection offsets (`setSelection(cursorPos - charCount, cursorPos)`); dragging back
     * to the right shrinks the selection smoothly or cancels deletion at 0.
     */
    fun onBackspaceSwipeHorizontal(
        accumulatedDragPx: Float,
        charStepWidthPx: Float,
        activationThresholdPx: Float = charStepWidthPx * 0.65f
    ) {
        val safeStepPx = charStepWidthPx.coerceAtLeast(1f)
        if (!swipeSelectActive && accumulatedDragPx < -activationThresholdPx) {
            backspaceHoldJob?.cancel()
            backspaceHoldJob = null
            isBackspaceHoldActive = false
            if (_isBackspaceRepeatingFlow.value) {
                _isBackspaceRepeatingFlow.value = false
            }
            flushPendingBackspaceUndo()
            swipeSelectActive = true
            bridge.beginSelectionSwipeSession()
        }
        if (!swipeSelectActive) return

        val desiredChars = if (accumulatedDragPx >= -safeStepPx * 0.35f) {
            0
        } else {
            ((-accumulatedDragPx) / safeStepPx).toInt().coerceIn(0, MAX_SWIPE_SELECT_CHARS)
        }

        if (desiredChars == swipeLastGraphemeCount) return

        if (desiredChars == 0) {
            swipeLastGraphemeCount = 0
            swipeSelectedUtf16Length = 0
            bridge.clearSelectionToEnd()
            possiblyHasSelection = false
            updateUiState { it.copy(swipeSelectedCharCount = 0) }
            emitHaptic(0.35f)
            return
        }

        val before = getCachedTextBeforeCursor(MAX_TEXT_CACHE_CHARS)
        val (graphemeCount, utf16Len) = computeLastNGraphemesLength(before, desiredChars)
        if (graphemeCount == swipeLastGraphemeCount && utf16Len == swipeSelectedUtf16Length) {
            return
        }

        swipeLastGraphemeCount = graphemeCount
        swipeSelectedUtf16Length = utf16Len
        if (utf16Len > 0) {
            bridge.setSelectionOffsets(before.length, utf16Len)
            possiblyHasSelection = true
            emitHaptic(0.45f)
        } else {
            bridge.clearSelectionToEnd()
            possiblyHasSelection = false
        }
        updateUiState { it.copy(swipeSelectedCharCount = graphemeCount) }
    }

    fun onUndoTap(autoCapEnabled: Boolean) {
        if (!undoEnabled) return
        lastGlideSwapLength = 0
        val now = clockMillis()
        var expired = false
        var poppedChunk: String? = null
        var remainingCount = 0
        synchronized(undoLock) {
            if (isUndoExpiredLocked(now)) {
                clearUndoStackLocked()
                expired = true
            } else {
                poppedChunk = undoStack.removeLastOrNull()
                remainingCount = undoStack.size
                if (poppedChunk != null) {
                    if (remainingCount == 0) {
                        lastUndoActivityMillis = 0L
                        undoAutoClearJob?.cancel()
                        undoAutoClearJob = null
                    } else {
                        lastUndoActivityMillis = now
                        scheduleUndoAutoClearLocked(now)
                    }
                }
            }
        }
        if (expired) {
            updateUiState { it.copy(undoBufferCount = 0, lastDeletedPreview = null) }
            return
        }
        val chunk = poppedChunk ?: return
        bridge.commitText(chunk)
        emitHaptic(1.0f)
        appendToPrecedingCache(chunk)
        updateUiState {
            it.copy(
                undoBufferCount = remainingCount,
                lastDeletedPreview = null
            )
        }
        syncAutoCapitalizationFromCache(autoCapEnabled)
        refreshPredictionsAsync(autoCapEnabled)
    }

    /**
     * Hold-and-pull-down on Backspace: immediately switches to rapid character-delete burst
     * without waiting for the standard 600ms long-hold ramp. Batches undo & defers predictions
     * until [onBackspaceRelease] to eliminate repeat-tick UI jitter.
     */
    fun onBackspaceTurboPullDownStep(autoCapEnabled: Boolean): Boolean {
        backspaceHoldJob?.cancel()
        backspaceHoldJob = null
        didHoldActionTrigger = true
        if (!_isBackspaceRepeatingFlow.value) {
            _isBackspaceRepeatingFlow.value = true
        }
        return deleteSingleUnicodeCharDeferred()
    }

    /**
     * Hold-and-pull-down on Spacebar: accepts the top prediction immediately when available,
     * otherwise inserts a space. Returns the accepted display word or null.
     */
    fun onSpacebarPullDownQuickAction(
        autoCapEnabled: Boolean,
        isIncognito: Boolean = effectiveIncognito
    ): String? {
        val topPrediction = _predictions.value.firstOrNull()
        if (topPrediction != null) {
            onPredictionTap(
                prediction = topPrediction,
                autoCapEnabled = autoCapEnabled,
                isIncognito = isIncognito
            )
            return topPrediction.displayWord
        }
        onSpacebarTapCommit(autoCapEnabled = autoCapEnabled, isIncognito = isIncognito)
        return null
    }

    fun onSpacebarTouchDown() {
        emitHaptic(0.85f)
    }

    fun onSpacebarTapCommit(
        autoCapEnabled: Boolean,
        isIncognito: Boolean = effectiveIncognito
    ) {
        finishPendingBackspaceRepeatSessionIfActive()
        lastGlideSwapLength = 0
        val currentState = _state.value
        learnCompletedWordFromCache(isIncognito)
        bridge.commitText(" ")
        appendToPrecedingCache(" ")

        if (currentState.layer == KeyboardLayer.ALPHA) {
            if (currentState.shiftMode == ShiftMode.SHIFT_ONCE) {
                updateUiState { it.copy(shiftMode = ShiftMode.LOWERCASE) }
            }
            syncAutoCapitalizationFromCache(autoCapEnabled)
        }
        refreshPredictionsAsync(autoCapEnabled)
    }

    fun onSpacebarDragStart() {
        lastGlideSwapLength = 0
        bridge.beginCursorMoveSession()
        updateUiState { it.copy(isSpacebarCursorActive = true, cursorDeltaIndicator = 0) }
    }

    fun onSpacebarCursorStep(steps: Int) {
        if (steps == 0) return
        val moved = bridge.moveCursorBy(steps)
        if (moved) {
            emitHaptic(0.45f)
            updateUiState { it.copy(cursorDeltaIndicator = it.cursorDeltaIndicator + steps) }
        }
    }

    fun onSpacebarDragEnd(autoCapEnabled: Boolean) {
        bridge.endCursorMoveSession()
        updateUiState { it.copy(isSpacebarCursorActive = false, cursorDeltaIndicator = 0) }
        invalidateTextCache()
        syncAutoCapitalization(autoCapEnabled)
    }

    fun pasteText(text: String, autoCapEnabled: Boolean) {
        finishPendingBackspaceRepeatSessionIfActive()
        lastGlideSwapLength = 0
        bridge.commitText(text)
        emitHaptic(1.0f)
        appendToPrecedingCache(text)
        syncAutoCapitalizationFromCache(autoCapEnabled)
        refreshPredictionsAsync(autoCapEnabled)
    }

    private fun learnCompletedWordFromCache(isIncognito: Boolean) {
        if (isIncognito) return
        val tail = readCacheTailForPrediction()
        if (tail.isEmpty()) return
        scope.launch(computeDispatcher) {
            val ctx = PredictionEngine.extractContext(tail)
            if (ctx.currentPrefix.isNotEmpty()) {
                predictionEngine.recordCommittedWord(
                    word = ctx.currentPrefix,
                    previousWord = ctx.previousWord,
                    isIncognito = false,
                    scope = scope,
                    contextWords = ctx.contextWords
                )
                predictionsInvalidated = true
            }
        }
    }

    /**
     * Records a committed word on [computeDispatcher] so the dictionary lock is never taken on Main.
     * No-op in incognito mode (matches UserDictionary.recordWord).
     */
    private fun recordCommittedWordAsync(
        word: String,
        previousWord: String?,
        isIncognito: Boolean,
        contextWords: List<String>
    ) {
        if (isIncognito) return
        scope.launch(computeDispatcher) {
            predictionEngine.recordCommittedWord(
                word = word,
                previousWord = previousWord,
                isIncognito = false,
                scope = scope,
                contextWords = contextWords
            )
            predictionsInvalidated = true
        }
    }

    private fun readCacheTailForPrediction(): String {
        synchronized(cacheLock) {
            if (!isCacheValid) return ""
            val len = precedingTextCache.length
            val start = (len - PREDICTION_CONTEXT_CHARS).coerceAtLeast(0)
            return precedingTextCache.substring(start, len)
        }
    }

    private fun isWordBoundaryChar(ch: Char): Boolean {
        return ch.isWhitespace() || ch == '.' || ch == ',' || ch == '!' ||
            ch == '?' || ch == ';' || ch == ':' || ch == ')' || ch == ']' || ch == '"'
    }

    private fun deleteSingleUnicodeChar(autoCapEnabled: Boolean): Boolean {
        if (possiblyHasSelection) {
            val selected = bridge.getSelectedText()
            if (!selected.isNullOrEmpty()) {
                bridge.deleteSurroundingTextFast(1, 0, checkSelection = true)
                invalidateTextCache()
                possiblyHasSelection = false
                pushToUndo(selected)
                emitHaptic(0.9f)
                syncAutoCapitalizationFromCache(autoCapEnabled)
                refreshPredictionsAsync(autoCapEnabled)
                return true
            }
            possiblyHasSelection = false
        }

        val before = getCachedTextBeforeCursor(16)
        if (before.isEmpty()) return false
        val charCount = lastGraphemeLength(before)
        val deleted = before.takeLast(charCount)
        bridge.deleteSurroundingTextFast(charCount, 0, checkSelection = false)
        removeFromPrecedingCacheTail(charCount)
        pushToUndo(deleted)
        emitHaptic(0.85f)
        syncAutoCapitalizationFromCache(autoCapEnabled)
        refreshPredictionsAsync(autoCapEnabled)
        return true
    }

    /**
     * Repeat-tick character deletion: updates only InputConnection + in-memory preceding cache
     * and accumulates deleted text in [pendingBackspaceUndo] without updating Compose UI state or
     * refreshing predictions until Backspace release.
     */
    private fun deleteSingleUnicodeCharDeferred(): Boolean {
        if (possiblyHasSelection) {
            val selected = bridge.getSelectedText()
            if (!selected.isNullOrEmpty()) {
                bridge.deleteSurroundingTextFast(1, 0, checkSelection = true)
                invalidateTextCache()
                possiblyHasSelection = false
                appendPendingBackspaceUndo(selected, isWordHold = false)
                emitHaptic(0.55f)
                return true
            }
            possiblyHasSelection = false
        }

        val before = getCachedTextBeforeCursor(16)
        if (before.isEmpty()) return false
        val charCount = lastGraphemeLength(before)
        val deleted = before.takeLast(charCount)
        bridge.deleteSurroundingTextFast(charCount, 0, checkSelection = false)
        removeFromPrecedingCacheTail(charCount)
        appendPendingBackspaceUndo(deleted, isWordHold = false)
        emitHaptic(0.45f)
        return true
    }

    private fun deletePrecedingWordDeferred() {
        val before = getCachedTextBeforeCursor(128)
        if (before.isEmpty()) return
        val len = computeLastNWordsCharLength(before, 1)
        if (len <= 0) return
        val deleted = before.takeLast(len)
        bridge.highlightDeletedPreview(true)
        bridge.deleteSurroundingTextFast(len, 0, checkSelection = possiblyHasSelection)
        removeFromPrecedingCacheTail(len)
        possiblyHasSelection = false
        appendPendingBackspaceUndo(deleted, isWordHold = true)
        emitHaptic(1.15f)
    }

    private fun appendPendingBackspaceUndo(deleted: String, isWordHold: Boolean) {
        if (deleted.isEmpty()) return
        synchronized(backspaceSessionLock) {
            if (isWordHold) {
                didWordHoldDeleteInSession = true
                lastHeldWordDeleted = deleted
            } else {
                didRepeatStepInSession = true
            }
            if (!undoEnabled) return
            // Prepend because Backspace deletes right-to-left; Undo restores left-to-right cleanly
            val available = MAX_BATCHED_UNDO_CHARS - pendingBackspaceUndo.length
            if (available > 0) {
                val slice = if (deleted.length <= available) deleted else deleted.takeLast(available)
                pendingBackspaceUndo.insert(0, slice)
            }
        }
    }

    private fun finishPendingBackspaceRepeatSessionIfActive() {
        val hadActiveRepeat = _isBackspaceRepeatingFlow.value || isBackspaceHoldActive
        if (!hadActiveRepeat && !didHoldActionTrigger) return
        backspaceHoldJob?.cancel()
        backspaceHoldJob = null
        isBackspaceHoldActive = false
        didHoldActionTrigger = false
        if (_isBackspaceRepeatingFlow.value) {
            _isBackspaceRepeatingFlow.value = false
        }
        synchronized(backspaceSessionLock) {
            didWordHoldDeleteInSession = false
            didRepeatStepInSession = false
            lastHeldWordDeleted = null
        }
        flushPendingBackspaceUndo()
    }

    private fun flushPendingBackspaceUndo() {
        val batched = synchronized(backspaceSessionLock) {
            if (pendingBackspaceUndo.isEmpty()) {
                ""
            } else {
                val text = pendingBackspaceUndo.toString()
                pendingBackspaceUndo.setLength(0)
                text
            }
        }
        if (batched.isNotEmpty()) {
            pushToUndo(batched)
        }
    }

    private fun emitHaptic(keyMultiplier: Float) {
        val cfg = _hapticConfig.value
        if (!cfg.enabled || cfg.intensity <= 0f || keyMultiplier <= 0f) return
        // Throttle during backspace hold / turbo repeat so haptic Binder IPC can't dominate the loop
        if (_isBackspaceRepeatingFlow.value) {
            val now = clockMillis()
            if (now - lastHapticMs < BACKSPACE_REPEAT_HAPTIC_MIN_GAP_MS) return
            lastHapticMs = now
        }
        val effectiveIntensity = (cfg.intensity * keyMultiplier).coerceIn(0.05f, 1.5f)
        hapticHelper?.pulse(
            enabled = true,
            strength = cfg.intensity,
            durationMs = cfg.durationMs,
            multiplier = keyMultiplier
        )
        onHapticTick(effectiveIntensity)
    }

    private fun syncAutoCapitalizationFromCache(autoCapEnabled: Boolean) {
        if (!autoCapEnabled) return
        if (_state.value.shiftMode == ShiftMode.CAPS_LOCK) return

        val shouldCapFromMemory = synchronized(cacheLock) {
            val canServeFromMemory = isCacheValid && (
                !cacheMayBeTruncated ||
                    precedingTextCache.length >= 64 ||
                    precedingTextCache.length >= MIN_CACHE_TAIL_REFILL
                )
            if (canServeFromMemory) {
                shouldAutoCapitalizeSlice(precedingTextCache, precedingTextCache.length)
            } else {
                null
            }
        }
        val shouldCap = shouldCapFromMemory ?: shouldAutoCapitalize(hydratePrecedingTextCacheFromBridge(64))
        val nextShift = if (shouldCap) ShiftMode.SHIFT_ONCE else ShiftMode.LOWERCASE
        if (_state.value.shiftMode != nextShift) {
            updateUiState { it.copy(shiftMode = nextShift) }
        }
    }

    private fun getCachedTextBeforeCursor(maxLength: Int): String {
        synchronized(cacheLock) {
            val canServeFromMemory = isCacheValid && (
                !cacheMayBeTruncated ||
                    precedingTextCache.length >= maxLength ||
                    precedingTextCache.length >= MIN_CACHE_TAIL_REFILL
                )
            if (canServeFromMemory) {
                val len = precedingTextCache.length
                val start = (len - maxLength).coerceAtLeast(0)
                return precedingTextCache.substring(start, len)
            }
        }
        return hydratePrecedingTextCacheFromBridge(maxLength)
    }

    private fun hydratePrecedingTextCacheFromBridge(maxLength: Int): String {
        val snapshot = bridge.getTextBeforeCursor(MAX_TEXT_CACHE_CHARS)
        synchronized(cacheLock) {
            cacheEpoch++
            precedingTextCache.setLength(0)
            precedingTextCache.append(snapshot)
            isCacheValid = true
            cacheMayBeTruncated = snapshot.length >= MAX_TEXT_CACHE_CHARS
            val len = precedingTextCache.length
            val start = (len - maxLength).coerceAtLeast(0)
            return precedingTextCache.substring(start, len)
        }
    }

    private fun appendToPrecedingCache(text: String) {
        if (text.isEmpty()) return
        selectionTracker.onOwnEdit(text.length)
        synchronized(cacheLock) {
            cacheEpoch++
            possiblyHasSelection = false
            if (!isCacheValid) return
            precedingTextCache.append(text)
            if (precedingTextCache.length > MAX_TEXT_CACHE_CHARS) {
                val excess = precedingTextCache.length - MAX_TEXT_CACHE_CHARS
                precedingTextCache.delete(0, excess)
                cacheMayBeTruncated = true
            }
        }
    }

    private fun removeFromPrecedingCacheTail(charCount: Int) {
        if (charCount <= 0) return
        selectionTracker.onOwnEdit(-charCount)
        synchronized(cacheLock) {
            cacheEpoch++
            possiblyHasSelection = false
            if (!isCacheValid) return
            val removeCount = minOf(charCount, precedingTextCache.length)
            val start = precedingTextCache.length - removeCount
            precedingTextCache.delete(start, precedingTextCache.length)
        }
    }

    private fun triggerWordHighlight(deleted: String) {
        highlightResetJob?.cancel()
        updateUiState {
            it.copy(
                isWordDeleteHighlight = true,
                lastDeletedPreview = deleted.trim().ifEmpty { "space" }.take(18)
            )
        }
        highlightResetJob = scope.launch {
            delay(650L)
            updateUiState { it.copy(isWordDeleteHighlight = false) }
        }
    }

    private fun pushToUndo(chunk: String) {
        if (!undoEnabled || chunk.isEmpty()) return
        val now = clockMillis()
        val newSize = synchronized(undoLock) {
            if (isUndoExpiredLocked(now)) {
                undoStack.clear()
            }
            // Maintain max 50 undo entries / chunks
            if (undoStack.size >= MAX_UNDO_ITEMS) {
                undoStack.removeFirst()
            }
            undoStack.addLast(chunk)
            lastUndoActivityMillis = now
            scheduleUndoAutoClearLocked(now)
            undoStack.size
        }
        updateUiState { it.copy(undoBufferCount = newSize) }
    }

    private fun isUndoExpiredLocked(nowMillis: Long): Boolean {
        if (!undoEnabled) return false
        val duration = undoAutoClearPolicy.durationMillis ?: return false
        if (undoStack.isEmpty() || lastUndoActivityMillis <= 0L) return false
        return (nowMillis - lastUndoActivityMillis) >= duration
    }

    private fun clearUndoStackLocked() {
        undoStack.clear()
        lastUndoActivityMillis = 0L
        undoAutoClearJob?.cancel()
        undoAutoClearJob = null
    }

    private fun scheduleUndoAutoClearLocked(nowMillis: Long) {
        undoAutoClearJob?.cancel()
        if (!undoEnabled) {
            undoAutoClearJob = null
            return
        }
        val duration = undoAutoClearPolicy.durationMillis ?: run {
            undoAutoClearJob = null
            return
        }
        if (undoStack.isEmpty()) {
            undoAutoClearJob = null
            return
        }
        val anchor = if (lastUndoActivityMillis > 0L) lastUndoActivityMillis else nowMillis
        val remainingMs = (duration - (nowMillis - anchor)).coerceAtLeast(1L)
        undoAutoClearJob = scope.launch {
            delay(remainingMs)
            checkUndoExpiration()
        }
    }

    private fun applySnippetFilter(
        indexed: List<IndexedSnippetUiModel>,
        query: String
    ): List<IndexedSnippetUiModel> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return indexed
        return indexed.filter { item ->
            item.snippet.title.lowercase().contains(q) ||
                item.snippet.shortcut.lowercase().contains(q) ||
                item.snippet.body.lowercase().contains(q)
        }
    }

    private fun clearTransientIncognitoClips() {
        val now = clockMillis()
        synchronized(clipDismissLock) {
            latestSourceClips = latestSourceClips.filterNot { it.id < 0L }
            val iterator = dismissedClipRecords.entries.iterator()
            while (iterator.hasNext()) {
                if (iterator.next().value.isIncognitoTransient) {
                    iterator.remove()
                }
            }
            val remaining = _clipChips.value.filterNot { it.entity.id < 0L }
            if (remaining.size != _clipChips.value.size) {
                _clipChips.value = remaining
            }
            scheduleClipExpirationLocked(remaining.map { it.entity }, now)
        }
    }

    private fun filterActiveClipsLocked(
        clips: List<ClipboardEntity>,
        nowMillis: Long
    ): List<ClipboardEntity> {
        pruneDismissedRecordsLocked(nowMillis)
        if (clips.isEmpty()) return emptyList()
        val result = ArrayList<ClipboardEntity>(minOf(clips.size, MAX_RECENT_CLIP_CHIPS))
        for (clip in clips) {
            if (!isClipSuppressedOrExpiredLocked(clip, nowMillis)) {
                result.add(clip)
            }
        }
        return result
    }

    private fun isClipSuppressedOrExpiredLocked(
        clip: ClipboardEntity,
        nowMillis: Long
    ): Boolean {
        val normalized = clip.content.trim()
        if (normalized.isEmpty()) return true
        if (isClipExpiredLocked(clip, nowMillis)) return true

        val existingRecord = dismissedClipRecords[normalized] ?: return false
        val normalizedHash = normalized.hashCode()
        if (existingRecord.contentHash != normalizedHash || existingRecord.normalizedContent != normalized) {
            return false
        }
        val clipTimestamp = maxOf(clip.updatedAtMillis, clip.createdAtMillis)
        return if (clipTimestamp <= existingRecord.clipUpdatedAtMillis) {
            // Identical or older version was already consumed/dismissed
            true
        } else {
            // User explicitly copied text again later with a newer timestamp -> allow re-surfacing
            dismissedClipRecords.remove(normalized)
            false
        }
    }

    private fun isClipExpiredLocked(clip: ClipboardEntity, nowMillis: Long): Boolean {
        if (clip.isPinned) return false
        val explicitExpiry = clip.expiresAtMillis
        if (explicitExpiry != null && nowMillis >= explicitExpiry) return true
        if (clipChipTtlMs <= 0L) return false
        val clipTimestamp = maxOf(clip.updatedAtMillis, clip.createdAtMillis)
        return clipTimestamp > 0L && (nowMillis - clipTimestamp) >= clipChipTtlMs
    }

    private fun recordClipDismissedLocked(clip: ClipboardEntity, nowMillis: Long) {
        pruneDismissedRecordsLocked(nowMillis)
        val normalized = clip.content.trim()
        if (normalized.isEmpty()) return
        dismissedClipRecords[normalized] = DismissedClipRecord(
            contentHash = normalized.hashCode(),
            normalizedContent = normalized,
            clipUpdatedAtMillis = maxOf(clip.updatedAtMillis, clip.createdAtMillis),
            dismissedAtMillis = nowMillis,
            isIncognitoTransient = clip.id < 0L
        )
        while (dismissedClipRecords.size > MAX_DISMISSED_CLIP_RECORDS) {
            val oldestKey = dismissedClipRecords.keys.firstOrNull() ?: break
            dismissedClipRecords.remove(oldestKey)
        }
    }

    private fun pruneDismissedRecordsLocked(nowMillis: Long) {
        if (dismissedClipRecords.isEmpty()) return
        val iterator = dismissedClipRecords.entries.iterator()
        while (iterator.hasNext()) {
            val age = nowMillis - iterator.next().value.dismissedAtMillis
            if (age >= DISMISSED_CLIP_MEMORY_MS) {
                iterator.remove()
            }
        }
    }

    private fun scheduleClipExpirationLocked(
        activeClips: List<ClipboardEntity>,
        nowMillis: Long
    ) {
        clipExpirationJob?.cancel()
        if (clipChipTtlMs <= 0L || activeClips.isEmpty()) {
            clipExpirationJob = null
            return
        }
        var earliestExpiry = Long.MAX_VALUE
        for (clip in activeClips) {
            if (clip.isPinned) continue
            val clipTimestamp = maxOf(clip.updatedAtMillis, clip.createdAtMillis)
            if (clipTimestamp > 0L) {
                val ttlExpiry = clipTimestamp + clipChipTtlMs
                if (ttlExpiry < earliestExpiry) earliestExpiry = ttlExpiry
            }
            val explicitExpiry = clip.expiresAtMillis
            if (explicitExpiry != null && explicitExpiry < earliestExpiry) {
                earliestExpiry = explicitExpiry
            }
        }
        if (earliestExpiry == Long.MAX_VALUE) {
            clipExpirationJob = null
            return
        }
        val remainingMs = (earliestExpiry - nowMillis).coerceAtLeast(1L)
        clipExpirationJob = scope.launch {
            delay(remainingMs)
            pruneExpiredClipChips()
        }
    }

    private fun matchesClip(a: ClipboardEntity, b: ClipboardEntity): Boolean {
        if (a.id != 0L && b.id != 0L && a.id == b.id) return true
        val normA = a.content.trim()
        val normB = b.content.trim()
        return normA.hashCode() == normB.hashCode() && normA == normB
    }

    companion object {
        const val MAX_UNDO_ITEMS = 50
        const val MAX_TEXT_CACHE_CHARS = 512
        const val MAX_PREDICTIONS = 3
        const val DEFAULT_CLIP_CHIP_TTL_MS = 5L * 60_000L
        private const val PREDICTION_CONTEXT_CHARS = 192
        private const val MAX_SWIPE_SELECT_CHARS = 180
        private const val MAX_BATCHED_UNDO_CHARS = 2048
        private const val MIN_CACHE_TAIL_REFILL = 32
        private const val MAX_RECENT_CLIP_CHIPS = 10
        private const val MAX_DISMISSED_CLIP_RECORDS = 64
        private const val DISMISSED_CLIP_MEMORY_MS = 24L * 60L * 60_000L
        private const val GLIDE_SCORING_INTERVAL_MS = 36L
        private const val BACKSPACE_REPEAT_HAPTIC_MIN_GAP_MS = 45L

        private val breakIteratorThreadLocal = object : ThreadLocal<BreakIterator>() {
            override fun initialValue(): BreakIterator = BreakIterator.getCharacterInstance()
        }

        private fun isFastSingleCodeUnitChar(ch: Char): Boolean {
            val code = ch.code
            return code in 0x0020..0x02FF && code != 0x00AD
        }

        fun computeLastNGraphemesLength(text: String, graphemeCount: Int): Pair<Int, Int> {
            if (text.isEmpty() || graphemeCount <= 0) return 0 to 0
            var idx = text.length
            var fastCount = 0
            while (fastCount < graphemeCount && idx > 0) {
                if (isFastSingleCodeUnitChar(text[idx - 1])) {
                    idx--
                    fastCount++
                } else {
                    break
                }
            }
            if (idx == 0 || fastCount == graphemeCount) {
                return fastCount to (text.length - idx)
            }

            val iterator = breakIteratorThreadLocal.get() ?: BreakIterator.getCharacterInstance()
            iterator.setText(text)
            val end = iterator.last()
            var start = end
            var count = 0
            while (count < graphemeCount) {
                val prev = iterator.previous()
                if (prev == BreakIterator.DONE) break
                start = prev
                count++
            }
            return count to (end - start)
        }

        fun shouldAutoCapitalizeSlice(text: CharSequence, endIndex: Int): Boolean {
            val clampedEnd = endIndex.coerceIn(0, text.length)
            if (clampedEnd == 0) return true
            if (text[clampedEnd - 1] == '\n') return true
            var idx = clampedEnd
            while (idx > 0 && text[idx - 1] == ' ') {
                idx--
            }
            if (idx < clampedEnd && idx > 0) {
                val lastNonSpace = text[idx - 1]
                if (lastNonSpace == '.' || lastNonSpace == '!' || lastNonSpace == '?') {
                    return true
                }
            }
            return false
        }

        fun shouldAutoCapitalize(textBeforeCursor: String): Boolean {
            return shouldAutoCapitalizeSlice(textBeforeCursor, textBeforeCursor.length)
        }

        fun lastGraphemeLength(text: String): Int {
            val len = text.length
            if (len == 0) return 0
            if (isFastSingleCodeUnitChar(text[len - 1])) return 1
            val iterator = breakIteratorThreadLocal.get() ?: BreakIterator.getCharacterInstance()
            iterator.setText(text)
            val end = iterator.last()
            val prev = iterator.previous()
            return if (prev != BreakIterator.DONE && end > prev) end - prev else 1
        }

        fun computeLastNWordsCharLength(text: String, wordCount: Int): Int {
            if (text.isEmpty() || wordCount <= 0) return 0
            var idx = text.length
            var wordsFound = 0

            while (wordsFound < wordCount && idx > 0) {
                // Include trailing whitespace belonging to this word step
                while (idx > 0 && text[idx - 1].isWhitespace() && text[idx - 1] != '\n') {
                    idx--
                }
                if (idx == 0) break
                if (text[idx - 1] == '\n') {
                    if (wordsFound == 0) idx--
                    break
                }
                // Consume word characters or single punctuation token
                if (text[idx - 1].isLetterOrDigit() || text[idx - 1] == '_' || text[idx - 1] == '\'') {
                    while (idx > 0 && (text[idx - 1].isLetterOrDigit() || text[idx - 1] == '_' || text[idx - 1] == '\'')) {
                        idx--
                    }
                } else {
                    idx--
                }
                wordsFound++
            }
            return text.length - idx
        }
    }
}

private const val EXTERNAL_SELECTION_REFRESH_DEBOUNCE_MS = 120L
