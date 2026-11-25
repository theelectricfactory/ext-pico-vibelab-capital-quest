package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import com.pico.theelectricfactory.vibelab.i18n.LocalStrings

/** The bar above the globe while playing, on the left: current score and best score. Content only. */
@Composable
fun ScorePanel(score: Int, bestScore: Int) {
    val strings = LocalStrings.current
    StatusBar {
        StatusScore(label = strings.scoreLabel, value = score)
        StatusBarDivider()
        StatusBestScore(label = strings.bestScoreLabel, value = bestScore)
    }
}

/**
 * The bar beside the score bar: the lives left. While [heartsIn3D], every life is a 3D heart and
 * the bar's glass is a 3D plate behind them (LivesHearts.kt); this panel only draws its label.
 * Content only.
 */
@Composable
fun LivesPanel(lives: Int, heartsIn3D: Boolean) {
    // With 3D hearts its glass is a 3D plate behind them (LivesHearts.kt): only the label here.
    StatusBar(width = livesBarWidth(MAX_LIVES), glass = !heartsIn3D) {
        StatusLives(
            label = LocalStrings.current.livesLabel,
            lives = lives,
            maxLives = MAX_LIVES,
            heartsIn3D = heartsIn3D,
        )
    }
}
