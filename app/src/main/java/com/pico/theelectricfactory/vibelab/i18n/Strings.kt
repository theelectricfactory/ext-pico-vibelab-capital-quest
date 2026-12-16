package com.pico.theelectricfactory.vibelab.i18n

import com.pico.theelectricfactory.vibelab.content.Continent
import com.pico.theelectricfactory.vibelab.content.Difficulty
import com.pico.theelectricfactory.vibelab.content.Region
import com.pico.theelectricfactory.vibelab.content.PopulationFigure
import java.util.Locale

/*
 * Every text the interface shows, once per language. Panels read them through `LocalStrings` and
 * never hold a literal of their own. The capitals' own texts (name, country, fact, hint) are data,
 * not here: `cities.json` and `cities_zh.json`.
 *
 * The Chinese font (res/font/noto_sans_sc.ttf) is Noto Sans SC subset to the characters the app
 * uses: a Chinese text with new characters needs the font subset again from the full Noto Sans SC,
 * or those characters fall back to the system font.
 */

internal interface Strings {
    // The game's name is a brand, written as the 3D title shows it, in every language.
    val gameName: String get() = "Capital Quest"

    // Intro
    val play: String
    val classicMode: String
    val collectorMode: String

    // The tips of the app's first use, one at a time over the first two capitals
    val tipWelcome: String get() = "Welcome to $gameName!"
    val tipConfirm: String
    val tipSpin: String
    val tipGuess: String
    val tipPinch: String

    // Prompt
    val findTheCapital: String
    /** "Easy": a difficulty's name, as the Collector's prompt shows it. */
    fun difficultyName(difficulty: Difficulty): String
    /** "Easy · 8 pts": the capital's difficulty and what a hit on it scores. */
    fun difficulty(difficulty: Difficulty, points: Int): String = "${difficultyName(difficulty)} · ${points(points)}"

    // Score bar
    val scoreLabel: String
    val bestScoreLabel: String
    val livesLabel: String

    // Collection (Collector mode)
    val collectedLabel: String
    val goldLabel: String
    val collection: String
    val collectionHowTo: String
    /** "12 / 52": capitals collected out of all there are. */
    fun collectedOf(found: Int, total: Int): String = "$found / $total"
    fun goldCount(count: Int): String
    val collectionComplete: String
    val newCollection: String
    val newCollectionTitle: String
    /** Asked before a new collection: what it erases. */
    fun newCollectionWarning(count: Int): String
    val keepCollection: String
    val eraseCollection: String

    // Result
    val hit: String
    val miss: String
    fun distanceAway(km: Int): String
    fun capitalOf(country: String): String
    val population: String
    fun population(figure: PopulationFigure): String
    val didYouKnow: String
    val nextCapital: String

    // Floating badges
    fun streak(count: Int, hard: Boolean): String

    // Settings: the globe
    val countryBorders: String
    val clouds: String
    val detectionArea: String
    fun kilometres(km: Int): String
    val hint: String
    val continentNames: String

    // Clues
    /** The button that opens the next clue, and what it costs: [cost] points off the score. */
    fun showClue(cost: Int): String
    /** The Collector's clue button: the first clue costs the capital its gold, the rest nothing. */
    fun showClueInCollector(costsGold: Boolean): String
    val noMoreClues: String
    val regionClue: String
    val countryClue: String
    /** A clue not opened yet. */
    val clueHidden: String
    fun continentName(continent: Continent): String
    fun regionName(region: Region): String

    // End of game
    val allCapitalsFound: String
    val gameOver: String
    fun points(points: Int): String
    val newBestScore: String
    fun hits(count: Int): String
    fun misses(count: Int): String
    fun hintsUsed(count: Int): String
    val playAgain: String

    // Controls and dialogs
    val settings: String
    val language: String
    val musicVolume: String
    val on: String
    val off: String
    val soundEffectsVolume: String
    val resetTutorial: String
    val done: String
    val leaveExperience: String
    val leaveTitle: String
    val menu: String
    val menuTitle: String
    /** "Save & go to menu": going back to the menu, keeping the game for "Continue". */
    val saveAndMenu: String
    val stay: String
    val leave: String

    // Saving a game on the way out, and picking it up on the intro
    /** Under [leaveTitle] while a game is in progress: the choice to keep it. */
    val leaveSaveQuestion: String
    /** …in Collector, where the collection is kept whatever the answer. */
    val leaveSaveQuestionCollector: String
    val dontSave: String
    val saveAndLeave: String
    /** The intro's first button while a saved game waits: "Continue". */
    val continueGame: String
    val newGameTitle: String
    val newGameWarning: String
    val keepSavedGame: String
    val startNewGame: String

