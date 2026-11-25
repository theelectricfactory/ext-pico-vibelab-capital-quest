package com.pico.theelectricfactory.vibelab.content

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Log
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.launch

/**
 * The background track, in `assets/audio/`: made to loop, its end leading straight back into its
 * start. FLAC so the loop is sample-exact (an MP3's encoder padding is a gap).
 */
private const val MUSIC_PATH = "audio/CapitalQuest.flac"

/**
 * Music level as mixed, 0–1: low enough that the quiz's sounds ([QuizSounds], at full volume)
 * stand out. The player's music setting scales it.
 */
private const val MUSIC_VOLUME = 0.25f

/** How long the music takes to rise from silence to its level when it first starts, on the intro. */
private const val FADE_IN_MS = 6000

/**
 * The fade-in's curve, in amplitude. Squared so it rises slowly at first: a linear ramp of the
 * amplitude sounds as if it jumps up straight away and then barely moves.
 */
private val FadeInEasing = Easing { it * it }

/**
 * Loops the background music for as long as the caller is composed. It fades in over [FADE_IN_MS]
 * when it first starts, pauses while the app is in the background (lifecycle stopped) and picks up
 * where it left off when it comes back; the players are released when the caller leaves
 * composition. If the track cannot be opened the game just plays without music. [volume] (0–1, the
 * player's setting) scales [MUSIC_VOLUME] and applies the moment it changes.
 */
@Composable
internal fun BackgroundMusic(volume: Float) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentVolume by rememberUpdatedState(volume)
    val fadeIn = remember { Animatable(0f) }
    var activeMusic by remember { mutableStateOf<GaplessLoop?>(null) }
    LaunchedEffect(activeMusic) {
        val music = activeMusic ?: return@LaunchedEffect
        fadeIn.snapTo(0f)
        launch { fadeIn.animateTo(1f, tween(FADE_IN_MS, easing = FadeInEasing)) }
        snapshotFlow { MUSIC_VOLUME * currentVolume * fadeIn.value }.collect { music.level = it }
    }
    DisposableEffect(context, lifecycleOwner) {
        val music =
            runCatching { GaplessLoop(context, MUSIC_PATH) }
                .onFailure { Log.w(TAG, "music $MUSIC_PATH unavailable", it) }
                .getOrNull()

        fun playIfStarted() {
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) music?.play()
        }
        playIfStarted()
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> playIfStarted()
                Lifecycle.Event.ON_STOP -> music?.pause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        activeMusic = music
        onDispose {
            activeMusic = null
            lifecycleOwner.lifecycle.removeObserver(observer)
            music?.release()
        }
    }
}

/**
 * Plays one asset in an endless loop with no gap at the seam. `MediaPlayer.isLooping` seeks back
 * to the start when the track ends, and the flush that seek causes leaves a short silence on every
 * lap, so instead two players take turns: the one queued with
 * [MediaPlayer.setNextMediaPlayer] starts the instant the playing one ends, and the finished one
 * is replaced by a fresh queued copy. Created, driven and called back on the main thread. Starts
 * silent; set [level] (0–1, applied to both players) before or after [play].
 */
private class GaplessLoop(private val context: Context, private val path: String) {
    var level: Float = 0f
        set(value) {
            field = value
            current?.setVolume(value, value)
            next?.setVolume(value, value)
        }

    private var wantsToPlay = false
    private var next: MediaPlayer? = null

    /** Whether [next] has finished preparing and can take over. */
    private var nextReady = false
    private var current: MediaPlayer? = newPlayer(prepared = true)

    init {
        queueNext()
    }

    fun play() {
        wantsToPlay = true
        current?.takeUnless { it.isPlaying }?.start()
    }

    fun pause() {
        wantsToPlay = false
        current?.takeIf { it.isPlaying }?.pause()
    }

    fun release() {
        wantsToPlay = false
        current?.release()
        next?.release()
        current = null
        next = null
    }

    /** A player for [path], its source set; [prepared] says whether it is ready to start yet. */
    private fun newPlayer(prepared: Boolean): MediaPlayer =
        MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            context.assets.openFd(path).use { setDataSource(it) }
            setVolume(level, level)
            if (prepared) prepare()
            setOnCompletionListener(::onLapDone)
        }

    /**
     * Prepares the player that takes over when [current] ends — asynchronously: preparing a
     * two-minute FLAC takes long enough to freeze every panel for a moment if done on the main
     * thread. Should that fail, [current] falls back to looping on its own,
     * with the seam's gap, but the music never stops.
     */
    private fun queueNext() {
        val playing = current ?: return
        val following =
            runCatching { newPlayer(prepared = false) }
                .onFailure { Log.w(TAG, "could not queue the next lap; looping with a gap", it) }
                .getOrNull()
        if (following == null) {
            playing.isLooping = true
            return
        }
        next = following
        nextReady = false
        following.setOnPreparedListener {
            nextReady = true
            // Still the one queued, and the lap it follows still playing: hand over at its end.
            if (next === following && current === playing) {
                runCatching { playing.setNextMediaPlayer(following) }
                    .onFailure { Log.w(TAG, "could not queue the next lap; looping with a gap", it) }
            }
        }
        following.setOnErrorListener { _, what, extra ->
            Log.w(TAG, "next lap failed to prepare ($what, $extra); looping with a gap")
            if (next === following) next = null
            following.release()
            if (current === playing) playing.isLooping = true
            true
        }
        following.prepareAsync()
    }

    /**
     * [finished] has ended and, normally, the queued player is already playing. Also called after
     * a playback error, when the queued one never started — hence the restart.
     */
    private fun onLapDone(finished: MediaPlayer) {
        if (finished !== current) return
        val following = next
        if (following == null || !nextReady) {
            // The next lap is not ready yet (or never will be): play this one again.
            if (wantsToPlay) finished.run { seekTo(0); start() }
            return
        }
        finished.release()
        current = following
        next = null
        nextReady = false
        queueNext()
        if (wantsToPlay && !following.isPlaying) following.start()
    }
}

private const val TAG = "BackgroundMusic"
