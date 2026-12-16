package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import com.pico.theelectricfactory.vibelab.R
import com.pico.theelectricfactory.vibelab.i18n.LocalStrings

/*
 * Collector mode's panels: the bar above the globe, the album with the progress per continent, the
 * round button that opens it, and the end of a completed collection. Content only.
 */

/** Above the globe in Collector, in place of the score and lives bars: capitals collected, and gold ones. */
@Composable
internal fun CollectionStatusPanel(width: Dp, found: Int, total: Int, gold: Int) {
    val strings = LocalStrings.current
    CollectionBar(width) {
        StatusCollected(strings.collectedLabel, strings.collectedOf(found, total))
        StatusBarDivider()
        StatusGold(strings.goldLabel, gold)
    }
}

/**
 * The album, left of the globe: the whole collection out of [cities], then each continent's share
 * of it, gold ones included. [closeLabel] is its button's label.
 */
@Composable
internal fun CollectionAlbumPanel(
    collection: CapitalCollection,
    cities: List<City>,
    closeLabel: String,
    onClose: () -> Unit,
) {
    val strings = LocalStrings.current
    SideDialogPanel {
        PanelEyebrow(strings.collection)
        PanelHeadline(strings.collectedOf(collection.size, cities.size))
        HintTally(strings.goldCount(collection.gold))
        CollectionRows {
            for (continent in Continent.entries) {
                val all = cities.filter { it.continent == continent }
                val found = all.count { it in collection }
                CollectionRow(
                    label = strings.continentName(continent),
                    value = strings.collectedOf(found, all.size),
                    found = found,
                    gold = all.count { collection.isGold(it) },
                    total = all.size,
                )
            }
        }
        PanelHint(strings.collectionHowTo)
        PanelCloseButton(label = closeLabel, onClick = onClose)
    }
}

/** The round button left of the move bar, in Collector: opens the album. */
@Composable
internal fun CollectionButtonPanel(onOpen: () -> Unit) {
    FloatingButtons {
        FloatingIconButton(icon = R.drawable.ic_collection, description = LocalStrings.current.collection, onClick = onOpen)
    }
}

/** Every capital collected: the end of a Collector game, in place of [GameOverPanel]. */
@Composable
internal fun CollectionCompletePanel(total: Int, gold: Int) {
    val strings = LocalStrings.current
    SummaryPanel {
        PanelEyebrow(strings.collectionComplete, success = true)
        PanelHeadline(strings.collectedOf(total, total))
        HintTally(strings.goldCount(gold))
    }
}

/** Asked before a new collection, which erases the [count] capitals collected: keep them, or erase. */
@Composable
internal fun NewCollectionConfirmPanel(count: Int, onKeep: () -> Unit, onErase: () -> Unit) {
    val strings = LocalStrings.current
    DialogPanel {
        ConfirmTitle(strings.newCollectionTitle)
        PanelHint(strings.newCollectionWarning(count))
        ConfirmActions(
            cancelLabel = strings.keepCollection,
            onCancel = onKeep,
            confirmLabel = strings.eraseCollection,
            onConfirm = onErase,
        )
    }
}
