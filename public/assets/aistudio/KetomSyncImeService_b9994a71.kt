package com.example.keyboard

import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color as AndroidColor
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.compose.runtime.getValue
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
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
    private val decorBottomInsetPx = MutableStateFlow(0)
    private val decorLeftInsetPx = MutableStateFlow(0)
    private val decorRightInsetPx = MutableStateFlow(0)
    private var cloudSyncJob: Job? = null
    private var lastCapturedClip: String? = null
    private var lastCapturedClipTimestamp: Long = -1L
    private var lastCapturedRealTimeMs: Long = 0L

    private val clipboardListener = ClipboardManager.OnPrimaryClipChangedListener {
        val text = coordinator.readSystemClipboardText() ?: return@OnPrimaryClipChangedListener
        val normalizedText = text.trim()
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clipTimestamp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            cm?.primaryClipDescription?.timestamp ?: -1L
        } else {
            -1L
        }
        val nowElapsed = android.os.SystemClock.elapsedRealtime()
        val isDuplicateCallback = normalizedText == lastCapturedClip && (
            (clipTimestamp > 0L && clipTimestamp == lastCapturedClipTimestamp) ||
                (clipTimestamp <= 0L && (nowElapsed - lastCapturedRealTimeMs) < 800L)
            )
        if (isDuplicateCallback) return@OnPrimaryClipChangedListener
        lastCapturedClip = normalizedText
        lastCapturedClipTimestamp = clipTimestamp
        lastCapturedRealTimeMs = nowElapsed

        // Privacy-safe OTP fast-path: keep verification codes strictly in-memory (2-min TTL)
        // and never persist them to Room SQLite or cloud Firestore.
        val extractedOtp = OtpExtractor.extract(text)
        if (extractedOtp != null) {
            ProcessOtpBus.shared.publishOtp(code = extractedOtp, source = OtpSource.CLIPBOARD)
            return@OnPrimaryClipChangedListener
        }

        val cfg = currentSettings.value
        serviceScope.launch {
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
            initialTabletHeightScale = currentSettings.value.tabletKeyboardHeightScale
        )
        keyboardController.loadAdaptiveStoresAsync(currentSettings.value.autoCapitalize)

        serviceScope.launch {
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
                keyboardController.updateHapticConfig(
                    enabled = settings.hapticEnabled,
                    intensity = settings.hapticStrength,
                    durationMs = settings.hapticDurationMs
                )
            }
        }

        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.addPrimaryClipChangedListener(clipboardListener)
        Firebase.auth.addAuthStateListener(authListener)
    }

    private fun startCloudObservers() {
        cloudSyncJob?.cancel()
        if (Firebase.auth.currentUser == null) return
        cloudSyncJob = serviceScope.launch {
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
                val insets = windowInsets.getInsetsIgnoringVisibility(insetTypes)
                val visibleInsets = windowInsets.getInsets(insetTypes)
                decorBottomInsetPx.value = maxOf(insets.bottom, visibleInsets.bottom)
                decorLeftInsetPx.value = maxOf(insets.left, visibleInsets.left)
                decorRightInsetPx.value = maxOf(insets.right, visibleInsets.right)
                ViewCompat.onApplyWindowInsets(view, windowInsets)
            }
            ViewCompat.requestApplyInsets(decor)
        }

        return ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                val settings by settingsDataStore.settingsFlow.collectAsStateWithLifecycle(initialValue = KetomSettings())
                val clips by coordinator.observeEffectiveClips(
                    kotlinx.coroutines.flow.flowOf(settings.incognitoMode)
                ).collectAsStateWithLifecycle(initialValue = emptyList())
                val snippets by coordinator.observeLocalSnippets()
                    .collectAsStateWithLifecycle(initialValue = emptyList())
                val bottomInsetPx by decorBottomInsetPx.collectAsStateWithLifecycle()
                val leftInsetPx by decorLeftInsetPx.collectAsStateWithLifecycle()
                val rightInsetPx by decorRightInsetPx.collectAsStateWithLifecycle()

                KetomSyncTheme(
                    themeMode = settings.themeMode,
                    dynamicColor = settings.dynamicColorEnabled
                ) {
                    KetomKeyboardDeck(
                        controller = keyboardController,
                        settings = settings,
                        recentClips = clips,
                        snippets = snippets,
                        onToggleIncognito = {
                            val next = !settings.incognitoMode
                            serviceScope.launch {
                                settingsDataStore.setIncognitoMode(next)
                                if (!next) {
                                    coordinator.clearIncognitoSession()
                                    keyboardController.dismissOtp()
                                    lastCapturedClip = null
                                    lastCapturedClipTimestamp = -1L
                                }
                            }
                        },
                        onCycleLayoutMode = {
                            val next = when (settings.keyboardLayoutMode) {
                                KeyboardLayoutMode.STANDARD -> KeyboardLayoutMode.ONE_HANDED_RIGHT
                                KeyboardLayoutMode.ONE_HANDED_RIGHT -> KeyboardLayoutMode.ONE_HANDED_LEFT
                                KeyboardLayoutMode.ONE_HANDED_LEFT -> KeyboardLayoutMode.FLOATING
                                KeyboardLayoutMode.FLOATING -> KeyboardLayoutMode.STANDARD
                            }
                            serviceScope.launch { settingsDataStore.setKeyboardLayoutMode(next) }
                        },
                        onFlipOneHandedSide = {
                            val next = if (settings.keyboardLayoutMode == KeyboardLayoutMode.ONE_HANDED_RIGHT) {
                                KeyboardLayoutMode.ONE_HANDED_LEFT
                            } else {
                                KeyboardLayoutMode.ONE_HANDED_RIGHT
                            }
                            serviceScope.launch { settingsDataStore.setKeyboardLayoutMode(next) }
                        },
                        onUpdateFloatingSize = { w, h ->
                            serviceScope.launch { settingsDataStore.setFloatingDimensions(w, h) }
                        },
                        onUpdateFloatingOffset = { x, y ->
                            serviceScope.launch { settingsDataStore.setFloatingOffset(x, y) }
                        },
                        onSelectUndoAutoClearPolicy = { policy ->
                            serviceScope.launch { settingsDataStore.setUndoAutoClearPolicy(policy) }
                        },
                        onToggleUndoEnabled = { enabled ->
                            serviceScope.launch { settingsDataStore.setUndoEnabled(enabled) }
                        },
                        onUpdateKeyboardHeightScale = { isTablet, scale ->
                            serviceScope.launch {
                                settingsDataStore.setKeyboardHeightScale(isTablet, scale)
                            }
                        },
                        applyNavigationInsets = true,
                        decorBottomInsetPx = bottomInsetPx,
                        decorLeftInsetPx = leftInsetPx,
                        decorRightInsetPx = rightInsetPx
                    )
                }
            }
        }
    }

    override fun onStartInputView(editorInfo: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(editorInfo, restarting)
        window?.window?.decorView?.let { ViewCompat.requestApplyInsets(it) }
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        keyboardController.onImeShown(currentSettings.value.autoCapitalize)
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        val isIncognito = currentSettings.value.incognitoMode
        keyboardController.onImeFinished(isIncognito = isIncognito)
        if (isIncognito) {
            coordinator.clearIncognitoSession()
            keyboardController.dismissOtp()
            keyboardController.invalidateTextCache()
            lastCapturedClip = null
            lastCapturedClipTimestamp = -1L
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.removePrimaryClipChangedListener(clipboardListener)
        Firebase.auth.removeAuthStateListener(authListener)
        cloudSyncJob?.cancel()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
        serviceScope.cancel()
    }
}
