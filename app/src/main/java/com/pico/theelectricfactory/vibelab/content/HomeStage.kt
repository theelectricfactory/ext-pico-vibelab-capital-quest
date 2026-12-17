package com.pico.theelectricfactory.vibelab.content

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.activity.ComponentActivity
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.core.ecs.Component
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.System
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.animation.AnimationBindTarget
import com.pico.spatial.core.ecs.animation.EaseType
import com.pico.spatial.core.ecs.animation.TweenAnimation
import com.pico.spatial.core.ecs.resource.AnimationResource
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.tracking.eye.EyeTrackingProvider
import com.pico.spatial.tracking.hmd.HMDTrackingProvider
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.content.AttachmentPanelBuilder
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialDragGesture
import com.pico.spatial.ui.foundation.gesture.detectSpatialScaleGesture
import com.pico.spatial.ui.foundation.gesture.detectSpatialTapGesture
import com.pico.spatial.ui.platform.LengthUnit
import com.pico.spatial.ui.platform.LocalPhysicalLengthConverter
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import com.pico.theelectricfactory.vibelab.i18n.LocalAppLanguage
import com.pico.theelectricfactory.vibelab.i18n.LocalLanguageSetting
import com.pico.theelectricfactory.vibelab.i18n.LocalStrings
import kotlin.math.cos
import kotlin.math.sin
import com.pico.spatial.core.ecs.resource.TextureResource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch

/**
 * The app's root 3D content, hosted by the default Stage: the authored scene with the globe, and the
 * quiz panels around it.
 *
 * A Stage has no walls and its origin sits at the user's feet (+Y up, −Z where they were facing when
 * it opened), so everything hangs from one `playArea` entity placed in front of them at
 * [PLAY_AREA_POSITION]. Every other position in this file is relative to that entity — the globe's
 * centre — which keeps the layout independent of where in the room it ends up. The play area holds
 * the globe and only ever moves; the UI (panels, title, move bar) hangs from `uiRig`, a child at the
 * same centre that turns round the globe to face the player as they walk round it.
 *
 * The panel pattern: `attachments` declares each panel with an `id`, `initial` looks the same `id`
 * back up as an entity, places it, and adds it to the UI rig. The `id` is the only link between
 * the two lambdas. Positions are in **meters**, and an [AttachmentPanel] declared without a `size`
 * wraps its content, so a panel's real size comes from Compose.
 *
 * The scene comes from the packed `editor-asset.bundle` — see [loadEditorScene].
 *
 * The game itself is a [GameState] (`QuizGame.kt`): null on the intro, then replaced on every
 * guess, continue and replay. Which panels show follows from it alone. Panels stay stateless.
 */
