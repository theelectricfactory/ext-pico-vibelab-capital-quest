package com.pico.theelectricfactory.vibelab.content

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.math.Color4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The 3D game title, exported from Blender with its looping `Idle` animation. */
private const val TITLE_MODEL = "asset://models/CapitalQuestTitle.glb"

/** The glTF animation that plays while the title is up. */
private const val IDLE_ANIMATION = "Idle"

/**
 * The title's sound, in `assets/audio/`: a split-flap board (the old airport departures kind)
 * clattering and settling, letter by letter, on the title (~2.6 s).
 */
private const val TITLE_SOUND = "audio/Title.wav"

/**
 * Volume of [TITLE_SOUND] as mixed, 0–1: soft, under the music rather than over it. The player's
 * sound-effects setting scales it.
 */
private const val TITLE_SOUND_VOLUME = 0.25f

/** `AnimationResource.repeat` count for "forever", as `SpatialAnimation.repeatCount` defines it. */
private const val REPEAT_FOREVER = -1

/**
 * How late [TitleIntro.startSound] may come after a pass of the animation has begun and still
 * play that pass's sound, rather than wait for the next one. Covers the frame or two between the
 * title loading and the first call.
 */
private const val LATE_START_MS = 250L

/**
 * The 3D title, its idle animation looping, and [TITLE_SOUND] replayed at the start of every pass
 * of the animation, [passMs] apart. The passes are counted from when the animation started (this
 * object's creation), not from the last replay, so the sound never drifts off the animation.
 * [startSound] begins the replays, on the current pass if it has only just begun, else on the next;
 * [stopSound] stops them and cuts the sound short. Without an animation ([passMs] null) the sound
 * plays once, only if started straight away. Call [release] when the Stage goes away. Main thread.
 */
internal class TitleIntro(val entity: Entity, private val sound: MediaPlayer?, val passMs: Long?) {
    private val startedAt = SystemClock.uptimeMillis()
    private val handler = Handler(Looper.getMainLooper())
    private var nextPass = 0L

    private val replay =
        object : Runnable {
            override fun run() {
                sound?.run {
                    seekTo(0)
                    start()
                }
                val pass = passMs ?: return
                nextPass++
                handler.postAtTime(this, startedAt + nextPass * pass)
            }
        }

    fun startSound() {
        handler.removeCallbacks(replay)
        if (sound == null) return
        val late = SystemClock.uptimeMillis() - startedAt - LATE_START_MS
        val pass = passMs
        if (pass == null) {
            if (late <= 0) replay.run()
            return
        }
        nextPass = if (late <= 0) 0 else (late + pass - 1) / pass
        handler.postAtTime(replay, startedAt + nextPass * pass)
    }

    fun stopSound() {
        handler.removeCallbacks(replay)
        if (sound?.isPlaying == true) sound.pause()
    }

    fun release() {
        handler.removeCallbacks(replay)
        sound?.release()
    }
}

/**
 * Loads the 3D title and starts its idle animation, looping. Its sound is prepared before the
 * animation starts, so [TitleIntro.startSound] can begin it together with the first pass. The title is centred on its
 * own origin, Y up and facing +Z, so it only needs placing. [effectsVolume] is the player's
 * sound-effects setting, 0–1. Must run on the main thread.
 */
internal suspend fun loadTitleIntro(context: Context, effectsVolume: Float): TitleIntro {
    val title = Entity.loadSuspend(TITLE_MODEL).apply { polishTitle() }
    val sound = withContext(Dispatchers.IO) { prepareTitleSound(context, effectsVolume) }
    val animations = title.getAnimationResources()
    val idle = animations.firstOrNull { it.getName() == IDLE_ANIMATION } ?: animations.firstOrNull()
    var passMs: Long? = null
    if (idle == null) {
        Log.w(TAG, "title model has no animations")
    } else {
        val playback = title.playAnimation(idle.repeat(REPEAT_FOREVER))
        passMs = (playback.getDuration() * 1000).toLong().takeIf { it > 0 }
    }
    return TitleIntro(title, sound, passMs)
}

/**
 * Gives the title a polished look, on its materials as loaded: the letters
 * (`CQ_Cyan`) glossier and less metallic, so they catch highlights and stay a bright cyan instead of
 * mirroring a dark room; the subtitle (`CQ_Blue`) a lighter, faintly glowing blue that reads against
 * any wall. The material names are part of the model's contract, like its node names.
 */
private fun Entity.polishTitle() {
    components[ModelComponent::class.java]?.materials?.filterIsInstance<PhysicallyBasedMaterial>()?.forEach { m ->
        val name = m.getName()
        when {
            "Cyan" in name -> {
                m.setMetallic(TITLE_LETTERS_METALLIC)
                m.setRoughness(TITLE_LETTERS_ROUGHNESS)
            }
            "Blue" in name -> {
                m.setBaseColor(SUBTITLE_COLOR)
                m.setEmissiveColor(SUBTITLE_GLOW)
                m.setMetallic(0.1f)
                m.setRoughness(0.35f)
            }
        }
    }
    getChildren().forEach { it.polishTitle() }
}

private const val TITLE_LETTERS_METALLIC = 0.45f
private const val TITLE_LETTERS_ROUGHNESS = 0.3f

// Colour4 is gamma (sRGB), like Compose: the subtitle's bright blue, and its glow.
private val SUBTITLE_COLOR = Color4(0.22f, 0.56f, 1f, 1f)
private val SUBTITLE_GLOW = Color4(0.06f, 0.24f, 0.58f, 1f)

/** A player for [TITLE_SOUND], ready to start. Null if the file cannot be opened: no sound then. */
private fun prepareTitleSound(context: Context, effectsVolume: Float): MediaPlayer? =
    runCatching {
            MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                context.assets.openFd(TITLE_SOUND).use { setDataSource(it) }
                setVolume(TITLE_SOUND_VOLUME * effectsVolume, TITLE_SOUND_VOLUME * effectsVolume)
                prepare()
            }
        }
        .onFailure { Log.w(TAG, "title sound $TITLE_SOUND unavailable", it) }
        .getOrNull()

private const val TAG = "TitleModel"
