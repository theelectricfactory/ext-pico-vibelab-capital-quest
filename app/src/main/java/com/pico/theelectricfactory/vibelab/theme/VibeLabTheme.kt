package com.pico.theelectricfactory.vibelab.theme

import androidx.annotation.FontRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Typography
import com.pico.theelectricfactory.vibelab.R
import com.pico.theelectricfactory.vibelab.i18n.AppLanguage
import com.pico.theelectricfactory.vibelab.i18n.LocalAppLanguage

/*
 * Both fonts are variable, one file each with every weight. Onest has no Chinese, and the Chinese
 * font — Noto Sans SC, subset to the characters the app uses — has
 * its own Latin, so in Chinese every text, digits included, is drawn in the Chinese font.
 */

private val OnestFontFamily = variableFontFamily(R.font.onest)
private val NotoSansScFontFamily = variableFontFamily(R.font.noto_sans_sc)

/** The font the interface is drawn in for this language. */
val AppLanguage.fontFamily: FontFamily
    get() =
        when (this) {
            AppLanguage.English -> OnestFontFamily
            AppLanguage.Chinese -> NotoSansScFontFamily
        }

private fun variableFontFamily(@FontRes font: Int) =
    FontFamily(
        weightVariant(font, FontWeight.Thin, 100),
        weightVariant(font, FontWeight.ExtraLight, 200),
        weightVariant(font, FontWeight.Light, 300),
        weightVariant(font, FontWeight.Normal, 400),
        weightVariant(font, FontWeight.Medium, 500),
        weightVariant(font, FontWeight.SemiBold, 600),
        weightVariant(font, FontWeight.Bold, 700),
        weightVariant(font, FontWeight.ExtraBold, 800),
        weightVariant(font, FontWeight.Black, 900),
    )

@OptIn(ExperimentalTextApi::class)
private fun weightVariant(@FontRes font: Int, weight: FontWeight, wght: Int): Font =
    Font(
        resId = font,
        weight = weight,
        variationSettings = FontVariation.Settings(FontVariation.weight(wght)),
    )

/** The app's theme, in the font of the interface's language (`LocalAppLanguage`). */
@Composable
fun VibeLabTheme(content: @Composable () -> Unit) {
    PicoTheme(
        colorScheme =
            PicoTheme.colorScheme.copy(
                labelPrimary = PicoTheme.colorScheme.labelPrimaryLight,
                labelSecondary = PicoTheme.colorScheme.labelPrimaryLight.copy(alpha = 0.80f),
            ),
        typography = PicoTheme.typography.withFontFamily(LocalAppLanguage.current.fontFamily),
        content = content,
    )
}

private fun Typography.withFontFamily(fontFamily: FontFamily): Typography =
    copy(
        bodyLarge = bodyLarge.copy(fontFamily = fontFamily),
        bodyLargeMultiline = bodyLargeMultiline.copy(fontFamily = fontFamily),
        bodyMedium = bodyMedium.copy(fontFamily = fontFamily),
        bodyMediumMultiline = bodyMediumMultiline.copy(fontFamily = fontFamily),
        bodySmall = bodySmall.copy(fontFamily = fontFamily),
        bodyTiny = bodyTiny.copy(fontFamily = fontFamily),
        displayLarge = displayLarge.copy(fontFamily = fontFamily),
        displayMedium = displayMedium.copy(fontFamily = fontFamily),
        displaySmall = displaySmall.copy(fontFamily = fontFamily),
        headlineLarge = headlineLarge.copy(fontFamily = fontFamily),
        headlineMedium = headlineMedium.copy(fontFamily = fontFamily),
        headlineSmall = headlineSmall.copy(fontFamily = fontFamily),
        labelLarge = labelLarge.copy(fontFamily = fontFamily),
        labelMedium = labelMedium.copy(fontFamily = fontFamily),
        labelSmall = labelSmall.copy(fontFamily = fontFamily),
        titleLarge = titleLarge.copy(fontFamily = fontFamily),
        titleMedium = titleMedium.copy(fontFamily = fontFamily),
        titleSmall = titleSmall.copy(fontFamily = fontFamily),
    )
