package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import com.pico.theelectricfactory.vibelab.i18n.LocalStrings
import com.pico.theelectricfactory.vibelab.i18n.localized

/**
 * The quiz prompt: which city to find, how hard it is and what a hit scores ([points]), and — while
 * [showHint] — how to answer.
 * Content only — the values come from [HomeStage], which owns the game state.
 */
@Composable
internal fun FindCityPanel(city: City, points: Int, showHint: Boolean) {
    val strings = LocalStrings.current
    PromptPanel {
        PanelEyebrow(strings.findTheCapital)
        PanelHeadline(city.localized().name)
        DifficultyTag(strings.difficulty(city.difficulty, points), city.difficulty)
        if (showHint) PanelHint(strings.howToAnswer)
    }
}
