package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import com.pico.theelectricfactory.vibelab.i18n.LocalStrings

/**
 * The blinking tips of the player's first game, in the order they show. Which one is up, and when,
 * is [HomeStage]'s job.
 */
internal enum class TutorialTip { Welcome, Capital, Spin, Guess, Pinch }

/** One first-game tip, pointing at what it is about. Content only. */
@Composable
internal fun TutorialTipPanel(tip: TutorialTip) {
    val strings = LocalStrings.current
    when (tip) {
        TutorialTip.Welcome -> TipSign(strings.tipWelcome, TipPointer.None)
        TutorialTip.Capital -> TipSign(strings.tipCapital, TipPointer.Down)
        TutorialTip.Spin -> TipSign(strings.tipSpin, TipPointer.Left)
        TutorialTip.Guess -> TipSign(strings.tipGuess, TipPointer.Left)
        TutorialTip.Pinch -> TipSign(strings.tipPinch, TipPointer.Left)
    }
}