@Composable
fun HomeStage() {
    var scene by remember { mutableStateOf<Entity?>(null) }
    var globe by remember { mutableStateOf<Entity?>(null) }
    var tapMarker by remember { mutableStateOf<Entity?>(null) }
    var cityMarker by remember { mutableStateOf<Entity?>(null) }
    var borders by remember { mutableStateOf<Entity?>(null) }
    var clouds by remember { mutableStateOf<Entity?>(null) }
    var globeZoom by remember { mutableStateOf<GlobeZoom?>(null) }
    var title by remember { mutableStateOf<TitleIntro?>(null) }
    var missArc by remember { mutableStateOf<MissArc?>(null) }
    var pins by remember { mutableStateOf<GlobePins?>(null) }
    var viewContent by remember { mutableStateOf<SpatialViewContent?>(null) }
    // The globe's centre in the room; the scene, the title and every panel are its children.
    var playArea by remember { mutableStateOf<Entity?>(null) }
    // Under the play area, centred on the globe: every panel, the title and the move bar. It turns
    // about the globe to face the player as they walk round it (UiFacing.kt); the globe does not.
    var uiRig by remember { mutableStateOf<Entity?>(null) }
    var confetti by remember { mutableStateOf<Confetti?>(null) }
    // Placed and tilted like the lives bar: the 3D hearts stand on it (LivesHearts.kt).
    var heartsRow by remember { mutableStateOf<Entity?>(null) }
    // The blue glow round the globe's edge (GlobeAtmosphere.kt), up with the globe.
    var atmosphere by remember { mutableStateOf<Entity?>(null) }
    var hearts by remember { mutableStateOf<LivesHearts?>(null) }
    // The 3D title as loaded, measured on the intro, so it can be moved above the bars in the game.
    var titleShape by remember { mutableStateOf<TitleShape?>(null) }
    val panels = remember { mutableStateMapOf<String, Entity>() }
    val context = LocalContext.current
    val cities = remember { loadCities(context) }
    val prefs = remember { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    // Each capital's article (Wikipedia, Baidu Baike), for its card's "More info".
    val articleLinks = remember { loadArticleLinks(context) }
    // A game saved on the way out, waiting on the intro's "Continue" ([savedMode] its mode).
    var savedGame by remember { mutableStateOf(prefs.getString(PREF_SAVED_GAME, null)) }
    val savedMode = savedGame?.let { savedGameMode(it) }
    val forgetSavedGame = {
        prefs.edit().remove(PREF_SAVED_GAME).apply()
        savedGame = null
    }
    val languageSetting = LocalLanguageSetting.current

    // Eye tracking, for the white ring that shows where the player is looking on the globe. Its
    // permission is asked the moment the experience opens, and the 3D title waits for the answer
    // (see `initial`), so the question never lands over the title's animation and sound.
    val eyeAnswer = remember { CompletableDeferred<Boolean>() }
    LaunchedEffect(Unit) {
        val activity = context.findActivity() as? ComponentActivity
        eyeAnswer.complete(activity?.requestEyeTracking() ?: false)
    }
    var eyesGranted by remember { mutableStateOf(false) }
    val eyes = remember { EyeTrackingProvider() }
    DisposableEffect(eyesGranted) {
        if (eyesGranted) eyes.start()
        onDispose { if (eyesGranted) eyes.stop() }
    }
    // In controller mode the ring follows the controller's ray instead; that needs no permission.
    val controllers = remember { ControllerAim() }
    DisposableEffect(controllers) {
        controllers.start()
        onDispose { controllers.stop() }
    }
    var gazeMarker by remember { mutableStateOf<Entity?>(null) }
    var game by remember { mutableStateOf<GameState?>(null) }
    val collector = game?.mode == GameMode.Collector

    // Collector's collection outlives the session: read when a Collector game starts, written as it
    // grows. Ids no longer in cities.json are dropped.
    val loadCollection = {
        val known = cities.mapTo(HashSet()) { it.id }
        val found = prefs.getStringSet(PREF_COLLECTED, null).orEmpty().filter { it in known }
        val gold = prefs.getStringSet(PREF_COLLECTED_GOLD, null).orEmpty()
        CapitalCollection(found.associateWith { it in gold })
    }
    LaunchedEffect(game?.collection) {
        val collection = game?.collection ?: return@LaunchedEffect
        prefs
            .edit()
            .putStringSet(PREF_COLLECTED, collection.found.keys.toSet())
            .putStringSet(PREF_COLLECTED_GOLD, collection.found.filterValues { it }.keys.toSet())
            .apply()
    }

    // The best score outlives the session: save it when a finished game beats the stored one.
    LaunchedEffect(game?.bestScore) {
        val best = game?.bestScore ?: return@LaunchedEffect
        if (best > prefs.getInt(PREF_BEST_SCORE, 0)) {
            prefs.edit().putInt(PREF_BEST_SCORE, best).apply()
        }
    }

    // Panels are laid out in dp but placed in meters, so derive offsets with the converter rather
    // than eyeballing them.
    val converter = LocalPhysicalLengthConverter.current
    // Every panel is drawn UI_SCALE times its authored size, so distances measured from their
    // authored dp sizes grow with them.
    val uiMeters = { dp: Dp -> converter.dpToLength(dp, LengthUnit.Meters) * UI_SCALE }
    val resultAboveDescription = uiMeters(RESULT_ABOVE_DESCRIPTION)
    // Above the globe, the score bar and the lives bar side by side, centred as a pair.
    val barsWidth = STATUS_BAR_WIDTH + BARS_GAP + livesBarWidth(MAX_LIVES)
    val scoreBarX = uiMeters(-barsWidth / 2 + STATUS_BAR_WIDTH / 2)
    val livesBarX = uiMeters(barsWidth / 2 - livesBarWidth(MAX_LIVES) / 2)
    val barsWidthM = uiMeters(barsWidth)
    val barsHalfHeight = uiMeters(STATUS_BAR_HALF_HEIGHT)
    // Where the flying badges land: the score bar's "Score" section, and the heart a life is lost
    // from or won back on.
    val scoreSectionX = uiMeters(STATUS_SCORE_CENTER_X)
    // In Collector, one bar as wide as the two: a collected capital's "+1" lands on its count.
    val collectedSectionX = uiMeters(collectedSectionCenterX(barsWidth))
    // In the hearts row's own frame (the row is scaled like the panels) and, for the badges, in the rig's.
    val lifeSlotLocalX = { index: Int ->
        converter.dpToLength(livesSlotCenterX(index.coerceIn(0, MAX_LIVES - 1), MAX_LIVES), LengthUnit.Meters)
    }
    val lifeSlotX = { index: Int -> lifeSlotLocalX(index) * UI_SCALE }
    val heartWidthM = converter.dpToLength(LIFE_HEART_WIDTH, LengthUnit.Meters)
    val nextBelowDescription = uiMeters(NEXT_BELOW_DESCRIPTION)
    // The hit/miss card's left edge lines up with the description's: shift it left (in the
    // panels' own, turned plane) by the difference of their half-widths.
    val resultLeftShift =
        uiMeters((DESCRIPTION_PANEL_WIDTH - RESULT_PANEL_WIDTH) / 2)
    val descriptionOffsetX =
        uiMeters(DESCRIPTION_PANEL_WIDTH / 2 + DESCRIPTION_GAP)
    val playHalfHeight = converter.dpToLength(PLAY_BUTTON_HALF_HEIGHT, LengthUnit.Meters) * INTRO_SCALE
    val newGameHalfHeight = converter.dpToLength(NEW_GAME_CONFIRM_HALF_HEIGHT, LengthUnit.Meters) * INTRO_SCALE
    val playAgainBelow = uiMeters(PLAY_AGAIN_BELOW_CARD)
    val tipOffsetX = uiMeters(TIP_GAP + TIP_SIGN_WIDTH / 2)
    // Where bar [id] (the score, lives or collection bar) is now: it moves with the globe's zoom (up and
    // forward), and the flying numbers must land on it — [sectionX] across, just in front of it.
    fun onBar(id: String, sectionX: Float): Vector3 {
        val bar =
            panels[id]?.components?.get(TransformComponent::class.java)?.position
                ?: Vector3(0f, SCORE_BAR_Y, SCORE_BAR_Z)
        return Vector3(bar.x + sectionX, bar.y, bar.z + POINTS_IN_FRONT_OF_BAR)
    }

    // Every panel is declared once and shown or hidden through `enabled` — the runtime side of the
    // Editor's visibility flag. Intro: title + tutorial. Playing: the scene and score bar, plus the
    // prompt, the result (with the capital's description beside it) or the end screen.
    val stage = game?.stage
    val intro = game == null
    // What is on screen, which trails `intro`: one side leaves completely before the other comes.
    // Into a game, the mode buttons pop out, then the title flies up above the bars, then the globe
    // and the game's panels come in. Back to the intro, the reverse: the game goes, the title flies
    // home, then the mode buttons.
    var phase by remember { mutableStateOf(Phase.Intro) }
    var titleUp by remember { mutableStateOf(false) }
    LaunchedEffect(intro) {
        if (intro) {
            if (phase == Phase.Intro) return@LaunchedEffect
            phase = Phase.ToIntro
            delay(POP_MILLIS)
            titleUp = false
            delay((TITLE_FLIGHT_SECONDS * 1000).toLong())
            phase = Phase.Intro
        } else {
            if (phase == Phase.Game) return@LaunchedEffect
            phase = Phase.ToGame
            delay(POP_MILLIS)
            titleUp = true
            delay((TITLE_FLIGHT_SECONDS * 1000).toLong())
            phase = Phase.Game
        }
    }
    val inGame = phase == Phase.Game
    // The game the panels show: the current one, or the last one while its panels pop out on the
    // way back to the intro, so they leave showing what they showed.
    var lastGame by remember { mutableStateOf<GameState?>(null) }
    LaunchedEffect(game) { if (game != null) lastGame = game }
    val shownGame = game ?: lastGame
    val shownCollector = shownGame?.mode == GameMode.Collector
    // The Play button comes once the title has played through once — or as soon as the title has
    // failed to load, so the game can always start.
    var titleSettled by remember { mutableStateOf(false) }
    var playReady by remember { mutableStateOf(false) }
    LaunchedEffect(titleSettled) {
        if (!titleSettled) return@LaunchedEffect
        delay(title?.passMs ?: 0L)
        playReady = true
    }

    // The result card waits a beat after the tap, so the ring lands on the globe first. Until it
    // shows, the prompt stays up — the player still sees which city they were looking for.
    // What the result panels show is captured as they open, not read live: they are still popping
    // out after the game has moved on to the next city, and must keep showing this one.
    // Then the result panels come in one after another — the hit/miss card, the description, the
    // Next button — and leave in their own order when the player moves on.
    var resultRevealed by remember { mutableStateOf(false) }
    var revealedDistanceKm by remember { mutableIntStateOf(0) }
    var revealedCity by remember { mutableStateOf<City?>(null) }
    var showResultCard by remember { mutableStateOf(false) }
    var showDescription by remember { mutableStateOf(false) }
    var showNextButton by remember { mutableStateOf(false) }
    var leavingResult by remember { mutableStateOf(false) }
    LaunchedEffect(stage) {
        resultRevealed = false
        showResultCard = false
        showDescription = false
        showNextButton = false
        leavingResult = false
        if (game?.isLastLifeLost == true) {
            // The miss that lost the last life: no result to read and no "Next capital", which
            // would promise another turn. The rings show where the capital was while the "−♥"
            // flies to its heart; then straight to the end of the game.
            delay(RESULT_REVEAL_DELAY_MS)
            resultRevealed = true // The prompt goes.
            delay(LAST_LIFE_TO_GAME_OVER_MS)
            game = game?.next()
            return@LaunchedEffect
        }
        if (stage is Stage.Result) {
            delay(RESULT_REVEAL_DELAY_MS)
            revealedDistanceKm = stage.distanceKm
            revealedCity = game?.city
            resultRevealed = true // The prompt goes first.
            delay(POP_MILLIS)
            showResultCard = true
            delay(RESULT_STAGGER_MS)
            showDescription = true
            delay(RESULT_STAGGER_MS)
            showNextButton = true
        }
    }
    val hit = (stage as? Stage.Result)?.hit

    // Hit or miss sounds the moment the guess is scored, together with the ring on the globe.
    val sounds = remember { QuizSounds(context) }
    DisposableEffect(sounds) { onDispose { sounds.release() } }
    // The player's volumes, set in Settings: one for the music, one for every other sound.
    val audio = remember { AudioSettings(context.applicationContext) }
    SideEffect { sounds.volume = audio.effects }
    // Music loops underneath for as long as the Stage is open, intro included.
    BackgroundMusic(volume = audio.music)
    LaunchedEffect(stage) {
        val result = stage as? Stage.Result ?: return@LaunchedEffect
        sounds.play(if (result.hit) QuizSound.Hit else QuizSound.Miss)
    }

    // The end of a game plays out one panel at a time, each waiting for the previous pop to end:
    // the last hit/miss card closes, the game-over card opens, then the Play Again button. Play
    // Again runs it backwards — button, then card — and only then starts the new game.
    val scope = rememberCoroutineScope()
    // How each panel is drawn while it pops, bounces or flies (see PanelMotion): its content's
    // scale and alpha, never its entity's.
    val motions = remember { mutableMapOf<String, PanelMotion>() }
    fun motion(id: String) = motions.getOrPut(id) { PanelMotion() }
    // The panels whose content is composed: those shown, and those still popping out. A hidden
    // panel's content is left out, or every change of the game's state would recompose, measure and
    // draw every panel, shown or not, and each tap would cost a long frame.
    val composedPanels = remember { mutableStateMapOf<String, Unit>() }

    // Points: on a hit, "+N" pops up at the tap, holds a moment, then flies to the score bar's
    // "Score" section. The bar shows `shownScore`, which only catches up with the game's score
    // when the points land — then the bar gives a little bounce.
    // In Collector the same "+1" flies to the collection bar, whose counts (`shownCollection`)
    // catch up when it lands.
    var shownScore by remember { mutableIntStateOf(0) }
    var shownCollection by remember { mutableStateOf(CapitalCollection()) }
    var pointsVisible by remember { mutableStateOf(false) }
    var pointsWon by remember { mutableIntStateOf(0) }
    LaunchedEffect(stage) {
        val current = game
        val result = stage as? Stage.Result
        if (current == null || result == null || !result.hit) {
            pointsVisible = false
            panels[POINTS_PANEL_ID]?.enabled = false
            shownScore = current?.score ?: 0
            shownCollection = current?.collection ?: CapitalCollection()
            return@LaunchedEffect
        }
        val root = playArea
        val rig = uiRig
        val badge = panels[POINTS_PANEL_ID]
        val globeEntity = globe
        val collecting = current.mode == GameMode.Collector
        val barId = if (collecting) COLLECTION_PANEL_ID else SCORE_PANEL_ID
        pointsWon = if (collecting) 1 else current.city.difficulty.points
        if (root != null && badge != null && globeEntity != null) {
            delay(POINTS_DELAY_MS)
            val start = globeEntity.aboveTap(root, rig, result.guessLat, result.guessLon)
            val end = onBar(barId, if (collecting) collectedSectionX else scoreSectionX)
            badge.popHoldFly(start, end, motion(POINTS_PANEL_ID)) { pointsVisible = it }
        }
        shownScore = current.score
        shownCollection = current.collection ?: CapitalCollection()
        sounds.play(QuizSound.Hint)
        // On the screen's scope: a bounce cut short would leave the bar small.
        scope.launch { motion(barId).bump() }
    }
    // A clue is paid for the moment it opens: the score drops at once, and the bar shakes.
    val cluesOnCapital = game?.cluesOpened ?: 0
    LaunchedEffect(cluesOnCapital) {
        val current = game ?: return@LaunchedEffect
        if (cluesOnCapital == 0 || current.stage != Stage.Asking) return@LaunchedEffect
        shownScore = current.score
        panels[SCORE_PANEL_ID]?.shake()
    }

    // Lives: the mirror image for a miss — "−♥" pops up over the red ring and flies to the
    // hearts; the bar shows `shownLives`, so the heart only empties when it lands, and the bar
    // shakes. A hit that completes a streak does the same with "+♥" (or "+2♥"), popping up as the
    // points fly off, and the bar bounces instead. Any other moment just shows the game's lives.
    var shownLives by remember { mutableIntStateOf(MAX_LIVES) }
    var lifeLostVisible by remember { mutableStateOf(false) }
    var lifeGainedVisible by remember { mutableStateOf(false) }
    var livesGained by remember { mutableIntStateOf(0) }
    LaunchedEffect(stage) {
        val current = game
        val result = stage as? Stage.Result
        val change = when {
            result == null -> 0
            result.hit -> result.livesGained
            current?.mode == GameMode.Collector -> 0 // No lives to lose.
            else -> -1
        }
        if (current == null || result == null || change == 0) {
            lifeLostVisible = false
            lifeGainedVisible = false
            panels[LIFE_LOST_PANEL_ID]?.enabled = false
            panels[LIFE_GAINED_PANEL_ID]?.enabled = false
            shownLives = current?.lives ?: MAX_LIVES
            return@LaunchedEffect
        }
        val gained = change > 0
        val root = playArea
        val rig = uiRig
        val badge = panels[if (gained) LIFE_GAINED_PANEL_ID else LIFE_LOST_PANEL_ID]
        val globeEntity = globe
        if (gained) livesGained = change
        if (root != null && badge != null && globeEntity != null) {
            // A gained life waits for the points to leave the tap, so the two never overlap.
            delay(if (gained) POINTS_DELAY_MS + POP_MILLIS + POINTS_HOLD_MS else POINTS_DELAY_MS)
            if (gained) sounds.play(QuizSound.PowerUp)
            val start = globeEntity.aboveTap(root, rig, result.guessLat, result.guessLon)
            // A lost life lands on the heart it empties; won back, on the last heart it fills.
            val slot = if (gained) current.lives - 1 else current.lives
            val end = onBar(LIVES_PANEL_ID, lifeSlotX(slot))
            val badgeId = if (gained) LIFE_GAINED_PANEL_ID else LIFE_LOST_PANEL_ID
            badge.popHoldFly(start, end, motion(badgeId)) { if (gained) lifeGainedVisible = it else lifeLostVisible = it }
        }
        shownLives = current.lives
        // The bar and the 3D hearts in front of it react together.
        val livesBar = listOfNotNull(panels[LIVES_PANEL_ID], heartsRow)
        if (gained) {
            sounds.play(QuizSound.EarnLives)
            scope.launch { motion(LIVES_PANEL_ID).bump() }
            heartsRow?.playScaleSteps(1f, HEARTS_BUMP_STEPS)
        } else {
            sounds.play(QuizSound.LooseLive)
            livesBar.forEach { it.shake() }
        }
    }
    // The lives still held stand as 3D hearts in front of the lives bar; they pop in and out as
    // `shownLives` changes, so a heart only goes once the "−♥" has landed on it.
    LaunchedEffect(hearts, shownLives) { hearts?.show(shownLives) }
    // Streak: one hit short of a life, and on the hit that earns it, "N IN A ROW!" appears in
    // yellow just above the points and the "+♥", its left edge lined up with the heart's, and
    // drifts up from the start, growing a little, fading away halfway through.
    var streakCallout by remember { mutableStateOf<StreakCallout?>(null) }
    var heartWidth by remember { mutableStateOf(0.dp) } // The "+♥" as drawn, reported by its panel.
    var streakVisible by remember { mutableStateOf(false) }
    LaunchedEffect(stage) {
        val callout = game?.streakCallout()
        val root = playArea
        val rig = uiRig
        val badge = panels[STREAK_PANEL_ID]
        val globeEntity = globe
        val result = stage as? Stage.Result
        if (callout == null || result == null || root == null || badge == null || globeEntity == null) {
            streakVisible = false
            badge?.enabled = false
            return@LaunchedEffect
        }
        streakCallout = callout
        val streakMotion = motion(STREAK_PANEL_ID)
        // It grows past its size: the panel is set that big once, and its content starts small.
        streakMotion.scale.snapTo(1f / STREAK_END_SCALE)
        streakMotion.alpha.snapTo(1f)
        delay(POINTS_DELAY_MS)
        val above = globeEntity.aboveTap(root, rig, result.guessLat, result.guessLon)
        // The "+♥" is centred on the tap, so its left edge is half its width to the left; the
        // callout's left edge sits half the callout's width left of its own centre.
        val halfWidth = uiMeters(STREAK_BADGE_WIDTH / 2)
        val alignX = halfWidth - uiMeters(heartWidth / 2)
        val start = Vector3(above.x + alignX, above.y + STREAK_ABOVE_POINTS, above.z)
        // It grows about its centre: drift right as it does, so the left edge stays put.
        val end = Vector3(start.x + (STREAK_END_SCALE - 1f) * halfWidth, start.y + STREAK_RISE, start.z)
        // Halfway between: a straight line, no arc.
        val mid = Vector3((start.x + end.x) / 2, (start.y + end.y) / 2, start.z)
        badge.components[TransformComponent::class.java]?.apply {
            position = start
            scaleVector = Vector3(badge.baseScale * STREAK_END_SCALE)
        }
        streakVisible = true
        badge.enabled = true
        badge.startFlight(start, mid, end, STREAK_SECONDS)
        launch { streakMotion.scale.animateTo(1f, tween((STREAK_SECONDS * 1000).toInt(), easing = FastOutSlowInEasing)) }
        delay(STREAK_FADE_DELAY_MS)
        streakMotion.alpha.animateTo(0f, tween(STREAK_FADE_MS))
        streakVisible = false
        badge.enabled = false
    }
    // The globe's settings, in Settings: the border switch and the cloud slider drive the scene's
    // Borders and clouds nodes, the radius slider (and its − / + steps) sets how close a tap must land
    // to count as a hit. All four are kept in the preferences, so the next session opens the way the
    // player left it.
    var showBorders by remember { mutableStateOf(prefs.getBoolean(PREF_SHOW_BORDERS, false)) }
    var cloudsOpacity by remember {
        mutableFloatStateOf(prefs.getFloat(PREF_CLOUDS_OPACITY, 1f).coerceIn(0f, 1f))
    }
    var hitRadiusKm by remember {
        mutableIntStateOf(
            prefs.getInt(PREF_HIT_RADIUS_KM, DEFAULT_HIT_RADIUS_KM).coerceIn(MIN_HIT_RADIUS_KM, MAX_HIT_RADIUS_KM)
        )
    }
    // The continent names on the globe (ContinentLabels.kt), on unless the player turns them off.
    var showContinents by remember { mutableStateOf(prefs.getBoolean(PREF_SHOW_CONTINENTS, true)) }
    val saveGlobeSettings = {
        prefs
            .edit()
            .putBoolean(PREF_SHOW_BORDERS, showBorders)
            .putBoolean(PREF_SHOW_CONTINENTS, showContinents)
            .putFloat(PREF_CLOUDS_OPACITY, cloudsOpacity)
            .putInt(PREF_HIT_RADIUS_KM, hitRadiusKm)
            .apply()
    }
    var continentLabels by remember { mutableStateOf<Entity?>(null) }
    // Written in the interface's language: rebuilt when it changes.
    val language = LocalAppLanguage.current
    val strings = LocalStrings.current
    LaunchedEffect(globe, language) {
        val g = globe ?: return@LaunchedEffect
        continentLabels?.destroy()
        continentLabels = null
        continentLabels = createContinentLabels(context, g, language, strings)
    }
    LaunchedEffect(continentLabels, showContinents, inGame) {
        continentLabels?.setContinentLabelsVisible(showContinents && inGame)
    }
    // Clues open on the current capital: part of the game, so they reset with every capital.
    val cluesOpened = game?.cluesOpened ?: 0
    LaunchedEffect(borders, showBorders) { borders?.enabled = showBorders }
    // Every ring is as wide as the hit radius: the aim ring shows how close a tap must land to count,
    // and the result's rings how close it landed.
    LaunchedEffect(gazeMarker, tapMarker, cityMarker, hitRadiusKm) {
        listOfNotNull(gazeMarker, tapMarker, cityMarker).forEach { it.setMarkerRadiusKm(hitRadiusKm.toFloat()) }
    }
    LaunchedEffect(clouds, cloudsOpacity) { clouds?.setCloudOpacity(cloudsOpacity) }

    // The move bar — 3D, under the game — carries the whole game, the play area and everything on
    // it, with the hand that drags it (MoveBar.kt). Its drag is caught by the SpatialView, which
    // never moves, so each step is measured against a still frame. The head (below) is what the UI
    // rig turns to face.
    var moveBar by remember { mutableStateOf<Entity?>(null) }
    // It arrives with the game. Its capsules are switched too: disabling the plain holder alone
    // leaves them on screen.
    LaunchedEffect(moveBar, inGame) {
        moveBar?.let { bar -> (listOf(bar) + bar.getChildren()).forEach { it.enabled = inGame } }
    }
    val hmd = remember { HMDTrackingProvider() }
    DisposableEffect(hmd) {
        hmd.start()
        onDispose { hmd.stop() }
    }
    // Gesture amounts come in view pixels: through dp, the same converter the layout uses.
    val density = LocalDensity.current
    val pxToMeters = { px: Float -> with(density) { converter.dpToLength(px.toDp(), LengthUnit.Meters) } }
    // The round buttons beside the bar, clear of its hit box — so the bar never takes the pointer
    // meant for them: half the hit box, a gap, half the pair of buttons.
    val controlButtonsX =
        MOVE_BAR_HIT_HALF_WIDTH_M * UI_SCALE + uiMeters(CONTROL_BUTTONS_GAP + FLOATING_BUTTONS_WIDTH / 2)
    val collectionButtonX = MOVE_BAR_HIT_HALF_WIDTH_M * UI_SCALE + uiMeters(CONTROL_BUTTONS_GAP + FLOATING_BUTTON_SIZE / 2)
    // Leaving asks first. Confirmed, it closes the Stage — the app's only container — and finishes
    // the activity hosting it, so the app is gone rather than left running with nothing on screen.
    val navigator = LocalSpatialNavigator.current
    var leaveAsked by remember { mutableStateOf(false) }
    // Settings open in the same spot as the leave question, and the two never show together.
    var settingsOpen by remember { mutableStateOf(false) }
    // Collector's album: from its round button left of the move bar, it opens left of the globe, in
    // the clues' place. Not a question: the game goes on beside it.
    var albumOpen by remember { mutableStateOf(false) }
    // Going back to the menu mid-game asks first (Classic: the game ends), and so does a new
    // collection, which erases the old one. Both open there too.
    var menuAsked by remember { mutableStateOf(false) }
    var newCollectionAsked by remember { mutableStateOf(false) }
    // The card's "More info" opens the capital's article in the browser: a way of leaving too
    // ([leaveReason]), asked like the leave button.
    var leaveReason by remember { mutableStateOf(LeaveReason.Quit) }
    // On the intro, a new game while one is saved asks first, since it replaces it: the mode it would start.
    var newGameAsked by remember { mutableStateOf<GameMode?>(null) }
    // Any one is a question in front of everything, which the 3D content must not compete with.
    val modalOpen = leaveAsked || settingsOpen || menuAsked || newCollectionAsked || newGameAsked != null
    // They share one spot: opening one closes the others.
    val closeDialogs = {
        leaveAsked = false
        settingsOpen = false
        albumOpen = false
        menuAsked = false
        newCollectionAsked = false
        newGameAsked = null
    }
    // While the globe is being spun or zoomed, or the game moved, the aim ring fades out of the way.
    var dragging by remember { mutableStateOf(false) }
    // Spins, pinches and guesses on the globe since the Stage opened, which the first-game tips
    // wait for. Only ever counted up, so a run of tips started mid-game measures from where it began.
    var globeSpins by remember { mutableIntStateOf(0) }
    var globePinches by remember { mutableIntStateOf(0) }
    var globeGuesses by remember { mutableIntStateOf(0) }

    // The app's first use is walked through with blinking tips, one at a time, each waiting for the
    // player to show they have got it: the welcome for its button, the spin tip for a spin. Only
    // then does the capital come in, with the tip that asks for a guess; on the next capital, the
    // pinch tip waits for a pinch. No guess counts while a tip asks for something else
    // ([tipsLockGuess]), so a stray tap cannot skip a step, and the aim ring stays hidden too.
    // Each step done is kept in the preferences ([PREF_TIPS_STEP]), so the tips run once in the
    // app's life, whatever the mode: leaving halfway, the next game (Classic or Collector) carries
    // on from the step left. "Reset tutorial" in Settings clears it and bumps [tipsRun], which runs
    // them again straight away, from the next capital asked.
    var tip by remember { mutableStateOf<TutorialTip?>(null) }
    var tipsRun by remember { mutableIntStateOf(0) }
    var tipsLockGuess by remember { mutableStateOf(false) }
    // Until the spin tip is done, the capital is not asked yet: the prompt stays away.
    var tipsHoldPrompt by remember { mutableStateOf(false) }
    var welcomeConfirms by remember { mutableIntStateOf(0) }
    LaunchedEffect(intro, tipsRun) {
        tip = null
        tipsLockGuess = false
        tipsHoldPrompt = false
        // An older install kept only whether the tips had been seen.
        val stepsDone =
            if (prefs.getBoolean(PREF_TIPS_SEEN_LEGACY, false)) TutorialTip.entries.size
            else prefs.getInt(PREF_TIPS_STEP, 0)
        if (intro || stepsDone >= TutorialTip.entries.size) return@LaunchedEffect
        val from = TutorialTip.entries[stepsDone]
        val passed = { step: TutorialTip -> prefs.edit().putInt(PREF_TIPS_STEP, step.ordinal + 1).apply() }
        // A capital being asked, with the game on screen.
        val asking = { game?.stage == Stage.Asking && phase == Phase.Game }
        // Started from Settings in the middle of a result or at the end of a game: wait for a capital.
        snapshotFlow(asking).first { it }
        // Each tip waits for the last one to pop out, so two never overlap in the same spot.
        suspend fun showUntil(next: TutorialTip, done: () -> Boolean) {
            if (tip != null) {
                tip = null
                delay(POP_MILLIS)
            }
            tip = next
            sounds.play(QuizSound.Tip)
            snapshotFlow(done).first { it }
        }
        if (from <= TutorialTip.Spin) {
            try {
                tipsHoldPrompt = true
                tipsLockGuess = true
                if (from == TutorialTip.Welcome) {
                    val confirmsBefore = welcomeConfirms
                    showUntil(TutorialTip.Welcome) { welcomeConfirms > confirmsBefore }
                    passed(TutorialTip.Welcome)
                }
                val spinsBefore = globeSpins
                showUntil(TutorialTip.Spin) { globeSpins > spinsBefore }
                passed(TutorialTip.Spin)
                // The spin tip pops out first, so the capital, the guess tip and the aim ring come in together.
                tip = null
                delay(POP_MILLIS)
            } finally {
                tipsHoldPrompt = false
                tipsLockGuess = false
            }
        }
        if (from <= TutorialTip.Guess) {
            val guessesBefore = globeGuesses
            showUntil(TutorialTip.Guess) { globeGuesses > guessesBefore }
            passed(TutorialTip.Guess)
            tip = null
            // Pinching comes with the next capital, once its prompt is up: the guess has just left
            // the game on its result.
            snapshotFlow(asking).first { it }
            delay(TIP_PINCH_DELAY_MS)
        }
        try {
            tipsLockGuess = true
            val pinchesBefore = globePinches
            showUntil(TutorialTip.Pinch) { globePinches > pinchesBefore }
            passed(TutorialTip.Pinch)
        } finally {
            tipsLockGuess = false
        }
        tip = null
    }
    // The welcome floats in front of the globe, where a tap meant for its button would land on the
    // globe behind: the globe takes no pointer while it is up.
    val tipInFrontOfGlobe = tip == TutorialTip.Welcome
    // The aim ring helps aim: only while a capital is being asked, never behind the leave question
    // or the settings, and not before the first-game tips let the player guess.
    LaunchedEffect(gazeMarker, stage, modalOpen, dragging, tipsLockGuess) {
        gazeMarker?.setGazeWanted(
            stage == Stage.Asking && !modalOpen && !dragging && !tipsLockGuess,
            quickHide = dragging,
        )
    }
    // While the question is up, the 3D things that take the pointer stop taking it: the globe's
    // collider stands right behind the question, and in gaze mode it could win the eyes over the
    // question's buttons. It also keeps a tap on the globe from playing a guess behind the question.
    // The same at the end of a game: there is nothing to guess, and the Play Again button stands in
    // front of the globe, where in gaze mode the sphere could take the eyes from it.
    val gameOver = stage is Stage.Over
    LaunchedEffect(globe, moveBar, modalOpen, gameOver, tipInFrontOfGlobe) {
        globe?.setInteractive(!modalOpen && !gameOver && !tipInFrontOfGlobe)
        moveBar?.setInteractive(!modalOpen)
    }
    var leaving by remember { mutableStateOf(false) }
    // [save]: keep the game in progress for the intro's "Continue" next time. [url]: open it in the
    // browser on the way out — an Android app, which runs outside the game's full space, so the
    // game closes either way; if the browser cannot open, the game stays.
    val leave: (save: Boolean, url: String?) -> Unit = { save, url ->
        if (!leaving) {
            leaving = true
            sounds.play(QuizSound.Tap)
            if (save) {
                game?.savable()?.let { prefs.edit().putString(PREF_SAVED_GAME, it.toSaveJson()).commit() }
            }
            audio.save()
            saveGlobeSettings()
            val opened =
                url == null ||
                    runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                        .onFailure { Log.w(TAG, "could not open $url", it) }
                        .isSuccess
            if (!opened) {
                leaving = false
                leaveAsked = false
            } else scope.launch {
                runCatching { navigator.closeStage() }
                    .onFailure { Log.w(TAG, "closing the Stage failed", it) }
                context.findActivity()?.finish()
            }
        }
    }

    var endStep by remember { mutableStateOf(EndStep.None) }
    val isOver = stage is Stage.Over
    LaunchedEffect(isOver) {
        if (!isOver) return@LaunchedEffect
        delay(POP_MILLIS)
        endStep = EndStep.Card
        // The end of the game sounds as its card opens: a win for clearing every capital or
        // beating the best score, game over otherwise.
        val over = stage as? Stage.Over
        sounds.play(if (over?.won == true || over?.newBest == true) QuizSound.Win else QuizSound.GameOver)
        delay(POP_MILLIS)
        endStep = EndStep.CardAndButton
    }
    // Moving on (Next button or the hit/miss card): Next button out, then the card, then the
    // description — and only then the next city. Ignored until everything is in, and while leaving.
    val nextCapital: () -> Unit = {
        sounds.play(QuizSound.Tap)
        if (showNextButton && !leavingResult) {
            leavingResult = true
            scope.launch {
                showNextButton = false
                delay(RESULT_STAGGER_MS)
                showResultCard = false
                delay(RESULT_STAGGER_MS)
                showDescription = false
                delay(RESULT_STAGGER_MS)
                game = game?.next()
            }
        }
    }
    // Leaving the end of a game backwards — button, then card — and only then [next] starts.
    val replay: (() -> GameState) -> Unit = { next ->
        if (endStep == EndStep.CardAndButton) {
            scope.launch {
                endStep = EndStep.Card
                delay(POP_MILLIS)
                endStep = EndStep.None
                delay(POP_MILLIS)
                game = next()
            }
        }
    }
    val playAgain: () -> Unit = {
        sounds.play(QuizSound.Tap)
        // The end of a Collector game is a complete collection: a new one erases it, so it asks first.
        if (game?.mode == GameMode.Collector) {
            closeDialogs()
            newCollectionAsked = true
        } else {
            replay { newGame(cities, game?.bestScore ?: 0) }
        }
    }
    val eraseCollection: () -> Unit = {
        sounds.play(QuizSound.Tap)
        newCollectionAsked = false
        replay { newCollectorGame(cities, CapitalCollection(), game?.bestScore ?: 0) }
    }
    // Back to the intro, to pick a mode again — always after a question ([menuAsked]).
    // [save]: keep the game for the intro's "Continue", which then shows straight away.
    val goToMenu: (save: Boolean) -> Unit = { save ->
        if (save) {
            game?.savable()?.toSaveJson()?.let { json ->
                prefs.edit().putString(PREF_SAVED_GAME, json).apply()
                savedGame = json
            }
        }
        closeDialogs()
        endStep = EndStep.None
        game = null
    }
    val askMenu: () -> Unit = {
        sounds.play(QuizSound.Tap)
        closeDialogs()
        menuAsked = true
    }
    // The panels round the globe (the prompt, the clues or the album, the result, the end of the
    // game, the tips) step aside for a question, which opens in front of the globe: nothing stands
    // beside or behind it.
    val clear = !modalOpen
    val gameVisible =
        mapOf(
            SCORE_PANEL_ID to !collector,
            LIVES_PANEL_ID to !collector,
            COLLECTION_PANEL_ID to collector,
            COLLECTION_BUTTON_ID to collector,
            // Left of the globe, where the clues show: it takes their place while open.
            ALBUM_PANEL_ID to (albumOpen && clear),
            POINTS_PANEL_ID to pointsVisible,
            LIFE_LOST_PANEL_ID to lifeLostVisible,
            LIFE_GAINED_PANEL_ID to lifeGainedVisible,
            STREAK_PANEL_ID to streakVisible,
            FIND_CITY_PANEL_ID to
                ((stage == Stage.Asking || (stage is Stage.Result && !resultRevealed)) && !tipsHoldPrompt && clear),
            HIT_PANEL_ID to (showResultCard && hit == true && clear),
            MISS_PANEL_ID to (showResultCard && hit == false && clear),
            // Hit or miss, the player learns about the capital they were looking for.
            DESCRIPTION_PANEL_ID to (showDescription && clear),
            NEXT_BUTTON_ID to (showNextButton && clear),
            GAME_OVER_PANEL_ID to (isOver && endStep != EndStep.None && clear),
            PLAY_AGAIN_BUTTON_ID to (isOver && endStep == EndStep.CardAndButton && clear),
            HINT_PANEL_ID to (cluesOpened > 0 && stage == Stage.Asking && !albumOpen && clear),
            // The round buttons arrive with the game, like the move bar.
            CONTROL_BUTTONS_ID to true,
            LEAVE_CONFIRM_ID to leaveAsked,
            MENU_CONFIRM_ID to menuAsked,
            NEW_COLLECTION_CONFIRM_ID to newCollectionAsked,
            SETTINGS_ID to settingsOpen,
        ) + TutorialTip.entries.associate { it.panelId to (tip == it && clear) }
    // The intro's panels only once the game has gone, the game's only once the intro has.
    val visible =
        mapOf(
            PLAY_BUTTON_ID to (phase == Phase.Intro && playReady && newGameAsked == null),
            NEW_GAME_CONFIRM_ID to (phase == Phase.Intro && newGameAsked != null),
        ) + gameVisible.mapValues { (_, shown) -> shown && inGame }
    // The in-game panels (prompt, hit/miss, description, end of game) pop in when they appear and
    // pop out — the same bounce, reversed — when they go; the rest just switch on and off. A panel popping out
    // stays enabled until its animation ends (the SDK will not animate a disabled entity); that
    // wait runs on its own, so later visibility changes never cut it short.
    // What goes, goes first: a panel coming in waits until every panel still popping out has gone,
    // so two never share the screen mid-change. The flying badges are the exception: they belong
    // to the moment and run their own animation.
    val shownPanels = remember { mutableSetOf<String>() }
    val closingPanels = remember { mutableMapOf<String, Job>() }
    // Hide a panel and let its content go (see composedPanels).
    fun dismiss(id: String, panel: Entity) {
        panel.enabled = false
        if (id !in ALWAYS_COMPOSED_IDS) composedPanels.remove(id)
    }
    LaunchedEffect(panels.size, visible) {
        suspend fun show(id: String, panel: Entity) {
            closingPanels.remove(id)?.cancel()
            if (id !in ALWAYS_COMPOSED_IDS && id !in composedPanels) {
                composedPanels[id] = Unit
                // Composed, measured and drawn before it is seen: no frame shows it empty.
                repeat(2) { withFrameNanos {} }
            }
            val pops = id !in shownPanels && id in POP_PANEL_IDS
            // Small before it is seen: no frame shows it at full size first.
            if (pops) motion(id).scale.snapTo(POP_SMALL)
            panel.enabled = true
            if (pops) scope.launch { motion(id).pop() }
            shownPanels += id
        }
        panels.forEach { (id, panel) ->
            if (visible[id] == true) return@forEach
            when {
                id in shownPanels && id in POP_PANEL_IDS ->
                    closingPanels[id] =
                        scope.launch {
                            motion(id).popOut()
                            dismiss(id, panel)
                            closingPanels.remove(id)
                        }
                id in closingPanels -> Unit // still popping out
                else -> dismiss(id, panel)
            }
            shownPanels -= id
        }
        val (badges, rest) = panels.filterKeys { visible[it] == true }.toList().partition { it.first in BADGE_PANEL_IDS }
        badges.forEach { (id, panel) -> show(id, panel) }
        if (rest.any { it.first !in shownPanels }) {
            closingPanels.filterKeys { id -> rest.none { it.first == id } }.values.toList().joinAll()
        }
        rest.forEach { (id, panel) -> show(id, panel) }
    }
    // The rings on the globe. A hit: green where the player tapped. A miss: red where they tapped,
    // green on the capital they missed. Faded out whenever no result is showing. The fades and the
    // pulse run in RingAnimationSystem, registered only while this Stage is on screen.
    DisposableEffect(Unit) {
        System.register(RingAnimationSystem::class.java)
        System.register(PointsFlightSystem::class.java)
        System.register(CloudDriftSystem::class.java)
        System.register(GazeMarkerSystem::class.java)
        System.register(UiFacingSystem::class.java)
        System.register(PinDropSystem::class.java)
        System.register(HitBurstSystem::class.java)
        System.register(ConfettiSystem::class.java)
        System.register(LivesHeartSystem::class.java)
        System.register(GlobeEntranceSystem::class.java)
        System.register(AtmosphereSystem::class.java)
        onDispose {
            System.unregister(AtmosphereSystem::class.java)
            System.unregister(GlobeEntranceSystem::class.java)
            System.unregister(LivesHeartSystem::class.java)
            System.unregister(ConfettiSystem::class.java)
            System.unregister(HitBurstSystem::class.java)
            System.unregister(PinDropSystem::class.java)
            System.unregister(RingAnimationSystem::class.java)
            System.unregister(PointsFlightSystem::class.java)
            System.unregister(CloudDriftSystem::class.java)
            System.unregister(GazeMarkerSystem::class.java)
            System.unregister(UiFacingSystem::class.java)
        }
    }
    // After a miss, a dot marks the capital's exact location, with a dotted path to it out of the
    // red ring round the tap; all of it goes when the next capital is asked.
    LaunchedEffect(tapMarker, cityMarker, missArc, stage) {
        val result = stage as? Stage.Result
        val current = game
        if (result == null || current == null) {
            tapMarker?.hideMarker()
            cityMarker?.hideMarker()
            missArc?.hide()
            return@LaunchedEffect
        }
        // A hit: the green ring flashes where the player tapped and makes way for the pin (GlobePins).
        // A miss: the red ring stays round the tap, with the path out of it to the capital's dot.
        if (result.hit) {
            tapMarker?.hideMarker()
            cityMarker?.flashMarkerAt(result.guessLat, result.guessLon)
            missArc?.hide()
        } else {
            cityMarker?.hideMarker()
            tapMarker?.showMarkerAt(result.guessLat, result.guessLon)
            missArc?.show(result.guessLat, result.guessLon, current.city.lat, current.city.lon, hitRadiusKm.toFloat())
        }
    }
    // A pin, in the difficulty's colour, on every capital hit this game; a new game clears them.
    LaunchedEffect(pins, game) { pins?.sync(game) }
    DisposableEffect(pins) {
        val current = pins
        onDispose { current?.close() }
    }

    // The globe stays hidden through the intro, and its atmosphere with it.
    // It comes in growing and spinning to a stop, then the atmosphere lights up (GlobeEntrance.kt).
    LaunchedEffect(scene, atmosphere, inGame) {
        if (inGame) scene?.startGlobeEntrance(atmosphere) else scene?.hideGlobe(atmosphere)
    }
    // Confetti round the globe as the end card opens, when the game ended in triumph (as the sound
    // does): gold for a complete collection, every colour for every capital played, cyan for a new best
    // score. It goes with the card.
    val celebration =
        (stage as? Stage.Over)
            ?.takeIf { inGame && endStep != EndStep.None && (it.won || it.newBest) }
            ?.let {
                when {
                    collector -> ConfettiStyle.Gold
                    it.won -> ConfettiStyle.Win
                    else -> ConfettiStyle.Record
                }
            }
    LaunchedEffect(confetti, celebration) {
        val zoom = globeZoom
        if (celebration == null || zoom == null) confetti?.stop() else confetti?.play(celebration) { zoom.radius }
    }
    // The hearts arrive with the game, like the bar they stand on.
    // Collector has no lives: neither the bar nor its hearts.
    LaunchedEffect(heartsRow, hearts, inGame, collector) {
        heartsRow?.enabled = inGame && !collector
        hearts?.visible = inGame && !collector
    }
    // The 3D title opens the intro in front of where the globe will be; when the game starts it
    // flies up and shrinks to sit above the score and lives bars, and stays there, following the
    // globe's zoom like the bars. Back on the intro (the menu button), it flies home again.
    val titleInGame = remember { booleanArrayOf(false) }
    LaunchedEffect(title, titleShape, titleUp) {
        val entity = title?.entity ?: return@LaunchedEffect
        val shape = titleShape ?: return@LaunchedEffect
        if (!titleUp) {
            if (!titleInGame[0]) return@LaunchedEffect
            titleInGame[0] = false
            globeZoom?.unfollow(entity)
            val transform = entity.components[TransformComponent::class.java]
            val home = Vector3(0f, INTRO_TITLE_Y, INTRO_Z)
            val from = transform?.position ?: home
            val control = Vector3(0f, (from.y + home.y) / 2, maxOf(from.z, home.z) + TITLE_FLIGHT_BULGE)
            val scale = transform?.scaleVector?.x ?: INTRO_SCALE
            entity.startFlight(from, control, home, TITLE_FLIGHT_SECONDS, endScale = INTRO_SCALE, startScale = scale)
            return@LaunchedEffect
        }
        titleInGame[0] = true
        val scale = barsWidthM * TITLE_WIDTH_OVER_BARS / shape.width
        val centreY = SCORE_BAR_Y + barsHalfHeight + TITLE_ABOVE_BARS + shape.halfHeight * scale
        val spot = Vector3(0f, centreY - shape.centreY * scale, TITLE_GAME_Z)
        val from = entity.components[TransformComponent::class.java]?.position ?: spot
        val control = Vector3(0f, (from.y + spot.y) / 2, maxOf(from.z, spot.z) + TITLE_FLIGHT_BULGE)
        entity.startFlight(from, control, spot, TITLE_FLIGHT_SECONDS, endScale = scale, startScale = INTRO_SCALE)
        delay((TITLE_FLIGHT_SECONDS * 1000).toLong())
        globeZoom?.follow(entity, spot, UP)
    }
    // Its sound replays with every pass of its animation while it is up, and stops while the app
    // is in the background. Adding the observer replays ON_START at once if the app is started.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(title, intro, lifecycleOwner) {
        val shown = title?.takeIf { intro }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> shown?.startSound()
                Lifecycle.Event.ON_STOP -> shown?.stopSound()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            shown?.stopSound()
        }
    }
    // Captured, not read at dispose time: by then `title` already holds the next value, and the
    // effect keyed on the old one would release the new title's sound.
    DisposableEffect(title) {
        val shown = title
        onDispose { shown?.release() }
    }

    SpatialView(
        modifier =
            Modifier.pointerInput(globe, viewContent) {
                val target = globe ?: return@pointerInput
                val content = viewContent ?: return@pointerInput
                detectSpatialTapGesture(context, TargetEntity.hit(target)) { tap ->
                    val current = game ?: return@detectSpatialTapGesture
                    // Until the first-game tips have had the player spin the globe, a tap is no guess.
                    if (current.stage != Stage.Asking || tipsLockGuess) return@detectSpatialTapGesture
                    val (lat, lon) =
                        tapToLatLon(tap, content, target) ?: return@detectSpatialTapGesture
                    game = current.guess(lat, lon, hitRadiusKm)
                    globeGuesses++
                }
            }
                // Each spatial gesture needs its own pointerInput: detectors sharing one block
                // cancel each other out. A drag never also fires as a tap — the runtime decides.
                // Left / right are the player's: the UI rig's axes, which face them.
                .pointerInput(globe, uiRig) {
                    val target = globe ?: return@pointerInput
                    val frame = uiRig ?: return@pointerInput
                    detectSpatialDragGesture(
                        context,
                        TargetEntity.hit(target),
                        onDragStart = { _, _ -> dragging = true },
                        onDragEnd = {
                            dragging = false
                            globeSpins++
                        },
                        onDragCancel = { dragging = false },
                    ) {
                        spinGlobe(it, frame, pxToMeters, target)
                    }
                }
                // Dragging the move bar moves the whole game.
                .pointerInput(moveBar, playArea) {
                    val bar = moveBar ?: return@pointerInput
                    val area = playArea ?: return@pointerInput
                    detectSpatialDragGesture(
                        context,
                        TargetEntity.hit(bar),
                        onDragStart = { _, _ -> dragging = true },
                        onDragEnd = { dragging = false },
                        onDragCancel = { dragging = false },
                    ) {
                        val step = it.dragAmount
                        area.moveBy(pxToMeters(step.x), pxToMeters(step.y), pxToMeters(step.z))
                    }
                }
                // A two-handed pinch on the globe zooms it; the panels around it make room.
                .pointerInput(globe, viewContent, globeZoom) {
                    val target = globe ?: return@pointerInput
                    val root = playArea ?: return@pointerInput
                    val zoom = globeZoom ?: return@pointerInput
                    detectSpatialScaleGesture(
                        context,
                        TargetEntity.hit(target),
                        onScaleStart = { dragging = true },
                        onScaleEnd = {
                            dragging = false
                            globePinches++
                        },
                        onScaleCancel = { dragging = false },
                    ) {
                        zoom.scaleBy(it.scaleValue, root)
                    }
                },
        initial = { content, attachments ->
            viewContent = content
            var globeRadius: Float? = null
            // The arc's glow atlas (its spots in every shade of the arc), likewise.
            val arcGlow =
                runCatching {
                        TextureResource.create(
                            withContext(Dispatchers.Default) { arcGlowAtlas() }
                        )
                    }
                    .onFailure { Log.w(TAG, "arc glow unavailable", it) }
                    .getOrNull()
            // The light of the burst on a hit (HitBurst.kt), likewise.
            val burstAtlas =
                runCatching { TextureResource.create(withContext(Dispatchers.Default) { hitBurstAtlas() }) }
                    .onFailure { Log.w(TAG, "hit burst atlas unavailable", it) }
                    .getOrNull()
            val confettiColors =
                runCatching { TextureResource.create(withContext(Dispatchers.Default) { confettiAtlas() }) }
                    .onFailure { Log.w(TAG, "confetti colours unavailable", it) }
                    .getOrNull()
            // The rings' glow, baked once off the main thread (Glow.kt); null if the runtime refuses it.
            val ringGlow =
                runCatching {
                        TextureResource.create(
                            withContext(Dispatchers.Default) { glowTexture(RING_GLOW_TEXTURE_SIZE, ::ringGlowLight) }
                        )
                    }
                    .onFailure { Log.w(TAG, "ring glow unavailable", it) }
                    .getOrNull()
            val area =
                Entity().apply {
                    components[TransformComponent::class.java]?.setPosition(PLAY_AREA_POSITION)
                    content.addEntity(this)
                }
            playArea = area
            val ui =
                Entity().apply {
                    area.addChild(this)
                    faceThePlayer(hmd)
                }
            uiRig = ui
            confetti =
                confettiColors?.let { atlas ->
                    runCatching { Confetti.create(ui, Vector3(0f, SCENE_Y, 0f), atlas) }
                        .onFailure { Log.w(TAG, "confetti unavailable", it) }
                        .getOrNull()
                }
            loadEditorScene().apply {
                components[TransformComponent::class.java]?.apply {
                    setPosition(Vector3(0f, SCENE_Y, 0f))
                }
                // Hidden from the first frame: the game starts on the intro, without the globe.
                enabled = false
                area.addChild(this)
                scene = this
                // The tap collider's radius, which the aim ring casts against too.
                var tapRadius = 0f
                globe = findEntity(GLOBE_NODE)?.apply { tapRadius = makeTappableGlobe() }
                // The globe's radius (clouds included: they are its edge), measured now, before the
                // rings' and the arc's glows are hung from it and inflate its bounds.
                globeRadius =
                    globe?.getVisualBounds(relativeTo = area)?.takeUnless { it.isEmpty() }?.size?.x?.div(2f)
                globeZoom = globe?.let { g -> globeRadius?.let { GlobeZoom(g, it) } }
                // The see-through layers are drawn before every panel, or a floating badge in front
                // of them cuts them out in its rectangle (RenderOrder.kt).
                tapMarker =
                    findEntity(TAP_MARKER_NODE)?.apply {
                        prepareMarker()
                        paintMarker(TAP_MARKER_COLOR)
                        sortBeforePanels(MARKERS_SORT_BIAS)
                        ringGlow?.let { addRingGlow(it, TAP_MARKER_COLOR) }
                    }
                cityMarker =
                    findEntity(CITY_MARKER_NODE)?.apply {
                        prepareMarker()
                        paintMarker(CITY_MARKER_COLOR)
                        sortBeforePanels(MARKERS_SORT_BIAS)
                        ringGlow?.let { addRingGlow(it, CITY_MARKER_COLOR) }
                    }
                gazeMarker =
                    globe?.let { g ->
                        findEntity(GAZE_MARKER_NODE)?.apply {
                            prepareGazeMarker(g, controllers, eyes, tapRadius)
                            sortBeforePanels(MARKERS_SORT_BIAS)
                        }
                    }
                borders =
                    findEntity(BORDERS_NODE)?.apply {
                        enabled = showBorders
                        sortBeforePanels(BORDERS_SORT_BIAS)
                    }
                clouds =
                    findEntity(CLOUDS_NODE)?.apply {
                        setCloudOpacity(cloudsOpacity)
                        sortBeforePanels(CLOUDS_SORT_BIAS)
                        startCloudDrift()
                    }
                missArc =
                    globe?.let { g ->
                        runCatching { MissArc.create(g, arcGlow) }
                            .onFailure { Log.w(TAG, "miss arc unavailable", it) }
                            .getOrNull()
                    }
                pins =
                    globe?.let { g ->
                        val burst =
                            burstAtlas?.let { atlas ->
                                runCatching { HitBurst.create(g, atlas) }
                                    .onFailure { Log.w(TAG, "hit burst unavailable", it) }
                                    .getOrNull()
                            }
                        GlobePins(g, cities = cities, burst = burst)
                    }
            }
            // The atmosphere, sized from the globe as loaded (clouds included: they are its edge).
            atmosphere =
                globe?.let { g ->
                    globeRadius?.let { createAtmosphere(area, g, it, Vector3(0f, SCENE_Y, 0f), hmd) }
                }?.apply { setAtmosphereVisible(!intro) }

            // Visibility is set here too, not only by the effect above, so nothing that the intro
            // hides flashes on screen for the first frame.
            // `yawDegrees` turns the panel about the vertical axis (negative: to the left);
            // `pitchDegrees` tips it about the horizontal one (negative: top leans back, so a panel
            // below eye level faces up towards the player). `awayFromGlobe` is the direction the
            // panel moves in to stay clear of the globe when the player pinches it larger or smaller.
            fun place(
                id: String,
                position: Vector3,
                yawDegrees: Float = 0f,
                pitchDegrees: Float = 0f,
                scale: Float = UI_SCALE,
                awayFromGlobe: Vector3? = null,
            ) {
                attachments.entity(id = id)?.apply {
                    enabled = visible[id] == true
                    val yaw = Quat(Vector3.UP, Math.toRadians(yawDegrees.toDouble()).toFloat())
                    val pitch = Quat(Vector3(1f, 0f, 0f), Math.toRadians(pitchDegrees.toDouble()).toFloat())
                    components[TransformComponent::class.java]
                        ?.setPosition(position)
                        ?.setQuaternion(yaw * pitch)
                        ?.setScaleVector(Vector3(scale))
                    baseScale = scale
                    ui.addChild(this)
                    panels[id] = this
                    if (awayFromGlobe != null) globeZoom?.follow(this, position, awayFromGlobe)
                }
            }
            // The eye-tracking question comes first: the title (and its sound) only once it is
            // answered — or straight away if the permission was already granted.
            eyesGranted = eyeAnswer.await()
            // Intro: the 3D title in front of where the globe will be, and the Play button under it.
            title =
                runCatching { loadTitleIntro(context, audio.effects) }
                    .onFailure { Log.w(TAG, "title model unavailable", it) }
                    .getOrNull()
                    ?.also {
                        it.entity.apply {
                            components[TransformComponent::class.java]
                                ?.setPosition(Vector3(0f, INTRO_TITLE_Y, INTRO_Z))
                                ?.setScaleVector(Vector3(INTRO_SCALE))
                            enabled = true // Up from the intro on: it moves above the bars in the game.
                            ui.addChild(this)
                        }
                    }
            // The button hangs below the title's lowest point as loaded, measured rather than guessed;
            // without a title, where its lower edge would be.
            val titleBounds = title?.entity?.getVisualBounds(relativeTo = ui)?.takeUnless { it.isEmpty() }
            val titleBottom = titleBounds?.min?.y ?: (INTRO_TITLE_Y - TITLE_FALLBACK_HALF_HEIGHT)
            // The same bounds at the model's own scale, for its place in the game.
            titleShape =
                titleBounds?.takeIf { it.size.x > 0f }?.let {
                    TitleShape(
                        width = it.size.x / INTRO_SCALE,
                        halfHeight = it.size.y / 2 / INTRO_SCALE,
                        centreY = ((it.min.y + it.max.y) / 2 - INTRO_TITLE_Y) / INTRO_SCALE,
                    )
                }
            place(
                PLAY_BUTTON_ID,
                Vector3(0f, titleBottom - PLAY_BELOW_TITLE - playHalfHeight, INTRO_Z),
                scale = INTRO_SCALE, // The intro has its own size, matched to the 3D title.
            )
            titleSettled = true
            // Playing: the score and the lives above the globe, side by side under the title,
            // tipped down towards the player; the prompt below it, tipped up...
            place(
                SCORE_PANEL_ID,
                Vector3(scoreBarX, SCORE_BAR_Y, SCORE_BAR_Z),
                pitchDegrees = SCORE_BAR_PITCH_DEGREES,
                awayFromGlobe = UP,
            )
            val livesSpot = Vector3(livesBarX, SCORE_BAR_Y, SCORE_BAR_Z)
            place(LIVES_PANEL_ID, livesSpot, pitchDegrees = SCORE_BAR_PITCH_DEGREES, awayFromGlobe = UP)
            // Collector's bar instead of the two, centred where they are as a pair.
            place(
                COLLECTION_PANEL_ID,
                Vector3(0f, SCORE_BAR_Y, SCORE_BAR_Z),
                pitchDegrees = SCORE_BAR_PITCH_DEGREES,
                awayFromGlobe = UP,
            )
            // The 3D hearts on a row placed and tilted just like the lives bar, following the zoom
            // the same way, so each one stands on its slot.
            val row =
                Entity().apply {
                    components[TransformComponent::class.java]
                        ?.setPosition(livesSpot)
                        ?.setQuaternion(
                            Quat(Vector3(1f, 0f, 0f), Math.toRadians(SCORE_BAR_PITCH_DEGREES.toDouble()).toFloat())
                        )
                        ?.setScaleVector(Vector3(UI_SCALE))
                    baseScale = UI_SCALE
                    enabled = !intro && !collector
                    ui.addChild(this)
                    globeZoom?.follow(this, livesSpot, UP)
                }
            heartsRow = row
            hearts =
                runCatching {
                        val heart = loadHeart()
                        // The bar's glass as a 3D plate behind the hearts, baked from PanelStyle's
                        // glass at PLATE_PIXELS_PER_DP; without it the hearts would fringe on the 2D panel.
                        val widthDp = livesBarWidth(MAX_LIVES)
                        val glass =
                            withContext(Dispatchers.Default) {
                                glassPlateBitmap(
                                    (widthDp.value * PLATE_PIXELS_PER_DP).toInt(),
                                    (STATUS_BAR_HEIGHT.value * PLATE_PIXELS_PER_DP).toInt(),
                                    PLATE_PIXELS_PER_DP,
                                )
                            }
                        val plate =
                            createGlassPlate(
                                row,
                                converter.dpToLength(widthDp, LengthUnit.Meters),
                                converter.dpToLength(STATUS_BAR_HEIGHT, LengthUnit.Meters),
                                converter.dpToLength(PANEL_CORNER_RADIUS, LengthUnit.Meters),
                                glass,
                            )
                        LivesHearts(
                            template = heart,
                            row = row,
                            slotsX = List(MAX_LIVES) { lifeSlotLocalX(it) },
                            widthMeters = heartWidthM,
                            lives = shownLives,
                            plate = plate,
                        ).also { it.visible = !intro && !collector }
                    }
                    .onFailure { Log.w(TAG, "heart model unavailable: 2D hearts instead", it) }
                    .getOrNull()
            place(POINTS_PANEL_ID, Vector3(0f, SCENE_Y, 0f)) // Moved to the tap on each hit.
            place(LIFE_LOST_PANEL_ID, Vector3(0f, SCENE_Y, 0f)) // Moved to the tap on each miss.
            place(LIFE_GAINED_PANEL_ID, Vector3(0f, SCENE_Y, 0f)) // Moved to the tap on each streak.
            place(STREAK_PANEL_ID, Vector3(0f, SCENE_Y, 0f)) // Moved above the tap on each streak.
            place(
                FIND_CITY_PANEL_ID,
                Vector3(0f, FIND_CITY_Y, FIND_CITY_Z),
                pitchDegrees = FIND_CITY_PITCH_DEGREES,
                awayFromGlobe = DOWN,
            )
            // ...on the right, what the city is, with the hit/miss card stacked above it in the same
            // column and turned the same way; the end screen centred in front of the globe.
            // The left shift is along the panels' own horizontal axis, which the yaw turns away from
            // the room's X: rotate it the same way.
            val yaw = Math.toRadians(DESCRIPTION_YAW_DEGREES.toDouble())
            val resultSpot =
                Vector3(
                    descriptionOffsetX - resultLeftShift * cos(yaw).toFloat(),
                    SCENE_Y + resultAboveDescription,
                    SIDE_PANEL_Z + resultLeftShift * sin(yaw).toFloat(),
                )
            place(HIT_PANEL_ID, resultSpot, yawDegrees = DESCRIPTION_YAW_DEGREES, awayFromGlobe = RIGHT)
            place(MISS_PANEL_ID, resultSpot, yawDegrees = DESCRIPTION_YAW_DEGREES, awayFromGlobe = RIGHT)
            // Angled in towards the user, like the side of a book left open.
            place(
                DESCRIPTION_PANEL_ID,
                Vector3(descriptionOffsetX, SCENE_Y, SIDE_PANEL_Z),
                yawDegrees = DESCRIPTION_YAW_DEGREES,
                awayFromGlobe = RIGHT,
            )
            place(
                NEXT_BUTTON_ID,
                Vector3(descriptionOffsetX, SCENE_Y - nextBelowDescription, SIDE_PANEL_Z),
                yawDegrees = DESCRIPTION_YAW_DEGREES,
                awayFromGlobe = RIGHT,
            )
            // On the left, the description's mirror image: the clues, while a capital is asked.
            place(
                HINT_PANEL_ID,
                Vector3(-descriptionOffsetX, SCENE_Y, SIDE_PANEL_Z),
                yawDegrees = -DESCRIPTION_YAW_DEGREES,
                awayFromGlobe = LEFT,
            )
            // Collector's album in the same spot: it takes the clues' place while open.
            place(
                ALBUM_PANEL_ID,
                Vector3(-descriptionOffsetX, SCENE_Y, SIDE_PANEL_Z),
                yawDegrees = -DESCRIPTION_YAW_DEGREES,
                awayFromGlobe = LEFT,
            )
            place(GAME_OVER_PANEL_ID, Vector3(0f, SCENE_Y, FRONT_PANEL_Z), awayFromGlobe = FORWARD)
            place(
                PLAY_AGAIN_BUTTON_ID,
                Vector3(0f, SCENE_Y - playAgainBelow, FRONT_PANEL_Z + PLAY_AGAIN_IN_FRONT_OF_CARD),
                awayFromGlobe = FORWARD,
            )
            // The move bar under everything, its round buttons floating to its right; the leave
            // question and the settings where the end card shows.
            val barSpot = Vector3(0f, MOVE_BAR_Y, MOVE_BAR_Z)
            moveBar =
                createMoveBar().also { bar ->
                    bar.components[TransformComponent::class.java]?.setPosition(barSpot)?.setScaleVector(Vector3(UI_SCALE))
                    bar.enabled = !intro
                    ui.addChild(bar)
                    globeZoom?.follow(bar, barSpot, DOWN)
                }
            place(CONTROL_BUTTONS_ID, Vector3(controlButtonsX, MOVE_BAR_Y, MOVE_BAR_Z), awayFromGlobe = DOWN)
            // Collector's album button mirrors them, left of the bar.
            place(COLLECTION_BUTTON_ID, Vector3(-collectionButtonX, MOVE_BAR_Y, MOVE_BAR_Z), awayFromGlobe = DOWN)
            place(LEAVE_CONFIRM_ID, Vector3(0f, SCENE_Y, FRONT_PANEL_Z), awayFromGlobe = FORWARD)
            // On the intro, where the mode buttons were, and at their scale.
            place(
                NEW_GAME_CONFIRM_ID,
                Vector3(0f, titleBottom - PLAY_BELOW_TITLE - newGameHalfHeight, INTRO_Z),
                scale = INTRO_SCALE,
            )
            place(MENU_CONFIRM_ID, Vector3(0f, SCENE_Y, FRONT_PANEL_Z), awayFromGlobe = FORWARD)
            place(NEW_COLLECTION_CONFIRM_ID, Vector3(0f, SCENE_Y, FRONT_PANEL_Z), awayFromGlobe = FORWARD)
            place(SETTINGS_ID, Vector3(0f, SCENE_Y, FRONT_PANEL_Z), awayFromGlobe = FORWARD)
            // First-use tips: the welcome in front of the globe; the globe's ones to its right,
            // pointing left at it — where the description shows later, empty while a capital is asked.
            place(TutorialTip.Welcome.panelId, Vector3(0f, SCENE_Y, FRONT_PANEL_Z), awayFromGlobe = FORWARD)
            for (globeTip in listOf(TutorialTip.Spin, TutorialTip.Guess, TutorialTip.Pinch)) {
                place(
                    globeTip.panelId,
                    Vector3(tipOffsetX, SCENE_Y, SIDE_PANEL_Z),
                    yawDegrees = DESCRIPTION_YAW_DEGREES,
                    awayFromGlobe = RIGHT,
                )
            }
        },
        attachments = {
            // Every panel draws through its motion's layer, so pops and bounces never touch its entity's scale.
            // A hidden panel composes nothing (see composedPanels), but for ALWAYS_COMPOSED_IDS.
            fun AttachmentPanelBuilder.panel(id: String, content: @Composable () -> Unit) =
                AttachmentPanel(id = id) {
                    if (id in ALWAYS_COMPOSED_IDS || id in composedPanels) MotionLayer(motion(id), content)
                }
            // The game the panels show (see shownGame), so they leave showing what they showed.
            val current = shownGame
            val city = current?.city ?: cities.first()
            val over = current?.stage as? Stage.Over
            // Where the card's "More info" leads.
            val moreInfoUrl = moreInfoUrl(revealedCity ?: city, language, articleLinks)

            // A new game of [mode]; a saved one waiting is replaced (asked first, see newGameAsked).
            val startGame = { mode: GameMode ->
                closeDialogs()
                forgetSavedGame()
                val best = prefs.getInt(PREF_BEST_SCORE, 0)
                when (mode) {
                    GameMode.Classic -> game = newGame(cities, best)
                    GameMode.Collector -> game = newCollectorGame(cities, loadCollection(), best)
                }
            }
            val pickMode = { mode: GameMode ->
                sounds.play(QuizSound.Tap)
                if (savedGame != null) {
                    closeDialogs()
                    newGameAsked = mode
                } else startGame(mode)
            }
            panel(id = PLAY_BUTTON_ID) {
                // Continue forgets the saved game at once, while the buttons are still popping out:
                // they leave as they were, or Classic and Collector would show alone for a moment.
                var introSavedMode by remember { mutableStateOf(savedMode) }
                if (game == null) introSavedMode = savedMode
                IntroModeButtons(
                    saved = introSavedMode,
                    onContinue = {
                        sounds.play(QuizSound.Tap)
                        // Picked up, it is no longer saved: leaving again asks again.
                        val restored =
                            savedGame?.let { restoreGame(it, cities, loadCollection(), prefs.getInt(PREF_BEST_SCORE, 0)) }
                        if (restored == null) Log.w(TAG, "saved game unreadable, dropped")
                        forgetSavedGame()
                        game = restored
                    },
                    onClassic = { pickMode(GameMode.Classic) },
                    onCollector = { pickMode(GameMode.Collector) },
                )
            }
            panel(id = NEW_GAME_CONFIRM_ID) {
                NewGameConfirmPanel(
                    onKeep = {
                        sounds.play(QuizSound.Tap)
                        newGameAsked = null
                    },
                    onStartNew = {
                        sounds.play(QuizSound.Tap)
                        newGameAsked?.let(startGame)
                    },
                )
            }
            panel(id = SCORE_PANEL_ID) {
                ScorePanel(
                    score = shownScore,
                    // The record stays as it was until the game ends; then it catches up with the points.
                    bestScore =
                        if (current?.stage is Stage.Over) maxOf(current.startingBest, shownScore)
                        else current?.startingBest ?: 0,
                )
            }
            panel(id = LIVES_PANEL_ID) { LivesPanel(lives = shownLives, heartsIn3D = hearts != null) }
            panel(id = COLLECTION_PANEL_ID) {
                CollectionStatusPanel(
                    width = barsWidth,
                    found = shownCollection.size,
                    total = cities.size,
                    gold = shownCollection.gold,
                )
            }
            panel(id = COLLECTION_BUTTON_ID) {
                CollectionButtonPanel(
                    // Opens the album, or closes it if it is open.
                    onOpen = {
                        sounds.play(QuizSound.Tap)
                        val open = !albumOpen
                        closeDialogs()
                        albumOpen = open
                    }
                )
            }
            panel(id = ALBUM_PANEL_ID) {
                CollectionAlbumPanel(
                    // Live, not the bar's catching-up counts: the album is read between capitals.
                    collection = current?.collection ?: CapitalCollection(),
                    cities = cities,
                    closeLabel = strings.done,
                    onClose = {
                        sounds.play(QuizSound.Tap)
                        albumOpen = false
                    },
                )
            }
            panel(id = POINTS_PANEL_ID) { PointsPopup(pointsWon) }
            panel(id = LIFE_LOST_PANEL_ID) { LifeLostPopup() }
            panel(id = LIFE_GAINED_PANEL_ID) { LifeGainedPopup(livesGained) { heartWidth = it } }
            panel(id = STREAK_PANEL_ID) { StreakPopup(streakCallout) }
            panel(id = FIND_CITY_PANEL_ID) {
                FindCityPanel(
                    city = city,
                    points = city.difficulty.points.takeUnless { shownCollector },
                    // Clues open one at a time while a capital is asked, each lowering what it scores.
                    nextClueCost = current?.takeIf { it.stage == Stage.Asking }?.nextClueCost,
                    allCluesOpen = cluesOpened >= MAX_CLUES,
                    collector = shownCollector,
                    clueCostsGold = current?.cluesCostGold == true,
                    onShowClue = {
                        // The clues open where the album is.
                        albumOpen = false
                        val before = game
                        game = game?.openClue()
                        if (game !== before) sounds.play(QuizSound.Hint)
                    },
                )
            }
            panel(id = HIT_PANEL_ID) {
                HitPanel(distanceKm = revealedDistanceKm)
            }
            panel(id = MISS_PANEL_ID) {
                MissPanel(distanceKm = revealedDistanceKm)
            }
            panel(id = DESCRIPTION_PANEL_ID) {
                CapitalDescriptionPanel(
                    city = revealedCity ?: city,
                    onMoreInfo = {
                        sounds.play(QuizSound.Tap)
                        closeDialogs()
                        leaveReason = LeaveReason.Article
                        leaveAsked = true
                    },
                )
            }
            panel(id = NEXT_BUTTON_ID) {
                NextCapitalButton(onNext = nextCapital)
            }
            panel(id = GAME_OVER_PANEL_ID) {
                if (shownCollector) {
                    CollectionCompletePanel(total = cities.size, gold = current?.collection?.gold ?: 0)
                } else {
                    GameOverPanel(
                        won = over?.won == true,
                        score = current?.score ?: 0,
                        newBest = over?.newBest == true,
                        hits = current?.hits ?: 0,
                        misses = current?.misses ?: 0,
                        hintsUsed = current?.hintsUsed ?: 0,
                    )
                }
            }
            panel(id = PLAY_AGAIN_BUTTON_ID) {
                if (shownCollector) PlayAgainButton(onPlayAgain = playAgain, label = strings.newCollection)
                else PlayAgainButton(onPlayAgain = playAgain)
            }
            panel(id = HINT_PANEL_ID) { HintPanel(city, cluesOpened) }
            for (each in TutorialTip.entries) {
                panel(id = each.panelId) {
                    TutorialTipPanel(each) {
                        sounds.play(QuizSound.Tap)
                        welcomeConfirms++
                    }
                }
            }
            panel(id = CONTROL_BUTTONS_ID) {
                ControlButtonsPanel(
                    onMenu = askMenu,
                    onSettings = {
                        sounds.play(QuizSound.Tap)
                        closeDialogs()
                        settingsOpen = true
                    },
                    onLeave = {
                        sounds.play(QuizSound.Tap)
                        closeDialogs()
                        leaveReason = LeaveReason.Quit
                        leaveAsked = true
                    },
                )
            }
            panel(id = MENU_CONFIRM_ID) {
                MenuConfirmPanel(
                    // A game with something left to play can be kept for the intro's "Continue".
                    canSave = current?.savable() != null,
                    collector = shownCollector,
                    onStay = {
                        sounds.play(QuizSound.Tap)
                        menuAsked = false
                    },
                    onMenu = { save ->
                        sounds.play(QuizSound.Tap)
                        goToMenu(save)
                    },
                )
            }
            panel(id = NEW_COLLECTION_CONFIRM_ID) {
                NewCollectionConfirmPanel(
                    count = current?.collection?.size ?: 0,
                    onKeep = {
                        sounds.play(QuizSound.Tap)
                        newCollectionAsked = false
                    },
                    onErase = eraseCollection,
                )
            }
            panel(id = LEAVE_CONFIRM_ID) {
                LeaveConfirmPanel(
                    reason = leaveReason,
                    // A game with something left to play can be kept for next time.
                    canSave = current?.savable() != null,
                    collector = shownCollector,
                    onStay = {
                        sounds.play(QuizSound.Tap)
                        leaveAsked = false
                    },
                    onLeave = { save -> leave(save, if (leaveReason == LeaveReason.Article) moreInfoUrl else null) },
                )
            }
            panel(id = SETTINGS_ID) {
                SettingsPanel(
                    onLanguage = {
                        sounds.play(QuizSound.Tap)
                        languageSetting.choose(it)
                    },
                    showBorders = showBorders,
                    onShowBordersChange = {
                        sounds.play(QuizSound.Tap)
                        showBorders = it
                        saveGlobeSettings()
                    },
                    showContinents = showContinents,
                    onShowContinentsChange = {
                        sounds.play(QuizSound.Tap)
                        showContinents = it
                        saveGlobeSettings()
                    },
                    cloudsOpacity = cloudsOpacity,
                    onCloudsOpacityChange = { cloudsOpacity = it },
                    onCloudsOpacitySet = {
                        saveGlobeSettings()
                        sounds.play(QuizSound.Tap)
                    },
                    hitRadiusKm = hitRadiusKm,
                    onHitRadiusChange = { hitRadiusKm = it.coerceIn(MIN_HIT_RADIUS_KM, MAX_HIT_RADIUS_KM) },
                    onHitRadiusSet = {
                        saveGlobeSettings()
                        sounds.play(QuizSound.Tap)
                    },
                    musicVolume = audio.music,
                    onMusicVolume = { audio.music = it },
                    onMusicVolumeSet = audio::save,
                    effectsVolume = audio.effects,
                    onEffectsVolume = { audio.effects = it },
                    // A tap at the new level, so the player hears what they picked.
                    onEffectsVolumeSet = {
                        audio.save()
                        sounds.play(QuizSound.Tap)
                    },
                    onResetTutorial = {
                        sounds.play(QuizSound.Tap)
                        prefs.edit().remove(PREF_TIPS_STEP).remove(PREF_TIPS_SEEN_LEGACY).apply()
                        settingsOpen = false
                        tipsRun++
                    },
                    onDone = {
                        sounds.play(QuizSound.Tap)
                        audio.save()
                        settingsOpen = false
                    },
                )
            }
        },
    )
}

