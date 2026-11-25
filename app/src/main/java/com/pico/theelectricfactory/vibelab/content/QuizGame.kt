package com.pico.theelectricfactory.vibelab.content

import com.pico.theelectricfactory.vibelab.i18n.AppLanguage
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * The quiz rules, free of Android and of the scene: plain data in, plain data out. HomeStage holds
 * a GameState and replaces it with the result of guess() / next(); the panels only read it.
 */

/**
 * How close a guess must land, along the Earth's surface, to count as a hit — by default. The
 * player can set it anywhere from [MIN_HIT_RADIUS_KM] to [MAX_HIT_RADIUS_KM] in the help panel,
 * in steps of [HIT_RADIUS_STEP_KM].
 */
internal const val DEFAULT_HIT_RADIUS_KM = 550
internal const val MIN_HIT_RADIUS_KM = 200
internal const val MAX_HIT_RADIUS_KM = 1000
internal const val HIT_RADIUS_STEP_KM = 10

internal const val MAX_LIVES = 5

/** Consecutive hits that earn a life back (never above [MAX_LIVES]). */
internal const val STREAK_FOR_LIFE = 5

/**
 * Hard capitals hit without a miss in between that earn a life back, on top of [STREAK_FOR_LIFE].
 * Easy and medium hits in between neither count nor break it; only a miss does.
 */
internal const val HARD_STREAK_FOR_LIFE = 3

private const val EARTH_RADIUS_KM = 6371.0

/**
 * The opening stretch of every game, a block of rounds at a time: how many medium and hard
 * capitals each block holds, picked at random within the range; easy ones fill the rest. Once the
 * blocks run out, whatever is left comes fully shuffled.
 */
private class RampBlock(val rounds: Int, val medium: IntRange, val hard: IntRange)

private val DIFFICULTY_RAMP = listOf(
    RampBlock(rounds = 10, medium = 1..2, hard = 0..0),
    RampBlock(rounds = 10, medium = 2..4, hard = 1..2),
)

/**
 * How hard a capital is, and what a hit on it scores. Every capital is worth more than all its
 * clues cost together (1 + 2 + 3 = 6 points), so a hit pays however many were bought: easy nets 2,
 * medium 6, hard 14.
 */
internal enum class Difficulty(val points: Int) {
    Easy(8),
    Medium(12),
    Hard(20);

    companion object {
        fun parse(value: String): Difficulty =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
                ?: error("Unknown city category '$value' — expected easy, medium or hard")
    }
}

/** The continents, as the clues and the globe's labels name them (codes as in cities.json). */
internal enum class Continent(val code: String) {
    Africa("africa"),
    Europe("europe"),
    Asia("asia"),
    NorthAmerica("north_america"),
    SouthAmerica("south_america"),
    Oceania("oceania");

    companion object {
        fun parse(value: String): Continent =
            entries.firstOrNull { it.code == value } ?: error("Unknown continent '$value' in cities.json")
    }
}

/** The second clue: a region within a continent (UN subregions, codes as in cities.json). */
internal enum class Region(val code: String) {
    NorthAfrica("north_africa"),
    WestAfrica("west_africa"),
    CentralAfrica("central_africa"),
    EastAfrica("east_africa"),
    SouthernAfrica("southern_africa"),
    NorthernEurope("northern_europe"),
    WesternEurope("western_europe"),
    SouthernEurope("southern_europe"),
    EasternEurope("eastern_europe"),
    WesternAsia("western_asia"),
    CentralAsia("central_asia"),
    SouthAsia("south_asia"),
    EastAsia("east_asia"),
    SoutheastAsia("southeast_asia"),
    NorthernAmerica("northern_america"),
    CentralAmerica("central_america"),
    Caribbean("caribbean"),
    SouthAmerica("south_america"),
    AustraliaNewZealand("australia_new_zealand"),
    Melanesia("melanesia"),
    Micronesia("micronesia"),
    Polynesia("polynesia");

    companion object {
        fun parse(value: String): Region =
            entries.firstOrNull { it.code == value } ?: error("Unknown region '$value' in cities.json")
    }
}

/**
 * The clues a capital can be asked for, one after another, each more telling than the last: its
 * continent; then its region and the written hint; then its country — with all three open, it is
 * found. Each one costs points off the score the moment it is opened ([clueCost]).
 */
internal const val MAX_CLUES = 3

/** What opening clue number [clue] (1-based) costs: 1 point, then 2, then 3. */
internal fun clueCost(clue: Int): Int = clue

internal data class City(
    val id: String,
    /** The city's texts in English, which every city has. */
    val en: CityText,
    /** …and in Chinese, from `cities_zh.json`; null falls back to [en]. */
    val zh: CityText?,
    val difficulty: Difficulty,
    /** Urban-area population; only ever shown rounded to a general figure. */
    val population: Int,
    val lat: Double,
    val lon: Double,
    /** The first two clues. */
    val continent: Continent,
    val region: Region,
)

