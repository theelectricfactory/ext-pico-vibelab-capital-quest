package com.pico.theelectricfactory.vibelab.content

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.util.Log

/** Every sound the quiz plays, by its file in `assets/audio/`. */
internal enum class QuizSound(val path: String) {
    /**
     * A UI click: Play, Next Capital (button or hit/miss card), Play Again, the borders
     * switch. Show hint plays [Hint] instead.
     */
    Tap("audio/Tap.wav"),
    Hit("audio/Hit.wav"),
    Miss("audio/Miss.mp3"),
    /** The "+♥" lands on the score bar, as it bounces. */
    EarnLives("audio/EarnLives.mp3"),
    /** The "−♥" lands on the score bar, as it shakes. */
    LooseLive("audio/LooseLive.wav"),
    /** A hint opened, and the points landing on the score bar as it bounces. */
    Hint("audio/Hint.wav"),
    /** A first-game tip appearing: two soft marimba notes. */
    Tip("audio/Tip.wav"),
    /** A streak earned a life back, as the "+♥" pops up. */
    PowerUp("audio/PowerUp.wav"),
    /** The game ended in triumph: every capital played, or a new best score. */
    Win("audio/Win.wav"),
    /** The game ended out of lives, without a new best. */
    GameOver("audio/GameOver.wav"),
}

/**
 * The quiz's short feedback sounds. SoundPool decodes them all up front, so each plays the moment
 * it is asked for. Loading is asynchronous: a play before it finishes is silently skipped. Call
 * [release] when the Stage goes away.
 */
internal class QuizSounds(context: Context) {
    private val pool =
        SoundPool.Builder()
            .setMaxStreams(MAX_STREAMS)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .build()

    private val ids: Map<QuizSound, Int> = QuizSound.entries.associateWith { load(context, it.path) }

    /** The player's sound-effects setting, 0–1; applies from the next sound played. */
    var volume = 1f

    fun play(sound: QuizSound) {
        val id = ids[sound] ?: 0
        if (id != 0) pool.play(id, volume, volume, 1, 0, 1f)
    }

    fun release() = pool.release()

    private fun load(context: Context, path: String): Int =
        runCatching { context.assets.openFd(path).use { pool.load(it, 1) } }
            .onFailure { Log.w(TAG, "sound $path unavailable", it) }
            .getOrDefault(0)

    private companion object {
        const val TAG = "QuizSounds"

        /** A hit, its "+♥" and a click can overlap. */
        const val MAX_STREAMS = 4
    }
}
