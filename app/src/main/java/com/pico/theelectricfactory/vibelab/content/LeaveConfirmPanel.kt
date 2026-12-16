package com.pico.theelectricfactory.vibelab.content

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import com.pico.theelectricfactory.vibelab.i18n.LocalStrings

/** Why the game is being left: the leave button, or opening a capital's article in the browser. */
enum class LeaveReason { Quit, Article }

/**
 * Asked before leaving the game — from the control bar's leave button, or before opening an
 * article in the browser, which closes it too ([reason]). With a game in progress ([canSave]) it
 * also asks whether to keep it: stay, leave without saving, or save and leave ([onLeave] says
 * which); in Collector ([collector]) it says the collection is kept either way. Content only.
 */
@Composable
fun LeaveConfirmPanel(
    reason: LeaveReason,
    canSave: Boolean,
    collector: Boolean,
    onStay: () -> Unit,
    onLeave: (save: Boolean) -> Unit,
) {
    val strings = LocalStrings.current
    val article = reason == LeaveReason.Article
    val content: @Composable ColumnScope.() -> Unit = {
        ConfirmTitle(if (article) strings.openArticleTitle else strings.leaveTitle)
        if (article) PanelHint(strings.openArticleWarning)
        if (canSave) PanelHint(if (collector) strings.leaveSaveQuestionCollector else strings.leaveSaveQuestion)
        if (canSave) {
            ConfirmActions(
                cancelLabel = strings.stay,
                onCancel = onStay,
                discardLabel = strings.dontSave,
                onDiscard = { onLeave(false) },
                confirmLabel = if (article) strings.saveAndOpen else strings.saveAndLeave,
                onConfirm = { onLeave(true) },
            )
        } else {
            ConfirmActions(
                cancelLabel = strings.stay,
                onCancel = onStay,
                confirmLabel = if (article) strings.openWithoutSaving else strings.leave,
                onConfirm = { onLeave(false) },
                destructive = !article,
            )
        }
    }
    if (canSave) WideConfirmPanel(content) else DialogPanel(content)
}

/**
 * Asked before going back to the menu from a game. With a game in progress ([canSave]) it asks, like
 * leaving, whether to keep it for the intro's "Continue": stay, go without saving, or save and go
 * ([onMenu] says which); in Collector ([collector]) it says the collection is kept either way. A
 * game already over just asks stay or go. Content only.
 */
@Composable
fun MenuConfirmPanel(canSave: Boolean, collector: Boolean, onStay: () -> Unit, onMenu: (save: Boolean) -> Unit) {
    val strings = LocalStrings.current
    if (canSave) {
        WideConfirmPanel {
            ConfirmTitle(strings.menuTitle)
            PanelHint(if (collector) strings.leaveSaveQuestionCollector else strings.leaveSaveQuestion)
            ConfirmActions(
                cancelLabel = strings.stay,
                onCancel = onStay,
                discardLabel = strings.dontSave,
                onDiscard = { onMenu(false) },
                confirmLabel = strings.saveAndMenu,
                onConfirm = { onMenu(true) },
            )
        }
    } else {
        DialogPanel {
            ConfirmTitle(strings.menuTitle)
            ConfirmActions(
                cancelLabel = strings.stay,
                onCancel = onStay,
                confirmLabel = strings.menu,
                onConfirm = { onMenu(false) },
                destructive = false,
            )
        }
    }
}