private const val TAG = "CapitalQuest"

/** How finely the lives bar's 3D glass plate is baked: pixels per dp of the panel it stands in for. */
private const val PLATE_PIXELS_PER_DP = 4f

/** The rings' glow texture, in pixels: small, it is a soft blur. */
private const val RING_GLOW_TEXTURE_SIZE = 128

private val POP_PANEL_IDS =
    setOf(
        PLAY_BUTTON_ID,
        FIND_CITY_PANEL_ID,
        HIT_PANEL_ID,
        MISS_PANEL_ID,
        DESCRIPTION_PANEL_ID,
        NEXT_BUTTON_ID,
        GAME_OVER_PANEL_ID,
        PLAY_AGAIN_BUTTON_ID,
        HINT_PANEL_ID,
        LEAVE_CONFIRM_ID,
        SETTINGS_ID,
        ALBUM_PANEL_ID,
        MENU_CONFIRM_ID,
        NEW_COLLECTION_CONFIRM_ID,
    ) + TutorialTip.entries.map { it.panelId }

/** The badges that pop up over the globe and fly to the bars; they come and go on their own. */
/**
 * Panels composed even while hidden: the badges, whose flight is set up before they show, and
 * Settings, whose first composition (sliders, two columns of text) is slow enough to show on opening,
 * while what it reads hardly ever changes during a game.
 */
