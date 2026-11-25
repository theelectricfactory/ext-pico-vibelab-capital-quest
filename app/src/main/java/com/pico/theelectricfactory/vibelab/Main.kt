package com.pico.theelectricfactory.vibelab

import com.pico.spatial.ui.foundation.dsl.DefaultStage
import com.pico.spatial.ui.foundation.dsl.SpatialAppScope
import com.pico.theelectricfactory.vibelab.content.HomeStage
import com.pico.theelectricfactory.vibelab.i18n.ProvideAppLanguage
import com.pico.theelectricfactory.vibelab.theme.VibeLabTheme

// The default container is a Stage, so the app opens straight into full space. Its id and style
// live in the manifest's `pico.spatial.stage.*` meta-data on LaunchActivity. The language sits
// outside the theme, which takes its font from it.
fun mainApp(scope: SpatialAppScope) =
    with(scope) { DefaultStage { ProvideAppLanguage { VibeLabTheme { HomeStage() } } } }