    // The capital's article, in the browser: Wikipedia (Baidu Baike in Chinese)
    /** The card's button that opens it. */
    val moreInfo: String
    val openArticleTitle: String
    /** Under [openArticleTitle]: why it is a question at all. */
    val openArticleWarning: String
    val saveAndOpen: String
    val openWithoutSaving: String
}

/** The name each language goes by, in itself — the same whatever the interface is in. */
internal val AppLanguage.nativeName: String
    get() =
        when (this) {
            AppLanguage.English -> "English"
            AppLanguage.Chinese -> "中文"
        }

private fun Int.withThousands() = "%,d".format(Locale.US, this)

internal object EnglishStrings : Strings {
    override val play = "Play"
    override val classicMode = "Classic"
    override val collectorMode = "Collector"

    override val tipConfirm = "Got it"
    override val tipSpin = "Drag the globe to spin it"
    override val tipGuess = "Find the capital below: click on the globe where you think it is"
    override val tipPinch = "Pinch with both hands to zoom the globe in or out"

    override val findTheCapital = "Find the capital"

    override fun difficultyName(difficulty: Difficulty) = difficulty.name

    override val scoreLabel = "Score:"
    override val bestScoreLabel = "Best score:"
    override val livesLabel = "Lives:"

    override val collectedLabel = "Collected:"
    override val goldLabel = "Gold:"
    override val collection = "Your collection"
    override val collectionHowTo = "Hit a capital to collect it. Hit it without a clue and it's gold."

    override fun goldCount(count: Int) = "$count gold"

    override val collectionComplete = "Collection complete!"
    override val newCollection = "New collection"
    override val newCollectionTitle = "Start a new collection?"

    override fun newCollectionWarning(count: Int) =
        "This erases all $count capitals you collected, gold ones included."

    override val keepCollection = "Keep"
    override val eraseCollection = "Erase"

    override val hit = "HIT!"
    override val miss = "MISS"

    override fun distanceAway(km: Int) = "${km.withThousands()} km away"

    override fun capitalOf(country: String) = "Capital of $country"

    override val population = "Population"

    override fun population(figure: PopulationFigure) =
        when (figure) {
            PopulationFigure.Uninhabited -> "Uninhabited"
            PopulationFigure.UnderAThousand -> "Under 1,000"
            PopulationFigure.AFewThousand -> "A few thousand"
            is PopulationFigure.About ->
                if (figure.people < 1_000_000) "About ${figure.people.withThousands()}"
                else "About ${figure.people / 1_000_000} million"
        }

    override val didYouKnow = "Did you know?"
    override val nextCapital = "Next Capital"

    override fun streak(count: Int, hard: Boolean) =
        if (hard) "$count HARD IN A ROW!" else "$count IN A ROW!"

    override val countryBorders = "Country borders"
    override val clouds = "Clouds"
    override val detectionArea = "Hit radius"

    override fun kilometres(km: Int) = "${km.withThousands()} km"

    override val hint = "Hint"
    override val continentNames = "Continent names"

    override fun showClue(cost: Int) = "💡 Show clue · −${points(cost)}"

    override fun showClueInCollector(costsGold: Boolean) = if (costsGold) "💡 Show clue · no gold" else "💡 Show clue"
    override val noMoreClues = "No more clues"
    override val regionClue = "Region"
    override val countryClue = "Country"
    override val clueHidden = "?"

    override fun continentName(continent: Continent) =
        when (continent) {
            Continent.Africa -> "Africa"
            Continent.Europe -> "Europe"
            Continent.Asia -> "Asia"
            Continent.NorthAmerica -> "North America"
            Continent.SouthAmerica -> "South America"
            Continent.Oceania -> "Oceania"
        }

