package com.example.keyboard

import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color as AndroidColor
import android.graphics.Rect
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.inputmethod.EditorInfo
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.data.local.ClipboardSyncCoordinator
import com.example.data.local.KetomDatabase
import com.example.data.local.KetomSettings
import com.example.data.local.SettingsDataStore
import com.example.data.model.KeyboardLayoutMode
import com.example.data.remote.SyncRepository
import com.example.data.util.HapticFeedbackHelper
import com.example.ui.theme.KetomSyncTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class KetomSyncImeService :
    InputMethodService(),
    LifecycleOwner,
    ViewModelStoreOwner,
    SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = savedStateRegistryController.savedStateRegistry

    private lateinit var settingsDataStore: SettingsDataStore
    private lateinit var syncRepository: SyncRepository
    private lateinit var coordinator: ClipboardSyncCoordinator
    private lateinit var haptics: HapticFeedbackHelper
    private lateinit var keyboardController: KetomKeyboardController

    private val currentSettings = MutableStateFlow(KetomSettings())
    private val settingsLoaded = MutableStateFlow(false)   // first-frame gate: real settings have arrived
    private val insetsSeen = MutableStateFlow(false)       // first-frame gate: real window insets have arrived
    private val privateField = MutableStateFlow(false)     // focused field is password / no-personalized-learning
    private val decorTopInsetPx = MutableStateFlow(0)
    private val decorBottomInsetPx = MutableStateFlow(0)
    private val decorLeftInsetPx = MutableStateFlow(0)
    private val decorRightInsetPx = MutableStateFlow(0)
    private val floatingTouchableBoundsPx = Rect()
    @Volatile private var floatingGestureActive = false  // true while the user drags/resizes the floating card
    private var rootComposeView: ComposeView? = null
    private var lastConfiguredFloatingMode: Boolean? = null
    private var cloudSyncJob: Job? = null
    private var cachedClipboardManager: ClipboardManager? = null
    private val clipboardLock = Any()
    private var lastCapturedClip: String? = null
    private var lastCapturedClipTimestamp: Long = -1L
    private var lastCapturedRealTimeMs: Long = 0L

    private val clipboardListener = ClipboardManager.OnPrimaryClipChangedListener {
        val cfg = currentSettings.value
        val cm = cachedClipboardManager
        serviceScope.launch(Dispatchers.IO) {
            val text = coordinator.readSystemClipboardText() ?: return@launch
            val normalizedText = text.trim()
            val clipTimestamp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                cm?.primaryClipDescription?.timestamp ?: -1L
            } else {
                -1L
            }
            val nowElapsed = android.os.SystemClock.elapsedRealtime()
            val isDuplicateCallback = synchronized(clipboardLock) {
                val dup = normalizedText == lastCapturedClip && (
                    (clipTimestamp > 0L && clipTimestamp == lastCapturedClipTimestamp) ||
                        (clipTimestamp <= 0L && (nowElapsed - lastCapturedRealTimeMs) < 800L)
                    )
                if (!dup) {
                    lastCapturedClip = normalizedText
                    lastCapturedClipTimestamp = clipTimestamp
                    lastCapturedRealTimeMs = nowElapsed
                }
                dup
            }
            if (isDuplicateCallback) return@launch

            // Privacy-safe OTP fast-path: keep verification codes strictly in-memory (2-min TTL)
            // and never persist them to Room SQLite or cloud Firestore.
            val extractedOtp = OtpExtractor.extract(text)
            if (extractedOtp != null) {
                ProcessOtpBus.shared.publishOtp(code = extractedOtp, source = OtpSource.CLIPBOARD)
                return@launch
            }

            coordinator.recordCapturedText(
                rawText = text,
                retentionPolicy = cfg.retentionPolicy,
                isIncognito = cfg.incognitoMode,
                syncToCloud = cfg.crossDeviceSyncEnabled
            )
        }
    }

    private val authListener = FirebaseAuth.AuthStateListener { auth ->
        val user = auth.currentUser
        if (user != null) {
            startCloudObservers()
        } else {
            cloudSyncJob?.cancel()
            cloudSyncJob = null
        }
    }

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)

        settingsDataStore = SettingsDataStore(applicationContext)
        syncRepository = SyncRepository(applicationContext)
        coordinator = ClipboardSyncCoordinator(
            context = applicationContext,
            database = KetomDatabase.getInstance(applicationContext),
            syncRepository = syncRepository
        )
        haptics = HapticFeedbackHelper(applicationContext)

        val dictionary = UserDictionary(
            persistence = FileUserDictionaryPersistence(java.io.File(filesDir, "ketom_user_dictionary.dat")),
            ioDispatcher = Dispatchers.IO,
            lexiconLoader = AssetLexiconLoader(applicationContext)
        )
        val predictionEngine = PredictionEngine(
            dictionary = dictionary,
            computeDispatcher = Dispatchers.Default
        )
        val glideTypingEngine = GlideTypingEngine(
            dictionary = dictionary,
            computeDispatcher = Dispatchers.Default
        )
        val emojiStore = RecentEmojiStore(
            persistence = FileEmojiPersistence(java.io.File(filesDir, "ketom_recent_emojis.dat")),
            ioDispatcher = Dispatchers.IO
        )

        val bridge = AndroidInputConnectionBridge(
            inputConnectionProvider = { currentInputConnection },
            editorInfoProvider = { currentInputEditorInfo }
        )
        keyboardController = KetomKeyboardController(
            bridge = bridge,
            scope = serviceScope,
            hapticHelper = haptics,
            predictionEngine = predictionEngine,
            recentEmojiStore = emojiStore,
            glideTypingEngine = glideTypingEngine,
            initialUndoEnabled = currentSettings.value.undoEnabled,
            initialPhoneHeightScale = currentSettings.value.phoneKeyboardHeightScale,
            initialTabletHeightScale = currentSettings.value.tabletKeyboardHeightScale,
            initialThemeConfig = currentSettings.value.keyboardTheme,
            initialKeyTouchAnimationsEnabled = currentSettings.value.keyTouchAnimationsEnabled
        )
        keyboardController.loadAdaptiveStoresAsync(currentSettings.value.autoCapitalize)

        serviceScope.launch(Dispatchers.IO) {
            coordinator.ensureStarterSnippetsSeeded()
        }
        serviceScope.launch {
            settingsDataStore.settingsFlow.collectLatest { settings ->
                currentSettings.value = settings
                keyboardController.setIncognitoMode(settings.incognitoMode)
                keyboardController.setUndoEnabled(settings.undoEnabled)
                keyboardController.setUndoAutoClearPolicy(settings.undoAutoClearPolicy)
                keyboardController.setPhoneHeightScale(settings.phoneKeyboardHeightScale)
                keyboardController.setTabletHeightScale(settings.tabletKeyboardHeightScale)
                keyboardController.setThemeConfig(settings.keyboardTheme)
                keyboardController.setKeyTouchAnimationsEnabled(settings.keyTouchAnimationsEnabled)
                keyboardController.updateHapticConfig(
                    enabled = settings.hapticEnabled,
                    intensity = settings.hapticStrength,
                    durationMs = settings.hapticDurationMs
                )
                val isFloating = settings.keyboardLayoutMode == KeyboardLayoutMode.FLOATING
                if (lastConfiguredFloatingMode != isFloating) {
                    if (!isFloating) {
                        floatingTouchableBoundsPx.setEmpty()
                    }
                    window?.window?.let { win ->
                        applyFloatingWindowLayout(win, isFloating)
                        win.decorView.requestLayout()
                    }
                }
                settingsLoaded.value = true
            }
        }

        cachedClipboardManager = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cachedClipboardManager?.addPrimaryClipChangedListener(clipboardListener)
        Firebase.auth.addAuthStateListener(authListener)
    }

    private fun startCloudObservers() {
        cloudSyncJob?.cancel()
        if (Firebase.auth.currentUser == null) return
        cloudSyncJob = serviceScope.launch(Dispatchers.IO) {
            launch {
                try {
                    syncRepository.observeClipboardEntries().collectLatest { remote ->
                        if (currentSettings.value.crossDeviceSyncEnabled && !currentSettings.value.incognitoMode) {
                            coordinator.mergeRemoteClips(remote)
                        }
                    }
                } catch (_: Exception) {
                    // Handled in repository & logged via handleFirestoreError
                }
            }
            launch {
                try {
                    syncRepository.observeSnippets().collectLatest { remote ->
                        coordinator.mergeRemoteSnippets(remote)
                    }
                } catch (_: Exception) {
                    // Handled in repository
                }
            }
        }
    }

    override fun onCreateInputView(): View {
        window?.window?.let { win ->
            WindowCompat.setDecorFitsSystemWindows(win, false)
            @Suppress("DEPRECATION")
            win.navigationBarColor = AndroidColor.TRANSPARENT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                win.isNavigationBarContrastEnforced = false
            }
            val decor = win.decorView
            decor.setViewTreeLifecycleOwner(this)
            decor.setViewTreeViewModelStoreOwner(this)
            decor.setViewTreeSavedStateRegistryOwner(this)

            ViewCompat.setOnApplyWindowInsetsListener(decor) { view, windowInsets ->
                val insetTypes = WindowInsetsCompat.Type.navigationBars() or
                    WindowInsetsCompat.Type.captionBar() or
                    WindowInsetsCompat.Type.mandatorySystemGestures() or
                    WindowInsetsCompat.Type.displayCutout()
                val topTypes = WindowInsetsCompat.Type.statusBars() or
                    WindowInsetsCompat.Type.displayCutout()
                val insets = windowInsets.getInsetsIgnoringVisibility(insetTypes)
                val visibleInsets = windowInsets.getInsets(insetTypes)
                val topInsets = windowInsets.getInsetsIgnoringVisibility(topTypes)
                val topVisible = windowInsets.getInsets(topTypes)
                decorTopInsetPx.value = maxOf(topInsets.top, topVisible.top)
                decorBottomInsetPx.value = maxOf(insets.bottom, visibleInsets.bottom)
                decorLeftInsetPx.value = maxOf(insets.left, visibleInsets.left)
                decorRightInsetPx.value = maxOf(insets.right, visibleInsets.right)
                insetsSeen.value = true
                ViewCompat.onApplyWindowInsets(view, windowInsets)
            }
            ViewCompat.requestApplyInsets(decor)
        }

        val initialIsFloating = currentSettings.value.keyboardLayoutMode == KeyboardLayoutMode.FLOATING
        val composeView = ComposeView(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                if (initialIsFloating) ViewGroup.LayoutParams.MATCH_PARENT else ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                val settings by currentSettings.collectAsStateWithLifecycle()
                val loaded by settingsLoaded.collectAsStateWithLifecycle()
                val sawInsets by insetsSeen.collectAsStateWithLifecycle()
                val isPrivateField by privateField.collectAsStateWithLifecycle()
                var gateTimedOut by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) {
                    delay(250L)
                    gateTimedOut = true
                }
                val firstFrameReady = loaded && (sawInsets || gateTimedOut)
                val deckSettings = remember(settings, isPrivateField) {
                    if (isPrivateField && !settings.incognitoMode) settings.copy(incognitoMode = true) else settings
                }
                val incognitoFlow = remember(currentSettings) {
                    currentSettings.map { it.incognitoMode }.distinctUntilChanged()
                }

                val clipsFlow = remember(coordinator) {
                    coordinator.observeEffectiveClips(incognitoFlow)
                }
                val clips by clipsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
                val snippetsFlow = remember(coordinator) {
                    coordinator.observeLocalSnippets()
                }
                val snippets by snippetsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
                val topInsetPx by decorTopInsetPx.collectAsStateWithLifecycle()
                val bottomInsetPx by decorBottomInsetPx.collectAsStateWithLifecycle()
                val leftInsetPx by decorLeftInsetPx.collectAsStateWithLifecycle()
                val rightInsetPx by decorRightInsetPx.collectAsStateWithLifecycle()
                val isFloatingMode = settings.keyboardLayoutMode == KeyboardLayoutMode.FLOATING

                val onToggleIncognitoStable = remember(coordinator, keyboardController, settingsDataStore) {
                    {
                        val next = !currentSettings.value.incognitoMode
                        serviceScope.launch(Dispatchers.IO) {
                            settingsDataStore.setIncognitoMode(next)
                            if (!next) {
                                coordinator.clearIncognitoSession()
                                keyboardController.dismissOtp()
                                synchronized(clipboardLock) {
                                    lastCapturedClip = null
                                    lastCapturedClipTimestamp = -1L
                                }
                            }
                        }
                        Unit
                    }
                }
                val onCycleLayoutModeStable = remember(settingsDataStore) {
                    {
                        val next = when (currentSettings.value.keyboardLayoutMode) {
                            KeyboardLayoutMode.STANDARD -> KeyboardLayoutMode.ONE_HANDED_RIGHT
                            KeyboardLayoutMode.ONE_HANDED_RIGHT -> KeyboardLayoutMode.ONE_HANDED_LEFT
                            KeyboardLayoutMode.ONE_HANDED_LEFT -> KeyboardLayoutMode.FLOATING
                            KeyboardLayoutMode.FLOATING -> KeyboardLayoutMode.STANDARD
                        }
                        serviceScope.launch(Dispatchers.IO) { settingsDataStore.setKeyboardLayoutMode(next) }
                        Unit
                    }
                }
                val onFlipOneHandedSideStable = remember(settingsDataStore) {
                    {
                        val next = if (currentSettings.value.keyboardLayoutMode == KeyboardLayoutMode.ONE_HANDED_RIGHT) {
                            KeyboardLayoutMode.ONE_HANDED_LEFT
                        } else {
                            KeyboardLayoutMode.ONE_HANDED_RIGHT
                        }
                        serviceScope.launch(Dispatchers.IO) { settingsDataStore.setKeyboardLayoutMode(next) }
                        Unit
                    }
                }
                val onUpdateFloatingSizeStable = remember(settingsDataStore) {
                    { w: Float, h: Float ->
                        serviceScope.launch(Dispatchers.IO) { settingsDataStore.setFloatingDimensions(w, h) }
                        Unit
                    }
                }
                val onUpdateFloatingOffsetStable = remember(settingsDataStore) {
                    { x: Float, y: Float ->
                        serviceScope.launch(Dispatchers.IO) { settingsDataStore.setFloatingOffset(x, y) }
                        Unit
                    }
                }
                val onSelectUndoPolicyStable = remember(settingsDataStore) {
                    { policy: com.example.data.model.UndoAutoClearPolicy ->
                        serviceScope.launch(Dispatchers.IO) { settingsDataStore.setUndoAutoClearPolicy(policy) }
                        Unit
                    }
                }
                val onToggleUndoEnabledStable = remember(settingsDataStore) {
                    { enabled: Boolean ->
                        serviceScope.launch(Dispatchers.IO) { settingsDataStore.setUndoEnabled(enabled) }
                        Unit
                    }
                }
                val onUpdateHeightScaleStable = remember(settingsDataStore) {
                    { isTablet: Boolean, scale: Float ->
                        serviceScope.launch(Dispatchers.IO) {
                            settingsDataStore.setKeyboardHeightScale(isTablet, scale)
                        }
                        Unit
                    }
                }

                val onFloatingBoundsChangedStable = remember {
                    { bounds: Rect ->
                        if (floatingTouchableBoundsPx != bounds) {
                            floatingTouchableBoundsPx.set(bounds)
                            // During a gesture only store the bounds; one layout pass happens on release.
                            if (!floatingGestureActive &&
                                currentSettings.value.keyboardLayoutMode == KeyboardLayoutMode.FLOATING &&
                                isInputViewShown
                            ) {
                                window?.window?.decorView?.requestLayout()
                            }
                        }
                    }
                }
                val onFloatingGestureActiveChangedStable = remember {
                    { active: Boolean ->
                        floatingGestureActive = active
                        if (!active &&
                            currentSettings.value.keyboardLayoutMode == KeyboardLayoutMode.FLOATING &&
                            isInputViewShown
                        ) {
                            window?.window?.decorView?.requestLayout()
                        }
                    }
                }

                if (firstFrameReady) {
                    KetomSyncTheme(
                        themeMode = settings.themeMode,
                        dynamicColor = settings.dynamicColorEnabled,
                        customTheme = settings.keyboardTheme,
                        keyTouchAnimationsEnabled = settings.keyTouchAnimationsEnabled
                    ) {
                        KetomKeyboardDeck(
                            controller = keyboardController,
                            settings = deckSettings,
                            recentClips = clips,
                            snippets = snippets,
                            onToggleIncognito = onToggleIncognitoStable,
                            onCycleLayoutMode = onCycleLayoutModeStable,
                            onFlipOneHandedSide = onFlipOneHandedSideStable,
                            onUpdateFloatingSize = onUpdateFloatingSizeStable,
                            onUpdateFloatingOffset = onUpdateFloatingOffsetStable,
                            modifier = if (isFloatingMode) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
                            onSelectUndoAutoClearPolicy = onSelectUndoPolicyStable,
                            onToggleUndoEnabled = onToggleUndoEnabledStable,
                            onUpdateKeyboardHeightScale = onUpdateHeightScaleStable,
                            applyNavigationInsets = true,
                            decorBottomInsetPx = bottomInsetPx,
                            decorLeftInsetPx = leftInsetPx,
                            decorRightInsetPx = rightInsetPx,
                            decorTopInsetPx = topInsetPx,
                            onFloatingTouchableBoundsChanged = onFloatingBoundsChangedStable,
                            onFloatingGestureActiveChanged = onFloatingGestureActiveChangedStable
                        )
                    }
                }
            }
        }
        rootComposeView = composeView
        window?.window?.let { applyFloatingWindowLayout(it, initialIsFloating) }
        return composeView
    }

    private fun applyFloatingWindowLayout(win: Window, isFloating: Boolean) {
        val targetHeight = if (isFloating) {
            ViewGroup.LayoutParams.MATCH_PARENT
        } else {
            ViewGroup.LayoutParams.WRAP_CONTENT
        }
        win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, targetHeight)

        val decor = win.decorView
        val inputArea = decor.findViewById<View>(android.R.id.inputArea)
        inputArea?.layoutParams?.let { lp ->
            if (lp.height != targetHeight) {
                lp.height = targetHeight
                inputArea.layoutParams = lp
            }
        }
        rootComposeView?.let { cv ->
            cv.layoutParams?.let { lp ->
                if (lp.height != targetHeight) {
                    lp.height = targetHeight
                    cv.layoutParams = lp
                }
            }
        }
        lastConfiguredFloatingMode = isFloating
    }

    override fun onEvaluateFullscreenMode(): Boolean {
        if (currentSettings.value.keyboardLayoutMode == KeyboardLayoutMode.FLOATING) {
            return false
        }
        return super.onEvaluateFullscreenMode()
    }

    override fun onConfigureWindow(win: Window, isFullscreen: Boolean, isKeyboardOpen: Boolean) {
        super.onConfigureWindow(win, isFullscreen, isKeyboardOpen)
        val isFloating = currentSettings.value.keyboardLayoutMode == KeyboardLayoutMode.FLOATING && !isFullscreen
        applyFloatingWindowLayout(win, isFloating)
    }

    override fun onComputeInsets(outInsets: Insets) {
        super.onComputeInsets(outInsets)
        if (currentSettings.value.keyboardLayoutMode == KeyboardLayoutMode.FLOATING && isInputViewShown) {
            val decorHeight = window?.window?.decorView?.height ?: 0
            if (decorHeight > 0) {
                outInsets.contentTopInsets = decorHeight
                outInsets.visibleTopInsets = decorHeight
            }
            if (!floatingTouchableBoundsPx.isEmpty) {
                outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_REGION
                outInsets.touchableRegion.set(floatingTouchableBoundsPx)
            }
        }
    }

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        val isPrivate = PrivateFieldDetector.isPrivate(attribute)
        privateField.value = isPrivate
        if (::keyboardController.isInitialized) {
            keyboardController.setForcedIncognito(isPrivate)
        }
    }

    override fun onFinishInput() {
        super.onFinishInput()
        privateField.value = false
        if (::keyboardController.isInitialized) {
            keyboardController.setForcedIncognito(false)
        }
    }

    override fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        if (::keyboardController.isInitialized) {
            keyboardController.onSystemSelectionUpdate(newSelStart, newSelEnd, currentSettings.value.autoCapitalize)
        }
    }

    override fun onStartInputView(editorInfo: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(editorInfo, restarting)
        window?.window?.let { win ->
            val isFloating = currentSettings.value.keyboardLayoutMode == KeyboardLayoutMode.FLOATING
            applyFloatingWindowLayout(win, isFloating)
            ViewCompat.requestApplyInsets(win.decorView)
        }
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        keyboardController.onImeShown(
            autoCapEnabled = currentSettings.value.autoCapitalize,
            initialSelEnd = editorInfo?.initialSelEnd ?: -1
        )
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        floatingGestureActive = false
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        val isIncognito = currentSettings.value.incognitoMode
        keyboardController.onImeFinished(isIncognito = isIncognito)
        if (isIncognito) {
            coordinator.clearIncognitoSession()
            keyboardController.dismissOtp()
            keyboardController.invalidateTextCache()
            synchronized(clipboardLock) {
                lastCapturedClip = null
                lastCapturedClipTimestamp = -1L
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        cachedClipboardManager?.removePrimaryClipChangedListener(clipboardListener)
        cachedClipboardManager = null
        rootComposeView = null
        floatingGestureActive = false
        floatingTouchableBoundsPx.setEmpty()
        Firebase.auth.removeAuthStateListener(authListener)
        cloudSyncJob?.cancel()
        if (::keyboardController.isInitialized) {
            keyboardController.destroy()
        }
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
        serviceScope.cancel()
    }
}
