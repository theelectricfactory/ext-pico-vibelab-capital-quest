package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import com.pico.theelectricfactory.vibelab.i18n.LocalStrings

/**
 * The intro's controls, under the 3D title: one button per game mode, each starting it — and, while
 * a saved game waits ([saved], its mode), "Continue" first, picking it up. Content only.
 */
@Composable
internal fun IntroModeButtons(
    saved: GameMode?,
    onContinue: () -> Unit,
    onClassic: () -> Unit,
    onCollector: () -> Unit,
) {
    val strings = LocalStrings.current
    IntroButtons {
        if (saved != null) {
            PrimaryButton(label = strings.continueGame, onClick = onContinue, large = true)
        }
        PrimaryButton(label = strings.classicMode, onClick = onClassic, large = true)
        PrimaryButton(label = strings.collectorMode, onClick = onCollector, large = true)
    }
}

/** Asked when a new game would replace the saved one: keep it, or start anew. Content only. */
@Composable
internal fun NewGameConfirmPanel(onKeep: () -> Unit, onStartNew: () -> Unit) {
    val strings = LocalStrings.current
    DialogPanel {
        ConfirmTitle(strings.newGameTitle)
        PanelHint(strings.newGameWarning)
        ConfirmActions(
            cancelLabel = strings.keepSavedGame,
            onCancel = onKeep,
            confirmLabel = strings.startNewGame,
            onConfirm = onStartNew,
        )
    }
}