    override fun regionName(region: Region) =
        when (region) {
            Region.NorthAfrica -> "North Africa"
            Region.WestAfrica -> "West Africa"
            Region.CentralAfrica -> "Central Africa"
            Region.EastAfrica -> "East Africa"
            Region.SouthernAfrica -> "Southern Africa"
            Region.NorthernEurope -> "Northern Europe"
            Region.WesternEurope -> "Western Europe"
            Region.SouthernEurope -> "Southern Europe"
            Region.EasternEurope -> "Eastern Europe"
            Region.WesternAsia -> "Western Asia (Middle East)"
            Region.CentralAsia -> "Central Asia"
            Region.SouthAsia -> "South Asia"
            Region.EastAsia -> "East Asia"
            Region.SoutheastAsia -> "Southeast Asia"
            Region.NorthernAmerica -> "Northern America"
            Region.CentralAmerica -> "Central America"
            Region.Caribbean -> "The Caribbean"
            Region.SouthAmerica -> "South America"
            Region.AustraliaNewZealand -> "Australia and New Zealand"
            Region.Melanesia -> "Melanesia"
            Region.Micronesia -> "Micronesia"
            Region.Polynesia -> "Polynesia"
        }

    override val allCapitalsFound = "All capitals found!"
    override val gameOver = "Game over"

    override fun points(points: Int) = if (points == 1) "1 pt" else "$points pts"

    override val newBestScore = "New best score!"

    override fun hits(count: Int) = "$count ${if (count == 1) "hit" else "hits"}"

    override fun misses(count: Int) = "$count ${if (count == 1) "miss" else "misses"}"

    override fun hintsUsed(count: Int) = "$count ${if (count == 1) "clue" else "clues"} used"

    override val playAgain = "Play Again"

    override val settings = "Settings"
    override val language = "Language"
    override val musicVolume = "Music volume"
    override val on = "ON"
    override val off = "OFF"
    override val soundEffectsVolume = "Sound effects volume"
    override val resetTutorial = "Reset tutorial"
    override val done = "Done"
    override val leaveExperience = "Leave experience"
    override val leaveTitle = "Leave $gameName?"
    override val menu = "Menu"
    override val menuTitle = "Back to the menu?"
    override val saveAndMenu = "Save & go to menu"
    override val stay = "Stay"
    override val leave = "Leave"

    override val leaveSaveQuestion = "Save this game to pick it up next time?"
    override val leaveSaveQuestionCollector =
        "Your collection is always kept. Save this round too, to pick it up next time?"
    override val dontSave = "Don't save"
    override val saveAndLeave = "Save & leave"
    override val continueGame = "Continue"
    override val newGameTitle = "Start a new game?"
    override val newGameWarning = "Your saved game will be lost."
    override val keepSavedGame = "Keep it"
    override val startNewGame = "Start new"

    override val moreInfo = "More info"
    override val openArticleTitle = "Open Wikipedia?"
    override val openArticleWarning = "It opens in the browser, outside the game, so $gameName will close."
    override val saveAndOpen = "Save & open"
    override val openWithoutSaving = "Open"
}

internal object ChineseStrings : Strings {
    override val play = "开始游戏"
    override val classicMode = "经典模式"
    override val collectorMode = "收藏模式"

    override val tipWelcome = "欢迎来到 $gameName！"
    override val tipConfirm = "知道了"
    override val tipSpin = "拖动地球，让它转起来"
    override val tipGuess = "找出下方的首都：点击地球上你认为它所在的位置"
    override val tipPinch = "用双手捏合，放大或缩小地球"

    override val findTheCapital = "寻找首都"

    override fun difficultyName(difficulty: Difficulty) =
        when (difficulty) {
            Difficulty.Easy -> "简单"
            Difficulty.Medium -> "中等"
            Difficulty.Hard -> "困难"
        }

    override val scoreLabel = "得分："
    override val bestScoreLabel = "最高分："
    override val livesLabel = "生命："

    override val collectedLabel = "已收集："
    override val goldLabel = "金色："
    override val collection = "你的收藏"
    override val collectionHowTo = "命中首都即可收入收藏。不用线索命中，就是金色。"

    override fun goldCount(count: Int) = "金色 $count 个"

    override val collectionComplete = "收藏全部完成！"
    override val newCollection = "重新收藏"
    override val newCollectionTitle = "重新开始收藏？"

    override fun newCollectionWarning(count: Int) = "这会清除你收藏的全部 $count 个首都，包括金色的。"

    override val keepCollection = "保留"
    override val eraseCollection = "清除"

    override val hit = "命中！"
    override val miss = "未命中"

    override fun distanceAway(km: Int) = "相距 ${km.withThousands()} 公里"

    override fun capitalOf(country: String) = "${country}的首都"

    override val population = "人口"

