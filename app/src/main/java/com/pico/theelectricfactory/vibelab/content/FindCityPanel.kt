package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import com.pico.theelectricfactory.vibelab.i18n.LocalStrings
import com.pico.theelectricfactory.vibelab.i18n.localized

/**
 * The quiz prompt: which city to find, how hard it is and what a hit scores ([points]; null in
 * Collector, which scores none), and the button that opens the next clue in the [HintPanel].
 *
 * The clue button says what the next clue costs: [nextClueCost] points off the score, null when no
 * clue can be opened now (between capitals, or all [MAX_CLUES] open, which [allCluesOpen] tells
 * apart). In Collector ([collector]) clues cost no points: it says instead whether opening one costs
 * the capital its gold ([clueCostsGold]).
 *
 * Content only — the values come from [HomeStage], which owns the game state.
 */
@Composable
internal fun FindCityPanel(
    city: City,
    points: Int?,
    nextClueCost: Int?,
    allCluesOpen: Boolean,
    collector: Boolean,
    clueCostsGold: Boolean,
    onShowClue: () -> Unit,
) {
    val strings = LocalStrings.current
    PromptPanel {
        PanelEyebrow(strings.findTheCapital)
        PanelHeadline(city.localized().name)
        val tag = if (points != null) strings.difficulty(city.difficulty, points) else strings.difficultyName(city.difficulty)
        DifficultyTag(tag, city.difficulty)
        PanelSecondaryButton(
            label =
                when {
                    allCluesOpen -> strings.noMoreClues
                    collector -> strings.showClueInCollector(clueCostsGold)
                    else -> strings.showClue(nextClueCost ?: 0)
                },
            onClick = onShowClue,
            enabled = nextClueCost != null,
        )
    }
}