private val ALWAYS_COMPOSED_IDS by lazy { BADGE_PANEL_IDS + SETTINGS_ID }

private val BADGE_PANEL_IDS =
    setOf(POINTS_PANEL_ID, LIFE_LOST_PANEL_ID, LIFE_GAINED_PANEL_ID, STREAK_PANEL_ID)

/** The panel showing a first-game tip. */
private val TutorialTip.panelId: String
    get() = "tutorial_tip_${name.lowercase()}"

/** How long after the second capital's prompt the pinch tip comes. */
private const val TIP_PINCH_DELAY_MS = 800L

/** How many of the first-use tips the player has been through, in the preferences. */
private const val PREF_TIPS_STEP = "tutorial_step"

/** What older installs kept instead: whether the tips had been seen. */
private const val PREF_TIPS_SEEN_LEGACY = "tutorial_tips_seen"



/** Clearance between the globe's centre line and the inner edge of the globe's tips. */
private val TIP_GAP = 510.dp

/**
 * Plays [steps] on this entity's scale, one after another from [from], with the SDK's tween
 * animations in a sequence. Scales are relative to the entity's [baseScale] (1 is its full size).
 * For 3D entities only: a panel's is never animated (see [PanelMotion]).
 * Sets [from] first, so no frame shows the old size. The entity must already be enabled — the
 * SDK will not animate a disabled one. Returns whether it is playing.
 */
