# Capital Quest

## Overview

Capital Quest is a geography quiz for PICO headsets. A 3D globe floats in front of the player, who is asked to find the world's capitals and taps the globe where each one should be. The game scores each guess by its distance from the real city, with progressive clues, facts about every capital and a link to its article. It is available in English and Simplified Chinese.

There are two modes:

- **Classic**: every capital once, with five lives, points, streaks and a best score.
- **Collector**: no lives and no score. Every capital found joins a collection that is kept between sessions, gold if it was found without a clue.

A game in progress can be saved on the way out and continued later.

## Tech Stack

### Platform

- PICO OS 6.
- Full-space app: a single default **Stage** in the **Mixed** style, so the virtual content is drawn over the room's passthrough video and lit by the real room.
- The globe, the 3D title, the hearts and the move bar are 3D entities. The interface is 2D panels (`AttachmentPanel`) built with SpatialUI and placed around the globe; they turn to face the player as they walk around it.

### Language and SDK

- Kotlin 2.0.0.
- Jetpack Compose, through PICO SpatialUI's own Compose fork.
- PICO Spatial SDK 6.2.8 (BOM `com.pico.spatial:bom:6.2.8`). Modules used:
  - `com.pico.spatial.core:core`: the ECS runtime. Entities, components and systems, meshes, materials, textures and the loading of 3D models and of the Spatial Editor bundle.
  - `com.pico.spatial.ui:platform`: the Spatial activity host (`SpatialLaunchActivity`), glass materials and unit conversion between dp and meters.
  - `com.pico.spatial.ui:foundation`: `DefaultStage`, `SpatialView` and its panels, spatial tap, drag and pinch gestures, hover effects and the frosted-glass background.
  - `com.pico.spatial.ui:design`: `PicoTheme` and the SpatialUI components, such as text, sliders and icons.
  - `com.pico.spatial.tracking:tracking`: head, controller and eye tracking. These turn the interface to face the player and drive the aim ring on the globe.
- Spatial Editor: the 3D scene (globe with its animated ocean, clouds, borders and markers) is authored in the `editor-asset` module. It is packed by the `com.pico.spatial.tools` Gradle plugin 6.2.2.

### Build

| Tool | Version |
|---|---|
| Gradle | 8.13 (wrapper included) |
| Android Gradle Plugin | 8.11.2 |
| Java (source / target) | 11 |
| compileSdk / minSdk / targetSdk | 35 / 35 / 35 |
| ABI | arm64-v8a |

### Content creation tools

- ElevenLabs
- Tripo AI
- Figma Make
- Weavy
- Blender
- OpenAI

### Third-party data and assets

- **Earth textures** (day map and clouds): "Earth Day Map" and "Earth Clouds" by Solar System Scope (<https://www.solarsystemscope.com/textures/>), licensed under [Creative Commons Attribution 4.0 International (CC BY 4.0)](https://creativecommons.org/licenses/by/4.0/). The day map was modified: islands too small to show on it were painted in. The clouds are used unmodified. This attribution must accompany the app wherever it is distributed (for example, in its store listing). See [`licenses/SolarSystemScope-CC-BY-4.0.txt`](licenses/SolarSystemScope-CC-BY-4.0.txt).
- **Country borders and island outlines**: drawn from [Natural Earth](https://www.naturalearthdata.com) data, which is in the public domain.
- **Difficulty of each capital**: derived from figures on international tourist arrivals, including the World Bank's (indicator [ST.INT.ARVL](https://data.worldbank.org/indicator/ST.INT.ARVL), [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)). Only the resulting category (easy, medium or hard) is in the app.
- **Articles**: "More info" opens the capital's article in the browser, on Wikipedia in English or Baidu Baike in Chinese. The app contains only the links, not the articles' text.

## AI Model

Claude Opus 5.5 (Anthropic)

## Requirements and Setup

- PICO Spatial SDK 6.2 installed, including the Spatial Editor 6.2.
- JDK 17 or newer, which the Android Gradle Plugin 8.x needs to run. The code itself targets Java 11.
- Android SDK with API level 35.
- A PICO headset running PICO OS 6, or the PICO emulator.
- Recommended: the PICO CLI (`npm install -g @picoxr/pico-cli`), to run the PICO emulator and install the app on a headset or emulator.

Create a `local.properties` file in the project root. It is per-machine and should not be committed. It needs:

```properties
sdk.dir=/path/to/Android/sdk
spatial.tools.dir=/path/to/PICO/sdk
```

`spatial.tools.dir` is the root of the PICO SDK installation (for example `~/Library/PICO/sdk` on macOS). The `editor-asset` module needs it to pack the Spatial Editor scene during the build.

## Build

```bash
./gradlew :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. The debug build is signed with the local debug key. A release build needs its own signing configuration and keystore.

## Project Structure

```
app/                     The application module
  src/main/java/…/vibelab/
    Main.kt, platform/   Entry point: the default Stage and its activity
    content/             The game: scene setup, panels, ECS systems, quiz rules, audio
    i18n/                Interface texts in English and Simplified Chinese
    theme/               The SpatialUI theme and fonts
  src/main/assets/       Capitals data (cities.json, cities_zh.json, cities_wiki.json), audio, 3D models
  src/main/res/          Fonts, icons, launcher icon, Android resources
editor-asset/            The Spatial Editor project (globe scene), packed into the app at build time
licenses/                Third-party licenses
```
