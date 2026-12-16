package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import com.pico.theelectricfactory.vibelab.i18n.LocalStrings
import com.pico.theelectricfactory.vibelab.i18n.localized

/**
 * Left of the globe while a capital is asked: the clues about it, opened one at a time from the
 * clue button on [FindCityPanel], top to bottom: its region; then the written hint; then its
 * country. [clues] of them are open, the rest shown as not yet revealed. Every row is always there,
 * so the panel keeps one size as they open. Content only.
 */
@Composable
internal fun HintPanel(city: City, clues: Int) {
    val strings = LocalStrings.current
    val text = city.localized()
    DescriptionPanel {
        PanelField(strings.regionClue, if (clues >= 1) strings.regionName(city.region) else strings.clueHidden)
        PanelFieldLabel(strings.hint)
        HintBody(if (clues >= 2) text.hint else strings.clueHidden)
        PanelField(strings.countryClue, if (clues >= 3) text.country else strings.clueHidden)
    }
}
