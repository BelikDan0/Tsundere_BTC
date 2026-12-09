package com.example.data

import androidx.core.text.HtmlCompat
import com.example.model.NewsArticle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class NewsFetchResult(
    val articles: List<NewsArticle>,
    val sourcesSucceeded: Int,
    val totalSources: Int = 4
)

/**
 * Fetches fresh crypto news in parallel from 4 free public sources (CryptoCompare, CoinDesk RSS2JSON,
 * Cointelegraph RSS2JSON, ForkLog RSS2JSON), handling each source independently so failure of one never breaks the others.
 */
class CryptoNewsRepository {

    companion object {
        private const val CRYPTOCOMPARE_URL =
            "https://min-api.cryptocompare.com/data/v2/news/?lang=EN&categories=BTC"
        private const val COINDESK_RSS2JSON_URL =
            "https://api.rss2json.com/v1/api.json?rss_url=https://www.coindesk.com/arc/outboundfeeds/rss/"
        private const val COINTELEGRAPH_RSS2JSON_URL =
            "https://api.rss2json.com/v1/api.json?rss_url=https://cointelegraph.com/rss"
        private const val FORKLOG_RSS2JSON_URL =
            "https://api.rss2json.com/v1/api.json?rss_url=https://forklog.com/feed"
        private const val MAX_ARTICLES = 15
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun fetchLatestNews(): NewsFetchResult = withContext(Dispatchers.IO) {
        coroutineScope {
            val ccDeferred = async { runCatching { fetchCryptoCompare() } }
            val cdDeferred = async { runCatching { fetchRss2Json(COINDESK_RSS2JSON_URL, "CoinDesk") } }
            val ctDeferred = async { runCatching { fetchRss2Json(COINTELEGRAPH_RSS2JSON_URL, "Cointelegraph") } }
            val flDeferred = async { runCatching { fetchRss2Json(FORKLOG_RSS2JSON_URL, "ForkLog") } }

            val results = listOf(
                ccDeferred.await(),
                cdDeferred.await(),
                ctDeferred.await(),
                flDeferred.await()
            )
            var succeeded = 0
            val combined = mutableListOf<NewsArticle>()

            results.forEach { res ->
                res.onSuccess { list ->
                    if (list.isNotEmpty()) {
                        succeeded++
                        combined.addAll(list)
                    }
                }
            }

            // Deduplicate by normalized title prefix & URL, sort newest first, keep top 15
            val seenTitles = HashSet<String>()
            val seenUrls = HashSet<String>()
            val cleaned = combined
                .sortedByDescending { it.publishedAtMs }
                .filter { article ->
                    val titleKey = article.title
                        .lowercase(Locale.ROOT)
                        .replace(Regex("[^\\p{L}\\p{N}]"), "")
                        .take(56)
                    val urlKey = article.url.lowercase(Locale.ROOT).substringBefore("?")
                    titleKey.isNotEmpty() &&
                        seenTitles.add(titleKey) &&
                        (urlKey.isEmpty() || seenUrls.add(urlKey))
                }
                .take(MAX_ARTICLES)

            NewsFetchResult(
                articles = cleaned,
                sourcesSucceeded = succeeded,
                totalSources = 4
            )
        }
    }

    private fun fetchCryptoCompare(): List<NewsArticle> {
        val body = executeGet(CRYPTOCOMPARE_URL)
        val root = JSONObject(body)
        val data = root.optJSONArray("Data") ?: return emptyList()
        val list = mutableListOf<NewsArticle>()

        for (i in 0 until minOf(data.length(), 15)) {
            val item = data.getJSONObject(i)
            val title = stripHtml(item.optString("title"))
            if (title.isBlank()) continue
            val rawBody = stripHtml(item.optString("body"))
            val publishedSec = item.optLong("published_on", 0L)
            val publishedMs = if (publishedSec > 0L) publishedSec * 1000L else System.currentTimeMillis()
            val url = sanitizeUrl(item.optString("url"))
            val sourceName = item.optJSONObject("source_info")
                ?.optString("name")
                ?.takeIf { it.isNotBlank() }
                ?: item.optString("source").takeIf { it.isNotBlank() }
                ?: "CryptoCompare"

            list.add(
                NewsArticle(
                    id = "cc_${item.optString("id", i.toString())}",
                    title = title,
                    summary = truncateSummary(rawBody),
                    source = sourceName,
                    url = url,
                    publishedAtMs = publishedMs
                )
            )
        }
        return list
    }

    private fun fetchRss2Json(endpointUrl: String, defaultSource: String): List<NewsArticle> {
        val body = executeGet(endpointUrl)
        val root = JSONObject(body)
        if (root.optString("status") == "error") return emptyList()
        val items = root.optJSONArray("items") ?: return emptyList()
        val list = mutableListOf<NewsArticle>()

        for (i in 0 until minOf(items.length(), 15)) {
            val item = items.getJSONObject(i)
            val title = stripHtml(item.optString("title"))
            if (title.isBlank()) continue
            val descRaw = item.optString("description").ifBlank { item.optString("content") }
            val cleanedSummary = truncateSummary(stripHtml(descRaw))
            val publishedMs = parseRssDate(item.optString("pubDate"))
            val url = sanitizeUrl(item.optString("link"))

            list.add(
                NewsArticle(
                    id = "${defaultSource.lowercase(Locale.ROOT)}_${i}_$publishedMs",
                    title = title,
                    summary = cleanedSummary,
                    source = defaultSource,
                    url = url,
                    publishedAtMs = publishedMs
                )
            )
        }
        return list
    }

    private fun executeGet(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "BTCPulseAndroid/1.0")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code}")
            }
            return response.body?.string().orEmpty()
        }
    }

    private fun stripHtml(raw: String): String {
        if (raw.isBlank()) return ""
        val decoded = runCatching {
            HtmlCompat.fromHtml(raw, HtmlCompat.FROM_HTML_MODE_LEGACY).toString()
        }.getOrElse {
            raw.replace(Regex("<[^>]*>"), " ")
        }
        return decoded
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun truncateSummary(text: String, maxLen: Int = 280): String {
        if (text.length <= maxLen) return text
        val cut = text.substring(0, maxLen)
        val lastSpace = cut.lastIndexOf(' ')
        return (if (lastSpace > maxLen / 2) cut.substring(0, lastSpace) else cut).trimEnd() + "…"
    }

    private fun sanitizeUrl(url: String): String {
        val trimmed = url.trim()
        return if (trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("http://", ignoreCase = true)
        ) {
            trimmed
        } else {
            ""
        }
    }

    private fun parseRssDate(dateStr: String): Long {
        if (dateStr.isBlank()) return System.currentTimeMillis()
        val formats = listOf(
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "EEE, dd MMM yyyy HH:mm:ss Z"
        )
        for (pattern in formats) {
            runCatching {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                sdf.parse(dateStr.trim())?.time?.let { return it }
            }
        }
        return System.currentTimeMillis()
    }
}