/** What the player reads about a city, in one language. */
internal data class CityText(
    val name: String,
    val country: String,
    /** Replaces "Capital of …" where that reads oddly, e.g. a city-state. */
    val subtitle: String?,
    /** "Did you know?": a curious fact, or the political context where that matters more. */
    val fact: String,
    /**
     * Where to look, shown on request while the city is asked. Easy and medium hints never name the
     * country (medium ones may name its neighbours); hard ones may.
     */
    val hint: String,
)

/**
 * A population as a general figure, never an exact count — the source numbers are estimates, and
 * rough ones age better. Each language words it its own way ("About 30,000", "约3万").
 */
internal sealed interface PopulationFigure {
    data object Uninhabited : PopulationFigure

    data object UnderAThousand : PopulationFigure

    data object AFewThousand : PopulationFigure

    /** Already rounded: to 10,000s under 100,000, to 100,000s under a million, then to millions. */
    data class About(val people: Int) : PopulationFigure
}

internal fun generalPopulation(people: Int): PopulationFigure =
    when {
        people <= 0 -> PopulationFigure.Uninhabited
        people < 1_000 -> PopulationFigure.UnderAThousand
        people < 10_000 -> PopulationFigure.AFewThousand
        people < 100_000 -> PopulationFigure.About(roundTo(people, 10_000))
        people < 1_000_000 -> PopulationFigure.About(roundTo(people, 100_000))
        people < 10_000_000 -> PopulationFigure.About(roundTo(people, 1_000_000))
        else -> PopulationFigure.About(roundTo(people, 5_000_000))
    }

private fun roundTo(n: Int, step: Int) = maxOf(step, ((n + step / 2) / step) * step)

/** Where a round is: waiting for a tap, showing the outcome, or the game has ended. */
internal sealed interface Stage {
    data object Asking : Stage

    /** [guessLat]/[guessLon]: where the player tapped, so the scene can mark it. */
    data class Result(
        val hit: Boolean,
        val distanceKm: Int,
        /** Lives this hit earned back: one per streak completed, never past [MAX_LIVES]. */
        val livesGained: Int,
        val guessLat: Double,
        val guessLon: Double,
    ) : Stage

    data class Over(val won: Boolean, val newBest: Boolean) : Stage
}

internal data class GameState(
    /** This game's capitals, dealt once (see rampedDeck), so none repeats. */
    val deck: List<City>,
    val round: Int,
    val score: Int,
    val lives: Int,
    val streak: Int,
    /** Hard capitals hit since the last miss, towards [HARD_STREAK_FOR_LIFE]. */
    val hardStreak: Int = 0,
    val bestScore: Int,
    /** The best score when this game started, to tell whether it was beaten. */
    val startingBest: Int,
    val stage: Stage,
    /** Guesses inside / outside the hit radius so far this game, for the end-of-game summary. */
    val hits: Int = 0,
    val misses: Int = 0,
    /** Clues opened so far this game, for the end-of-game summary. */
    val hintsUsed: Int = 0,
    /** Clues open on the current capital, 0..[MAX_CLUES]; cleared for the next one. */
    val cluesOpened: Int = 0,
) {
    val city: City
        get() = deck[round]

    /** What opening the next clue on the current capital costs; null once all are open. */
    val nextClueCost: Int?
        get() = if (cluesOpened < MAX_CLUES) clueCost(cluesOpened + 1) else null
}

/** Every capital once: easy ones first, harder ones mixed in per [DIFFICULTY_RAMP], then the rest at random. */
private fun rampedDeck(cities: List<City>, random: Random): List<City> {
    val pools = Difficulty.entries.associateWith { d ->
        cities.filter { it.difficulty == d }.shuffled(random).toMutableList()
    }
    fun draw(d: Difficulty, n: Int): List<City> =
        pools.getValue(d).let { pool -> List(minOf(n, pool.size)) { pool.removeAt(pool.lastIndex) } }

    val deck = mutableListOf<City>()
    for (block in DIFFICULTY_RAMP) {
        val tier = mutableListOf<City>()
        tier += draw(Difficulty.Medium, block.medium.random(random))
        tier += draw(Difficulty.Hard, block.hard.random(random))
        // Easy fills the block; should easy run short, the next-easiest category tops it up.
        for (d in Difficulty.entries) tier += draw(d, block.rounds - tier.size)
        deck += tier.shuffled(random)
    }
    deck += pools.values.flatten().shuffled(random)
    return deck
}

internal fun newGame(cities: List<City>, bestScore: Int, random: Random = Random.Default): GameState {
    require(cities.isNotEmpty()) { "cities.json has no cities" }
    return GameState(
        deck = rampedDeck(cities, random),
        round = 0,
        score = 0,
        lives = MAX_LIVES,
        streak = 0,
        bestScore = bestScore,
        startingBest = bestScore,
        stage = Stage.Asking,
    )
}

