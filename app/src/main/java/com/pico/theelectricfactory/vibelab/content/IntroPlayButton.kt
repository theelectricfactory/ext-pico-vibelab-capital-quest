package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import com.pico.theelectricfactory.vibelab.i18n.LocalStrings

/** The intro's one control, under the 3D title: starts the game. Content only. */
@Composable
internal fun IntroPlayButton(onPlay: () -> Unit) {
    PrimaryButton(label = LocalStrings.current.play, onClick = onPlay, large = true)
}
