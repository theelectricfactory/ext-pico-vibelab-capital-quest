package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import com.pico.theelectricfactory.vibelab.i18n.LocalStrings
import com.pico.theelectricfactory.vibelab.R

/**
 * The three round buttons floating to the right of the move bar: back to the menu (the intro),
 * settings, and leaving the experience. Content only — [HomeStage] decides what they do.
 */
@Composable
fun ControlButtonsPanel(onMenu: () -> Unit, onSettings: () -> Unit, onLeave: () -> Unit) {
    val strings = LocalStrings.current
    FloatingButtons {
        FloatingIconButton(icon = R.drawable.ic_menu, description = strings.menu, onClick = onMenu)
        FloatingIconButton(icon = R.drawable.ic_settings, description = strings.settings, onClick = onSettings)
        FloatingIconButton(icon = R.drawable.ic_exit, description = strings.leaveExperience, onClick = onLeave)
    }
}
