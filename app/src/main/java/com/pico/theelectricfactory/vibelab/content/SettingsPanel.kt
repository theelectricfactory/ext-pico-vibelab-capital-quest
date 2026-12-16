package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import com.pico.theelectricfactory.vibelab.i18n.AppLanguage
import com.pico.theelectricfactory.vibelab.i18n.LocalAppLanguage
import com.pico.theelectricfactory.vibelab.i18n.LocalStrings
import com.pico.theelectricfactory.vibelab.i18n.nativeName
import kotlin.math.roundToInt

/**
 * Settings, from the control bar's settings button, in two columns. On the left, the globe: the
 * country-border and continent-name switches, how thick the clouds are ([cloudsOpacity], 0–1, no
 * figure shown) and the hit radius around each capital ([hitRadiusKm], in km, by slider or one
 * [HIT_RADIUS_STEP_KM] step at a time with − / +). On the right, the interface's language and the
 * volume of the music and of the sound effects (0–1). A choice applies on the spot — this panel
 * included — and is kept for next time. "Reset tutorial" shows the first-game tips again. Each
 * `…Set` callback fires once its slider is let go. Content only.
 */
@Composable
internal fun SettingsPanel(
    onLanguage: (AppLanguage) -> Unit,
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
    WideDialogPanel(
        header = { PanelEyebrow(strings.settings) },
        // The globe on one side…
        left = {
            PanelToggles {
                PanelToggle(strings.countryBorders, checked = showBorders, onCheckedChange = onShowBordersChange)
                PanelToggle(strings.continentNames, checked = showContinents, onCheckedChange = onShowContinentsChange)
            }
            VolumeSliders {
                PanelSlider(
                    label = strings.clouds,
                    valueText = null,
                    value = cloudsOpacity,
                    valueRange = 0f..1f,
                    onValueChange = onCloudsOpacityChange,
                    onValueChangeFinished = onCloudsOpacitySet,
                )
                // A step is a whole change: it is saved and sounds at once, like a slider let go.
                val step = { km: Int ->
                    onHitRadiusChange(km)
                    onHitRadiusSet()
                }
                SteppedSlider(
                    label = strings.detectionArea,
                    valueText = strings.kilometres(hitRadiusKm),
                    value = hitRadiusKm.toFloat(),
                    valueRange = MIN_HIT_RADIUS_KM.toFloat()..MAX_HIT_RADIUS_KM.toFloat(),
                    onValueChange = { km -> onHitRadiusChange((km / HIT_RADIUS_STEP_KM).roundToInt() * HIT_RADIUS_STEP_KM) },
                    onValueChangeFinished = onHitRadiusSet,
                    onStepDown = { step(hitRadiusKm - HIT_RADIUS_STEP_KM) }.takeIf { hitRadiusKm > MIN_HIT_RADIUS_KM },
                    onStepUp = { step(hitRadiusKm + HIT_RADIUS_STEP_KM) }.takeIf { hitRadiusKm < MAX_HIT_RADIUS_KM },
                )
            }
        },
        // …language and sound on the other.
        right = {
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
        },
        actions = {
            PanelSecondaryButton(label = strings.resetTutorial, onClick = onResetTutorial)
            PanelCloseButton(label = strings.done, onClick = onDone)
        },
    )
}
