package com.pico.theelectricfactory.vibelab.content

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue

/**
 * The player's two volume settings, from the Settings panel, 0–1 each: [music] for the background
 * track, [effects] for every other sound (the quiz's feedback and the title's). Each scales the
 * level the sound was mixed at, so 1 — the default — plays everything as designed.
 *
 * Both are Compose state, so a slider's change reaches the sounds on the spot; [save] keeps them
 * in the `capital_quest` preferences for next time.
 */
internal class AudioSettings(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var music by mutableFloatStateOf(prefs.getFloat(PREF_MUSIC_VOLUME, 1f).coerceIn(0f, 1f))
    var effects by mutableFloatStateOf(prefs.getFloat(PREF_EFFECTS_VOLUME, 1f).coerceIn(0f, 1f))

    /** Writes both volumes; called once a slider is let go, not on every step of the drag. */
    fun save() {
        prefs.edit().putFloat(PREF_MUSIC_VOLUME, music).putFloat(PREF_EFFECTS_VOLUME, effects).apply()
    }

    private companion object {
        /** The same preferences file as the best score and the language. */
        const val PREFS_NAME = "capital_quest"
        const val PREF_MUSIC_VOLUME = "music_volume"
        const val PREF_EFFECTS_VOLUME = "effects_volume"
    }
}
