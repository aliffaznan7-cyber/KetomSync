package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.KeyboardHeightPreset
import com.example.data.model.KeyboardLayoutMode
import com.example.data.util.HapticFeedbackHelper
import com.example.keyboard.KetomKeyboardController
import com.example.keyboard.KetomKeyboardDeck
import com.example.keyboard.SandboxEditorBridge
import com.example.ui.viewmodel.KetomViewModel

@Composable
fun KeyboardSandboxScreen(
    viewModel: KetomViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val clips by viewModel.clips.collectAsStateWithLifecycle()
    val snippets by viewModel.snippets.collectAsStateWithLifecycle()

    val haptics = remember(context) { HapticFeedbackHelper(context) }
    val bridge = remember { SandboxEditorBridge() }
    val controller = remember(bridge, scope, haptics, context) {
        val dict = com.example.keyboard.UserDictionary(
            persistence = com.example.keyboard.FileUserDictionaryPersistence(
                java.io.File(context.filesDir, "ketom_user_dictionary.dat")
            ),
            lexiconLoader = com.example.keyboard.AssetLexiconLoader(context)
        )
        val emojiStore = com.example.keyboard.RecentEmojiStore(
            persistence = com.example.keyboard.FileEmojiPersistence(
                java.io.File(context.filesDir, "ketom_recent_emojis.dat")
            )
        )
        val predictionEngine = com.example.keyboard.PredictionEngine(dictionary = dict)
        val glideEngine = com.example.keyboard.GlideTypingEngine(dictionary = dict)
        KetomKeyboardController(
            bridge = bridge,
            scope = scope,
            hapticHelper = haptics,
            predictionEngine = predictionEngine,
            recentEmojiStore = emojiStore,
            glideTypingEngine = glideEngine,
            initialUndoEnabled = settings.undoEnabled,
            initialPhoneHeightScale = settings.phoneKeyboardHeightScale,
            initialTabletHeightScale = settings.tabletKeyboardHeightScale,
            initialThemeConfig = settings.keyboardTheme,
            initialKeyTouchAnimationsEnabled = settings.keyTouchAnimationsEnabled
        )
    }

    LaunchedEffect(controller) {
        controller.loadAdaptiveStoresAsync(settings.autoCapitalize)
    }
    LaunchedEffect(settings.incognitoMode) {
        controller.setIncognitoMode(settings.incognitoMode)
    }
    LaunchedEffect(settings.hapticEnabled, settings.hapticStrength, settings.hapticDurationMs) {
        controller.updateHapticConfig(
            enabled = settings.hapticEnabled,
            intensity = settings.hapticStrength,
            durationMs = settings.hapticDurationMs
        )
    }
    LaunchedEffect(settings.autoCapitalize) {
        controller.syncAutoCapitalization(settings.autoCapitalize)
    }
    LaunchedEffect(settings.undoEnabled) {
        controller.setUndoEnabled(settings.undoEnabled)
    }
    LaunchedEffect(settings.undoAutoClearPolicy) {
        controller.setUndoAutoClearPolicy(settings.undoAutoClearPolicy)
    }
    LaunchedEffect(settings.phoneKeyboardHeightScale, settings.tabletKeyboardHeightScale) {
        controller.setPhoneHeightScale(settings.phoneKeyboardHeightScale)
        controller.setTabletHeightScale(settings.tabletKeyboardHeightScale)
    }
    LaunchedEffect(settings.keyboardTheme) {
        controller.setThemeConfig(settings.keyboardTheme)
    }
    LaunchedEffect(settings.keyTouchAnimationsEnabled) {
        controller.setKeyTouchAnimationsEnabled(settings.keyTouchAnimationsEnabled)
    }

    val latestIncognito by androidx.compose.runtime.rememberUpdatedState(settings.incognitoMode)
    val onToggleIncognitoStable = remember(viewModel) {
        { viewModel.setIncognitoMode(!latestIncognito) }
    }

    val isFloating = settings.keyboardLayoutMode == KeyboardLayoutMode.FLOATING

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
            val isWide = maxWidth >= 700.dp
            val isTabletWidth = (maxWidth + 32.dp) >= 600.dp
            val activeHeightScale = if (isTabletWidth) {
                settings.tabletKeyboardHeightScale
            } else {
                settings.phoneKeyboardHeightScale
            }

            if (isWide) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1.2f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        LayoutQuickSelector(
                            currentMode = settings.keyboardLayoutMode,
                            undoEnabled = settings.undoEnabled,
                            activeHeightScale = activeHeightScale,
                            onSelect = viewModel::setKeyboardLayoutMode,
                            onToggleUndo = { viewModel.setUndoEnabled(!settings.undoEnabled) },
                            onCycleHeightPreset = {
                                val next = KeyboardHeightPreset.nextPreset(activeHeightScale)
                                viewModel.setKeyboardHeightScale(isTabletWidth, next.scale)
                            }
                        )
                        SandboxEditorField(
                            bridge = bridge,
                            label = "KetomSync Live Gesture Sandbox",
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                    }
                    SandboxTelemetryCard(
                        controller = controller,
                        undoEnabled = settings.undoEnabled,
                        modifier = Modifier.weight(0.8f)
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LayoutQuickSelector(
                        currentMode = settings.keyboardLayoutMode,
                        undoEnabled = settings.undoEnabled,
                        activeHeightScale = activeHeightScale,
                        onSelect = viewModel::setKeyboardLayoutMode,
                        onToggleUndo = { viewModel.setUndoEnabled(!settings.undoEnabled) },
                        onCycleHeightPreset = {
                            val next = KeyboardHeightPreset.nextPreset(activeHeightScale)
                            viewModel.setKeyboardHeightScale(isTabletWidth, next.scale)
                        }
                    )
                    SandboxEditorField(
                        bridge = bridge,
                        label = "Live Gesture Sandbox",
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                    SandboxTelemetryCard(
                        controller = controller,
                        undoEnabled = settings.undoEnabled,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

            if (!isFloating) {
                KetomKeyboardDeck(
                    controller = controller,
                    settings = settings,
                    recentClips = clips,
                    snippets = snippets,
                    onToggleIncognito = onToggleIncognitoStable,
                    onCycleLayoutMode = viewModel::cycleKeyboardLayoutMode,
                    onFlipOneHandedSide = viewModel::flipOneHandedSide,
                    onUpdateFloatingSize = viewModel::setFloatingDimensions,
                    onUpdateFloatingOffset = viewModel::setFloatingOffset,
                    onSelectUndoAutoClearPolicy = viewModel::setUndoAutoClearPolicy,
                    onToggleUndoEnabled = viewModel::setUndoEnabled,
                    onUpdateKeyboardHeightScale = viewModel::setKeyboardHeightScale,
                    applyNavigationInsets = false
                )
            }
        }

        if (isFloating) {
            KetomKeyboardDeck(
                controller = controller,
                settings = settings,
                recentClips = clips,
                snippets = snippets,
                onToggleIncognito = onToggleIncognitoStable,
                onCycleLayoutMode = viewModel::cycleKeyboardLayoutMode,
                onFlipOneHandedSide = viewModel::flipOneHandedSide,
                onUpdateFloatingSize = viewModel::setFloatingDimensions,
                onUpdateFloatingOffset = viewModel::setFloatingOffset,
                modifier = Modifier.fillMaxSize(),
                onSelectUndoAutoClearPolicy = viewModel::setUndoAutoClearPolicy,
                onToggleUndoEnabled = viewModel::setUndoEnabled,
                onUpdateKeyboardHeightScale = viewModel::setKeyboardHeightScale,
                applyNavigationInsets = false
            )
        }
    }
}

@Composable
private fun SandboxEditorField(
    bridge: SandboxEditorBridge,
    label: String,
    modifier: Modifier = Modifier
) {
    val fieldValue by bridge.fieldValue.collectAsStateWithLifecycle()
    OutlinedTextField(
        value = fieldValue,
        onValueChange = { bridge.updateFromExternalField(it) },
        label = { Text(label) },
        modifier = modifier.testTag("sandbox_editor_field")
    )
}

@Composable
private fun SandboxTelemetryCard(
    controller: KetomKeyboardController,
    undoEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val keyboardState by controller.state.collectAsStateWithLifecycle()
    GestureTelemetryCard(
        undoCount = keyboardState.undoBufferCount,
        undoEnabled = undoEnabled,
        shiftLabel = keyboardState.shiftMode.name,
        selectedChars = keyboardState.swipeSelectedCharCount,
        cursorDelta = keyboardState.cursorDeltaIndicator,
        isGliding = keyboardState.isGliding,
        modifier = modifier
    )
}

@Composable
private fun LayoutQuickSelector(
    currentMode: KeyboardLayoutMode,
    undoEnabled: Boolean,
    activeHeightScale: Float,
    onSelect: (KeyboardLayoutMode) -> Unit,
    onToggleUndo: () -> Unit,
    onCycleHeightPreset: () -> Unit
) {
    val presetLabel = KeyboardHeightPreset.matchingPreset(activeHeightScale)?.label
        ?: "${(activeHeightScale * 100).toInt()}%"
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            FilterChip(
                selected = kotlin.math.abs(activeHeightScale - 1.0f) > 0.02f,
                onClick = onCycleHeightPreset,
                label = { Text("Height: $presetLabel") },
                modifier = Modifier.testTag("sandbox_height_cycle_chip")
            )
        }
        item {
            FilterChip(
                selected = undoEnabled,
                onClick = onToggleUndo,
                label = { Text(if (undoEnabled) "Undo: On" else "Undo: Off") },
                modifier = Modifier.testTag("sandbox_undo_toggle_chip")
            )
        }
        items(KeyboardLayoutMode.entries) { mode ->
            FilterChip(
                selected = currentMode == mode,
                onClick = { onSelect(mode) },
                label = { Text(mode.label) }
            )
        }
    }
}

@Composable
private fun GestureTelemetryCard(
    undoCount: Int,
    undoEnabled: Boolean,
    shiftLabel: String,
    selectedChars: Int,
    cursorDelta: Int,
    isGliding: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Gesture Hints",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "${if (undoEnabled) "Undo: $undoCount/50" else "Undo: Off"} • ${if (isGliding) "GLIDE" else shiftLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = "• Glide across letters to swipe words • Pull down Q–P (~16 dp) or hold 280ms for 1–0\n• Drag Spacebar: 1 char per 12 dp (${if (cursorDelta >= 0) "+" else ""}$cursorDelta) • Backspace left-swipe: select chars ($selectedChars)",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
