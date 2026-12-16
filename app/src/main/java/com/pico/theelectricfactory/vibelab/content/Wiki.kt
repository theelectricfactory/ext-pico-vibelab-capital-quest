package com.pico.theelectricfactory.vibelab.content

import android.content.Context
import android.util.Log
import com.pico.theelectricfactory.vibelab.i18n.AppLanguage
import java.net.URLEncoder
import org.json.JSONObject

/*
 * Where the capital card's "More info" leads: its English Wikipedia article, or in Chinese its
 * Baidu Baike entry (Baidu Baike has no English edition). A bare name lands on a disambiguation
 * page on both ("Victoria", "布鲁塞尔"), so the exact article of each ships in
 * assets/cities_wiki.json: Wikipedia's title, Baidu Baike's lemma id. A capital with no Baidu id
 * opens Baidu Baike's search for its name and country instead, whose first result is the capital.
 */

/** Which article "More info" opens for one capital; null where the lookup found none. */
internal class ArticleLinks(val wikipediaTitle: String?, val baiduId: Long?)

/** Every capital's links, by city id; empty (and logged) if the file is missing or broken. */
internal fun loadArticleLinks(context: Context): Map<String, ArticleLinks> =
    runCatching {
        val root = JSONObject(context.assets.open(LINKS_ASSET).bufferedReader().use { it.readText() })
        buildMap {
            for (id in root.keys()) {
                val o = root.getJSONObject(id)
                put(
                    id,
                    ArticleLinks(
                        wikipediaTitle = o.optString("wikipedia").takeIf { it.isNotEmpty() },
                        baiduId = o.optLong("baidu").takeIf { it > 0 },
                    ),
                )
            }
        }
    }
        .onFailure { Log.w(TAG, "$LINKS_ASSET unavailable: links fall back to names", it) }
        .getOrDefault(emptyMap())

/**
 * The page "More info" opens for [city] in [language]. Where no article is known: Wikipedia's bare
 * name, or Baidu Baike's search for the name and country.
 */
internal fun moreInfoUrl(city: City, language: AppLanguage, links: Map<String, ArticleLinks>): String {
    val known = links[city.id]
    return if (language == AppLanguage.Chinese) {
        val zh = city.text(AppLanguage.Chinese)
        known?.baiduId?.let { BAIDU_BAIKE_URL + encode(zh.name) + "/$it" }
            ?: (BAIDU_SEARCH_URL + encode("${zh.name} ${zh.country}"))
    } else {
        WIKIPEDIA_URL + encode((known?.wikipediaTitle ?: city.en.name).replace(' ', '_'))
    }
}

private fun encode(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

private const val TAG = "Wiki"
private const val LINKS_ASSET = "cities_wiki.json"
private const val WIKIPEDIA_URL = "https://en.wikipedia.org/wiki/"
private const val BAIDU_BAIKE_URL = "https://baike.baidu.com/item/"
private const val BAIDU_SEARCH_URL = "https://baike.baidu.com/search?word="