private fun Entity.playScaleSteps(relativeFrom: Float, relativeSteps: List<Triple<Float, Float, EaseType>>): Boolean {
    val base = baseScale
    val from = relativeFrom * base
    val steps = relativeSteps.map { (to, seconds, ease) -> Triple(to * base, seconds, ease) }
    components[TransformComponent::class.java]?.scaleVector = Vector3(from)
    // A failed play does not always throw: it can hand back an invalid controller instead.
    return runCatching { playAnimation(AnimationResource.sequence(scaleTweens(from, steps))).valid }
        .onFailure { Log.w(TAG, "scale animation failed", it) }
        .getOrDefault(false)
}

/** [steps] as one scale tween each, chained from [from]. */
private fun scaleTweens(from: Float, steps: List<Triple<Float, Float, EaseType>>): List<AnimationResource> {
    var start = from
    return steps.map { (to, seconds, ease) ->
        val tween = tween(AnimationBindTarget.bindScale(), Vector3(start), Vector3(to), seconds, ease)
        start = to
        tween
    }
}

private fun tween(
    target: AnimationBindTarget,
    from: Vector3,
    to: Vector3,
    seconds: Float,
    ease: EaseType,
): AnimationResource =
    AnimationResource.generateWithTweenAnimation(
        TweenAnimation.createTweenAnimation(
            bindTarget = target,
            from = from,
            to = to,
            duration = seconds,
            easeType = ease,
        )
    )

