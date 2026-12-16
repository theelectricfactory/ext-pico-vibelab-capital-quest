package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import com.pico.theelectricfactory.vibelab.i18n.LocalStrings

/**
 * End of a game — out of lives, or every capital played: the session's score. Its own panel,
 * apart from [PlayAgainButton], so each can pop in and out on its own beat. Content only.
 */
@Composable
fun GameOverPanel(
    won: Boolean,
    score: Int,
    newBest: Boolean,
    hits: Int,
    misses: Int,
    hintsUsed: Int,
) {
    val strings = LocalStrings.current
    SummaryPanel {
        if (won) PanelEyebrow(strings.allCapitalsFound, success = true) else PanelEyebrow(strings.gameOver)
        PanelHeadline(strings.points(score))
        if (newBest) NewBestTag(strings.newBestScore)
        HitMissTally(strings.hits(hits), strings.misses(misses))
        HintTally(strings.hintsUsed(hintsUsed))
    }
}

/** Starts a new game; shown under [GameOverPanel]. [label] for a different start ("New collection"). Content only. */
@Composable
fun PlayAgainButton(onPlayAgain: () -> Unit, label: String = LocalStrings.current.playAgain) {
    PrimaryButton(label = label, onClick = onPlayAgain)
}
