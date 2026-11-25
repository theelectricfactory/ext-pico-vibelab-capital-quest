package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import com.pico.theelectricfactory.vibelab.i18n.AppLanguage
import com.pico.theelectricfactory.vibelab.i18n.LocalAppLanguage
import com.pico.theelectricfactory.vibelab.i18n.LocalStrings
import com.pico.theelectricfactory.vibelab.i18n.nativeName

/**
 * Settings, from the control bar's settings button: the interface's language, and the volume of the
 * music and of the sound effects. A choice applies on the spot — this panel included — and is kept
 * for next time. "Reset tutorial" shows the first-game tips again. The volumes are 0–1; each `…Set`
 * callback fires once a slider is let go. Content only.
 */
@Composable
internal fun SettingsPanel(
    onLanguage: (AppLanguage) -> Unit,
    musicVolume: Float,
    onMusicVolume: (Float) -> Unit,
    onMusicVolumeSet: () -> Unit,
    effectsVolume: Float,
    onEffectsVolume: (Float) -> Unit,
    onEffectsVolumeSet: () -> Unit,
    onResetTutorial: () -> Unit,
    onDone: () -> Unit,
) {
    val strings = LocalStrings.current
    val current = LocalAppLanguage.current
    DialogPanel {
        PanelEyebrow(strings.settings)
        ChoiceButtons(strings.language) {
            for (language in AppLanguage.entries) {
                ChoiceButton(
                    label = language.nativeName,
                    selected = language == current,
                    onClick = { onLanguage(language) },
                    labelLanguage = language,
                )
            }
        }
        VolumeSliders {
            VolumeSlider(strings.musicVolume, musicVolume, onMusicVolume, onMusicVolumeSet)
            VolumeSlider(strings.soundEffectsVolume, effectsVolume, onEffectsVolume, onEffectsVolumeSet)
        }
        PanelSecondaryButton(label = strings.resetTutorial, onClick = onResetTutorial)
        PanelCloseButton(label = strings.done, onClick = onDone)
    }
}