    // Chinese counts large numbers in 万 (ten thousand): 3万, 30万, 800万.
    override fun population(figure: PopulationFigure) =
        when (figure) {
            PopulationFigure.Uninhabited -> "无常住人口"
            PopulationFigure.UnderAThousand -> "不足1000人"
            PopulationFigure.AFewThousand -> "数千人"
            is PopulationFigure.About -> "约${figure.people / 10_000}万"
        }

    override val didYouKnow = "你知道吗？"
    override val nextCapital = "下一个首都"

    override fun streak(count: Int, hard: Boolean) = if (hard) "困难题${count}连中！" else "${count}连中！"

    override val countryBorders = "国界线"
    override val clouds = "云层"
    override val detectionArea = "命中范围"

    override fun kilometres(km: Int) = "${km.withThousands()} 公里"

    override val hint = "提示"
    override val continentNames = "大洲名称"

    override fun showClue(cost: Int) = "💡 显示线索 · −${points(cost)}"

    override fun showClueInCollector(costsGold: Boolean) = if (costsGold) "💡 显示线索 · 失去金色" else "💡 显示线索"
    override val noMoreClues = "没有更多线索"
    override val regionClue = "地区"
    override val countryClue = "国家"
    override val clueHidden = "？"

    override fun continentName(continent: Continent) =
        when (continent) {
            Continent.Africa -> "非洲"
            Continent.Europe -> "欧洲"
            Continent.Asia -> "亚洲"
            Continent.NorthAmerica -> "北美洲"
            Continent.SouthAmerica -> "南美洲"
            Continent.Oceania -> "大洋洲"
        }

    override fun regionName(region: Region) =
        when (region) {
            Region.NorthAfrica -> "北非"
            Region.WestAfrica -> "西非"
            Region.CentralAfrica -> "中非"
            Region.EastAfrica -> "东非"
            Region.SouthernAfrica -> "南部非洲"
            Region.NorthernEurope -> "北欧"
            Region.WesternEurope -> "西欧"
            Region.SouthernEurope -> "南欧"
            Region.EasternEurope -> "东欧"
            Region.WesternAsia -> "西亚"
            Region.CentralAsia -> "中亚"
            Region.SouthAsia -> "南亚"
            Region.EastAsia -> "东亚"
            Region.SoutheastAsia -> "东南亚"
            Region.NorthernAmerica -> "北美"
            Region.CentralAmerica -> "中美洲"
            Region.Caribbean -> "加勒比地区"
            Region.SouthAmerica -> "南美洲"
            Region.AustraliaNewZealand -> "澳大利亚和新西兰"
            Region.Melanesia -> "美拉尼西亚"
            Region.Micronesia -> "密克罗尼西亚"
            Region.Polynesia -> "波利尼西亚"
        }

    override val allCapitalsFound = "所有首都都找到了！"
    override val gameOver = "游戏结束"

    override fun points(points: Int) = "$points 分"

    override val newBestScore = "新的最高分！"

    override fun hits(count: Int) = "命中 $count 次"

    override fun misses(count: Int) = "未中 $count 次"

    override fun hintsUsed(count: Int) = "使用线索 $count 次"

    override val playAgain = "再玩一次"

    override val settings = "设置"
    override val language = "语言"
    override val musicVolume = "音乐音量"
    override val on = "开"
    override val off = "关"
    override val soundEffectsVolume = "音效音量"
    override val resetTutorial = "重新显示教程"
    override val done = "完成"
    override val leaveExperience = "离开体验"
    override val leaveTitle = "要离开 $gameName 吗？"
    override val menu = "菜单"
    override val menuTitle = "返回菜单？"
    override val saveAndMenu = "保存并返回菜单"
    override val stay = "留下"
    override val leave = "离开"

    override val leaveSaveQuestion = "要保存本局游戏，下次继续吗？"
    override val leaveSaveQuestionCollector = "你的收藏会一直保留。要保存这一轮，下次继续吗？"
    override val dontSave = "不保存"
    override val saveAndLeave = "保存并离开"
    override val continueGame = "继续"
    override val newGameTitle = "开始新游戏？"
    override val newGameWarning = "已保存的游戏将会丢失。"
    override val keepSavedGame = "保留"
    override val startNewGame = "开始新游戏"

    override val moreInfo = "更多信息"
    override val openArticleTitle = "打开百度百科？"
    override val openArticleWarning = "它会在游戏外的浏览器中打开，$gameName 将会关闭。"
    override val saveAndOpen = "保存并打开"
    override val openWithoutSaving = "打开"
}
