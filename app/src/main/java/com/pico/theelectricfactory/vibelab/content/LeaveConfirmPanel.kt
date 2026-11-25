package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import com.pico.theelectricfactory.vibelab.i18n.LocalStrings

/**
 * Asked before leaving, from the control bar's leave button: just the question, then stay or close
 * the experience. Content only.
 */
@Composable
fun LeaveConfirmPanel(onStay: () -> Unit, onLeave: () -> Unit) {
    val strings = LocalStrings.current
    DialogPanel {
        ConfirmTitle(strings.leaveTitle)
        ConfirmActions(
            cancelLabel = strings.stay,
            onCancel = onStay,
            confirmLabel = strings.leave,
            onConfirm = onLeave,
        )
    }
}
