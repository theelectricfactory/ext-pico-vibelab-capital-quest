package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import com.pico.theelectricfactory.vibelab.i18n.LocalStrings
import com.pico.theelectricfactory.vibelab.i18n.localized

/**
 * Shown beside the globe after every guess, hit or miss: the capital the player was looking for,
 * and "More info", which opens its article in the browser ([onMoreInfo] — which asks first, since
 * that closes the game). Content only.
 */
@Composable
internal fun CapitalDescriptionPanel(city: City, onMoreInfo: () -> Unit) {
    val strings = LocalStrings.current
    val text = city.localized()
    DescriptionPanel {
        DescriptionTitle(text.name)
        PanelEyebrow(text.subtitle ?: strings.capitalOf(text.country), centered = false)
        PanelField(label = strings.population, value = strings.population(generalPopulation(city.population)))
        PanelFieldLabel(strings.didYouKnow)
        PanelBody(text.fact)
        PanelLinkButton(label = strings.moreInfo, onClick = onMoreInfo)
    }
}

/**
 * Moves on to the next capital; shown under [CapitalDescriptionPanel] as its own panel, so it
 * can come and go on its own beat. Content only.
 */
@Composable
fun NextCapitalButton(onNext: () -> Unit) {
    PrimaryButton(label = LocalStrings.current.nextCapital, onClick = onNext)
}