/**
 * Scores a tap at [lat]/[lon] against the current city: a hit within [hitRadiusKm]. Ignored unless
 * the game is asking. A miss that takes the last life is still a result — the scene shows where the
 * capital was — but [next] then ends the game, and the scene does that on its own, without waiting
 * for "Next capital" ([isLastLifeLost]).
 */
internal fun GameState.guess(lat: Double, lon: Double, hitRadiusKm: Int = DEFAULT_HIT_RADIUS_KM): GameState {
    if (stage != Stage.Asking) return this
    val km = distanceKm(lat, lon, city.lat, city.lon)
    if (km > hitRadiusKm) {
        return copy(
            lives = lives - 1,
            streak = 0,
            hardStreak = 0,
            misses = misses + 1,
            stage = Stage.Result(false, km.roundToInt(), 0, lat, lon),
        )
    }
    val newStreak = streak + 1
    val hard = city.difficulty == Difficulty.Hard
    val newHardStreak = if (hard) hardStreak + 1 else hardStreak
    // Both streaks can complete on the same hit: two lives, as far as there is room for them.
    val earned = (if (newStreak % STREAK_FOR_LIFE == 0) 1 else 0) +
        (if (hard && newHardStreak % HARD_STREAK_FOR_LIFE == 0) 1 else 0)
    val livesGained = minOf(earned, MAX_LIVES - lives)
    val newScore = score + city.difficulty.points
    return copy(
        score = newScore,
        streak = newStreak,
        hardStreak = newHardStreak,
        lives = lives + livesGained,
        bestScore = max(bestScore, newScore),
        hits = hits + 1,
        stage = Stage.Result(true, km.roundToInt(), livesGained, lat, lon),
    )
}

/** The streak a hit is celebrated with: "5 in a row!", or "3 hard in a row!" when [hard]. */
internal data class StreakCallout(val count: Int, val hard: Boolean)

/**
 * The streak to celebrate after this hit, or null: shown only one hit before a streak earns a life
 * ("4 IN A ROW!") and on the hit that earns it ("5 IN A ROW!"), then quiet until the next one comes
 * close (9, 10, …). A hard capital shows the hard streak (2 and 3, 5 and 6, …) instead of the plain
 * one — except when the plain one is the streak that just earned a life, so the "+♥" under it
 * always matches the reason above it.
 */
internal fun GameState.streakCallout(): StreakCallout? {
    if ((stage as? Stage.Result)?.hit != true) return null
    val hard = city.difficulty == Difficulty.Hard
    val hardLife = hard && hardStreak % HARD_STREAK_FOR_LIFE == 0
    val plainLife = streak % STREAK_FOR_LIFE == 0
    val hardClose = hard && hardStreak % HARD_STREAK_FOR_LIFE == HARD_STREAK_FOR_LIFE - 1
    val plainClose = streak % STREAK_FOR_LIFE == STREAK_FOR_LIFE - 1
    return when {
        hardLife -> StreakCallout(hardStreak, hard = true)
        plainLife -> StreakCallout(streak, hard = false)
        hardClose -> StreakCallout(hardStreak, hard = true)
        plainClose -> StreakCallout(streak, hard = false)
        else -> null
    }
}

/**
 * Opens the next clue on the current capital and takes its cost off the score (never below 0).
 * Ignored unless the game is asking, or once all are open.
 */
internal fun GameState.openClue(): GameState {
    val cost = nextClueCost ?: return this
    if (stage != Stage.Asking) return this
    return copy(cluesOpened = cluesOpened + 1, hintsUsed = hintsUsed + 1, score = maxOf(0, score - cost))
}

/** Whether this result is the miss that lost the last life: the game is over, only not shown yet. */
internal val GameState.isLastLifeLost: Boolean
    get() = (stage as? Stage.Result)?.hit == false && lives <= 0

/** Leaves the result: on to the next capital, or to the end — out of lives, or out of capitals. */
internal fun GameState.next(): GameState {
    if (stage !is Stage.Result) return this
    val newBest = score > startingBest
    return when {
        lives <= 0 -> copy(stage = Stage.Over(won = false, newBest = newBest))
        round + 1 >= deck.size -> copy(stage = Stage.Over(won = true, newBest = newBest))
        else -> copy(round = round + 1, stage = Stage.Asking, cluesOpened = 0)
    }
}

/** Great-circle distance (haversine). */
internal fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a =
        sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
    return 2 * EARTH_RADIUS_KM * asin(sqrt(a).coerceAtMost(1.0))
}

/** The city's texts in [language]: Chinese where it has them, English otherwise. */
internal fun City.text(language: AppLanguage): CityText =
    if (language == AppLanguage.Chinese) zh ?: en else en
