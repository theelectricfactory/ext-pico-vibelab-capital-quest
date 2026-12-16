package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import com.pico.theelectricfactory.vibelab.i18n.LocalStrings

/**
 * The blinking tips of the app's first use, in the order they show. Each waits for the player:
 * the welcome for its button, the others for what they ask (spin, guess, pinch). Which one is up,
 * and when, is [HomeStage]'s job.
 */
internal enum class TutorialTip { Welcome, Spin, Guess, Pinch }

/** One first-use tip, pointing at what it is about. Content only. [onConfirm]: the welcome's button. */
@Composable
internal fun TutorialTipPanel(tip: TutorialTip, onConfirm: () -> Unit) {
    val strings = LocalStrings.current
    when (tip) {
        TutorialTip.Welcome -> TipSign(strings.tipWelcome, TipPointer.None, strings.tipConfirm, onConfirm)
        TutorialTip.Spin -> TipSign(strings.tipSpin, TipPointer.Left)
        TutorialTip.Guess -> TipSign(strings.tipGuess, TipPointer.Left)
        TutorialTip.Pinch -> TipSign(strings.tipPinch, TipPointer.Left)
    }
}
