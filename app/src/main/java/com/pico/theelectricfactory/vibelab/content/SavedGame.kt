package com.pico.theelectricfactory.vibelab.content

import org.json.JSONArray
import org.json.JSONObject

/*
 * A game kept on the way out ("Save & leave"), to be picked up from the intro next time. One slot,
 * in the preferences as JSON: the deck by city id and the counters — everything [GameState] needs
 * that is not read afresh (the best score, the collection). A game is always saved at a question:
 * saved during a result, it picks up at the next capital.
 */

/** What would be saved now: the game at its next question, or null if there is nothing left to play. */
internal fun GameState.savable(): GameState? =
    when (stage) {
        Stage.Asking -> this
        is Stage.Result -> next().takeIf { it.stage == Stage.Asking }
        is Stage.Over -> null
    }

internal fun GameState.toSaveJson(): String =
    JSONObject()
        .put(KEY_VERSION, SAVE_VERSION)
        .put(KEY_MODE, mode.name)
        .put(KEY_DECK, JSONArray(deck.map { it.id }))
        .put(KEY_ROUND, round)
        .put(KEY_SCORE, score)
        .put(KEY_LIVES, lives)
        .put(KEY_STREAK, streak)
        .put(KEY_HARD_STREAK, hardStreak)
        .put(KEY_HITS, hits)
        .put(KEY_MISSES, misses)
        .put(KEY_HINTS_USED, hintsUsed)
        .put(KEY_CLUES_OPENED, cluesOpened)
        .put(KEY_HIT_IDS, JSONArray(hitIds))
        .toString()

/** Which mode a saved game is in, for the intro's "Continue" button; null if it cannot be read. */
internal fun savedGameMode(json: String): GameMode? =
    runCatching { GameMode.valueOf(JSONObject(json).getString(KEY_MODE)) }.getOrNull()

/**
 * The saved game in [json], ready to play: null if it cannot be read, was saved by another version
 * of the format, or names a capital no longer in [cities] (its deck could not be dealt the same).
 * A Collector game gets [collection], the one in the preferences, which may have grown since.
 */
internal fun restoreGame(json: String, cities: List<City>, collection: CapitalCollection, bestScore: Int): GameState? =
    runCatching {
        val o = JSONObject(json)
        if (o.getInt(KEY_VERSION) != SAVE_VERSION) return null
        val byId = cities.associateBy { it.id }
        val mode = GameMode.valueOf(o.getString(KEY_MODE))
        val ids = o.getJSONArray(KEY_DECK)
        val deck = List(ids.length()) { byId[ids.getString(it)] ?: return null }
        val round = o.getInt(KEY_ROUND)
        if (round !in deck.indices) return null
        val hitIds = o.getJSONArray(KEY_HIT_IDS).let { a -> List(a.length()) { a.getString(it) } }
        GameState(
            deck = deck,
            round = round,
            score = o.getInt(KEY_SCORE),
            lives = o.getInt(KEY_LIVES),
            streak = o.getInt(KEY_STREAK),
            hardStreak = o.getInt(KEY_HARD_STREAK),
            // The record as it stands now: another game may have raised it since this one was saved.
            bestScore = bestScore,
            startingBest = bestScore,
            stage = Stage.Asking,
            hits = o.getInt(KEY_HITS),
            misses = o.getInt(KEY_MISSES),
            hintsUsed = o.getInt(KEY_HINTS_USED),
            cluesOpened = o.getInt(KEY_CLUES_OPENED).coerceIn(0, MAX_CLUES),
            mode = mode,
            collection = if (mode == GameMode.Collector) collection else null,
            hitIds = hitIds.filter { it in byId },
        )
    }.getOrNull()

private const val SAVE_VERSION = 1
private const val KEY_VERSION = "version"
private const val KEY_MODE = "mode"
private const val KEY_DECK = "deck"
private const val KEY_ROUND = "round"
private const val KEY_SCORE = "score"
private const val KEY_LIVES = "lives"
private const val KEY_STREAK = "streak"
private const val KEY_HARD_STREAK = "hard_streak"
private const val KEY_HITS = "hits"
private const val KEY_MISSES = "misses"
private const val KEY_HINTS_USED = "hints_used"
private const val KEY_CLUES_OPENED = "clues_opened"
private const val KEY_HIT_IDS = "hit_ids"
