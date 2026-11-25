package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import com.pico.theelectricfactory.vibelab.i18n.LocalStrings
import com.pico.theelectricfactory.vibelab.i18n.localized
import kotlin.math.roundToInt

/**
 * Left of the globe while playing: the country-border and continent-name switches, how thick the
 * clouds are ([cloudsOpacity], 0–1, no figure shown), the hit radius around each capital
 * ([hitRadiusKm], in km), and the button that opens the next clue in the [HintPanel] below it,
 * labelled with what it costs ([nextClueCost] points off the score; null when no clue can be
 * opened now — between capitals, or all [MAX_CLUES] open, which [allCluesOpen] tells apart). Each
 * `…Set` callback fires once its slider is let go. Content only — the state lives in [HomeStage].
 */
@Composable
internal fun HelpPanel(
    showBorders: Boolean,
    onShowBordersChange: (Boolean) -> Unit,
    showContinents: Boolean,
    onShowContinentsChange: (Boolean) -> Unit,
    cloudsOpacity: Float,
    onCloudsOpacityChange: (Float) -> Unit,
    onCloudsOpacitySet: () -> Unit,
    hitRadiusKm: Int,
    onHitRadiusChange: (Int) -> Unit,
    onHitRadiusSet: () -> Unit,
    nextClueCost: Int?,
    allCluesOpen: Boolean,
    onShowClue: () -> Unit,
) {
    val strings = LocalStrings.current
    DescriptionPanel {
        DescriptionTitle(strings.help)
        PanelToggles {
            PanelToggle(strings.countryBorders, checked = showBorders, onCheckedChange = onShowBordersChange)
            PanelToggle(strings.continentNames, checked = showContinents, onCheckedChange = onShowContinentsChange)
        }
        PanelSlider(
            label = strings.clouds,
            valueText = null,
            value = cloudsOpacity,
            valueRange = 0f..1f,
            onValueChange = onCloudsOpacityChange,
            onValueChangeFinished = onCloudsOpacitySet,
        )
        PanelSlider(
            label = strings.detectionArea,
            valueText = strings.kilometres(hitRadiusKm),
            value = hitRadiusKm.toFloat(),
            valueRange = MIN_HIT_RADIUS_KM.toFloat()..MAX_HIT_RADIUS_KM.toFloat(),
            onValueChange = { km ->
                onHitRadiusChange((km / HIT_RADIUS_STEP_KM).roundToInt() * HIT_RADIUS_STEP_KM)
            },
            onValueChangeFinished = onHitRadiusSet,
        )
        PanelFieldLabel(strings.stuck)
        PrimaryButton(
            label = if (allCluesOpen) strings.noMoreClues else strings.showClue(nextClueCost ?: 0),
            onClick = onShowClue,
            enabled = nextClueCost != null,
        )
    }
}

/**
 * The clues about the capital being asked, opened one at a time from [HelpPanel]: its continent;
 * then its region and the written hint; then its country — [clues] of them open, the rest shown as
 * not yet revealed. Every row is always there, so the panel keeps one size as they open. Content only.
 */
@Composable
internal fun HintPanel(city: City, clues: Int) {
    val strings = LocalStrings.current
    val text = city.localized()
    DescriptionPanel {
        PanelField(strings.continentClue, if (clues >= 1) strings.continentName(city.continent) else strings.clueHidden)
        PanelField(strings.regionClue, if (clues >= 2) strings.regionName(city.region) else strings.clueHidden)
        PanelField(strings.countryClue, if (clues >= 3) text.country else strings.clueHidden)
        PanelFieldLabel(strings.hint)
        HintBody(if (clues >= 2) text.hint else strings.clueHidden)
    }
}