/**
 * Where a "+N" / "−♥" first appears for a tap at [lat]/[lon]: on the globe's surface, then a
 * little up and towards the player — not along the surface normal, which points up on top of the
 * globe but down below it and would bury the number in the ring for low taps. Measured in the
 * play area's frame ([area], the globe's ancestor), then brought into [rig]'s, where the panels live
 * and whose +Z faces the player.
 */
private fun Entity.aboveTap(area: Entity, rig: Entity?, lat: Double, lon: Double): Vector3 {
    val inArea = positionIn(area, globeSurfacePoint(lat, lon, POINTS_RADIUS))
    val tap = rig?.fromParentFrame(inArea) ?: inArea
    return Vector3(tap.x, tap.y + POINTS_ABOVE_TAP, tap.z + POINTS_TOWARDS_PLAYER)
}

/**
 * The floating-number routine shared by points and lost lives: show it at [start], pop in like the
 * cards, hold so it can be read, then fly along an arc to [end] while shrinking, and hide it.
 * [visible] keeps the panel visibility state in step. Returns once it has landed.
 */
private suspend fun Entity.popHoldFly(start: Vector3, end: Vector3, motion: PanelMotion, visible: (Boolean) -> Unit) {
    val control = Vector3((start.x + end.x) / 2, (start.y + end.y) / 2 + POINTS_ARC_LIFT, (start.z + end.z) / 2)
    components[TransformComponent::class.java]?.apply {
        position = start
        scaleVector = Vector3(baseScale) // Its full size, for good: only its content shrinks.
    }
    motion.scale.snapTo(POP_SMALL)
    visible(true)
    enabled = true
    motion.pop()
    delay(POINTS_HOLD_MS)
    // It moves in ECS, and shrinks in its layer over the same time and curve.
    startFlight(start, control, end, POINTS_FLY_SECONDS)
    motion.scale.animateTo(POINTS_END_SCALE, tween((POINTS_FLY_SECONDS * 1000).toInt(), easing = FastOutSlowInEasing))
    visible(false)
    enabled = false
}

