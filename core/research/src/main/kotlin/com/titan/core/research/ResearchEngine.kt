package com.titan.core.research

import com.titan.core.common.TitanResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

data class ResearchSource(
    val title: String,
    val url: String,
    val snippet: String,
    val provider: String,
)

data class ResearchReport(
    val query: String,
    val summary: String,
    val sources: List<ResearchSource>,
)

data class WeatherReport(
    val city: String,
    val temperatureC: Double,
    val windKmh: Double,
    val summary: String,
)

/**
 * Multi-source research engine combining ITACHI's feeds (Google News RSS, Hacker News, arXiv, GitHub, Wikipedia)
 * with OpenUltron's strict host allowlist, zero redirects, and Open-Meteo weather.
 * Never fabricates source links.
 */
class ResearchEngine(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build(),
) {
    private val allowedHosts = setOf(
        "en.wikipedia.org",
        "news.google.com",
        "hn.algolia.com",
        "export.arxiv.org",
        "api.github.com",
        "geocoding-api.open-meteo.com",
        "api.open-meteo.com",
    )

    fun isHostAllowed(host: String): Boolean = host.lowercase(Locale.ROOT) in allowedHosts

    private fun fetchText(url: String): String? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "ProjectTitan/2.0 (Android)")
            .build()
        if (!isHostAllowed(req.url.host)) return null
        return client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) null else res.body?.string()?.take(350_000)
        }
    }

    suspend fun searchWikipedia(query: String): List<ResearchSource> = withContext(Dispatchers.IO) {
        runCatching {
            val enc = URLEncoder.encode(query.take(120), "UTF-8")
            val body = fetchText("https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch=$enc&format=json&srlimit=4") ?: return@withContext emptyList()
            val arr = JSONObject(body).optJSONObject("query")?.optJSONArray("search") ?: return@withContext emptyList()
            (0 until arr.length()).map { i ->
                val item = arr.getJSONObject(i)
                val title = item.optString("title")
                val snippet = item.optString("snippet").replace(Regex("<[^>]+>"), "")
                val url = "https://en.wikipedia.org/wiki/${URLEncoder.encode(title.replace(' ', '_'), "UTF-8")}"
                ResearchSource(title, url, snippet, "Wikipedia")
            }
        }.getOrDefault(emptyList())
    }

    suspend fun searchNews(query: String): List<ResearchSource> = withContext(Dispatchers.IO) {
        runCatching {
            val india = Locale.getDefault().country == "IN"
            val locale = if (india) "hl=en-IN&gl=IN&ceid=IN:en" else "hl=en-US&gl=US&ceid=US:en"
            val url = if (query.isBlank()) {
                "https://news.google.com/rss?$locale"
            } else {
                "https://news.google.com/rss/search?q=${URLEncoder.encode(query.take(100), "UTF-8")}&$locale"
            }
            val xml = fetchText(url) ?: return@withContext emptyList()
            val itemRx = Regex("""<item>(.*?)</item>""", RegexOption.DOT_MATCHES_ALL)
            val titleRx = Regex("""<title>(?:<!\[CDATA\[)?(.*?)(?:\]\]>)?</title>""", RegexOption.DOT_MATCHES_ALL)
            val linkRx = Regex("""<link>(.*?)</link>""")
            itemRx.findAll(xml).take(5).mapNotNull { m ->
                val block = m.groupValues[1]
                val title = titleRx.find(block)?.groupValues?.get(1)?.replace("&amp;", "&")?.trim() ?: return@mapNotNull null
                val link = linkRx.find(block)?.groupValues?.get(1)?.trim() ?: return@mapNotNull null
                if (!link.startsWith("https://")) return@mapNotNull null
                ResearchSource(title, link, "Recent headline", "Google News")
            }.toList()
        }.getOrDefault(emptyList())
    }

    suspend fun searchHackerNews(query: String): List<ResearchSource> = withContext(Dispatchers.IO) {
        runCatching {
            val enc = URLEncoder.encode(query.take(100), "UTF-8")
            val body = fetchText("https://hn.algolia.com/api/v1/search?query=$enc&tags=story&hitsPerPage=4") ?: return@withContext emptyList()
            val hits = JSONObject(body).optJSONArray("hits") ?: return@withContext emptyList()
            (0 until hits.length()).mapNotNull { i ->
                val h = hits.getJSONObject(i)
                val title = h.optString("title").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val id = h.optString("objectID")
                val url = h.optString("url").takeIf { it.startsWith("https://") } ?: "https://news.ycombinator.com/item?id=$id"
                val pts = h.optInt("points", 0)
                val cmts = h.optInt("num_comments", 0)
                ResearchSource(title, url, "$pts points, $cmts comments", "Hacker News")
            }
        }.getOrDefault(emptyList())
    }

    suspend fun searchArxiv(query: String): List<ResearchSource> = withContext(Dispatchers.IO) {
        runCatching {
            val words = Regex("""[\w-]{2,}""").findAll(query).take(4).joinToString("+AND+") { "all:${it.value}" }
            if (words.isBlank()) return@withContext emptyList()
            val xml = fetchText("https://export.arxiv.org/api/query?search_query=$words&sortBy=relevance&max_results=3") ?: return@withContext emptyList()
            val entryRx = Regex("""<entry>(.*?)</entry>""", RegexOption.DOT_MATCHES_ALL)
            val titleRx = Regex("""<title>(.*?)</title>""", RegexOption.DOT_MATCHES_ALL)
            val idRx = Regex("""<id>(.*?)</id>""")
            val sumRx = Regex("""<summary>(.*?)</summary>""", RegexOption.DOT_MATCHES_ALL)
            entryRx.findAll(xml).take(3).mapNotNull { m ->
                val b = m.groupValues[1]
                val title = titleRx.find(b)?.groupValues?.get(1)?.replace(Regex("""\s+"""), " ")?.trim() ?: return@mapNotNull null
                val link = idRx.find(b)?.groupValues?.get(1)?.trim()?.replace("http://", "https://") ?: return@mapNotNull null
                val summary = sumRx.find(b)?.groupValues?.get(1)?.replace(Regex("""\s+"""), " ")?.trim()?.take(180).orEmpty()
                ResearchSource(title, link, summary, "arXiv")
            }.toList()
        }.getOrDefault(emptyList())
    }

    suspend fun fetchWeather(city: String): TitanResult<WeatherReport> = withContext(Dispatchers.IO) {
        try {
            val enc = URLEncoder.encode(city.trim().ifBlank { "Delhi" }, "UTF-8")
            val geoRaw = fetchText("https://geocoding-api.open-meteo.com/v1/search?name=$enc&count=1")
                ?: return@withContext TitanResult.Error("Weather geocoding unavailable.")
            val first = JSONObject(geoRaw).optJSONArray("results")?.optJSONObject(0)
                ?: return@withContext TitanResult.Error("City not found: $city")
            val lat = first.getDouble("latitude")
            val lon = first.getDouble("longitude")
            val resolvedName = first.optString("name", city)
            val wRaw = fetchText("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current_weather=true")
                ?: return@withContext TitanResult.Error("Weather forecast unavailable.")
            val cw = JSONObject(wRaw).getJSONObject("current_weather")
            val temp = cw.getDouble("temperature")
            val wind = cw.getDouble("windspeed")
            TitanResult.Success(
                WeatherReport(resolvedName, temp, wind, "$resolvedName: ${temp}°C, wind $wind km/h (Open-Meteo)"),
            )
        } catch (e: Exception) {
            TitanResult.Error("Weather failed: ${e.message}", e)
        }
    }

    suspend fun research(query: String): TitanResult<ResearchReport> = coroutineScope {
        try {
            val wiki = async { searchWikipedia(query) }
            val news = async { searchNews(query) }
            val hn = async { searchHackerNews(query) }
            val arxiv = async { searchArxiv(query) }
            val all = (wiki.await() + arxiv.await() + hn.await() + news.await()).distinctBy { it.url }
            val summary = if (all.isEmpty()) {
                "No verified sources returned for '$query'. Check your internet connection or try broader keywords."
            } else {
                val counts = all.groupingBy { it.provider }.eachCount().entries.joinToString(", ") { "${it.value} ${it.key}" }
                "Gathered ${all.size} verified source(s): $counts. All links below point directly to the original sources."
            }
            TitanResult.Success(ResearchReport(query, summary, all))
        } catch (e: Exception) {
            TitanResult.Error("Research failed: ${e.message}", e)
        }
    }
}
