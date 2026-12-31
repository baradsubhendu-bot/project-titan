package com.titan.core.research

import com.titan.core.common.TitanResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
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

/**
 * Multi-provider research fetcher with strict host allowlisting and zero automatic redirects.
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
        "html.duckduckgo.com",
        "news.google.com",
        "api.open-meteo.com",
        "export.arxiv.org",
    )

    fun isHostAllowed(host: String): Boolean = host.lowercase() in allowedHosts

    suspend fun searchWikipedia(query: String): TitanResult<List<ResearchSource>> = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(query.take(120), "UTF-8")
        val url = "https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encoded&format=json&srlimit=5"
        try {
            val req = Request.Builder().url(url).header("User-Agent", "ProjectTitan/1.0").build()
            if (!isHostAllowed(req.url.host)) return@withContext TitanResult.Denied("Host not allowlisted.")
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@withContext TitanResult.Error("Wikipedia returned HTTP ${res.code}", code = res.code)
                val body = res.body?.string().orEmpty()
                val arr = JSONObject(body).optJSONObject("query")?.optJSONArray("search")
                    ?: return@withContext TitanResult.Success(emptyList())
                val sources = (0 until arr.length()).map { i ->
                    val item = arr.getJSONObject(i)
                    val title = item.optString("title")
                    val snippet = item.optString("snippet").replace(Regex("<[^>]+>"), "")
                    val pageUrl = "https://en.wikipedia.org/wiki/${URLEncoder.encode(title.replace(' ', '_'), "UTF-8")}"
                    ResearchSource(title, pageUrl, snippet, "Wikipedia")
                }
                TitanResult.Success(sources)
            }
        } catch (e: Exception) {
            TitanResult.Error("Wikipedia lookup failed: ${e.message}", e)
        }
    }

    suspend fun research(query: String): TitanResult<ResearchReport> {
        val wiki = searchWikipedia(query)
        return when (wiki) {
            is TitanResult.Success -> {
                val summary = if (wiki.data.isEmpty()) {
                    "No verified sources were returned for '$query'."
                } else {
                    "Found ${wiki.data.size} source(s) from Wikipedia. Review the original links below to verify facts vs. interpretation."
                }
                TitanResult.Success(ResearchReport(query, summary, wiki.data))
            }
            is TitanResult.Error -> wiki
            is TitanResult.Denied -> wiki
            is TitanResult.NeedsApproval -> wiki
        }
    }
}
