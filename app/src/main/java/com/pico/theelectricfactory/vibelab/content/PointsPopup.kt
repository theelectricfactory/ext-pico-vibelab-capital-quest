package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import com.pico.theelectricfactory.vibelab.i18n.LocalStrings
import androidx.compose.ui.unit.Dp

/** The points a hit is worth, flying from the globe to the score bar. Content only. */
@Composable
internal fun PointsPopup(points: Int) {
    PointsBadge("+$points")
}

/** The life a miss costs, flying from the globe to the hearts in the score bar. Content only. */
@Composable
internal fun LifeLostPopup() {
    LifeBadge("−♥")
}

/** The streak a hit is on, over the points and lives it wins: "5 IN A ROW!". Fades by [alpha]. Content only. */
@Composable
internal fun StreakPopup(callout: StreakCallout?, alpha: Float) {
    if (callout == null) return
    StreakBadge(LocalStrings.current.streak(callout.count, callout.hard), alpha)
}

/**
 * The lives a streak earns back — "+♥", or "+2♥" when two streaks end on the same hit. Reports its
 * width through [onWidth]. Content only.
 */
@Composable
internal fun LifeGainedPopup(lives: Int, onWidth: (Dp) -> Unit) {
    LifeGainedBadge(if (lives > 1) "+$lives♥" else "+♥", onWidth)
}
