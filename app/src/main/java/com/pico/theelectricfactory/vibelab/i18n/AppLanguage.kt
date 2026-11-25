package com.pico.theelectricfactory.vibelab.i18n

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import com.pico.theelectricfactory.vibelab.content.City
import com.pico.theelectricfactory.vibelab.content.CityText
import com.pico.theelectricfactory.vibelab.content.text

/*
 * The UI language. Only the interface's text follows it — images, the 3D title and the audio stay
 * as they are. It is app state, not an Android locale: switching it recomposes the panels on the
 * spot, with no activity restart (which would close and reopen the Stage).
 */

/** The languages the interface is written in. [English] is the default. */
enum class AppLanguage(internal val tag: String, internal val strings: Strings) {
    English("en", EnglishStrings),
    Chinese("zh", ChineseStrings),
}

/**
 * The language in use, and the player's choice of it. Until the player picks one in Settings, it
 * follows the device: Chinese when the device is set to any Chinese, English otherwise. A choice
 * is saved and wins from then on.
 */
@Stable
class LanguageSetting internal constructor(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var language: AppLanguage by
        mutableStateOf(
            AppLanguage.entries.firstOrNull { it.tag == prefs.getString(PREF_LANGUAGE, null) }
                ?: deviceLanguage(context)
        )
        private set

    fun choose(choice: AppLanguage) {
        language = choice
        prefs.edit().putString(PREF_LANGUAGE, choice.tag).apply()
    }

    private companion object {
        // The same file as the best score, so the app keeps one place for what it remembers.
        const val PREFS_NAME = "capital_quest"
        const val PREF_LANGUAGE = "language"

        fun deviceLanguage(context: Context): AppLanguage {
            val device = context.resources.configuration.locales[0]?.language
            return if (device == AppLanguage.Chinese.tag) AppLanguage.Chinese else AppLanguage.English
        }
    }
}

/** The language setting, for Settings to change. */
val LocalLanguageSetting = staticCompositionLocalOf<LanguageSetting> { error("No LanguageSetting provided") }

/** The language the interface is in now. */
val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.English }

/** Every interface text, in the current language. */
internal val LocalStrings = staticCompositionLocalOf<Strings> { EnglishStrings }

/** Provides the language — the setting, the language and its texts — to everything inside it. */
@Composable
fun ProvideAppLanguage(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val setting = remember { LanguageSetting(context.applicationContext) }
    val language = setting.language
    CompositionLocalProvider(
        LocalLanguageSetting provides setting,
        LocalAppLanguage provides language,
        LocalStrings provides language.strings,
        content = content,
    )
}

/** [city]'s texts in the interface's language. */
@Composable
internal fun City.localized(): CityText = text(LocalAppLanguage.current)
