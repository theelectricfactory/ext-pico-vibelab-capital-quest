package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import com.pico.theelectricfactory.vibelab.i18n.LocalStrings

/**
 * Shown when the guess lands inside the hit radius. Display only — the Next button moves on.
 * Content only — see `PanelStyle.kt`.
 */
@Composable
fun HitPanel(distanceKm: Int) {
    val strings = LocalStrings.current
    ResultCard(ResultKind.Hit) {
        ResultEmoji("🎯") // Direct hit.
        ResultTitle(strings.hit, ResultKind.Hit)
        DistanceLabel(strings.distanceAway(distanceKm))
    }
}

/** Shown when the guess lands outside the hit radius. Display only, like [HitPanel]. */
@Composable
fun MissPanel(distanceKm: Int) {
    val strings = LocalStrings.current
    ResultCard(ResultKind.Miss) {
        ResultEmoji("💨") // Dashing away.
        ResultTitle(strings.miss, ResultKind.Miss)
        DistanceLabel(strings.distanceAway(distanceKm))
    }
}
