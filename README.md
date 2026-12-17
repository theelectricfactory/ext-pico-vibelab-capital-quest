# Capital Quest

## Overview

Capital Quest is a geography quiz for PICO headsets. A 3D globe floats in front of the player, who is asked to find the world's capitals and taps the globe where each one should be. The game scores each guess by its distance from the real city, with progressive clues, facts about every capital and a link to its article. It is available in English and Simplified Chinese.

Capital Quest is made to be published on **PICO VibeLab**.

There are two modes:

- **Classic**: every capital once, with five lives, points, streaks and a best score.
- **Collector**: no lives and no score. Every capital found joins a collection that is kept between sessions, gold if it was found without a clue.

A game in progress can be saved on the way out and continued later.

Other features:

- The globe can be spun by dragging it and zoomed with a two-handed pinch, and the whole game can be moved around the room by the bar under it.
- A white ring on the globe shows where the player is aiming, and how close a guess must land to count as a hit. It follows the controller or, without one, the player's eyes.
- Every capital found leaves a pin on its exact location. After a miss, a dotted path leads from the guess to the capital.
- A short tutorial guides the first game. It can be run again from the settings.
- The settings cover the country borders, the continent names, the clouds, the hit radius, the language and the volume of the music and the sound effects. They are kept between sessions.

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
- Spatial Editor 6.2: the 3D scene (globe with its animated ocean, clouds, borders and markers) is authored in the `editor-asset` project. It is already packed into `app/src/main/assets/editor-asset.bundle`, so building the app does not need Spatial Editor.

### Build

| Tool | Version |
|---|---|
| Gradle | 8.13 (wrapper included) |
| Android Gradle Plugin | 8.13.2 |
| Java (source / target) | 11 |
| compileSdk / minSdk / targetSdk | 35 / 35 / 35 |
| ABI | arm64-v8a |

### Permissions

- **Eye tracking** (`com.picovr.permission.EYE_TRACKING`): moves the aim ring with the player's eyes when no controller is in use. It is requested when the app opens and is optional: if it is refused, the ring only follows the controller.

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
- **Fonts**: [Onest](https://github.com/googlefonts/onest) and Noto Sans SC (reduced to the characters the app uses), both under the SIL Open Font License 1.1. See [`licenses/Onest-OFL.txt`](licenses/Onest-OFL.txt) and [`licenses/NotoSansSC-OFL.txt`](licenses/NotoSansSC-OFL.txt).
- **Articles**: "More info" opens the capital's article in the browser, on Wikipedia in English or Baidu Baike in Chinese. The app contains only the links, not the articles' text.

## AI Model

Claude Opus 5.5 (Anthropic)

## Requirements and Setup

- JDK 17, which the Android Gradle Plugin 8.13 needs to run. The code itself targets Java 11.
- Android SDK with API level 35.
- An internet connection for the first build: Gradle downloads the PICO Spatial SDK and the other dependencies from public Maven repositories.
- To run the app: a PICO headset with PICO OS 6, or the PICO emulator.
- Recommended: the PICO CLI (`npm install -g @picoxr/pico-cli`), to run the PICO emulator and install the app on a headset or emulator.

Create a `local.properties` file in the project root with the path to the Android SDK. It is per-machine and should not be committed:

```properties
sdk.dir=/path/to/Android/sdk
```

## Build

For testing:

```bash
./gradlew :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`, signed with the local debug key, and can be installed directly on a headset or emulator.

For release:

```bash
./gradlew assembleRelease
```

The APK is written to `app/build/outputs/apk/release/app-release-unsigned.apk`. It is unsigned on purpose: PICO signs it when the app is published, so the project has no signing configuration or keystore.

### Editing the 3D scene

This is only needed to change the scene, not to build the app. Open `editor-asset/src/main/res3d/SpatialPackContent` in Spatial Editor and, after saving the changes, pack the scene again with the PICO CLI from the project root:

```bash
pico-cli editor pack --project editor-asset/src/main/res3d/SpatialPackContent --target-app-root .
```

## Project Structure

```
app/                     The application module
  src/main/java/…/vibelab/
    Main.kt, platform/   Entry point: the default Stage and its activity
    content/             The game: scene setup, panels, ECS systems, quiz rules, audio
    i18n/                Interface texts in English and Simplified Chinese
    theme/               The SpatialUI theme and fonts
  src/main/assets/       Capitals data (cities.json, cities_zh.json, cities_wiki.json), audio, 3D models,
                         and the packed 3D scene (editor-asset.bundle, editor-asset.scenes.json)
  src/main/res/          Fonts, icons, launcher icon, Android resources
editor-asset/            The Spatial Editor project of the 3D scene. Not part of the build
licenses/                Third-party licenses
```