// Points flight. Times in seconds unless named _MS / _MILLIS; distances in meters.
private const val POINTS_DELAY_MS = 350L // After the tap: lets the ring land first.
private const val POINTS_RADIUS = 0.52f // The tap on the globe's surface, at the rings' height (globe = 0.5).
private const val POINTS_HOLD_MS = 300L
private const val POINTS_ABOVE_TAP = 0.06f // How far above the tap the number first appears.
private const val POINTS_TOWARDS_PLAYER = 0.04f // …and how far in front, so the globe never hides it.
private const val POINTS_FLY_SECONDS = 0.5f
private const val POINTS_END_SCALE = 0.5f // How small a badge ends its flight, relative to its full size.
private const val POINTS_ARC_LIFT = 0.08f // How far the flight's midpoint rises above the straight line.
/**
 * How far in front of the score bar a badge lands, in meters: well clear of it, so the badge — whose
 * see-through rectangle cuts out whatever is drawn after it behind — is sorted after the bar.
 */
private const val POINTS_IN_FRONT_OF_BAR = 0.08f

// The streak callout: how far above the points it appears, and its rise — the whole of its life —
// with the fade taking over the second half.
private const val STREAK_ABOVE_POINTS = 0.025f
private const val STREAK_RISE = 0.05f
private const val STREAK_SECONDS = 1.2f
private const val STREAK_FADE_DELAY_MS = 500L
private const val STREAK_FADE_MS = 700
private const val STREAK_END_SCALE = 1.1f

