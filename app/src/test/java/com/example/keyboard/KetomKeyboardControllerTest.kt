package com.example.keyboard

import com.example.data.model.ClipboardCategory
import com.example.data.model.KeyboardThemeConfig
import com.example.data.model.MAX_KEY_CORNER_RADIUS_DP
import com.example.data.model.UndoAutoClearPolicy
import com.example.data.util.ClipboardCategorizer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KetomKeyboardControllerTest {

    @Test
    fun tapBackspace_deletesSingleUnicodeGraphemeAndRestoresViaUndo() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val bridge = SandboxEditorBridge("Hello 👋")
        val controller = KetomKeyboardController(bridge, scope, mainDispatcherOverride = Dispatchers.Unconfined)

        // Tap backspace once should remove the multi-codeunit emoji 👋
        controller.onBackspacePressDown(autoCapEnabled = true)
        controller.onBackspaceRelease(autoCapEnabled = true)
        assertEquals("Hello ", bridge.fieldValue.value.text)
        assertEquals(1, controller.state.value.undoBufferCount)

        // Undo restores 👋
        controller.onUndoTap(autoCapEnabled = true)
        assertEquals("Hello 👋", bridge.fieldValue.value.text)
        assertEquals(0, controller.state.value.undoBufferCount)
        scope.cancel()
    }

    @Test
    fun undoBuffer_capsAtFiftyEntries() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val bridge = SandboxEditorBridge("a".repeat(60))
        val controller = KetomKeyboardController(bridge, scope, mainDispatcherOverride = Dispatchers.Unconfined)

        repeat(55) {
            controller.onBackspacePressDown(autoCapEnabled = false)
            controller.onBackspaceRelease(autoCapEnabled = false)
        }
        assertEquals(5, bridge.fieldValue.value.text.length)
        assertEquals(50, controller.state.value.undoBufferCount)
        scope.cancel()
    }

    @Test
    fun holdBackspace_deletesPrecedingWordWithHighlight() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val bridge = SandboxEditorBridge("KetomSync keyboard ")
        val controller = KetomKeyboardController(bridge, scope, mainDispatcherOverride = Dispatchers.Unconfined)

        controller.onBackspacePressDown(autoCapEnabled = true)
        delay(440L) // within 300-600ms window
        controller.onBackspaceRelease(autoCapEnabled = true)

        assertEquals("KetomSync ", bridge.fieldValue.value.text)
        assertTrue(controller.state.value.isWordDeleteHighlight)
        scope.cancel()
    }

    @Test
    fun swipeLeftFromBackspace_selectsCharsBidirectionallyAndCommitsOnRelease() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val bridge = SandboxEditorBridge("saya suka")
        val controller = KetomKeyboardController(bridge, scope, mainDispatcherOverride = Dispatchers.Unconfined)

        controller.onBackspacePressDown(autoCapEnabled = false)
        // Swipe left 2 characters (stepWidth = 12f -> -26f selects "ka")
        controller.onBackspaceSwipeHorizontal(accumulatedDragPx = -26f, charStepWidthPx = 12f)
        assertEquals(2, controller.state.value.swipeSelectedCharCount)
        assertEquals("ka", bridge.getSelectedText())

        // Drag back right slightly -> shrinks selection smoothly to 1 char ("a")
        controller.onBackspaceSwipeHorizontal(accumulatedDragPx = -14f, charStepWidthPx = 12f)
        assertEquals(1, controller.state.value.swipeSelectedCharCount)
        assertEquals("a", bridge.getSelectedText())

        // Drag back right to start -> cancels selection completely and release deletes nothing
        controller.onBackspaceSwipeHorizontal(accumulatedDragPx = 0f, charStepWidthPx = 12f)
        assertEquals(0, controller.state.value.swipeSelectedCharCount)
        assertEquals(null, bridge.getSelectedText())
        controller.onBackspaceRelease(autoCapEnabled = false)
        assertEquals("saya suka", bridge.fieldValue.value.text)

        // Swipe left 2 chars ("ka") and release -> commits deletion on release only
        controller.onBackspacePressDown(autoCapEnabled = false)
        controller.onBackspaceSwipeHorizontal(accumulatedDragPx = -26f, charStepWidthPx = 12f)
        assertEquals("saya suka", bridge.fieldValue.value.text)
        assertEquals("ka", bridge.getSelectedText())

        controller.onBackspaceRelease(autoCapEnabled = false)
        assertEquals("saya su", bridge.fieldValue.value.text)
        assertEquals(0, controller.state.value.swipeSelectedCharCount)
        assertEquals(1, controller.state.value.undoBufferCount)
        scope.cancel()
    }

    @Test
    fun spacebarCursorStep_movesCursorAccurately() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val bridge = SandboxEditorBridge("abcdef")
        val controller = KetomKeyboardController(bridge, scope, mainDispatcherOverride = Dispatchers.Unconfined)

        controller.onSpacebarDragStart()
        controller.onSpacebarCursorStep(-2)
        assertEquals(4, bridge.fieldValue.value.selection.end)
        controller.onSpacebarCursorStep(1)
        assertEquals(5, bridge.fieldValue.value.selection.end)
        controller.onSpacebarDragEnd(autoCapEnabled = false)
        scope.cancel()
    }

    @Test
    fun autoCapitalization_detectsSentenceBoundaries() {
        assertTrue(KetomKeyboardController.shouldAutoCapitalize(""))
        assertTrue(KetomKeyboardController.shouldAutoCapitalize("Hello. "))
        assertTrue(KetomKeyboardController.shouldAutoCapitalize("Line one\n"))
        assertFalse(KetomKeyboardController.shouldAutoCapitalize("Hello "))
        assertFalse(KetomKeyboardController.shouldAutoCapitalize("Hello."))
    }

    @Test
    fun clipboardCategorizer_andMacroExpansion_workAccurately() {
        assertEquals(ClipboardCategory.LINK, ClipboardCategorizer.categorize("https://kotlinlang.org"))
        assertEquals(ClipboardCategory.CODE, ClipboardCategorizer.categorize("fun main() { println(1) }"))
        assertEquals(ClipboardCategory.ADDRESS, ClipboardCategorizer.categorize("742 Evergreen St, 90210"))
        assertEquals(ClipboardCategory.TEXT, ClipboardCategorizer.categorize("Pick up milk later"))

        val vars = ClipboardCategorizer.extractTemplateVariables("Hi {name}, meet at {place}!")
        assertEquals(listOf("name", "place"), vars)
        val expanded = ClipboardCategorizer.expandTemplate(
            "Hi {name}, meet at {place}!",
            mapOf("name" to "Aliff", "place" to "GMI")
        )
        assertEquals("Hi Aliff, meet at GMI!", expanded)
    }

    @Test
    fun precedingTextCache_avoidsRepeatedIpcDuringRapidTypingAndBackspace() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val delegate = SandboxEditorBridge("")
        var getTextBeforeCursorCalls = 0
        val countingBridge = object : InputConnectionBridge by delegate {
            override fun getTextBeforeCursor(length: Int): String {
                getTextBeforeCursorCalls++
                return delegate.getTextBeforeCursor(length)
            }
        }
        val controller = KetomKeyboardController(
            bridge = countingBridge,
            scope = scope,
            computeDispatcher = Dispatchers.Unconfined,
            ioDispatcher = Dispatchers.Unconfined,
            mainDispatcherOverride = Dispatchers.Unconfined
        )

        // Single initial hydration on focus
        controller.syncAutoCapitalization(autoCapEnabled = true)
        assertEquals(1, getTextBeforeCursorCalls)

        // Rapid sentence typing including spaces & punctuation should incur ZERO additional IPC calls
        "hello. world ".forEach { ch ->
            if (ch == ' ') {
                controller.onSpacebarTouchDown()
                controller.onSpacebarTapCommit(autoCapEnabled = true)
            } else {
                controller.onKeyTap(ch.toString(), autoCapEnabled = true)
            }
        }
        assertEquals("Hello. World ", delegate.fieldValue.value.text)
        assertEquals(ShiftMode.LOWERCASE, controller.state.value.shiftMode)
        assertEquals(1, getTextBeforeCursorCalls)

        // Rapid backspaces should also hit the in-memory cache with ZERO additional IPC calls
        repeat(6) {
            controller.onBackspacePressDown(autoCapEnabled = true)
            controller.onBackspaceRelease(autoCapEnabled = true)
        }
        assertEquals("Hello. ", delegate.fieldValue.value.text)
        assertEquals(ShiftMode.SHIFT_ONCE, controller.state.value.shiftMode)
        assertEquals(1, getTextBeforeCursorCalls)

        scope.cancel()
    }

    @Test
    fun backgroundSnippetAndClipIndexing_populatesDerivedUiModels() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val bridge = SandboxEditorBridge()
        val controller = KetomKeyboardController(
            bridge = bridge,
            scope = scope,
            computeDispatcher = Dispatchers.Unconfined,
            ioDispatcher = Dispatchers.Unconfined,
            mainDispatcherOverride = Dispatchers.Unconfined
        )

        val snippets = listOf(
            com.example.data.local.SnippetEntity(
                id = 1L,
                remoteId = "s1",
                title = "Standup",
                shortcut = "/standup",
                body = "Working on {task} in {repo}",
                category = "macro",
                updatedAtMillis = 100L
            ),
            com.example.data.local.SnippetEntity(
                id = 2L,
                remoteId = "s2",
                title = "Greeting",
                shortcut = "/hi",
                body = "Hello there!",
                category = "reply",
                updatedAtMillis = 90L
            )
        )
        controller.updateSnippetsIndexAsync(snippets)
        assertEquals(2, controller.filteredSnippets.value.size)
        assertEquals(listOf("task", "repo"), controller.filteredSnippets.value.first().variables)

        controller.filterSnippetsAsync("standup")
        assertEquals(1, controller.filteredSnippets.value.size)
        assertEquals("/standup", controller.filteredSnippets.value.first().snippet.shortcut)

        val clips = listOf(
            com.example.data.local.ClipboardEntity(
                id = 10L,
                remoteId = "c1",
                content = "https://example.com\nline2",
                category = ClipboardCategory.LINK.wireValue,
                isPinned = true,
                deviceName = "Xiaomi Pad 7",
                deviceType = com.example.data.model.DeviceType.TABLET.wireValue,
                retentionPolicy = com.example.data.model.RetentionPolicy.NEVER.wireValue,
                createdAtMillis = 100L,
                updatedAtMillis = 100L,
                expiresAtMillis = null
            )
        )
        controller.updateClipboardChipsAsync(clips)
        assertEquals(1, controller.clipChips.value.size)
        assertEquals("https://example.com line", controller.clipChips.value.first().previewText)
        assertTrue(controller.clipChips.value.first().isTabletSource)

        scope.cancel()
    }

    @Test
    fun hapticIntensity_isAppliedAndScaledByController() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val bridge = SandboxEditorBridge()
        val settingsFlow = kotlinx.coroutines.flow.MutableStateFlow(
            com.example.data.local.KetomSettings(
                hapticEnabled = true,
                hapticStrength = 0.4f,
                hapticDurationMs = 12
            )
        )
        val emittedIntensities = mutableListOf<Float>()
        val controller = KetomKeyboardController(
            bridge = bridge,
            scope = scope,
            onHapticTick = { emittedIntensities.add(it) },
            computeDispatcher = Dispatchers.Unconfined,
            ioDispatcher = Dispatchers.Unconfined,
            mainDispatcherOverride = Dispatchers.Unconfined
        )
        controller.bindHapticSettings(settingsFlow)

        controller.onKeyTap("a", autoCapEnabled = false)
        assertEquals(1, emittedIntensities.size)
        assertEquals(0.4f, emittedIntensities[0], 0.001f)

        // Updating DataStore-backed settings updates controller intensity immediately
        settingsFlow.value = settingsFlow.value.copy(hapticStrength = 0.9f, hapticDurationMs = 24)
        controller.onEnterTap(autoCapEnabled = false)
        assertEquals(2, emittedIntensities.size)
        assertEquals(0.99f, emittedIntensities[1], 0.001f)
        assertEquals(24, controller.hapticConfig.value.durationMs)

        // Disabling haptics stops key-press vibrations
        settingsFlow.value = settingsFlow.value.copy(hapticEnabled = false)
        controller.onKeyTap("b", autoCapEnabled = false)
        assertEquals(2, emittedIntensities.size)

        scope.cancel()
    }

    @Test
    fun wordPrediction_learnsRanksReplacesPrefixAndRespectsIncognito() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val bridge = SandboxEditorBridge("")
        val dict = UserDictionary(ioDispatcher = Dispatchers.Unconfined, seedBaseline = true)
        val engine = PredictionEngine(dictionary = dict, computeDispatcher = Dispatchers.Unconfined)
        val controller = KetomKeyboardController(
            bridge = bridge,
            scope = scope,
            computeDispatcher = Dispatchers.Unconfined,
            ioDispatcher = Dispatchers.Unconfined,
            predictionEngine = engine,
            mainDispatcherOverride = Dispatchers.Unconfined
        )
        controller.syncAutoCapitalization(autoCapEnabled = false)

        // Teach custom word "KetomPad" twice in normal mode
        repeat(2) {
            "KetomPad".forEach { ch ->
                controller.onKeyTap(ch.toString(), autoCapEnabled = false, isIncognito = false)
            }
            controller.onSpacebarTapCommit(autoCapEnabled = false, isIncognito = false)
        }
        assertTrue(dict.isLearnedWord("ketompad"))

        // Type partial prefix "keto" -> "ketompad" should rank first and tapping replaces partial prefix cleanly
        "keto".forEach { ch ->
            controller.onKeyTap(ch.toString(), autoCapEnabled = false, isIncognito = false)
        }
        val predictions = controller.predictions.value
        assertTrue(predictions.isNotEmpty())
        assertEquals("ketompad", predictions.first().word.lowercase())

        controller.onPredictionTap(predictions.first(), autoCapEnabled = false, isIncognito = false)
        assertTrue(bridge.fieldValue.value.text.endsWith("ketompad "))

        // Incognito mode must NOT learn new words
        "SecretToken".forEach { ch ->
            controller.onKeyTap(ch.toString(), autoCapEnabled = false, isIncognito = true)
        }
        controller.onSpacebarTapCommit(autoCapEnabled = false, isIncognito = true)
        assertFalse(dict.isLearnedWord("secrettoken"))

        // Long-press removal forgets learned word
        controller.onPredictionLongPressRemove("ketompad", autoCapEnabled = false, isIncognito = false)
        assertFalse(dict.isLearnedWord("ketompad"))

        scope.cancel()
    }

    @Test
    fun emojiMode_switchesCleanlyCommitsAndSkipsRecentInIncognito() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val bridge = SandboxEditorBridge("Hi ")
        val emojiStore = RecentEmojiStore(ioDispatcher = Dispatchers.Unconfined)
        val controller = KetomKeyboardController(
            bridge = bridge,
            scope = scope,
            computeDispatcher = Dispatchers.Unconfined,
            ioDispatcher = Dispatchers.Unconfined,
            recentEmojiStore = emojiStore,
            mainDispatcherOverride = Dispatchers.Unconfined
        )
        controller.syncAutoCapitalization(autoCapEnabled = false)

        controller.toggleEmojiLayer()
        assertEquals(KeyboardLayer.EMOJI, controller.state.value.layer)

        // Commit emoji in normal mode -> recorded in recentEmojis
        controller.onEmojiTap("🚀", autoCapEnabled = false, isIncognito = false)
        assertEquals("Hi 🚀", bridge.fieldValue.value.text)
        assertEquals(listOf("🚀"), controller.recentEmojis.value)

        // Commit emoji in incognito mode -> inserted into editor, NOT recorded in recentEmojis
        controller.onEmojiTap("🕵️", autoCapEnabled = false, isIncognito = true)
        assertEquals("Hi 🚀🕵️", bridge.fieldValue.value.text)
        assertEquals(listOf("🚀"), controller.recentEmojis.value)

        // Return to typing layer
        controller.openTypingLayerFromEmoji()
        assertEquals(KeyboardLayer.ALPHA, controller.state.value.layer)

        scope.cancel()
    }

    @Test
    fun otpExtractor_handlesValidFormatsAndIgnoresPhoneNumbersAndSentences() {
        assertEquals("123456", OtpExtractor.extract("123456"))
        assertEquals("482910", OtpExtractor.extract("G-482910 is your Google verification code."))
        assertEquals("9012", OtpExtractor.extract("Your TAC is 9012. Call +60123456789 if unauthorized."))
        assertEquals("773311", OtpExtractor.extract("Kod pengesahan OTP anda: 773311 (sah 2 minit)."))

        // Ignore normal sentences, phone numbers, dates, and currency values
        assertEquals(null, OtpExtractor.extract("Let's meet at 1234 Elm Street tomorrow"))
        assertEquals(null, OtpExtractor.extract("Call me at +6012-3456789"))
        assertEquals(null, OtpExtractor.extract("Total price is RM 1299 on 2026-11-20"))
    }

    @Test
    fun otpController_commitsClearsExpiresAndNeverLearns() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val otpStore = OtpSessionStore(scope = scope, expirationMs = 150L)
        val bridge = SandboxEditorBridge("")
        val dict = UserDictionary(ioDispatcher = Dispatchers.Unconfined, seedBaseline = false)
        val controller = KetomKeyboardController(
            bridge = bridge,
            scope = scope,
            computeDispatcher = Dispatchers.Unconfined,
            ioDispatcher = Dispatchers.Unconfined,
            predictionEngine = PredictionEngine(dict, Dispatchers.Unconfined),
            otpSessionStore = otpStore,
            mainDispatcherOverride = Dispatchers.Unconfined
        )

        val code = controller.publishOtpCandidate(
            "Your KetomSync verification code is 654321",
            OtpSource.NOTIFICATION
        )
        assertEquals("654321", code)
        assertEquals("654321", controller.detectedOtp.value?.code)

        // Tap commits code directly and immediately clears the chip
        controller.onOtpTap(autoCapEnabled = false, isIncognito = false)
        assertEquals("654321", bridge.fieldValue.value.text)
        assertEquals(null, controller.detectedOtp.value)
        assertFalse(dict.isLearnedWord("654321"))

        // Publish another OTP and verify auto-expiration + dismiss + incognito exit clearing
        controller.publishOtpCandidate("G-112233", OtpSource.CLIPBOARD)
        assertEquals("112233", controller.detectedOtp.value?.code)
        delay(220L)
        assertEquals(null, controller.detectedOtp.value)

        controller.setIncognitoMode(true)
        controller.publishOtpCandidate("OTP: 889900", OtpSource.CLIPBOARD)
        assertEquals("889900", controller.detectedOtp.value?.code)
        controller.setIncognitoMode(false)
        assertEquals(null, controller.detectedOtp.value)

        scope.cancel()
    }

    @Test
    fun undoAutoClearPolicy_clearsExpiredStackAcrossOptionsAndRespectsOff() = runBlocking {
        var fakeNow = 1_000_000L
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val bridge = SandboxEditorBridge("abcdef")
        val controller = KetomKeyboardController(
            bridge = bridge,
            scope = scope,
            computeDispatcher = Dispatchers.Unconfined,
            ioDispatcher = Dispatchers.Unconfined,
            clockMillis = { fakeNow },
            mainDispatcherOverride = Dispatchers.Unconfined
        )

        // Default is 5 minutes
        assertEquals(UndoAutoClearPolicy.FIVE_MINUTES, controller.state.value.undoAutoClearPolicy)

        // Delete two characters -> undoBufferCount == 2
        controller.onBackspacePressDown(autoCapEnabled = false)
        controller.onBackspaceRelease(autoCapEnabled = false)
        fakeNow += 60_000L // +1 min
        controller.onBackspacePressDown(autoCapEnabled = false)
        controller.onBackspaceRelease(autoCapEnabled = false)
        assertEquals(2, controller.state.value.undoBufferCount)

        // Advance 4 minutes (< 5 min since last delete): undo still works
        fakeNow += 4L * 60_000L
        assertFalse(controller.checkUndoExpiration())
        controller.onUndoTap(autoCapEnabled = false)
        assertEquals(1, controller.state.value.undoBufferCount)
        assertEquals("abcde", bridge.fieldValue.value.text)

        // Advance past 5 minutes since last undo action -> IME show clears remaining stale undo
        fakeNow += 5L * 60_000L + 1L
        controller.onImeShown(autoCapEnabled = false)
        assertEquals(0, controller.state.value.undoBufferCount)

        // Switch to 10 minutes -> survives 7 minutes, expires at 10 minutes
        controller.setUndoAutoClearPolicy(UndoAutoClearPolicy.TEN_MINUTES)
        controller.onBackspacePressDown(autoCapEnabled = false)
        controller.onBackspaceRelease(autoCapEnabled = false)
        assertEquals(1, controller.state.value.undoBufferCount)
        fakeNow += 7L * 60_000L
        assertFalse(controller.checkUndoExpiration())
        fakeNow += 3L * 60_000L + 50L
        controller.onUndoTap(autoCapEnabled = false) // checks expiration on undo tap
        assertEquals(0, controller.state.value.undoBufferCount)
        assertEquals("abcd", bridge.fieldValue.value.text)

        // Switch to OFF -> stays indefinitely even after 1 hour
        controller.setUndoAutoClearPolicy(UndoAutoClearPolicy.OFF)
        controller.onBackspacePressDown(autoCapEnabled = false)
        controller.onBackspaceRelease(autoCapEnabled = false)
        fakeNow += 60L * 60_000L
        assertFalse(controller.checkUndoExpiration())
        assertEquals(1, controller.state.value.undoBufferCount)

        scope.cancel()
    }

    @Test
    fun longPressTopRow_replacesTentativeLetterWithMappedDigitCleanly() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val bridge = SandboxEditorBridge("")
        val controller = KetomKeyboardController(
            bridge = bridge,
            scope = scope,
            computeDispatcher = Dispatchers.Unconfined,
            ioDispatcher = Dispatchers.Unconfined,
            mainDispatcherOverride = Dispatchers.Unconfined
        )
        controller.syncAutoCapitalization(autoCapEnabled = true)

        // Quick tap on 'q' at sentence start commits 'Q' immediately; long-press replaces 'Q' with '1'
        val committed = controller.onKeyTap("q", autoCapEnabled = true)
        assertEquals("Q", committed)
        assertEquals("Q", bridge.fieldValue.value.text)

        controller.onKeyLongPressAlternate(
            replacedText = committed,
            alternateText = "1",
            autoCapEnabled = true
        )
        assertEquals("1", bridge.fieldValue.value.text)

        // Subsequent tap + long-press on 'p' -> '0' leaves "10" with zero unwanted letters
        val committedP = controller.onKeyTap("p", autoCapEnabled = true)
        controller.onKeyLongPressAlternate(
            replacedText = committedP,
            alternateText = "0",
            autoCapEnabled = true
        )
        assertEquals("10", bridge.fieldValue.value.text)
        scope.cancel()
    }

    @Test
    fun flickTopRow_immediatelyReplacesTentativeLetterWithMappedDigit() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val bridge = SandboxEditorBridge("Pin ")
        val controller = KetomKeyboardController(
            bridge = bridge,
            scope = scope,
            computeDispatcher = Dispatchers.Unconfined,
            ioDispatcher = Dispatchers.Unconfined,
            mainDispatcherOverride = Dispatchers.Unconfined
        )
        controller.syncAutoCapitalization(autoCapEnabled = false)

        // Rapid pull-down flick on 'w' -> '2', 'o' -> '9', 'p' -> '0'
        val tW = controller.onKeyTap("w", autoCapEnabled = false)
        controller.onKeyFlickAlternate(replacedText = tW, alternateText = "2", autoCapEnabled = false)

        val tO = controller.onKeyTap("o", autoCapEnabled = false)
        controller.onKeyFlickAlternate(replacedText = tO, alternateText = "9", autoCapEnabled = false)

        val tP = controller.onKeyTap("p", autoCapEnabled = false)
        controller.onKeyFlickAlternate(replacedText = tP, alternateText = "0", autoCapEnabled = false)

        assertEquals("Pin 290", bridge.fieldValue.value.text)
        scope.cancel()
    }

    @Test
    fun holdAndPullDown_supportsFastBurstRepeatAndSpacebarPredictionAccept() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val bridge = SandboxEditorBridge("")
        val dict = UserDictionary(ioDispatcher = Dispatchers.Unconfined, seedBaseline = false)
        dict.recordWord("ketomsync", previousWord = null, isIncognito = false)
        val controller = KetomKeyboardController(
            bridge = bridge,
            scope = scope,
            computeDispatcher = Dispatchers.Unconfined,
            ioDispatcher = Dispatchers.Unconfined,
            predictionEngine = PredictionEngine(dict, Dispatchers.Unconfined),
            mainDispatcherOverride = Dispatchers.Unconfined
        )
        controller.syncAutoCapitalization(autoCapEnabled = false)

        // Burst repeat on 'a' after initial tap (initial SHIFT_ONCE capitalizes first char -> "Aaa")
        controller.onKeyTap("a", autoCapEnabled = false)
        controller.onKeyBurstRepeatStep("a", autoCapEnabled = false)
        controller.onKeyBurstRepeatStep("a", autoCapEnabled = false)
        assertEquals("Aaa", bridge.fieldValue.value.text)

        // Turbo pull-down backspace removes characters cleanly
        assertTrue(controller.onBackspaceTurboPullDownStep(autoCapEnabled = false))
        assertTrue(controller.onBackspaceTurboPullDownStep(autoCapEnabled = false))
        assertTrue(controller.onBackspaceTurboPullDownStep(autoCapEnabled = false))
        assertEquals("", bridge.fieldValue.value.text)

        // Type prefix "keto" -> Spacebar hold-and-pull-down accepts top prediction "ketomsync"
        "keto".forEach { ch -> controller.onKeyTap(ch.toString(), autoCapEnabled = false) }
        val accepted = controller.onSpacebarPullDownQuickAction(autoCapEnabled = false)
        assertEquals("ketomsync", accepted)
        assertEquals("ketomsync ", bridge.fieldValue.value.text)

        scope.cancel()
    }

    @Test
    fun undoEnabled_clearsStackWhenDisabledAndBlocksRecordingUntilReenabled() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val bridge = SandboxEditorBridge("hello world")
        val controller = KetomKeyboardController(
            bridge = bridge,
            scope = scope,
            computeDispatcher = Dispatchers.Unconfined,
            ioDispatcher = Dispatchers.Unconfined,
            initialUndoEnabled = true,
            mainDispatcherOverride = Dispatchers.Unconfined
        )

        // Delete two chars while enabled -> recorded on undo stack
        controller.onBackspacePressDown(autoCapEnabled = false)
        controller.onBackspaceRelease(autoCapEnabled = false)
        controller.onBackspacePressDown(autoCapEnabled = false)
        controller.onBackspaceRelease(autoCapEnabled = false)
        assertTrue(controller.undoEnabledFlow.value)
        assertEquals(2, controller.state.value.undoBufferCount)

        // Turn undoEnabled off -> immediately clears undo stack and blocks new undo recording
        controller.setUndoEnabled(false)
        assertFalse(controller.undoEnabledFlow.value)
        assertFalse(controller.state.value.undoEnabled)
        assertEquals(0, controller.state.value.undoBufferCount)

        controller.onBackspacePressDown(autoCapEnabled = false)
        controller.onBackspaceRelease(autoCapEnabled = false)
        assertEquals(0, controller.state.value.undoBufferCount)
        val textAfterDelete = bridge.fieldValue.value.text
        controller.onUndoTap(autoCapEnabled = false)
        assertEquals(textAfterDelete, bridge.fieldValue.value.text)

        // Turn undoEnabled back on -> cleanly resumes undo recording
        controller.setUndoEnabled(true)
        assertTrue(controller.undoEnabledFlow.value)
        assertTrue(controller.state.value.undoEnabled)
        controller.onBackspacePressDown(autoCapEnabled = false)
        controller.onBackspaceRelease(autoCapEnabled = false)
        assertEquals(1, controller.state.value.undoBufferCount)
        controller.onUndoTap(autoCapEnabled = false)
        assertEquals(textAfterDelete, bridge.fieldValue.value.text)

        scope.cancel()
    }

    @Test
    fun glideTyping_learnsCustomWordsPredictsOnPathSwapsAlternatesAndRespectsIncognito() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val bridge = SandboxEditorBridge("")
        val dict = UserDictionary(ioDispatcher = Dispatchers.Unconfined, seedBaseline = true)
        val predEngine = PredictionEngine(dictionary = dict, computeDispatcher = Dispatchers.Unconfined)
        val glideEngine = GlideTypingEngine(dictionary = dict, computeDispatcher = Dispatchers.Unconfined)
        val controller = KetomKeyboardController(
            bridge = bridge,
            scope = scope,
            computeDispatcher = Dispatchers.Unconfined,
            ioDispatcher = Dispatchers.Unconfined,
            predictionEngine = predEngine,
            glideTypingEngine = glideEngine,
            mainDispatcherOverride = Dispatchers.Unconfined
        )
        controller.syncAutoCapitalization(autoCapEnabled = false)

        // Standard QWERTY test geometry (100px key width/height)
        val row1 = "qwertyuiop"
        val row2 = "asdfghjkl"
        val row3 = "zxcvbnm"
        val keyMap = HashMap<Char, GlideKeyCoordinate>()
        row1.forEachIndexed { idx, ch ->
            keyMap[ch] = GlideKeyCoordinate(ch, 50f + idx * 100f, 50f, 96f, 96f)
        }
        row2.forEachIndexed { idx, ch ->
            keyMap[ch] = GlideKeyCoordinate(ch, 100f + idx * 100f, 150f, 96f, 96f)
        }
        row3.forEachIndexed { idx, ch ->
            keyMap[ch] = GlideKeyCoordinate(ch, 200f + idx * 100f, 250f, 96f, 96f)
        }
        val geometry = GlideKeyboardGeometry(keys = keyMap, avgKeyWidth = 96f, avgKeyHeight = 96f)

        fun trajectoryForWord(word: String): List<GlidePoint> {
            val pts = ArrayList<GlidePoint>()
            val centers = word.map { keyMap.getValue(it) }
            for (i in 0 until centers.size - 1) {
                val a = centers[i]
                val b = centers[i + 1]
                for (step in 0..3) {
                    val t = step / 4f
                    pts.add(
                        GlidePoint(
                            x = a.centerX + (b.centerX - a.centerX) * t,
                            y = a.centerY + (b.centerY - a.centerY) * t,
                            timeMs = (i * 4 + step) * 16L
                        )
                    )
                }
            }
            val last = centers.last()
            pts.add(GlidePoint(last.centerX, last.centerY, centers.size * 64L))
            return pts
        }

        // Teach custom word "ketom" twice so adaptive ranking boosts it strongly
        repeat(2) {
            dict.recordWord("ketom", previousWord = null, isIncognito = false)
        }

        // Simulate ACTION_DOWN on 'k' followed by glide trajectory k -> e -> t -> o -> m
        val tentativeK = controller.onKeyTap("k", autoCapEnabled = false, isIncognito = false)
        controller.onGlideStart(replacedInitialText = tentativeK, autoCapEnabled = false)
        assertTrue(controller.state.value.isGliding)
        assertEquals("", bridge.fieldValue.value.text)

        val path = trajectoryForWord("ketom")
        controller.onGlideTrajectoryUpdate(geometry, path, autoCapEnabled = false)
        delay(30L)
        controller.onGlideComplete(geometry, path, autoCapEnabled = false, isIncognito = false)

        assertFalse(controller.state.value.isGliding)
        assertEquals("Ketom ", bridge.fieldValue.value.text)
        assertTrue(dict.isLearnedWord("ketom"))

        // If user taps an alternate suggestion right after glide commit, it swaps cleanly in place
        val altPrediction = controller.predictions.value.getOrNull(1)
        if (altPrediction != null) {
            controller.onPredictionTap(altPrediction, autoCapEnabled = false, isIncognito = false)
            assertEquals("${altPrediction.displayWord} ", bridge.fieldValue.value.text)
        }

        // Incognito glide commit must NOT record new words into UserDictionary
        val learnedBeforeIncognito = dict.getLearnedCount()
        assertFalse(dict.isLearnedWord("hello"))
        val privateWordPts = trajectoryForWord("hello")
        val initialH = controller.onKeyTap("h", autoCapEnabled = false, isIncognito = true)
        controller.onGlideStart(replacedInitialText = initialH, autoCapEnabled = false)
        controller.onGlideComplete(geometry, privateWordPts, autoCapEnabled = false, isIncognito = true)
        assertEquals(learnedBeforeIncognito, dict.getLearnedCount())
        assertFalse(dict.isLearnedWord("hello"))

        scope.cancel()
    }

    @Test
    fun quickPasteChip_consumeOnTapDismissesWithoutResurfacingUntilRecopied() = runBlocking {
        var fakeNow = 5_000_000L
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val bridge = SandboxEditorBridge("")
        val controller = KetomKeyboardController(
            bridge = bridge,
            scope = scope,
            computeDispatcher = Dispatchers.Unconfined,
            ioDispatcher = Dispatchers.Unconfined,
            clockMillis = { fakeNow },
            clipChipTtlMs = 5L * 60_000L,
            mainDispatcherOverride = Dispatchers.Unconfined
        )

        val clipUrl = com.example.data.local.ClipboardEntity(
            id = 101L,
            remoteId = "url_1",
            content = "https://ketomsync.app",
            category = ClipboardCategory.LINK.wireValue,
            isPinned = false,
            deviceName = "Pixel 9",
            deviceType = com.example.data.model.DeviceType.PHONE.wireValue,
            retentionPolicy = com.example.data.model.RetentionPolicy.TWENTY_FOUR_HOURS.wireValue,
            createdAtMillis = fakeNow,
            updatedAtMillis = fakeNow
        )
        val clipNote = com.example.data.local.ClipboardEntity(
            id = 102L,
            remoteId = "note_1",
            content = "Meet at 3pm",
            category = ClipboardCategory.TEXT.wireValue,
            isPinned = false,
            deviceName = "Xiaomi Pad 7",
            deviceType = com.example.data.model.DeviceType.TABLET.wireValue,
            retentionPolicy = com.example.data.model.RetentionPolicy.TWENTY_FOUR_HOURS.wireValue,
            createdAtMillis = fakeNow - 10_000L,
            updatedAtMillis = fakeNow - 10_000L
        )

        controller.updateClipboardChipsAsync(listOf(clipUrl, clipNote))
        assertEquals(2, controller.clipChips.value.size)

        // Tap quick-paste URL chip -> commits into editor and immediately dismisses that chip
        controller.onClipChipTap(clipUrl, autoCapEnabled = false)
        assertEquals("https://ketomsync.app", bridge.fieldValue.value.text)
        assertEquals(1, controller.clipChips.value.size)
        assertEquals(102L, controller.clipChips.value.first().entity.id)

        // Re-emitting the unchanged clipboard history must NOT re-surface the already-pasted chip
        controller.updateClipboardChipsAsync(listOf(clipUrl, clipNote))
        assertEquals(1, controller.clipChips.value.size)
        assertEquals("Meet at 3pm", controller.clipChips.value.first().entity.content)

        // Explicitly copying the same URL again later (newer updatedAtMillis) surfaces a fresh chip
        fakeNow += 15_000L
        val recopiedUrl = clipUrl.copy(updatedAtMillis = fakeNow)
        controller.updateClipboardChipsAsync(listOf(recopiedUrl, clipNote))
        assertEquals(2, controller.clipChips.value.size)
        assertEquals("https://ketomsync.app", controller.clipChips.value.first().entity.content)

        scope.cancel()
    }

    @Test
    fun quickPasteChip_expiresUnpinnedAfterTtlAndClearsTransientIncognitoOnImeFinish() = runBlocking {
        var fakeNow = 10_000_000L
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val bridge = SandboxEditorBridge("")
        val controller = KetomKeyboardController(
            bridge = bridge,
            scope = scope,
            computeDispatcher = Dispatchers.Unconfined,
            ioDispatcher = Dispatchers.Unconfined,
            clockMillis = { fakeNow },
            clipChipTtlMs = 5L * 60_000L,
            mainDispatcherOverride = Dispatchers.Unconfined
        )

        val unpinnedClip = com.example.data.local.ClipboardEntity(
            id = 201L,
            content = "transient-url",
            category = ClipboardCategory.LINK.wireValue,
            isPinned = false,
            deviceName = "Pixel 9",
            createdAtMillis = fakeNow,
            updatedAtMillis = fakeNow
        )
        val pinnedClip = com.example.data.local.ClipboardEntity(
            id = 202L,
            content = "pinned-template",
            category = ClipboardCategory.TEXT.wireValue,
            isPinned = true,
            deviceName = "Pixel 9",
            createdAtMillis = 100L,
            updatedAtMillis = 100L
        )

        controller.updateClipboardChipsAsync(listOf(unpinnedClip, pinnedClip))
        assertEquals(2, controller.clipChips.value.size)

        // Before 5-minute TTL elapses: both remain
        fakeNow += 4L * 60_000L
        controller.pruneExpiredClipChips()
        assertEquals(2, controller.clipChips.value.size)

        // Past 5-minute TTL: unpinned expires on IME show while pinned stays available
        fakeNow += 61_000L
        controller.onImeShown(autoCapEnabled = false)
        assertEquals(1, controller.clipChips.value.size)
        assertEquals(202L, controller.clipChips.value.first().entity.id)

        // Transient incognito clip (negative ID) is cleared cleanly on IME finish
        val incognitoTransient = com.example.data.local.ClipboardEntity(
            id = -fakeNow,
            content = "secret-one-time-link",
            category = ClipboardCategory.LINK.wireValue,
            isPinned = false,
            deviceName = "Pixel 9 (Incognito)",
            createdAtMillis = fakeNow,
            updatedAtMillis = fakeNow
        )
        controller.setIncognitoMode(true)
        controller.updateClipboardChipsAsync(listOf(incognitoTransient, pinnedClip))
        assertEquals(2, controller.clipChips.value.size)

        controller.onImeFinished(isIncognito = true)
        assertEquals(1, controller.clipChips.value.size)
        assertEquals(202L, controller.clipChips.value.first().entity.id)

        scope.cancel()
    }

    @Test
    fun englishLexiconAndContextAwareness_completesContraPrefixAndAdaptsToSentenceTopic() = runBlocking {
        val assetFile = listOf(
            java.io.File("src/main/assets/english_lexicon.tsv"),
            java.io.File("app/src/main/assets/english_lexicon.tsv")
        ).first { it.exists() }

        val dict = UserDictionary(
            ioDispatcher = Dispatchers.Unconfined,
            seedBaseline = true,
            lexiconLoader = FileLexiconLoader(assetFile)
        )
        dict.loadFromPersistence()
        assertTrue(dict.getLexiconSize() > 1000)

        val engine = PredictionEngine(dictionary = dict, computeDispatcher = Dispatchers.Unconfined)

        // 1. Rich prefix completions for "contra" even before any personal history
        val neutralWords = engine.predict(
            prefix = "contra",
            previousWord = null,
            capitalizeFirst = false,
            limit = 4
        ).map { it.word.lowercase() }
        assertTrue(neutralWords.contains("contract"))
        assertTrue(neutralWords.contains("contrast"))
        assertTrue(neutralWords.contains("contractor"))
        assertTrue(neutralWords.contains("contradiction"))

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

        // 2. Work/project sentence boosts "contractor" to #1
        val workBridge = SandboxEditorBridge("We need to hire a reliable ")
        val workController = KetomKeyboardController(
            bridge = workBridge,
            scope = scope,
            computeDispatcher = Dispatchers.Unconfined,
            ioDispatcher = Dispatchers.Unconfined,
            predictionEngine = engine,
            mainDispatcherOverride = Dispatchers.Unconfined
        )
        workController.syncAutoCapitalization(autoCapEnabled = false)
        "contra".forEach { ch -> workController.onKeyTap(ch.toString(), autoCapEnabled = false) }
        assertEquals("contractor", workController.predictions.value.first().word.lowercase())

        // 3. Logic/argument sentence boosts "contradiction" to #1
        val logicBridge = SandboxEditorBridge("That argument contains a logical ")
        val logicController = KetomKeyboardController(
            bridge = logicBridge,
            scope = scope,
            computeDispatcher = Dispatchers.Unconfined,
            ioDispatcher = Dispatchers.Unconfined,
            predictionEngine = engine,
            mainDispatcherOverride = Dispatchers.Unconfined
        )
        logicController.syncAutoCapitalization(autoCapEnabled = false)
        "contra".forEach { ch -> logicController.onKeyTap(ch.toString(), autoCapEnabled = false) }
        assertEquals("contradiction", logicController.predictions.value.first().word.lowercase())

        // 4. Design/visual sentence boosts "contrast" to #1
        val designBridge = SandboxEditorBridge("Adjust screen brightness and color ")
        val designController = KetomKeyboardController(
            bridge = designBridge,
            scope = scope,
            computeDispatcher = Dispatchers.Unconfined,
            ioDispatcher = Dispatchers.Unconfined,
            predictionEngine = engine,
            mainDispatcherOverride = Dispatchers.Unconfined
        )
        designController.syncAutoCapitalization(autoCapEnabled = false)
        "contra".forEach { ch -> designController.onKeyTap(ch.toString(), autoCapEnabled = false) }
        assertEquals("contrast", designController.predictions.value.first().word.lowercase())

        scope.cancel()
    }

    @Test
    fun coOccurrenceLearning_adaptsWithinSentenceContextAndRespectsIncognito() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val dict = UserDictionary(ioDispatcher = Dispatchers.Unconfined, seedBaseline = true)
        val engine = PredictionEngine(dictionary = dict, computeDispatcher = Dispatchers.Unconfined)

        // Teach two custom words sharing the same prefix "ket":
        // "ketomalpha" co-occurs with "deployment", while "ketombudget" co-occurs with "invoice".
        repeat(2) {
            dict.recordWord("ketomalpha", previousWord = null, isIncognito = false, contextWords = listOf("deployment"))
            dict.recordWord("ketombudget", previousWord = null, isIncognito = false, contextWords = listOf("invoice"))
        }

        val bridgeDeploy = SandboxEditorBridge("Start the deployment ")
        val controller = KetomKeyboardController(
            bridge = bridgeDeploy,
            scope = scope,
            computeDispatcher = Dispatchers.Unconfined,
            ioDispatcher = Dispatchers.Unconfined,
            predictionEngine = engine,
            mainDispatcherOverride = Dispatchers.Unconfined
        )
        controller.syncAutoCapitalization(autoCapEnabled = false)
        "ket".forEach { ch -> controller.onKeyTap(ch.toString(), autoCapEnabled = false, isIncognito = false) }
        assertEquals("ketomalpha", controller.predictions.value.first().word.lowercase())

        // Switch sentence context to "invoice" -> "ketombudget" wins for same "ket" prefix
        val bridgeInvoice = SandboxEditorBridge("Review the invoice ")
        val controller2 = KetomKeyboardController(
            bridge = bridgeInvoice,
            scope = scope,
            computeDispatcher = Dispatchers.Unconfined,
            ioDispatcher = Dispatchers.Unconfined,
            predictionEngine = engine,
            mainDispatcherOverride = Dispatchers.Unconfined
        )
        controller2.syncAutoCapitalization(autoCapEnabled = false)
        "ket".forEach { ch -> controller2.onKeyTap(ch.toString(), autoCapEnabled = false, isIncognito = false) }
        assertEquals("ketombudget", controller2.predictions.value.first().word.lowercase())

        // Incognito typing must not learn words or co-occurrences
        "ketomsecret ".forEach { ch ->
            controller2.onKeyTap(ch.toString(), autoCapEnabled = false, isIncognito = true)
        }
        assertFalse(dict.isLearnedWord("ketomsecret"))

        scope.cancel()
    }

    @Test
    fun keyboardHeightScale_persistsPhoneAndTabletSeparatelyAndClampsBounds() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val bridge = SandboxEditorBridge("")
        val controller = KetomKeyboardController(
            bridge = bridge,
            scope = scope,
            initialPhoneHeightScale = 0.50f,
            initialTabletHeightScale = 1.80f,
            mainDispatcherOverride = Dispatchers.Unconfined
        )

        // Initial values are clamped to [0.85f, 1.35f]
        assertEquals(0.85f, controller.phoneHeightScaleFlow.value, 0.001f)
        assertEquals(1.35f, controller.tabletHeightScaleFlow.value, 0.001f)

        // Updating phone scale does not alter tablet scale, and vice versa
        controller.setKeyboardHeightScale(isTablet = false, scale = 1.14f)
        assertEquals(1.14f, controller.activeHeightScale(isTablet = false), 0.001f)
        assertEquals(1.35f, controller.activeHeightScale(isTablet = true), 0.001f)

        controller.setKeyboardHeightScale(isTablet = true, scale = 0.88f)
        assertEquals(0.88f, controller.activeHeightScale(isTablet = true), 0.001f)
        assertEquals(1.14f, controller.activeHeightScale(isTablet = false), 0.001f)

        // Stepping rounds cleanly in 5% increments within bounds
        val stepped = controller.stepKeyboardHeightScale(isTablet = false, delta = 0.05f)
        assertEquals(1.20f, stepped, 0.001f)
        assertEquals(0.88f, controller.activeHeightScale(isTablet = true), 0.001f)

        // Binding DataStore settings syncs both phone & tablet height scales cleanly
        val settingsFlow = kotlinx.coroutines.flow.MutableStateFlow(
            com.example.data.local.KetomSettings(
                phoneKeyboardHeightScale = 0.92f,
                tabletKeyboardHeightScale = 1.24f
            )
        )
        controller.bindHapticSettings(settingsFlow)
        assertEquals(0.92f, controller.phoneHeightScaleFlow.value, 0.001f)
        assertEquals(1.24f, controller.tabletHeightScaleFlow.value, 0.001f)

        scope.cancel()
    }

    @Test
    fun adaptiveMetrics_scalesPhoneAndTabletIndependentlyAndKeepsGesturesAligned() {
        // Default scale preserves exact baseline key heights and gesture thresholds
        val phoneDefault = computeAdaptiveMetrics(
            availableWidth = androidx.compose.ui.unit.Dp(390f),
            boundedHeight = null,
            isTabletWidth = false,
            phoneHeightScale = 1.0f,
            tabletHeightScale = 1.28f
        )
        assertEquals(48f, phoneDefault.keyHeight.value, 0.01f)
        assertEquals(16f, phoneDefault.numberFlickThresholdDp.value, 0.01f)
        assertEquals(24f, phoneDefault.pullDownThresholdDp.value, 0.01f)
        assertEquals(12f, phoneDefault.charSwipeStepDp.value, 0.01f)

        // Tall phone scale raises key height while keeping Q–P flick threshold comfortably inside key
        val phoneExtraTall = computeAdaptiveMetrics(
            availableWidth = androidx.compose.ui.unit.Dp(390f),
            boundedHeight = null,
            isTabletWidth = false,
            phoneHeightScale = 1.28f,
            tabletHeightScale = 0.88f
        )
        assertEquals(48f * 1.28f, phoneExtraTall.keyHeight.value, 0.05f)
        assertTrue(phoneExtraTall.numberFlickThresholdDp.value <= phoneExtraTall.keyHeight.value * 0.40f)
        assertTrue(phoneExtraTall.pullDownThresholdDp.value <= phoneExtraTall.keyHeight.value * 0.62f)
        assertEquals(12f, phoneExtraTall.charSwipeStepDp.value, 0.01f)

        // Tablet width selects tabletHeightScale even if surface width is narrowed (e.g. one-handed mode)
        val tabletOneHanded = computeAdaptiveMetrics(
            availableWidth = androidx.compose.ui.unit.Dp(450f),
            boundedHeight = null,
            isTabletWidth = true,
            phoneHeightScale = 0.88f,
            tabletHeightScale = 1.20f
        )
        assertEquals(48f * 1.20f, tabletOneHanded.keyHeight.value, 0.05f)

        // Tablet full portrait uses tablet scale independently of phone scale
        val tabletCompact = computeAdaptiveMetrics(
            availableWidth = androidx.compose.ui.unit.Dp(768f),
            boundedHeight = null,
            isTabletWidth = true,
            phoneHeightScale = 1.30f,
            tabletHeightScale = 0.88f
        )
        assertEquals(64f * 0.88f, tabletCompact.keyHeight.value, 0.05f)
        assertTrue(tabletCompact.numberFlickThresholdDp.value <= tabletCompact.keyHeight.value * 0.40f)

        // Bounded container height clamps Extra Tall cleanly without letting flick exceed key height
        val crampedPhone = computeAdaptiveMetrics(
            availableWidth = androidx.compose.ui.unit.Dp(390f),
            boundedHeight = androidx.compose.ui.unit.Dp(260f),
            isTabletWidth = false,
            phoneHeightScale = 1.35f,
            tabletHeightScale = 1.0f
        )
        assertTrue(crampedPhone.keyHeight.value < 48f * 1.35f)
        assertTrue(crampedPhone.keyHeight.value >= 36f)
        assertTrue(crampedPhone.numberFlickThresholdDp.value <= crampedPhone.keyHeight.value * 0.40f)
    }

    @Test
    fun holdToRepeatBackspace_defersUndoAndPredictionsUntilReleaseAndRestoresEntireSpan() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val bridge = SandboxEditorBridge("KetomSync hello world")
        val controller = KetomKeyboardController(
            bridge = bridge,
            scope = scope,
            computeDispatcher = Dispatchers.Unconfined,
            ioDispatcher = Dispatchers.Unconfined,
            mainDispatcherOverride = Dispatchers.Unconfined
        )
        controller.syncAutoCapitalization(autoCapEnabled = false)

        // Hold past Phase 1 (360ms word delete) and into Phase 2 accelerated char repeat (600ms+)
        controller.onBackspacePressDown(autoCapEnabled = false)
        delay(820L)

        // During continuous hold repeat: repeating flag is active, undo stack stays untouched (0), no word highlight churn
        assertTrue(controller.isBackspaceRepeatingFlow.value)
        assertEquals(0, controller.undoBufferCountFlow.value)
        assertEquals(0, controller.state.value.undoBufferCount)
        assertFalse(controller.isWordDeleteHighlightFlow.value)
        val textAtRelease = bridge.fieldValue.value.text
        assertTrue(textAtRelease.length < "KetomSync hello".length)

        // Release commits 1 batched undo entry and resets repeating flag cleanly
        controller.onBackspaceRelease(autoCapEnabled = false)
        assertFalse(controller.isBackspaceRepeatingFlow.value)
        assertEquals(1, controller.undoBufferCountFlow.value)
        assertEquals(1, controller.state.value.undoBufferCount)

        // Single Undo tap restores the entire deleted span in exact original character order
        controller.onUndoTap(autoCapEnabled = false)
        assertEquals("KetomSync hello world", bridge.fieldValue.value.text)
        assertEquals(0, controller.undoBufferCountFlow.value)

        scope.cancel()
    }

    @Test
    fun turboPullDownBackspace_batchesRepeatTicksIntoSingleUndoOnRelease() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val bridge = SandboxEditorBridge("abcdef")
        val controller = KetomKeyboardController(
            bridge = bridge,
            scope = scope,
            computeDispatcher = Dispatchers.Unconfined,
            ioDispatcher = Dispatchers.Unconfined,
            mainDispatcherOverride = Dispatchers.Unconfined
        )
        controller.syncAutoCapitalization(autoCapEnabled = false)

        controller.onBackspacePressDown(autoCapEnabled = false)
        assertTrue(controller.onBackspaceTurboPullDownStep(autoCapEnabled = false))
        assertTrue(controller.onBackspaceTurboPullDownStep(autoCapEnabled = false))
        assertTrue(controller.onBackspaceTurboPullDownStep(autoCapEnabled = false))
        assertTrue(controller.isBackspaceRepeatingFlow.value)
        assertEquals("abc", bridge.fieldValue.value.text)
        // Undo stack deferred until finger lift
        assertEquals(0, controller.undoBufferCountFlow.value)

        controller.onBackspaceRelease(autoCapEnabled = false)
        assertFalse(controller.isBackspaceRepeatingFlow.value)
        assertEquals(1, controller.undoBufferCountFlow.value)

        controller.onUndoTap(autoCapEnabled = false)
        assertEquals("abcdef", bridge.fieldValue.value.text)
        assertEquals(0, controller.undoBufferCountFlow.value)

        scope.cancel()
    }

    @Test
    fun idempotentUndoFloorToggle_preservesStackWithoutRedundantUpdates() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val bridge = SandboxEditorBridge("KetomSync")
        var nowMs = 1_000L
        val controller = KetomKeyboardController(
            bridge = bridge,
            scope = scope,
            computeDispatcher = Dispatchers.Unconfined,
            ioDispatcher = Dispatchers.Unconfined,
            initialUndoEnabled = true,
            clockMillis = { nowMs },
            mainDispatcherOverride = Dispatchers.Unconfined
        )
        controller.syncAutoCapitalization(autoCapEnabled = false)

        controller.onBackspacePressDown(autoCapEnabled = false)
        controller.onBackspaceRelease(autoCapEnabled = false)
        assertEquals(1, controller.undoBufferCountFlow.value)

        // Switching Undo Floor policy updates policy cleanly and idempotent repeat is a no-op
        controller.setUndoAutoClearPolicy(UndoAutoClearPolicy.TEN_MINUTES)
        assertEquals(UndoAutoClearPolicy.TEN_MINUTES, controller.undoAutoClearPolicyFlow.value)
        assertEquals(1, controller.undoBufferCountFlow.value)

        nowMs += 2_000L
        controller.setUndoAutoClearPolicy(UndoAutoClearPolicy.TEN_MINUTES)
        controller.setUndoEnabled(true)
        assertEquals(UndoAutoClearPolicy.TEN_MINUTES, controller.undoAutoClearPolicyFlow.value)
        assertTrue(controller.undoEnabledFlow.value)
        assertEquals(1, controller.undoBufferCountFlow.value)

        // Switching directly between policies with unexpired entry keeps stack intact
        controller.setUndoAutoClearPolicy(UndoAutoClearPolicy.FIFTEEN_MINUTES)
        controller.setUndoAutoClearPolicy(UndoAutoClearPolicy.OFF)
        controller.setUndoAutoClearPolicy(UndoAutoClearPolicy.FIVE_MINUTES)
        assertEquals(UndoAutoClearPolicy.FIVE_MINUTES, controller.undoAutoClearPolicyFlow.value)
        assertEquals(1, controller.undoBufferCountFlow.value)

        scope.cancel()
    }

    @Test
    fun customThemeConfig_cachesClampedValuesInMemoryAndResetsCleanly() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val bridge = SandboxEditorBridge()
        val controller = KetomKeyboardController(
            bridge = bridge,
            scope = scope,
            computeDispatcher = Dispatchers.Unconfined,
            ioDispatcher = Dispatchers.Unconfined,
            mainDispatcherOverride = Dispatchers.Unconfined
        )

        val custom = KeyboardThemeConfig(
            keyboardBackgroundArgb = 0xFF000000.toInt(),
            letterKeyArgb = 0xFF1F2937.toInt(),
            modifierKeyArgb = 0xFF111827.toInt(),
            accentArgb = 0xFF06B6D4.toInt(),
            keyCornerRadiusDp = 99f, // clamps to MAX_KEY_CORNER_RADIUS_DP
            showKeyBorder = true,
            showNumberHints = false
        )
        controller.setThemeConfig(custom)

        assertEquals(MAX_KEY_CORNER_RADIUS_DP, controller.keyCornerRadiusDpFlow.value!!, 0.001f)
        assertTrue(controller.showKeyBorderFlow.value)
        assertFalse(controller.showNumberHintsFlow.value)
        assertEquals(0xFF06B6D4.toInt(), controller.themeConfigFlow.value.accentArgb)

        // Reset restores default/dynamic state cleanly
        controller.resetThemeConfig()
        assertEquals(KeyboardThemeConfig(), controller.themeConfigFlow.value)
        assertEquals(null, controller.keyCornerRadiusDpFlow.value)
        assertFalse(controller.showKeyBorderFlow.value)
        assertTrue(controller.showNumberHintsFlow.value)

        scope.cancel()
    }

    @Test
    fun keyTouchAnimationsEnabled_updatesIdempotentlyAndSyncsFromSettings() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val bridge = SandboxEditorBridge()
        val controller = KetomKeyboardController(
            bridge = bridge,
            scope = scope,
            computeDispatcher = Dispatchers.Unconfined,
            ioDispatcher = Dispatchers.Unconfined,
            mainDispatcherOverride = Dispatchers.Unconfined
        )

        // Default is enabled
        assertTrue(controller.keyTouchAnimationsEnabledFlow.value)

        // Updating toggles cached flow cleanly without redundant work
        controller.setKeyTouchAnimationsEnabled(false)
        assertFalse(controller.keyTouchAnimationsEnabledFlow.value)
        controller.setKeyTouchAnimationsEnabled(false)
        assertFalse(controller.keyTouchAnimationsEnabledFlow.value)

        // Binding DataStore-backed settings updates keyTouchAnimationsEnabledFlow automatically
        val settingsFlow = kotlinx.coroutines.flow.MutableStateFlow(
            com.example.data.local.KetomSettings(keyTouchAnimationsEnabled = true)
        )
        controller.bindHapticSettings(settingsFlow)
        assertTrue(controller.keyTouchAnimationsEnabledFlow.value)

        settingsFlow.value = settingsFlow.value.copy(keyTouchAnimationsEnabled = false)
        assertFalse(controller.keyTouchAnimationsEnabledFlow.value)

        scope.cancel()
    }

    @Test
    fun glideTrajectoryCoalescing_throttlesRapidMovesAndScoresLatestPath() = runBlocking {
        var fakeNow = 10_000L
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val bridge = SandboxEditorBridge("")
        val dict = UserDictionary(ioDispatcher = Dispatchers.Unconfined, seedBaseline = false)
        dict.recordWord("ketom", previousWord = null, isIncognito = false)
        val engine = GlideTypingEngine(dictionary = dict, computeDispatcher = Dispatchers.Unconfined)
        val controller = KetomKeyboardController(
            bridge = bridge,
            scope = scope,
            computeDispatcher = Dispatchers.Unconfined,
            ioDispatcher = Dispatchers.Unconfined,
            glideTypingEngine = engine,
            clockMillis = { fakeNow },
            mainDispatcherOverride = Dispatchers.Unconfined
        )

        val keyMap = hashMapOf(
            'k' to GlideKeyCoordinate('k', 750f, 150f, 96f, 96f),
            'e' to GlideKeyCoordinate('e', 250f, 50f, 96f, 96f),
            't' to GlideKeyCoordinate('t', 450f, 50f, 96f, 96f),
            'o' to GlideKeyCoordinate('o', 850f, 50f, 96f, 96f),
            'm' to GlideKeyCoordinate('m', 750f, 250f, 96f, 96f)
        )
        val geometry = GlideKeyboardGeometry(keys = keyMap, avgKeyWidth = 96f, avgKeyHeight = 96f)

        val initialK = controller.onKeyTap("k", autoCapEnabled = false)
        controller.onGlideStart(replacedInitialText = initialK, autoCapEnabled = false)

        val path = listOf(
            GlidePoint(750f, 150f, 0L),
            GlidePoint(250f, 50f, 10L),
            GlidePoint(450f, 50f, 20L),
            GlidePoint(850f, 50f, 30L),
            GlidePoint(750f, 250f, 40L)
        )
        // First update scores immediately even at initial timestamp; rapid <36ms bursts coalesce cleanly
        controller.onGlideTrajectoryUpdate(geometry, path.subList(0, 3), autoCapEnabled = false)
        fakeNow += 12L
        controller.onGlideTrajectoryUpdate(geometry, path, autoCapEnabled = false)
        // Throttled job should not have scored the full 5-point path synchronously inside the 12ms burst
        assertFalse(controller.predictions.value.any { it.word.equals("ketom", ignoreCase = true) })

        fakeNow += 40L
        controller.onGlideTrajectoryUpdate(geometry, path, autoCapEnabled = false)

        kotlinx.coroutines.withTimeout(1_000L) {
            while (controller.predictions.value.none { it.word.equals("ketom", ignoreCase = true) }) {
                kotlinx.coroutines.delay(10L)
            }
        }
        assertTrue(controller.predictions.value.any { it.word.equals("ketom", ignoreCase = true) })
        controller.onGlideCancel(autoCapEnabled = false)
        scope.cancel()
    }

    @Test
    fun imeFinishAndDestroy_resetTransientGestureFlagsAndCloseBridgeSessions() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val delegate = SandboxEditorBridge("KetomSync")
        var cursorSessionEnded = 0
        var swipeSessionEnded = 0
        val spyBridge = object : InputConnectionBridge by delegate {
            override fun endCursorMoveSession() {
                cursorSessionEnded++
                delegate.endCursorMoveSession()
            }

            override fun endSelectionSwipeSession() {
                swipeSessionEnded++
                delegate.endSelectionSwipeSession()
            }
        }
        val controller = KetomKeyboardController(
            bridge = spyBridge,
            scope = scope,
            computeDispatcher = Dispatchers.Unconfined,
            ioDispatcher = Dispatchers.Unconfined,
            mainDispatcherOverride = Dispatchers.Unconfined
        )

        controller.onSpacebarDragStart()
        assertTrue(controller.isSpacebarCursorActiveFlow.value)

        controller.onImeFinished(isIncognito = false)
        assertFalse(controller.isSpacebarCursorActiveFlow.value)
        assertFalse(controller.isGlidingFlow.value)
        assertEquals(0, controller.swipeSelectedCharCountFlow.value)
        assertTrue(cursorSessionEnded >= 1)
        assertTrue(swipeSessionEnded >= 1)

        controller.destroy()
        assertTrue(cursorSessionEnded >= 2)
        assertTrue(swipeSessionEnded >= 2)
        scope.cancel()
    }

    @Test
    fun fastGraphemeDelete_handlesAsciiEmojiAndActiveSelectionCleanly() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val delegate = SandboxEditorBridge("Hi 👋!")
        val checkSelectionFlags = mutableListOf<Boolean>()
        val spyBridge = object : InputConnectionBridge by delegate {
            override fun deleteSurroundingTextFast(
                beforeLength: Int,
                afterLength: Int,
                checkSelection: Boolean
            ) {
                checkSelectionFlags.add(checkSelection)
                delegate.deleteSurroundingTextFast(beforeLength, afterLength, checkSelection)
            }
        }
        val controller = KetomKeyboardController(
            bridge = spyBridge,
            scope = scope,
            computeDispatcher = Dispatchers.Unconfined,
            ioDispatcher = Dispatchers.Unconfined,
            mainDispatcherOverride = Dispatchers.Unconfined
        )

        // Single ASCII '!' delete skips selection check IPC when controller knows no selection is active
        controller.onBackspacePressDown(autoCapEnabled = false)
        controller.onBackspaceRelease(autoCapEnabled = false)
        assertEquals("Hi 👋", delegate.fieldValue.value.text)
        assertTrue(checkSelectionFlags.isNotEmpty())
        assertFalse(checkSelectionFlags.last())

        // Multi-codeunit emoji 👋 is removed as 1 grapheme cluster cleanly
        controller.onBackspacePressDown(autoCapEnabled = false)
        controller.onBackspaceRelease(autoCapEnabled = false)
        assertEquals("Hi ", delegate.fieldValue.value.text)

        // Swipe-selection delete still clears the selected span accurately
        controller.onBackspacePressDown(autoCapEnabled = false)
        controller.onBackspaceSwipeHorizontal(accumulatedDragPx = -26f, charStepWidthPx = 12f)
        assertEquals(2, controller.swipeSelectedCharCountFlow.value)
        controller.onBackspaceRelease(autoCapEnabled = false)
        assertEquals("H", delegate.fieldValue.value.text)

        scope.cancel()
    }

    @Test
    fun userDictionary_glideVocabularyCacheInvalidatesOnRecordAndRemove() = runBlocking {
        val dict = UserDictionary(ioDispatcher = Dispatchers.Unconfined, seedBaseline = false)
        assertTrue(dict.getGlideVocabulary(previousWord = null).entries.isEmpty())

        dict.recordWord("ketomvelocity", previousWord = null, isIncognito = false)
        val afterAdd = dict.getGlideVocabulary(previousWord = null).entries
        assertEquals(1, afterAdd.size)
        assertEquals("ketomvelocity", afterAdd.first().canonicalWord)
        assertTrue(afterAdd.first().dedupLetters.isNotEmpty())

        dict.removeWord("ketomvelocity", isIncognito = false)
        assertTrue(dict.getGlideVocabulary(previousWord = null).entries.isEmpty())
    }

    @Test
    fun floatingGeometry_clampsFreeFormOffsetLeftRightUpDownWithinViewport() {
        // Tablet 1000px wide x 1400px tall viewport; 500px wide x 320px tall floating wrapper
        val minTop = -(1400f - 320f) // -1080f
        val halfSlackX = (1000f - 500f) * 0.5f // 250f

        // Dragging far right (right-hand use) and far up stops cleanly inside viewport bounds
        val topRight = FloatingKeyboardGeometry.clampOffset(
            offsetX = 900f,
            offsetY = -2000f,
            viewportWidthPx = 1000f,
            viewportHeightPx = 1400f,
            wrapperWidthPx = 500f,
            wrapperHeightPx = 320f
        )
        assertEquals(halfSlackX, topRight.offsetX, 0.01f)
        assertEquals(minTop, topRight.offsetY, 0.01f)

        // Dragging far left (left-hand use) and below bottom safe bar clamps to -halfSlackX and 0f
        val bottomLeft = FloatingKeyboardGeometry.clampOffset(
            offsetX = -900f,
            offsetY = 300f,
            viewportWidthPx = 1000f,
            viewportHeightPx = 1400f,
            wrapperWidthPx = 500f,
            wrapperHeightPx = 320f
        )
        assertEquals(-halfSlackX, bottomLeft.offsetX, 0.01f)
        assertEquals(0f, bottomLeft.offsetY, 0.01f)
    }

    @Test
    fun floatingGeometry_allFourCornerResizesPinOppositeEdgesAndRespectMinMax() {
        val density = 2f
        val extraChrome = 48f // 12dp gutter * 2 * 2f density
        val viewportW = 2000f // 1000dp
        val viewportH = 1600f // 800dp

        // 1. Bottom-Right drag (+40px right, +20px down -> +20dp width, +10dp height):
        //    pins Top-Left edge (offsetX += 20px, offsetY += 20px)
        val br = FloatingKeyboardGeometry.resizeFromCorner(
            corner = FloatingResizeCorner.BOTTOM_RIGHT,
            deltaXPx = 40f,
            deltaYPx = 20f,
            density = density,
            currentWidthDp = 420f,
            currentHeightDp = 280f,
            currentOffsetX = 0f,
            currentOffsetY = -200f,
            extraChromeWidthPx = extraChrome,
            extraChromeHeightPx = extraChrome,
            viewportWidthPx = viewportW,
            viewportHeightPx = viewportH,
            isTabletScreenWidth = true
        )
        assertEquals(440f, br.widthDp, 0.01f)
        assertEquals(290f, br.heightDp, 0.01f)
        assertEquals(20f, br.offsetX, 0.01f)
        assertEquals(-180f, br.offsetY, 0.01f)

        // 2. Top-Left drag (-40px left, -30px up -> +20dp width, +15dp height):
        //    pins Bottom-Right edge (offsetX -= 20px, offsetY unchanged)
        val tl = FloatingKeyboardGeometry.resizeFromCorner(
            corner = FloatingResizeCorner.TOP_LEFT,
            deltaXPx = -40f,
            deltaYPx = -30f,
            density = density,
            currentWidthDp = 420f,
            currentHeightDp = 280f,
            currentOffsetX = 0f,
            currentOffsetY = -200f,
            extraChromeWidthPx = extraChrome,
            extraChromeHeightPx = extraChrome,
            viewportWidthPx = viewportW,
            viewportHeightPx = viewportH,
            isTabletScreenWidth = true
        )
        assertEquals(440f, tl.widthDp, 0.01f)
        assertEquals(295f, tl.heightDp, 0.01f)
        assertEquals(-20f, tl.offsetX, 0.01f)
        assertEquals(-200f, tl.offsetY, 0.01f)

        // 3. Shrinking past tablet minimum clamps safely to MIN_TABLET_WIDTH_DP / MIN_TABLET_HEIGHT_DP
        val minClamped = FloatingKeyboardGeometry.resizeFromCorner(
            corner = FloatingResizeCorner.TOP_RIGHT,
            deltaXPx = -1000f,
            deltaYPx = 1000f,
            density = density,
            currentWidthDp = 420f,
            currentHeightDp = 280f,
            currentOffsetX = 0f,
            currentOffsetY = -100f,
            extraChromeWidthPx = extraChrome,
            extraChromeHeightPx = extraChrome,
            viewportWidthPx = viewportW,
            viewportHeightPx = viewportH,
            isTabletScreenWidth = true
        )
        assertEquals(FloatingKeyboardGeometry.MIN_TABLET_WIDTH_DP, minClamped.widthDp, 0.01f)
        assertEquals(FloatingKeyboardGeometry.MIN_TABLET_HEIGHT_DP, minClamped.heightDp, 0.01f)
    }

    @Test
    fun floatingGeometry_computeFloatingKeyHeightMatchesTargetFloatingHeight() {
        val targetHeightDp = 320f
        val keyH = FloatingKeyboardGeometry.computeFloatingKeyHeightDp(
            floatingHeightDp = targetHeightDp,
            utilityStripHeightDp = 46f,
            predictionStripHeightDp = 42f,
            stripGapDp = 6f,
            rowGapDp = 8f,
            bottomDragHandleHeightDp = 28f
        )
        val reconstructedTotal = keyH * 4f + 6f + 46f + 12f + 42f + 24f + 28f + 4f
        assertEquals(targetHeightDp, reconstructedTotal, 0.01f)
    }

    @Test
    fun phase1ThreadContract_updatesCurrentWordPrefixAndInvalidatesOnImeFinish() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val bridge = SandboxEditorBridge("")
        val dict = UserDictionary(ioDispatcher = Dispatchers.Unconfined, seedBaseline = false)
        val engine = PredictionEngine(dictionary = dict, computeDispatcher = Dispatchers.Unconfined)
        val controller = KetomKeyboardController(
            bridge = bridge,
            scope = scope,
            computeDispatcher = Dispatchers.Unconfined,
            ioDispatcher = Dispatchers.Unconfined,
            predictionEngine = engine,
            mainDispatcherOverride = Dispatchers.Unconfined
        )

        controller.loadAdaptiveStoresAsync(autoCapEnabled = false)
        controller.onImeShown(autoCapEnabled = false)
        "ket".forEach { ch -> controller.onKeyTap(ch.toString(), autoCapEnabled = false) }
        assertEquals("Ket", controller.state.value.currentWordPrefix)

        controller.onSpacebarTapCommit(autoCapEnabled = false)
        assertEquals("", controller.state.value.currentWordPrefix)

        "ket".forEach { ch -> controller.onKeyTap(ch.toString(), autoCapEnabled = false) }
        assertEquals("ket", controller.state.value.currentWordPrefix)

        controller.onImeFinished(isIncognito = false)
        controller.onImeShown(autoCapEnabled = false)
        assertEquals("ket", controller.state.value.currentWordPrefix)

        scope.cancel()
    }
}