/** The 3D hearts' bounce when a life is won back: the lives bar's own ([PanelMotion.bump]). */
private val HEARTS_BUMP_STEPS =
    listOf(Triple(BUMP_LOW, 0.1f, EaseType.EASE_OUT), Triple(1f, 0.15f, EaseType.EASE_INOUT))


/**
 * After the last life is lost, how long the rings and the arc stay on their own — the "−♥" lands on
 * its heart within it — before the game-over card comes, counted from the result's reveal.
 */
private const val LAST_LIFE_TO_GAME_OVER_MS = 1400L

/** The beat between one result panel and the next, coming in and going out. */
private const val RESULT_STAGGER_MS = 200L

/** How long after a tap the hit/miss card (and the description) appears. */
private const val RESULT_REVEAL_DELAY_MS = 900L

private const val PREFS_NAME = "capital_quest"
private const val PREF_BEST_SCORE = "best_score"
// The globe's settings (see showBorders in HomeStage).
private const val PREF_SHOW_BORDERS = "show_borders"
private const val PREF_SHOW_CONTINENTS = "show_continents"
private const val PREF_CLOUDS_OPACITY = "clouds_opacity"
private const val PREF_HIT_RADIUS_KM = "hit_radius_km"
// Collector's collection: the ids of every capital collected, and of the gold ones among them.
private const val PREF_COLLECTED = "collected"
private const val PREF_SAVED_GAME = "saved_game"
private const val PREF_COLLECTED_GOLD = "collected_gold"

private const val PLAY_BUTTON_ID = "intro_play_button"
private const val SCORE_PANEL_ID = "score_panel"
private const val LIVES_PANEL_ID = "lives_panel"
private const val COLLECTION_PANEL_ID = "collection_panel"
private const val COLLECTION_BUTTON_ID = "collection_button"
private const val ALBUM_PANEL_ID = "collection_album"
private const val FIND_CITY_PANEL_ID = "find_city_panel"
private const val HIT_PANEL_ID = "hit_panel"
private const val MISS_PANEL_ID = "miss_panel"
private const val DESCRIPTION_PANEL_ID = "description_panel"
private const val NEXT_BUTTON_ID = "next_button"
private const val POINTS_PANEL_ID = "points_panel"
private const val LIFE_LOST_PANEL_ID = "life_lost_panel"
private const val LIFE_GAINED_PANEL_ID = "life_gained_panel"
private const val STREAK_PANEL_ID = "streak_panel"
private const val GAME_OVER_PANEL_ID = "game_over_panel"
private const val PLAY_AGAIN_BUTTON_ID = "play_again_button"

private const val HINT_PANEL_ID = "hint_panel"
private const val CONTROL_BUTTONS_ID = "control_buttons"

/** Space between the move bar's right end and the first round button. */
private val CONTROL_BUTTONS_GAP = 12.dp
private const val LEAVE_CONFIRM_ID = "leave_confirm"
private const val MENU_CONFIRM_ID = "menu_confirm"
private const val NEW_GAME_CONFIRM_ID = "new_game_confirm"
private const val NEW_COLLECTION_CONFIRM_ID = "new_collection_confirm"
private const val SETTINGS_ID = "settings"

/**
 * Height of the move bar's centre, in meters — under the find-city prompt, clear of it even when a
 * long capital's name takes two lines at [UI_SCALE]. It moves down with it as the globe is pinched
 * larger.
 */
private const val MOVE_BAR_Y = -0.72f

/** How far in front of the globe's centre the move bar sits, in meters: the prompt's plane. */
private const val MOVE_BAR_Z = 0.3f

/** The activity behind a Compose context, which may be wrapped (the theme, the container). */
private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

/**
 * How far the side, top and bottom panels come forward, towards the player, per meter the globe's
 * radius grows. Clearing the larger globe is mostly this — moving outwards (the vectors below) would
 * push the side panels off to the edges of the player's view — so it is the larger share.
 */
private const val PANEL_FORWARD_PER_GROWTH = 1.2f

// Which way each panel moves to keep clear of the globe as it is pinched larger (see GlobeZoom):
// mostly forward, only a little outwards.
private val UP = Vector3(0f, 0.5f, PANEL_FORWARD_PER_GROWTH)
private val DOWN = Vector3(0f, -0.3f, PANEL_FORWARD_PER_GROWTH)
private val LEFT = Vector3(-0.2f, 0f, PANEL_FORWARD_PER_GROWTH)
private val RIGHT = Vector3(0.2f, 0f, PANEL_FORWARD_PER_GROWTH)
private val FORWARD = Vector3(0f, 0f, 1.3f)

/** The scene node holding the country-border overlay — renaming it in the Editor breaks the switch. */
private const val BORDERS_NODE = "Borders"


/** Which end-of-game panels are up. */
private enum class EndStep { None, Card, CardAndButton }

/** What is on screen: the intro, the game, or the way from one to the other. */
private enum class Phase { Intro, ToGame, Game, ToIntro }

/**
 * How far below the game-over card's centre the Play Again button sits — clear of the card's
 * bottom edge even when it carries the "new best score" line, so the card's panel never covers it.
 */
private val PLAY_AGAIN_BELOW_CARD = 195.dp

/**
 * How far in front of the game-over card the Play Again button floats, in meters, so where the two
 * meet the button is the nearer one and takes the pointer — in gaze mode above all.
 */
private const val PLAY_AGAIN_IN_FRONT_OF_CARD = 0.02f

/** Height of the find-city prompt's centre, in meters — below the globe. */
private const val FIND_CITY_Y = -0.46f

/** How far in front of the globe's centre the find-city prompt sits, in meters. */
private const val FIND_CITY_Z = 0.3f

/** The find-city prompt's tilt about X; negative leans its top back to face the player above it. */
private const val FIND_CITY_PITCH_DEGREES = -15f

/**
 * How far above the description panel's centre the hit/miss card's centre sits: about half the
 * description (with its button) plus half the card plus a gap. Tune if the two touch or drift apart.
 */
private val RESULT_ABOVE_DESCRIPTION = 320.dp

/**
 * How far below the description panel's centre the Next button's centre sits: about half the
 * description plus a gap plus half the button. Tune if the two touch or drift apart.
 */
private val NEXT_BELOW_DESCRIPTION = 250.dp

/** Height of the score bar's centre, in meters — above the globe. */
private const val SCORE_BAR_Y = 0.46f

/** How far in front of the globe's centre the score bar sits, in meters. */
private const val SCORE_BAR_Z = 0.1f

/** The score bar's tilt about X; positive tips its top forward to face the player below it. */
private const val SCORE_BAR_PITCH_DEGREES = 15f

/** Space between the score bar and the lives bar beside it. */
private val BARS_GAP = 20.dp

/**
 * Half the score and lives bars' height: their padding plus a line of text. Tune if the title
 * touches them or drifts away.
 */
private val STATUS_BAR_HALF_HEIGHT = STATUS_BAR_HEIGHT / 2

/** The 3D title's size in the game: its width relative to the score and lives bars together. */
private const val TITLE_WIDTH_OVER_BARS = 1.1f

/** Gap between the bars' top edge and the title's lowest point in the game, in meters. */
private const val TITLE_ABOVE_BARS = 0.06f

/** How far in front of the globe's centre the title sits in the game, in meters: the bars' plane. */
private const val TITLE_GAME_Z = SCORE_BAR_Z

/** How long the title takes to fly from the intro up to its place above the bars. */
private const val TITLE_FLIGHT_SECONDS = 0.8f

/** How far towards the player the title's flight bows out on its way up, in meters. */
private const val TITLE_FLIGHT_BULGE = 0.05f

/**
 * The 3D title's shape at its own scale (1), measured on the intro: its width and half height, and
 * how far its visual centre sits above its origin — all in meters.
 */
private class TitleShape(val width: Float, val halfHeight: Float, val centreY: Float)

/** Clearance between the globe's centre line and the description panel's inner edge. */
private val DESCRIPTION_GAP = 550.dp

/** How far in front of the globe's centre the side panels sit, in meters. */
private const val SIDE_PANEL_Z = 0.25f

/** The description panel's turn about Y; negative faces it inwards, towards the user. */
private const val DESCRIPTION_YAW_DEGREES = -20f

/**
 * How far in front of the globe's centre the end screens float, in meters — and the leave question
 * and the settings, in the same spot.
 */
private const val FRONT_PANEL_Z = 0.4f

/**
 * Where the globe's centre sits in the Stage, in meters from the user's feet: a little below
 * standing eye height and above seated eye height, far enough ahead that the panels floating in
 * front of it (up to [FRONT_PANEL_Z] closer) stay at a comfortable reading distance. Fixed when the
 * Stage opens; the system re-anchors the Stage on every open, so it always lands in front of the user.
 */
private val PLAY_AREA_POSITION = Vector3(0f, 1.2f, -1.8f)

/**
 * Height of the scene's origin within the play area, in meters. The globe sits at that origin in
 * MyScene, so 0 puts it at the play area's centre; the side panels follow it.
 */
private const val SCENE_Y = 0f

/** Height of the 3D title's centre on the intro, in meters; the Play button hangs below it. */
private const val INTRO_TITLE_Y = 0.12f

/** Gap between the title's lowest point and the Play button's top edge, in meters. */
private const val PLAY_BELOW_TITLE = 0.05f

/** Half the Play button's height as authored (its padding plus a line of text), before [INTRO_SCALE]. */
private val PLAY_BUTTON_HALF_HEIGHT = 46.dp

/** About half the new-game question's height, so it hangs under the title like the buttons it replaces. */
private val NEW_GAME_CONFIRM_HALF_HEIGHT = 120.dp

/** Half the title's height, assumed only when its bounds cannot be measured. */
private const val TITLE_FALLBACK_HALF_HEIGHT = 0.1f

/** How far in front of the globe's centre the intro sits, in meters. */
private const val INTRO_Z = 0.15f

/**
 * How much larger than authored the game's UI is drawn: every panel, the score and lives bars (the
 * 3D hearts with them), the round buttons and the move bar. Distances derived from the panels' dp
 * sizes are scaled the same way ([HomeStage]'s `uiMeters`), so the layout grows without overlaps.
 */
private const val UI_SCALE = 1.2f

/** An entity's resting scale, which its pop and bump animations are relative to. */
private class BaseScaleComponent : Component() {
    var value = 1f
}

/** [this] entity's resting scale (1 unless set): what "full size" means for its animations. */
private var Entity.baseScale: Float
    get() = components[BaseScaleComponent::class.java]?.value ?: 1f
    set(value) {
        val c = components[BaseScaleComponent::class.java] ?: BaseScaleComponent().also { components.set(it) }
        c.value = value
    }

/** How much larger than authored the intro is drawn — the 3D title and the Play button alike. */
private const val INTRO_SCALE = 1.3f
