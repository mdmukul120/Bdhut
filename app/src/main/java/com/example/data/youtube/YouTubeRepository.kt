package com.example.data.youtube

import android.webkit.CookieManager
import com.example.BuildConfig
import com.example.data.network.HttpClientProvider
import com.example.security.EndpointVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class YouTubeApiKeyMissingException : IllegalStateException(
    "YouTube API key is not configured. Add YOUTUBE_API_KEY_1 in AI Studio Secrets."
)

object YouTubeRepository {

    private val YT_V3_BASE get() = EndpointVault.yt_v3()
    private val YT_INNERTUBE_BASE get() = EndpointVault.yt_it()
    private val YT_WEB_INNERTUBE_BASE get() = EndpointVault.yt_web_it()
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    private const val CONFIG_TTL_MS = 20L * 60L * 1000L
    private const val INSTANCE_CACHE_TTL_MS = 30L * 60L * 1000L
    private const val YT_TRENDING_PARAMS_NOW = "4gIOGgxtb3N0X3BvcHVsYXI="
    private const val YT_SEARCH_FILTER_TODAY = "EgIIAg=="
    private const val YT_SEARCH_FILTER_LIVE = "EgJAAQ=="

    private data class PublicYouTubeConfig(
        val apiKey: String?,
        val signatureTimestamp: Int?,
        val visitorData: String?,
        val fetchedAtMs: Long
    )

    @Volatile
    private var cachedVisitorData: String? = null

    @Volatile
    private var cachedPublicConfig: PublicYouTubeConfig? = null

    @Volatile
    private var cachedHealthyInvidious: Pair<Long, List<String>>? = null

    @Volatile
    private var webViewCookiesRequested: Boolean = false

    fun markWebViewSessionActive() {
        webViewCookiesRequested = true
    }

    private val probeClient: OkHttpClient by lazy {
        HttpClientProvider.client.newBuilder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    internal fun normalizeApiKey(raw: String?): String? {
        val trimmed = raw?.trim()?.trim('"', '\'').orEmpty()
        if (trimmed.isEmpty() || trimmed.startsWith("YOUR_", ignoreCase = true)) {
            return null
        }
        val keyMatch = Regex("[?&]key=([^&#\\s]+)", RegexOption.IGNORE_CASE).find(trimmed)
        val extracted = (keyMatch?.groupValues?.getOrNull(1) ?: trimmed).trim()
        if (extracted.isEmpty() ||
            extracted.startsWith("http://", ignoreCase = true) ||
            extracted.startsWith("https://", ignoreCase = true) ||
            extracted.startsWith("YOUR_", ignoreCase = true)
        ) {
            return null
        }
        return extracted
    }

    private fun configuredDataApiKeys(): List<String> {
        return listOfNotNull(
            normalizeApiKey(BuildConfig.YOUTUBE_API_KEY_1),
            normalizeApiKey(BuildConfig.YOUTUBE_API_KEY_2),
            normalizeApiKey(BuildConfig.YOUTUBE_INNERTUBE_KEY)
        ).distinct()
    }

    private fun configuredInnerTubeKeys(): List<String> {
        return listOfNotNull(
            normalizeApiKey(BuildConfig.YOUTUBE_INNERTUBE_KEY),
            normalizeApiKey(BuildConfig.YOUTUBE_API_KEY_1),
            normalizeApiKey(BuildConfig.YOUTUBE_API_KEY_2)
        ).distinct()
    }

    fun hasConfiguredApiKeys(): Boolean = configuredDataApiKeys().isNotEmpty()

    fun highResThumbUrl(videoId: String): String =
        "https://i.ytimg.com/vi/${videoId.trim()}/hq720.jpg"

    fun fallbackThumbUrl(videoId: String): String =
        "https://i.ytimg.com/vi/${videoId.trim()}/hqdefault.jpg"

    internal fun normalizeThumbUrl(raw: String?, videoId: String): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return highResThumbUrl(videoId)
        val httpsUrl = if (trimmed.startsWith("http://", ignoreCase = true) &&
            (trimmed.contains("ytimg.com", ignoreCase = true) ||
                trimmed.contains("youtube.com", ignoreCase = true) ||
                trimmed.contains("ggpht.com", ignoreCase = true))
        ) {
            "https://" + trimmed.removePrefix("http://")
        } else {
            trimmed
        }
        return if ((httpsUrl.contains("ytimg.com/vi/", ignoreCase = true) ||
                httpsUrl.contains("img.youtube.com/vi/", ignoreCase = true)) &&
            Regex("/(default|mqdefault|hqdefault)\\.jpg(?:\\?.*)?$", RegexOption.IGNORE_CASE)
                .containsMatchIn(httpsUrl)
        ) {
            highResThumbUrl(videoId)
        } else {
            httpsUrl
        }
    }

    suspend fun fetchVideos(
        query: String = "",
        regionCode: String = "BD",
        pageToken: String? = null,
        liveOnly: Boolean = false
    ): Pair<List<YtVideoItem>, String?> = withContext(Dispatchers.IO) {
        val keys = configuredDataApiKeys()
        val isAllTrendingFeed = query.isBlank() && !liveOnly
        val forceBrowseCont = pageToken?.startsWith("ITB:") == true
        val forceInnerTube = pageToken?.startsWith("IT:") == true
        val forceMirror = pageToken?.startsWith("IV:") == true

        // 0) Dedicated daily Bangladesh Trending pipeline for the ALL category
        if (isAllTrendingFeed && !forceInnerTube && !forceMirror) {
            if (keys.isNotEmpty() && !forceBrowseCont) {
                val v3Trending = runCatching {
                    fetchBangladeshTrendingViaDataApiV3(regionCode, pageToken, keys)
                }.getOrNull()
                if (v3Trending != null && v3Trending.first.isNotEmpty()) {
                    return@withContext v3Trending
                }
            }

            val bdTrendingResult = runCatching {
                fetchDailyBangladeshAllFeed(
                    regionCode = regionCode,
                    browseContinuation = pageToken?.removePrefix("ITB:"),
                    keys = configuredInnerTubeKeys()
                )
            }
            val bdData = bdTrendingResult.getOrNull()
            if (bdData != null && bdData.first.isNotEmpty()) {
                return@withContext bdData
            }
        }

        // 1) Use YouTube Data API v3 when keys are present (e.g. AI Studio Secrets)
        if (keys.isNotEmpty() && !forceInnerTube && !forceMirror && !forceBrowseCont) {
            val v3Result = runCatching {
                fetchVideosViaDataApiV3(query, regionCode, pageToken, liveOnly, keys)
            }
            val data = v3Result.getOrNull()
            if (data != null && data.first.isNotEmpty()) {
                return@withContext data
            }
        }

        // 2) Keyless YouTube InnerTube search (works in GitHub builds with no .env keys)
        var lastError: String? = null
        if (!forceMirror) {
            val innerTubeResult = runCatching {
                fetchVideosViaInnerTubeSearch(
                    query = query,
                    regionCode = regionCode,
                    continuationToken = pageToken?.removePrefix("IT:")?.removePrefix("ITB:"),
                    liveOnly = liveOnly,
                    keys = configuredInnerTubeKeys()
                )
            }
            val data = innerTubeResult.getOrNull()
            if (data != null && data.first.isNotEmpty()) {
                return@withContext data
            }
            lastError = innerTubeResult.exceptionOrNull()?.localizedMessage
        }

        // 3) Keyless public Piped / Invidious search & trending fallback
        val mirrorResult = runCatching {
            fetchVideosViaPublicMirrors(
                query = query,
                regionCode = regionCode,
                pageToken = pageToken,
                liveOnly = liveOnly
            )
        }
        val mirrorData = mirrorResult.getOrNull()
        if (mirrorData != null && mirrorData.first.isNotEmpty()) {
            return@withContext mirrorData
        }

        val errMsg = mirrorResult.exceptionOrNull()?.localizedMessage ?: lastError ?: "YouTube videos unavailable"
        throw IllegalStateException(errMsg)
    }

    suspend fun fetchSearchSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val endpoints = listOf(
            "${EndpointVault.yt_sug_1()}$encoded",
            "${EndpointVault.yt_sug_2()}$encoded"
        )
        for (endpoint in endpoints) {
            val suggestions = runCatching {
                val req = Request.Builder()
                    .url(endpoint)
                    .get()
                    .header("User-Agent", HttpClientProvider.DEFAULT_USER_AGENT)
                    .header("Accept", "application/json, text/javascript, */*; q=0.01")
                    .build()
                val (code, body) = okHttpExecuteSuspend(req)
                if (code in 200..299 && body.isNotBlank()) {
                    parseSuggestResponse(body)
                } else {
                    emptyList()
                }
            }.getOrDefault(emptyList())
            if (suggestions.isNotEmpty()) return@withContext suggestions
        }
        emptyList()
    }

    internal fun parseSuggestResponse(rawJson: String): List<String> {
        return runCatching {
            val trimmed = rawJson.trim()
            val arrayStart = trimmed.indexOf('[')
            val arrayEnd = trimmed.lastIndexOf(']')
            val jsonSlice = if (arrayStart >= 0 && arrayEnd > arrayStart) {
                trimmed.substring(arrayStart, arrayEnd + 1)
            } else {
                trimmed
            }
            val root = JSONArray(jsonSlice)
            val arr = root.optJSONArray(1) ?: return@runCatching emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val raw = arr.opt(i)
                    val item = when (raw) {
                        is JSONArray -> raw.optString(0, "").trim()
                        else -> arr.optString(i, "").trim()
                    }
                    if (item.isNotEmpty()) add(item)
                }
            }.distinct().take(8)
        }.getOrDefault(emptyList())
    }

    private suspend fun fetchBangladeshTrendingViaDataApiV3(
        regionCode: String,
        pageToken: String?,
        keys: List<String>
    ): Pair<List<YtVideoItem>, String?> = coroutineScope {
        val part = "snippet,contentDetails,statistics,status"
        val chartDeferred = async {
            runCatching {
                val params = mutableMapOf(
                    "part" to part,
                    "chart" to "mostPopular",
                    "maxResults" to "30",
                    "regionCode" to regionCode
                )
                if (!pageToken.isNullOrBlank()) params["pageToken"] = pageToken
                val json = callDataApi("videos", params, keys)
                val items = parseVideoArray(json.optJSONArray("items"), filterEmbeddable = true)
                val next = json.optString("nextPageToken", "").ifBlank { null }
                items to next
            }.getOrNull()
        }

        val todayDeferred = async {
            if (!pageToken.isNullOrBlank()) emptyList()
            else runCatching {
                val yesterdayIso = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                    timeZone = java.util.TimeZone.getTimeZone("UTC")
                }.format(java.util.Date(System.currentTimeMillis() - 36L * 3600L * 1000L))
                val searchJson = callDataApi(
                    "search",
                    mapOf(
                        "part" to "snippet",
                        "type" to "video",
                        "maxResults" to "18",
                        "order" to "viewCount",
                        "publishedAfter" to yesterdayIso,
                        "q" to "bangladesh OR bangla",
                        "regionCode" to regionCode,
                        "videoEmbeddable" to "true"
                    ),
                    keys
                )
                val searchItems = searchJson.optJSONArray("items") ?: JSONArray()
                val ids = (0 until searchItems.length()).mapNotNull { i ->
                    searchItems.optJSONObject(i)?.optJSONObject("id")?.optString("videoId")?.takeIf { it.isNotBlank() }
                }
                if (ids.isEmpty()) emptyList()
                else {
                    val detailJson = callDataApi("videos", mapOf("part" to part, "id" to ids.joinToString(",")), keys)
                    parseVideoArray(detailJson.optJSONArray("items"), filterEmbeddable = true)
                }
            }.getOrDefault(emptyList())
        }

        val chartRes = chartDeferred.await()
        val chartItems = chartRes?.first.orEmpty()
        val todayItems = todayDeferred.await()
        val merged = mergeBangladeshTrendingAndFresh(
            officialTrending = chartItems,
            mirrorTrending = emptyList(),
            todayFresh = todayItems
        )
        merged to chartRes?.second
    }

    private suspend fun fetchDailyBangladeshAllFeed(
        regionCode: String,
        browseContinuation: String?,
        keys: List<String>
    ): Pair<List<YtVideoItem>, String?> = coroutineScope {
        if (!browseContinuation.isNullOrBlank()) {
            return@coroutineScope fetchBangladeshTrendingViaInnerTube(
                regionCode = regionCode,
                continuationToken = browseContinuation,
                keys = keys
            )
        }

        val innerTubeTrendingJob = async {
            runCatching {
                fetchBangladeshTrendingViaInnerTube(
                    regionCode = regionCode,
                    continuationToken = null,
                    keys = keys
                )
            }.getOrNull()
        }
        val todayFreshJob = async {
            runCatching {
                withTimeoutOrNull(7500L) {
                    fetchVideosViaInnerTubeSearch(
                        query = "বাংলাদেশ bangladesh viral natok song news",
                        regionCode = regionCode,
                        continuationToken = null,
                        liveOnly = false,
                        keys = keys,
                        searchParamsOverride = YT_SEARCH_FILTER_TODAY
                    ).first
                } ?: emptyList()
            }.getOrDefault(emptyList())
        }
        val mirrorTrendingJob = async {
            runCatching {
                withTimeoutOrNull(5500L) {
                    fetchVideosViaPublicMirrors(
                        query = "",
                        regionCode = regionCode,
                        pageToken = null,
                        liveOnly = false
                    ).first
                } ?: emptyList()
            }.getOrDefault(emptyList())
        }

        val official = innerTubeTrendingJob.await()
        val todayFresh = todayFreshJob.await()
        val mirrorTrending = mirrorTrendingJob.await()

        val merged = mergeBangladeshTrendingAndFresh(
            officialTrending = official?.first.orEmpty(),
            mirrorTrending = mirrorTrending,
            todayFresh = todayFresh
        )
        if (merged.isEmpty()) {
            throw IllegalStateException("Could not load today's Bangladesh trending videos")
        }
        val nextToken = official?.second ?: "IT:search_bd_today"
        merged.take(40) to nextToken
    }

    private suspend fun fetchBangladeshTrendingViaInnerTube(
        regionCode: String,
        continuationToken: String?,
        keys: List<String>
    ): Pair<List<YtVideoItem>, String?> {
        val cookieHeader = if (webViewCookiesRequested) getYouTubeCookieString() else null
        val publicCfg = fetchYouTubePublicConfig(videoId = null, cookieHeader = cookieHeader)
        val effectiveKeys = (keys + listOfNotNull(publicCfg.apiKey)).distinct()
        val visitorData = publicCfg.visitorData ?: ensureVisitorData(effectiveKeys.firstOrNull())

        val endpoints = buildList {
            add("$YT_WEB_INNERTUBE_BASE/browse?prettyPrint=false")
            effectiveKeys.forEach { key ->
                add("$YT_INNERTUBE_BASE/browse?key=${URLEncoder.encode(key, "UTF-8")}&prettyPrint=false")
            }
            add("$YT_INNERTUBE_BASE/browse?prettyPrint=false")
        }

        var lastError = "Bangladesh trending unavailable"
        for (endpoint in endpoints) {
            val paramAttempts = if (!continuationToken.isNullOrBlank()) {
                listOf<String?>(null)
            } else {
                listOf(YT_TRENDING_PARAMS_NOW, null)
            }
            for (paramsCode in paramAttempts) {
                try {
                    val clientObj = JSONObject().apply {
                        put("clientName", "WEB")
                        put("clientVersion", "2.20250219.01.00")
                        put("hl", "en")
                        put("gl", regionCode)
                        visitorData?.let { put("visitorData", it) }
                    }
                    val body = JSONObject().apply {
                        put("context", JSONObject().apply { put("client", clientObj) })
                        if (!continuationToken.isNullOrBlank()) {
                            put("continuation", continuationToken)
                        } else {
                            put("browseId", "FEtrending")
                            if (!paramsCode.isNullOrBlank()) {
                                put("params", paramsCode)
                            }
                        }
                    }.toString()

                    val reqBuilder = Request.Builder()
                        .url(endpoint)
                        .post(body.toRequestBody(JSON_MEDIA_TYPE))
                        .header("Content-Type", "application/json")
                        .header("User-Agent", HttpClientProvider.DEFAULT_USER_AGENT)
                        .header("Origin", "https://www.youtube.com")
                        .header("Referer", "https://www.youtube.com/feed/trending?gl=$regionCode")
                        .header("X-YouTube-Client-Name", "1")
                        .header("X-YouTube-Client-Version", "2.20250219.01.00")
                    visitorData?.let { reqBuilder.header("X-Goog-Visitor-Id", it) }
                    applyYouTubeAuthHeaders(reqBuilder, cookieHeader)

                    val (code, text) = okHttpExecuteSuspend(reqBuilder.build())
                    if (code in 200..299 && text.isNotBlank()) {
                        val (items, cont) = parseInnerTubeSearchResponse(text)
                        if (items.isNotEmpty()) {
                            return items to cont?.let { "ITB:$it" }
                        }
                    } else {
                        lastError = "InnerTube trending HTTP $code"
                    }
                } catch (e: Exception) {
                    lastError = e.message ?: lastError
                }
            }
        }
        throw IllegalStateException(lastError)
    }

    internal fun isFreshPublishedText(publishedText: String): Boolean {
        val low = publishedText.trim().lowercase(Locale.US)
        if (low.isEmpty()) return false
        if (low.contains("just now") ||
            low.contains("second") ||
            low.contains("minute") ||
            low.contains("hour") ||
            low.contains("today") ||
            low.contains("streamed") && (low.contains("minute") || low.contains("hour") || low.contains("1 day")) ||
            Regex("\\b\\d+[mh]\\s+ago\\b").containsMatchIn(low) ||
            Regex("\\b[12]\\s+days?\\s+ago\\b").containsMatchIn(low) ||
            Regex("\\b[12]d\\s+ago\\b").containsMatchIn(low) ||
            low.contains("মিনিট") ||
            low.contains("ঘণ্টা") ||
            low.contains("আজ")
        ) {
            return true
        }
        return false
    }

    internal fun mergeBangladeshTrendingAndFresh(
        officialTrending: List<YtVideoItem>,
        mirrorTrending: List<YtVideoItem>,
        todayFresh: List<YtVideoItem>
    ): List<YtVideoItem> {
        val seen = hashSetOf<String>()
        val result = ArrayList<YtVideoItem>(officialTrending.size + mirrorTrending.size + todayFresh.size)

        // 1) Official live/today Bangladesh trending items (newest/today first, preserving top chart order)
        val (freshOfficial, olderOfficial) = officialTrending.partition { it.isLive || isFreshPublishedText(it.publishedText) }
        for (item in freshOfficial) {
            if (seen.add(item.id)) result.add(item)
        }
        for (item in olderOfficial) {
            if (seen.add(item.id)) result.add(item)
        }

        // 2) Public mirror BD trending (fresh first)
        val (freshMirror, olderMirror) = mirrorTrending.partition { it.isLive || isFreshPublishedText(it.publishedText) }
        for (item in freshMirror) {
            if (seen.add(item.id)) result.add(item)
        }

        // 3) Today's viral Bangladesh videos uploaded today
        val freshTodaySorted = todayFresh
            .filter { it.isLive || isFreshPublishedText(it.publishedText) || it.publishedText.isBlank() }
            .sortedByDescending { it.views }
        for (item in freshTodaySorted) {
            if (seen.add(item.id)) result.add(item)
        }

        // 4) Remaining mirror items if feed is still compact
        if (result.size < 20) {
            for (item in olderMirror) {
                if (seen.add(item.id)) result.add(item)
            }
        }
        return result
    }

    private fun fetchVideosViaDataApiV3(
        query: String,
        regionCode: String,
        pageToken: String?,
        liveOnly: Boolean,
        keys: List<String>
    ): Pair<List<YtVideoItem>, String?> {
        val part = "snippet,contentDetails,statistics,status"
        if (query.isBlank() && !liveOnly) {
            val params = mutableMapOf(
                "part" to part,
                "chart" to "mostPopular",
                "maxResults" to "30",
                "regionCode" to regionCode
            )
            if (!pageToken.isNullOrBlank()) params["pageToken"] = pageToken
            val json = callDataApi("videos", params, keys)
            val items = parseVideoArray(json.optJSONArray("items"), filterEmbeddable = true)
            val next = json.optString("nextPageToken", "").ifBlank { null }
            return items to next
        }

        val searchParams = mutableMapOf(
            "part" to "snippet",
            "type" to "video",
            "maxResults" to "30",
            "q" to query.trim().ifBlank { "live cricket news" },
            "regionCode" to regionCode,
            "videoEmbeddable" to "true"
        )
        if (liveOnly) searchParams["eventType"] = "live"
        if (!pageToken.isNullOrBlank()) searchParams["pageToken"] = pageToken

        val searchJson = callDataApi("search", searchParams, keys)
        val searchItems = searchJson.optJSONArray("items") ?: JSONArray()
        val ids = mutableListOf<String>()
        for (i in 0 until searchItems.length()) {
            val vid = searchItems.optJSONObject(i)
                ?.optJSONObject("id")
                ?.optString("videoId")
            if (!vid.isNullOrBlank()) ids.add(vid)
        }
        if (ids.isEmpty()) return emptyList<YtVideoItem>() to null

        val detailJson = callDataApi("videos", mapOf("part" to part, "id" to ids.joinToString(",")), keys)
        val items = parseVideoArray(detailJson.optJSONArray("items"), filterEmbeddable = true)
        val next = searchJson.optString("nextPageToken", "").ifBlank { null }
        return items to next
    }

    private suspend fun fetchVideosViaInnerTubeSearch(
        query: String,
        regionCode: String,
        continuationToken: String?,
        liveOnly: Boolean,
        keys: List<String>,
        searchParamsOverride: String? = null
    ): Pair<List<YtVideoItem>, String?> {
        val effectiveQuery = query.trim().ifBlank {
            if (liveOnly) "bangladesh live tv cricket news sports" else "bangladesh trending today"
        }
        val targetCount = 24
        val cookieHeader = if (webViewCookiesRequested) getYouTubeCookieString() else null
        val publicCfg = fetchYouTubePublicConfig(videoId = null, cookieHeader = cookieHeader)
        val effectiveKeys = (keys + listOfNotNull(publicCfg.apiKey)).distinct()
        val visitorData = publicCfg.visitorData ?: ensureVisitorData(effectiveKeys.firstOrNull())

        val endpoints = buildList {
            add("$YT_WEB_INNERTUBE_BASE/search?prettyPrint=false")
            effectiveKeys.forEach { key ->
                add("$YT_INNERTUBE_BASE/search?key=${URLEncoder.encode(key, "UTF-8")}&prettyPrint=false")
            }
            add("$YT_INNERTUBE_BASE/search?prettyPrint=false")
        }

        val resolvedCont = continuationToken?.takeIf { it != "search_bd_today" }
        val spFilter = searchParamsOverride ?: when {
            liveOnly -> YT_SEARCH_FILTER_LIVE
            query.isBlank() -> YT_SEARCH_FILTER_TODAY
            else -> null
        }

        var lastError = "YouTube search unavailable"
        for (endpoint in endpoints) {
            try {
                val collected = mutableListOf<YtVideoItem>()
                val seen = hashSetOf<String>()
                var nextToken = resolvedCont
                var attempts = 0

                while (collected.size < targetCount && attempts < 3) {
                    attempts++
                    val clientObj = JSONObject().apply {
                        put("clientName", "WEB")
                        put("clientVersion", "2.20250219.01.00")
                        put("hl", "en")
                        put("gl", regionCode)
                        visitorData?.let { put("visitorData", it) }
                    }
                    val body = JSONObject().apply {
                        put("context", JSONObject().apply { put("client", clientObj) })
                        if (!nextToken.isNullOrBlank()) {
                            put("continuation", nextToken)
                        } else {
                            put("query", effectiveQuery)
                            if (!spFilter.isNullOrBlank()) {
                                put("params", spFilter)
                            }
                        }
                    }.toString()

                    val reqBuilder = Request.Builder()
                        .url(endpoint)
                        .post(body.toRequestBody(JSON_MEDIA_TYPE))
                        .header("Content-Type", "application/json")
                        .header("User-Agent", HttpClientProvider.DEFAULT_USER_AGENT)
                        .header("Origin", "https://www.youtube.com")
                        .header("Referer", "https://www.youtube.com/")
                        .header("X-YouTube-Client-Name", "1")
                        .header("X-YouTube-Client-Version", "2.20250219.01.00")
                    visitorData?.let { reqBuilder.header("X-Goog-Visitor-Id", it) }
                    applyYouTubeAuthHeaders(reqBuilder, cookieHeader)

                    val (code, text) = okHttpExecuteSuspend(reqBuilder.build())
                    if (code in 200..299) {
                        val (pageItems, cont) = parseInnerTubeSearchResponse(text)
                        pageItems.forEach { item ->
                            if (seen.add(item.id)) collected.add(item)
                        }
                        nextToken = cont
                        if (nextToken.isNullOrBlank() || pageItems.isEmpty()) break
                    } else {
                        lastError = "InnerTube search HTTP $code"
                        break
                    }
                }

                if (collected.isNotEmpty()) {
                    return collected.take(targetCount) to nextToken?.let { "IT:$it" }
                }
            } catch (e: Exception) {
                lastError = e.message ?: lastError
            }
        }
        throw IllegalStateException(lastError)
    }

    private suspend fun fetchVideosViaPublicMirrors(
        query: String,
        regionCode: String,
        pageToken: String?,
        liveOnly: Boolean
    ): Pair<List<YtVideoItem>, String?> {
        val pageNum = pageToken?.removePrefix("IV:")?.toIntOrNull()?.coerceAtLeast(1) ?: 1
        val trimmed = query.trim()
        val effectiveQuery = trimmed.ifBlank {
            if (liveOnly) "bangladesh live tv cricket news" else "Bangladesh cricket highlights music"
        }
        val encodedQuery = URLEncoder.encode(effectiveQuery, "UTF-8")
        val encodedRegion = URLEncoder.encode(regionCode, "UTF-8")

        val tasks = buildList<suspend () -> Pair<List<YtVideoItem>, String?>?> {
            if (trimmed.isBlank() && !liveOnly && pageNum == 1) {
                PIPED_INSTANCES.forEach { base ->
                    add {
                        val req = Request.Builder()
                            .url("${base.trimEnd('/')}/trending?region=$encodedRegion")
                            .get()
                            .header("User-Agent", HttpClientProvider.DEFAULT_USER_AGENT)
                            .header("Accept", "application/json")
                            .build()
                        val (code, text) = okHttpExecuteSuspend(req)
                        if (code !in 200..299 || text.isBlank()) null
                        else {
                            val items = parsePipedVideoArrayJson(text)
                            if (items.isEmpty()) null else items.take(50) to "IV:2"
                        }
                    }
                }
                INVIDIOUS_INSTANCES.forEach { base ->
                    add {
                        val req = Request.Builder()
                            .url("${base.trimEnd('/')}/api/v1/trending?region=$encodedRegion")
                            .get()
                            .header("User-Agent", HttpClientProvider.DEFAULT_USER_AGENT)
                            .header("Accept", "application/json")
                            .build()
                        val (code, text) = okHttpExecuteSuspend(req)
                        if (code !in 200..299 || text.isBlank()) null
                        else {
                            val items = parseInvidiousVideoArrayJson(text)
                            if (items.isEmpty()) null else items.take(50) to "IV:2"
                        }
                    }
                }
            } else {
                if (pageNum == 1) {
                    val filter = if (liveOnly) "livestreams" else "videos"
                    PIPED_INSTANCES.forEach { base ->
                        add {
                            val req = Request.Builder()
                                .url("${base.trimEnd('/')}/search?q=$encodedQuery&filter=$filter")
                                .get()
                                .header("User-Agent", HttpClientProvider.DEFAULT_USER_AGENT)
                                .header("Accept", "application/json")
                                .build()
                            val (code, text) = okHttpExecuteSuspend(req)
                            if (code !in 200..299 || text.isBlank()) null
                            else {
                                val items = parsePipedSearchResponse(text)
                                if (items.isEmpty()) null else items.take(50) to "IV:2"
                            }
                        }
                    }
                }
                INVIDIOUS_INSTANCES.forEach { base ->
                    add {
                        val liveParam = if (liveOnly) "&features=live" else ""
                        val req = Request.Builder()
                            .url("${base.trimEnd('/')}/api/v1/search?q=$encodedQuery&type=video&page=$pageNum$liveParam")
                            .get()
                            .header("User-Agent", HttpClientProvider.DEFAULT_USER_AGENT)
                            .header("Accept", "application/json")
                            .build()
                        val (code, text) = okHttpExecuteSuspend(req)
                        if (code !in 200..299 || text.isBlank()) null
                        else {
                            val items = parseInvidiousVideoArrayJson(text)
                            if (items.isEmpty()) null else items.take(50) to "IV:${pageNum + 1}"
                        }
                    }
                }
            }
        }

        return raceFirstNonNull(tasks, timeoutMs = 10000L)
            ?: throw IllegalStateException("YouTube search unavailable right now")
    }

    internal fun parsePipedSearchResponse(rawJson: String): List<YtVideoItem> {
        val root = JSONObject(rawJson)
        val arr = root.optJSONArray("items") ?: return emptyList()
        return parsePipedItemsArray(arr)
    }

    internal fun parsePipedVideoArrayJson(rawJson: String): List<YtVideoItem> {
        return parsePipedItemsArray(JSONArray(rawJson))
    }

    private fun parsePipedItemsArray(arr: JSONArray): List<YtVideoItem> {
        val list = mutableListOf<YtVideoItem>()
        val seen = hashSetOf<String>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val type = o.optString("type", "stream")
            if (type.isNotBlank() && type != "stream") continue
            val id = extractVideoId(o.optString("url", "")) ?: continue
            if (!seen.add(id)) continue
            val duration = o.optInt("duration", 0)
            val isLive = duration <= 0 && o.optBoolean("isShort", false).not() &&
                (duration < 0 || o.optString("uploadedDate", "").isBlank())
            val thumb = normalizeThumbUrl(o.optString("thumbnail", ""), id)
            list.add(
                YtVideoItem(
                    id = id,
                    title = o.optString("title", "YouTube Video").ifBlank { "YouTube Video" },
                    channel = o.optString("uploaderName", ""),
                    thumb = thumb,
                    durationSec = if (duration > 0) duration else 0,
                    views = o.optLong("views", 0L).coerceAtLeast(0L),
                    isLive = isLive,
                    publishedText = o.optString("uploadedDate", "").trim(),
                    description = o.optString("shortDescription", "").trim()
                )
            )
        }
        return list
    }

    internal fun parseInvidiousVideoArrayJson(rawJson: String): List<YtVideoItem> {
        val arr = JSONArray(rawJson)
        val list = mutableListOf<YtVideoItem>()
        val seen = hashSetOf<String>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val type = o.optString("type", "video")
            if (type.isNotBlank() && type != "video") continue
            val id = o.optString("videoId", "").trim()
            if (id.length != 11 || !seen.add(id)) continue
            val thumbs = o.optJSONArray("videoThumbnails")
            var bestThumb = ""
            var bestWidth = -1
            if (thumbs != null && thumbs.length() > 0) {
                for (t in 0 until thumbs.length()) {
                    val tObj = thumbs.optJSONObject(t) ?: continue
                    val q = tObj.optString("quality", "").lowercase()
                    val u = tObj.optString("url", "")
                    if (!u.startsWith("http")) continue
                    val w = tObj.optInt("width", 0).let { width ->
                        if (width > 0) width else when (q) {
                            "maxres", "maxresdefault" -> 1280
                            "sddefault" -> 640
                            "high" -> 480
                            "medium" -> 320
                            else -> 120
                        }
                    }
                    if (w > bestWidth) {
                        bestWidth = w
                        bestThumb = u
                    }
                }
            }
            val thumb = normalizeThumbUrl(bestThumb, id)
            val isLive = o.optBoolean("liveNow", false)
            val duration = o.optInt("lengthSeconds", 0).coerceAtLeast(0)
            list.add(
                YtVideoItem(
                    id = id,
                    title = o.optString("title", "YouTube Video").ifBlank { "YouTube Video" },
                    channel = o.optString("author", ""),
                    thumb = thumb,
                    durationSec = if (isLive) 0 else duration,
                    views = o.optLong("viewCount", 0L).coerceAtLeast(0L),
                    isLive = isLive,
                    publishedText = o.optString("publishedText", "").trim(),
                    description = o.optString("description", "").trim()
                )
            )
        }
        return list
    }

    internal fun parseInnerTubeSearchResponse(rawJson: String): Pair<List<YtVideoItem>, String?> {
        val root = JSONObject(rawJson)
        root.optJSONObject("responseContext")
            ?.optString("visitorData", "")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let { cachedVisitorData = it }
        val videos = mutableListOf<YtVideoItem>()
        val seenIds = hashSetOf<String>()
        var nextContinuation: String? = null

        fun extractText(obj: JSONObject?): String {
            if (obj == null) return ""
            val simple = obj.optString("simpleText", "").trim()
            if (simple.isNotEmpty()) return simple
            val runs = obj.optJSONArray("runs") ?: return ""
            val sb = StringBuilder()
            for (i in 0 until runs.length()) {
                sb.append(runs.optJSONObject(i)?.optString("text", "").orEmpty())
            }
            return sb.toString().trim()
        }

        fun walk(node: Any?) {
            when (node) {
                is JSONObject -> {
                    val vr = node.optJSONObject("videoRenderer")
                        ?: node.optJSONObject("gridVideoRenderer")
                        ?: node.optJSONObject("compactVideoRenderer")
                    if (vr != null) {
                        val id = vr.optString("videoId", "").trim()
                        if (id.isNotEmpty() && seenIds.add(id)) {
                            val title = extractText(vr.optJSONObject("title")).ifBlank { "YouTube Video" }
                            val channel = extractText(vr.optJSONObject("ownerText"))
                                .ifBlank { extractText(vr.optJSONObject("shortBylineText")) }
                                .ifBlank { extractText(vr.optJSONObject("longBylineText")) }

                            val thumbsArr = vr.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
                            var rawBestThumb = ""
                            var bestThumbWidth = -1
                            if (thumbsArr != null) {
                                for (t in 0 until thumbsArr.length()) {
                                    val tObj = thumbsArr.optJSONObject(t) ?: continue
                                    val u = tObj.optString("url", "")
                                    val w = tObj.optInt("width", t)
                                    if (u.startsWith("http") && w >= bestThumbWidth) {
                                        bestThumbWidth = w
                                        rawBestThumb = u
                                    }
                                }
                            }
                            val thumb = normalizeThumbUrl(rawBestThumb, id)

                            val lengthStr = extractText(vr.optJSONObject("lengthText"))
                            val viewStr = extractText(vr.optJSONObject("viewCountText"))
                                .ifBlank { extractText(vr.optJSONObject("shortViewCountText")) }

                            var isLive = lengthStr.isBlank() &&
                                viewStr.contains("watching", ignoreCase = true)
                            val badges = vr.optJSONArray("badges")
                            if (!isLive && badges != null) {
                                for (b in 0 until badges.length()) {
                                    val badge = badges.optJSONObject(b)?.optJSONObject("metadataBadgeRenderer")
                                    val style = badge?.optString("style", "").orEmpty()
                                    val label = badge?.optString("label", "").orEmpty()
                                    if (style.contains("LIVE", ignoreCase = true) || label.equals("LIVE", ignoreCase = true)) {
                                        isLive = true
                                        break
                                    }
                                }
                            }
                            val overlays = vr.optJSONArray("thumbnailOverlays")
                            if (!isLive && overlays != null) {
                                for (o in 0 until overlays.length()) {
                                    val ts = overlays.optJSONObject(o)?.optJSONObject("thumbnailOverlayTimeStatusRenderer")
                                    val style = ts?.optString("style", "").orEmpty()
                                    val label = extractText(ts?.optJSONObject("text"))
                                    if (style.equals("LIVE", ignoreCase = true) || label.equals("LIVE", ignoreCase = true)) {
                                        isLive = true
                                        break
                                    }
                                }
                            }

                            val publishedText = extractText(vr.optJSONObject("publishedTimeText"))
                            val descText = vr.optJSONArray("detailedMetadataSnippets")
                                ?.optJSONObject(0)
                                ?.let { extractText(it.optJSONObject("snippetText")) }
                                .orEmpty()

                            videos.add(
                                YtVideoItem(
                                    id = id,
                                    title = title,
                                    channel = channel,
                                    thumb = thumb,
                                    durationSec = if (isLive) 0 else parseClockDuration(lengthStr),
                                    views = parseCompactViewCount(viewStr),
                                    isLive = isLive,
                                    publishedText = publishedText,
                                    description = descText
                                )
                            )
                        }
                    }

                    val cont = node.optJSONObject("continuationItemRenderer")
                    if (cont != null && nextContinuation == null) {
                        val token = cont.optJSONObject("continuationEndpoint")
                            ?.optJSONObject("continuationCommand")
                            ?.optString("token", "")
                            ?.trim()
                        if (!token.isNullOrEmpty()) {
                            nextContinuation = token
                        }
                    }

                    val keys = node.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        if (key != "videoRenderer" &&
                            key != "gridVideoRenderer" &&
                            key != "compactVideoRenderer" &&
                            key != "continuationItemRenderer"
                        ) {
                            walk(node.opt(key))
                        }
                    }
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        walk(node.opt(i))
                    }
                }
            }
        }

        walk(root)
        return videos to nextContinuation
    }

    private data class InnerTubeClientSpec(
        val clientIdHeader: String,
        val clientName: String,
        val clientVersion: String,
        val client: JSONObject,
        val userAgent: String,
        val sendOrigin: Boolean = false,
        val attachWebVisitorData: Boolean = false,
        val includeSignatureTimestamp: Boolean = false,
        val thirdPartyEmbedUrl: String? = null,
        val supportsCookies: Boolean = false
    )

    fun isBotVerificationError(message: String?): Boolean {
        if (message.isNullOrBlank()) return false
        return message.contains("bot", ignoreCase = true) ||
            message.contains("sign in to confirm", ignoreCase = true) ||
            message.contains("LOGIN_REQUIRED", ignoreCase = true) ||
            message.contains("not a bot", ignoreCase = true)
    }

    fun getYouTubeCookieString(): String? {
        return runCatching {
            val cm = CookieManager.getInstance()
            val merged = linkedMapOf<String, String>()
            listOf(
                "https://www.youtube.com",
                "https://m.youtube.com",
                "https://youtube.com"
            ).forEach { domain ->
                cm.getCookie(domain)
                    ?.split(";")
                    ?.forEach { part ->
                        val eq = part.indexOf('=')
                        if (eq > 0) {
                            val name = part.substring(0, eq).trim()
                            val value = part.substring(eq + 1).trim()
                            if (name.isNotEmpty() && value.isNotEmpty()) {
                                merged[name] = value
                            }
                        }
                    }
            }
            if (merged.isEmpty()) null else merged.entries.joinToString("; ") { "${it.key}=${it.value}" }
        }.getOrNull()
    }

    fun hasYouTubeSessionCookie(): Boolean {
        val cookies = getYouTubeCookieString() ?: return false
        return extractCookieValue(cookies, "SAPISID") != null ||
            extractCookieValue(cookies, "__Secure-3PAPISID") != null ||
            extractCookieValue(cookies, "__Secure-1PAPISID") != null
    }

    internal fun extractCookieValue(cookieHeader: String, name: String): String? {
        cookieHeader.split(";").forEach { segment ->
            val trimmed = segment.trim()
            val idx = trimmed.indexOf('=')
            if (idx > 0) {
                val key = trimmed.substring(0, idx).trim()
                if (key == name) {
                    return trimmed.substring(idx + 1).trim().takeIf { it.isNotEmpty() }
                }
            }
        }
        return null
    }

    internal fun buildSapisidHashHeader(
        sapisid: String,
        origin: String = "https://www.youtube.com",
        timestampSec: Long = System.currentTimeMillis() / 1000L
    ): String {
        val digest = MessageDigest.getInstance("SHA-1")
            .digest("$timestampSec $sapisid $origin".toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(Locale.US, it) }
        return "SAPISIDHASH ${timestampSec}_$hex"
    }

    private fun applyYouTubeAuthHeaders(
        builder: Request.Builder,
        cookieHeader: String?,
        origin: String = "https://www.youtube.com"
    ) {
        if (cookieHeader.isNullOrBlank()) return
        builder.header("Cookie", cookieHeader)
        val sapisid = extractCookieValue(cookieHeader, "SAPISID")
            ?: extractCookieValue(cookieHeader, "__Secure-3PAPISID")
            ?: extractCookieValue(cookieHeader, "__Secure-1PAPISID")
        if (sapisid != null) {
            builder.header("Authorization", buildSapisidHashHeader(sapisid, origin))
            builder.header("X-Origin", origin)
            builder.header("X-Goog-AuthUser", "0")
        }
    }

    private suspend fun okHttpExecuteSuspend(request: Request): Pair<Int, String> =
        suspendCancellableCoroutine { cont ->
            val call = HttpClientProvider.client.newCall(request)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { res ->
                        val body = runCatching { res.body?.string().orEmpty() }.getOrDefault("")
                        if (cont.isActive) cont.resume(res.code to body)
                    }
                }
            })
        }

    private suspend fun <T> raceFirstNonNull(
        tasks: List<suspend () -> T?>,
        timeoutMs: Long = 9500L
    ): T? = coroutineScope {
        if (tasks.isEmpty()) return@coroutineScope null
        val channel = Channel<T?>(tasks.size)
        val jobs = tasks.map { task ->
            launch(Dispatchers.IO) {
                val value = runCatching { withTimeoutOrNull(timeoutMs) { task() } }.getOrNull()
                channel.trySend(value)
            }
        }
        var remaining = jobs.size
        var winner: T? = null
        while (remaining > 0) {
            val item = channel.receive()
            remaining--
            if (item != null) {
                winner = item
                break
            }
        }
        jobs.forEach { it.cancel() }
        channel.close()
        winner
    }

    internal fun extractPublicConfigFromHtml(html: String): Triple<String?, Int?, String?> {
        if (html.isBlank()) return Triple(null, null, null)
        val apiKey = Regex("\"INNERTUBE_API_KEY\"\\s*:\\s*\"([^\"]+)\"")
            .find(html)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
        val sts = Regex("\"STS\"\\s*:\\s*(\\d+)")
            .find(html)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val visitorData = Regex("\"VISITOR_DATA\"\\s*:\\s*\"([^\"]+)\"")
            .find(html)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
        return Triple(apiKey, sts, visitorData)
    }

    internal fun extractJsonObjectAfterMarker(html: String, marker: String): String? {
        val markerIdx = html.indexOf(marker)
        if (markerIdx < 0) return null
        val braceStart = html.indexOf('{', markerIdx)
        if (braceStart < 0) return null

        var depth = 0
        var inString = false
        var escaped = false
        for (i in braceStart until html.length) {
            val ch = html[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (ch == '\\' && inString) {
                escaped = true
                continue
            }
            if (ch == '"') {
                inString = !inString
                continue
            }
            if (!inString) {
                if (ch == '{') depth++
                else if (ch == '}') {
                    depth--
                    if (depth == 0) {
                        return html.substring(braceStart, i + 1)
                    }
                }
            }
        }
        return null
    }

    internal fun codecPriorityScore(mimeOrCodec: String): Int {
        val lower = mimeOrCodec.lowercase(Locale.US)
        return when {
            lower.contains("avc1") || lower.contains("h264") -> 0
            lower.contains("vp9") || lower.contains("vp09") -> 1
            lower.contains("av01") || lower.contains("av1") -> 3
            else -> 2
        }
    }

    internal fun parseQualityHeight(label: String): Int {
        return Regex("(\\d{3,4})p", RegexOption.IGNORE_CASE)
            .find(label)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
    }

    private suspend fun fetchYouTubePublicConfig(
        videoId: String?,
        cookieHeader: String?
    ): PublicYouTubeConfig {
        val now = System.currentTimeMillis()
        val cached = cachedPublicConfig
        if (cached != null && !cached.apiKey.isNullOrBlank() && (now - cached.fetchedAtMs) < CONFIG_TTL_MS) {
            return cached
        }

        val urls = buildList {
            if (!videoId.isNullOrBlank()) {
                add("https://www.youtube.com/embed/$videoId")
            }
            add("https://m.youtube.com/")
            add("https://www.youtube.com/")
        }

        val fetched = raceFirstNonNull(
            tasks = urls.map { targetUrl ->
                suspend {
                    val req = Request.Builder()
                        .url(targetUrl)
                        .get()
                        .header("User-Agent", HttpClientProvider.DEFAULT_USER_AGENT)
                        .header("Accept-Language", "en-US,en;q=0.9")
                        .apply {
                            if (!cookieHeader.isNullOrBlank()) {
                                header("Cookie", cookieHeader)
                            }
                        }
                        .build()
                    val (code, html) = okHttpExecuteSuspend(req)
                    if (code !in 200..299 || html.isBlank()) {
                        null
                    } else {
                        val (apiKey, sts, visitorData) = extractPublicConfigFromHtml(html)
                        if (apiKey.isNullOrBlank() && sts == null && visitorData.isNullOrBlank()) {
                            null
                        } else {
                            PublicYouTubeConfig(
                                apiKey = apiKey,
                                signatureTimestamp = sts,
                                visitorData = visitorData,
                                fetchedAtMs = System.currentTimeMillis()
                            )
                        }
                    }
                }
            },
            timeoutMs = 3800L
        )

        if (fetched != null) {
            fetched.visitorData?.let { cachedVisitorData = it }
            cachedPublicConfig = fetched
            return fetched
        }
        return cached ?: PublicYouTubeConfig(null, null, cachedVisitorData, 0L)
    }

    private suspend fun ensureVisitorData(apiKey: String?): String? {
        cachedVisitorData?.takeIf { it.isNotBlank() }?.let { return it }
        return runCatching {
            val endpoint = if (!apiKey.isNullOrBlank()) {
                "$YT_INNERTUBE_BASE/visitor_id?key=${URLEncoder.encode(apiKey, "UTF-8")}&prettyPrint=false"
            } else {
                "$YT_WEB_INNERTUBE_BASE/visitor_id?prettyPrint=false"
            }
            val body = JSONObject().apply {
                put(
                    "context",
                    JSONObject().apply {
                        put(
                            "client",
                            JSONObject().apply {
                                put("clientName", "WEB")
                                put("clientVersion", "2.20250219.01.00")
                                put("hl", "en")
                                put("gl", "US")
                            }
                        )
                    }
                )
            }.toString()
            val req = Request.Builder()
                .url(endpoint)
                .post(body.toRequestBody(JSON_MEDIA_TYPE))
                .header("Content-Type", "application/json")
                .header("User-Agent", HttpClientProvider.DEFAULT_USER_AGENT)
                .build()
            val (code, text) = okHttpExecuteSuspend(req)
            if (code in 200..299) {
                JSONObject(text).optJSONObject("responseContext")
                    ?.optString("visitorData", "")
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
                    ?.also { cachedVisitorData = it }
            } else null
        }.getOrNull()
    }

    private suspend fun probeStreamUrl(
        url: String,
        userAgent: String?,
        isHls: Boolean,
        cookieHeader: String?
    ): String? = suspendCancellableCoroutine { cont ->
        val reqBuilder = Request.Builder()
            .url(url)
            .get()
            .header("User-Agent", userAgent ?: HttpClientProvider.DEFAULT_USER_AGENT)
        if (!isHls) {
            reqBuilder.header("Range", "bytes=0-1023")
        }
        if (url.contains("youtube.com", ignoreCase = true) && !cookieHeader.isNullOrBlank()) {
            reqBuilder.header("Cookie", cookieHeader)
        }
        val call = probeClient.newCall(reqBuilder.build())
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resume(null)
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { res ->
                    if (!res.isSuccessful) {
                        if (cont.isActive) cont.resume(null)
                        return
                    }
                    val contentType = res.header("Content-Type").orEmpty().lowercase(Locale.US)
                    if (contentType.contains("text/html") || contentType.contains("application/json")) {
                        if (cont.isActive) cont.resume(null)
                        return
                    }
                    if (isHls) {
                        val preview = runCatching { res.peekBody(1024).string() }.getOrDefault("")
                        val validHls = preview.contains("#EXTM3U", ignoreCase = true) ||
                            contentType.contains("mpegurl") ||
                            contentType.contains("vnd.apple")
                        if (cont.isActive) cont.resume(if (validHls) res.request.url.toString() else null)
                        return
                    }
                    val finalUrl = res.request.url.toString()
                    if (cont.isActive) cont.resume(finalUrl)
                }
            }
        })
    }

    private suspend fun verifyAndFilterStreamResult(
        result: YtStreamResult?,
        cookieHeader: String?
    ): YtStreamResult? {
        if (result == null) return null
        return coroutineScope {
            val hlsJob = async {
                result.hlsManifestUrl?.let { url ->
                    withTimeoutOrNull(4500L) {
                        probeStreamUrl(url, result.userAgent, isHls = true, cookieHeader = cookieHeader)
                    }
                }
            }
            val mp4Jobs = result.mp4Streams.take(4).map { (label, url) ->
                async {
                    val isHlsUrl = url.contains(".m3u8", ignoreCase = true) ||
                        url.contains("manifest/hls", ignoreCase = true)
                    val verifiedUrl = withTimeoutOrNull(4500L) {
                        probeStreamUrl(url, result.userAgent, isHls = isHlsUrl, cookieHeader = cookieHeader)
                    }
                    verifiedUrl?.let { label to it }
                }
            }
            val adaptiveJobs = result.adaptiveStreams.take(3).map { adaptive ->
                async {
                    val vDeferred = async {
                        withTimeoutOrNull(4500L) {
                            probeStreamUrl(adaptive.videoUrl, result.userAgent, isHls = false, cookieHeader = cookieHeader)
                        }
                    }
                    val aDeferred = async {
                        withTimeoutOrNull(4500L) {
                            probeStreamUrl(adaptive.audioUrl, result.userAgent, isHls = false, cookieHeader = cookieHeader)
                        }
                    }
                    val vUrl = vDeferred.await()
                    val aUrl = aDeferred.await()
                    if (vUrl != null && aUrl != null) {
                        adaptive.copy(videoUrl = vUrl, audioUrl = aUrl)
                    } else {
                        null
                    }
                }
            }

            val verifiedHls = hlsJob.await()
            val verifiedMp4s = mp4Jobs.awaitAll().filterNotNull()
            val verifiedAdaptive = adaptiveJobs.awaitAll().filterNotNull()

            if (verifiedHls == null && verifiedMp4s.isEmpty() && verifiedAdaptive.isEmpty()) {
                null
            } else {
                result.copy(
                    hlsManifestUrl = verifiedHls,
                    mp4Streams = verifiedMp4s,
                    adaptiveStreams = verifiedAdaptive
                )
            }
        }
    }

    private suspend fun getActiveInvidiousInstances(): List<String> {
        val now = System.currentTimeMillis()
        val cached = cachedHealthyInvidious
        if (cached != null && (now - cached.first) < INSTANCE_CACHE_TTL_MS) {
            return cached.second
        }
        val dynamicHosts = runCatching {
            withTimeoutOrNull(3500L) {
                val req = Request.Builder()
                    .url(EndpointVault.inv_registry())
                    .get()
                    .header("User-Agent", HttpClientProvider.DEFAULT_USER_AGENT)
                    .header("Accept", "application/json")
                    .build()
                val (code, text) = okHttpExecuteSuspend(req)
                if (code !in 200..299 || text.isBlank()) emptyList()
                else {
                    val arr = JSONArray(text)
                    buildList {
                        for (i in 0 until arr.length()) {
                            val pair = arr.optJSONArray(i) ?: continue
                            val meta = pair.optJSONObject(1) ?: continue
                            if (meta.optString("type") == "https" && meta.optBoolean("api", false)) {
                                val uri = meta.optString("uri", "").trim().trimEnd('/')
                                if (uri.startsWith("https://")) add(uri)
                            }
                            if (size >= 8) break
                        }
                    }
                }
            } ?: emptyList()
        }.getOrDefault(emptyList())

        val combined = (dynamicHosts + INVIDIOUS_INSTANCES).distinct()
        cachedHealthyInvidious = now to combined
        return combined
    }

    suspend fun fetchDirectStreams(
        videoId: String,
        forceRelay: Boolean = false
    ): YtStreamResult = withContext(Dispatchers.IO) {
        val cookieHeader = getYouTubeCookieString()
        val isSignedIn = hasYouTubeSessionCookie()
        val configuredKeys = configuredInnerTubeKeys()
        val publicConfig = if (!forceRelay) {
            fetchYouTubePublicConfig(videoId = videoId, cookieHeader = cookieHeader)
        } else {
            cachedPublicConfig ?: PublicYouTubeConfig(null, null, cachedVisitorData, 0L)
        }

        val effectiveKeys = (configuredKeys + listOfNotNull(publicConfig.apiKey)).distinct()
        val webVisitorData = publicConfig.visitorData ?: if (!forceRelay) {
            withTimeoutOrNull(2500L) { ensureVisitorData(effectiveKeys.firstOrNull()) }
        } else null
        val signatureTimestamp = publicConfig.signatureTimestamp ?: 20123
        val deviceRegion = Locale.getDefault().country
            .takeIf { it.length == 2 && it.all(Char::isLetter) }
            ?.uppercase(Locale.US) ?: "US"

        val lastError = AtomicReference("Stream extraction failed")

        fun recordError(candidate: String) {
            val current = lastError.get()
            if (current == "Stream extraction failed" || isBotVerificationError(candidate)) {
                lastError.set(candidate)
            }
        }

        if (!forceRelay) {
            val mwebSpec = InnerTubeClientSpec(
                clientIdHeader = "2",
                clientName = "MWEB",
                clientVersion = "2.20250219.01.00",
                client = JSONObject().apply {
                    put("clientName", "MWEB")
                    put("clientVersion", "2.20250219.01.00")
                    put("hl", "en")
                    put("gl", deviceRegion)
                    webVisitorData?.let { put("visitorData", it) }
                },
                userAgent = HttpClientProvider.DEFAULT_USER_AGENT,
                sendOrigin = true,
                attachWebVisitorData = true,
                includeSignatureTimestamp = true,
                supportsCookies = true
            )

            val webSpec = InnerTubeClientSpec(
                clientIdHeader = "1",
                clientName = "WEB",
                clientVersion = "2.20250219.01.00",
                client = JSONObject().apply {
                    put("clientName", "WEB")
                    put("clientVersion", "2.20250219.01.00")
                    put("hl", "en")
                    put("gl", deviceRegion)
                    webVisitorData?.let { put("visitorData", it) }
                },
                userAgent = HttpClientProvider.DEFAULT_USER_AGENT,
                sendOrigin = true,
                attachWebVisitorData = true,
                includeSignatureTimestamp = true,
                supportsCookies = true
            )

            // IMPORTANT: Do NOT inject WEB visitorData into ANDROID_VR / IOS / ANDROID clients,
            // otherwise YouTube returns "This video is unavailable".
            val mobileSpecs = listOf(
                InnerTubeClientSpec(
                    clientIdHeader = "28",
                    clientName = "ANDROID_VR",
                    clientVersion = "1.62.27",
                    client = JSONObject().apply {
                        put("clientName", "ANDROID_VR")
                        put("clientVersion", "1.62.27")
                        put("deviceMake", "Oculus")
                        put("deviceModel", "Quest 3")
                        put("osName", "Android")
                        put("osVersion", "14")
                        put("androidSdkVersion", 34)
                        put("hl", "en")
                        put("gl", deviceRegion)
                    },
                    userAgent = "com.google.android.apps.youtube.vr.oculus/1.62.27 (Linux; U; Android 14; eureka-user Build/UP1A.231005.007) gzip"
                ),
                InnerTubeClientSpec(
                    clientIdHeader = "28",
                    clientName = "ANDROID_VR",
                    clientVersion = "1.60.19",
                    client = JSONObject().apply {
                        put("clientName", "ANDROID_VR")
                        put("clientVersion", "1.60.19")
                        put("deviceMake", "Oculus")
                        put("deviceModel", "Quest 3")
                        put("osName", "Android")
                        put("osVersion", "12L")
                        put("androidSdkVersion", 32)
                        put("hl", "en")
                        put("gl", deviceRegion)
                    },
                    userAgent = "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
                ),
                InnerTubeClientSpec(
                    clientIdHeader = "5",
                    clientName = "IOS",
                    clientVersion = "20.10.4",
                    client = JSONObject().apply {
                        put("clientName", "IOS")
                        put("clientVersion", "20.10.4")
                        put("deviceMake", "Apple")
                        put("deviceModel", "iPhone16,2")
                        put("osName", "iPhone")
                        put("osVersion", "18.3.2.22D82")
                        put("hl", "en")
                        put("gl", deviceRegion)
                    },
                    userAgent = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
                ),
                InnerTubeClientSpec(
                    clientIdHeader = "85",
                    clientName = "TVHTML5_SIMPLY_EMBEDDED_PLAYER",
                    clientVersion = "2.0",
                    client = JSONObject().apply {
                        put("clientName", "TVHTML5_SIMPLY_EMBEDDED_PLAYER")
                        put("clientVersion", "2.0")
                        put("clientScreen", "EMBED")
                        put("hl", "en")
                        put("gl", deviceRegion)
                        webVisitorData?.let { put("visitorData", it) }
                    },
                    userAgent = "Mozilla/5.0 (SMART-TV; LINUX; Tizen 6.0) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/85.0.4183.93 TV Safari/537.36",
                    sendOrigin = true,
                    attachWebVisitorData = true,
                    includeSignatureTimestamp = true,
                    thirdPartyEmbedUrl = "https://www.youtube.com/",
                    supportsCookies = true
                ),
                InnerTubeClientSpec(
                    clientIdHeader = "56",
                    clientName = "WEB_EMBEDDED_PLAYER",
                    clientVersion = "1.20250219.01.00",
                    client = JSONObject().apply {
                        put("clientName", "WEB_EMBEDDED_PLAYER")
                        put("clientVersion", "1.20250219.01.00")
                        put("clientScreen", "EMBED")
                        put("hl", "en")
                        put("gl", deviceRegion)
                        webVisitorData?.let { put("visitorData", it) }
                    },
                    userAgent = HttpClientProvider.DEFAULT_USER_AGENT,
                    sendOrigin = true,
                    attachWebVisitorData = true,
                    includeSignatureTimestamp = true,
                    thirdPartyEmbedUrl = "https://www.youtube.com/",
                    supportsCookies = true
                ),
                InnerTubeClientSpec(
                    clientIdHeader = "30",
                    clientName = "ANDROID_TESTSUITE",
                    clientVersion = "1.9",
                    client = JSONObject().apply {
                        put("clientName", "ANDROID_TESTSUITE")
                        put("clientVersion", "1.9")
                        put("androidSdkVersion", 34)
                        put("osName", "Android")
                        put("osVersion", "14")
                        put("hl", "en")
                        put("gl", deviceRegion)
                    },
                    userAgent = "com.google.android.youtube/1.9 (Linux; U; Android 14) gzip"
                ),
                InnerTubeClientSpec(
                    clientIdHeader = "3",
                    clientName = "ANDROID",
                    clientVersion = "20.10.38",
                    client = JSONObject().apply {
                        put("clientName", "ANDROID")
                        put("clientVersion", "20.10.38")
                        put("androidSdkVersion", 35)
                        put("osName", "Android")
                        put("osVersion", "15")
                        put("hl", "en")
                        put("gl", deviceRegion)
                    },
                    userAgent = "com.google.android.youtube/20.10.38 (Linux; U; Android 15) gzip"
                )
            )

            val specs = if (isSignedIn) {
                listOf(mwebSpec, webSpec) + mobileSpecs
            } else {
                mobileSpecs + listOf(mwebSpec, webSpec)
            }

            suspend fun executeInnerTubePlayer(
                spec: InnerTubeClientSpec,
                endpointUrl: String,
                apiKeyHeader: String? = null
            ): YtStreamResult? {
                val contextObj = JSONObject().apply {
                    put("client", spec.client)
                    spec.thirdPartyEmbedUrl?.let { embedUrl ->
                        put("thirdParty", JSONObject().apply { put("embedUrl", embedUrl) })
                    }
                }
                val bodyJson = JSONObject().apply {
                    put("context", contextObj)
                    put("videoId", videoId)
                    put("contentCheckOk", true)
                    put("racyCheckOk", true)
                    if (spec.includeSignatureTimestamp) {
                        put(
                            "playbackContext",
                            JSONObject().apply {
                                put(
                                    "contentPlaybackContext",
                                    JSONObject().apply {
                                        put("html5Preference", "HTML5_PREF_WANTS")
                                        put("signatureTimestamp", signatureTimestamp)
                                    }
                                )
                            }
                        )
                    }
                }.toString()

                val reqBuilder = Request.Builder()
                    .url(endpointUrl)
                    .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
                    .header("Content-Type", "application/json")
                    .header("User-Agent", spec.userAgent)
                    .header("X-YouTube-Client-Name", spec.clientIdHeader)
                    .header("X-YouTube-Client-Version", spec.clientVersion)

                if (!apiKeyHeader.isNullOrBlank()) {
                    reqBuilder.header("X-Goog-Api-Key", apiKeyHeader)
                }
                if (spec.attachWebVisitorData) {
                    webVisitorData?.let { reqBuilder.header("X-Goog-Visitor-Id", it) }
                }
                if (spec.sendOrigin) {
                    reqBuilder.header("Origin", "https://www.youtube.com")
                    reqBuilder.header("Referer", "https://www.youtube.com/")
                }
                if (spec.supportsCookies) {
                    applyYouTubeAuthHeaders(reqBuilder, cookieHeader)
                }

                val (code, resText) = okHttpExecuteSuspend(reqBuilder.build())
                if (code in 200..299) {
                    val parsed = parseInnerTubeResponse(videoId, resText, spec.userAgent)
                    if (parsed != null) {
                        val verified = verifyAndFilterStreamResult(parsed, cookieHeader)
                        if (verified != null) return verified
                        recordError("CDN rejected stream URL (HTTP 403)")
                        return null
                    }
                    val statusObj = runCatching { JSONObject(resText).optJSONObject("playabilityStatus") }.getOrNull()
                    val reason = statusObj?.optString("reason", "")?.ifBlank { null }
                        ?: statusObj?.optString("status", "")?.ifBlank { null }
                    if (reason != null) recordError(reason)
                } else {
                    val reason = runCatching {
                        JSONObject(resText).optJSONObject("playabilityStatus")
                            ?.optString("reason", "")?.ifBlank { null }
                    }.getOrNull()
                    recordError(reason ?: "InnerTube HTTP $code")
                }
                return null
            }

            // 1) Race direct InnerTube clients + Embed/Watch HTML scrape, ALL verified playable before winning
            val innerTubeTasks = buildList<suspend () -> YtStreamResult?> {
                if (isSignedIn) {
                    add { verifyAndFilterStreamResult(fetchFromWatchHtml(videoId, cookieHeader), cookieHeader) }
                }
                specs.forEach { spec ->
                    val isWebFamily = spec.sendOrigin
                    if (isWebFamily) {
                        add {
                            executeInnerTubePlayer(spec, "$YT_WEB_INNERTUBE_BASE/player?prettyPrint=false")
                        }
                    }
                    effectiveKeys.forEach { key ->
                        add {
                            executeInnerTubePlayer(
                                spec = spec,
                                endpointUrl = "$YT_INNERTUBE_BASE/player?key=${URLEncoder.encode(key, "UTF-8")}&prettyPrint=false",
                                apiKeyHeader = key
                            )
                        }
                    }
                }
                add { verifyAndFilterStreamResult(fetchFromEmbedHtml(videoId, cookieHeader), cookieHeader) }
                if (!isSignedIn) {
                    add { verifyAndFilterStreamResult(fetchFromWatchHtml(videoId, cookieHeader), cookieHeader) }
                }
            }

            raceFirstNonNull(innerTubeTasks, timeoutMs = 10000L)?.let { return@withContext it }
        }

        // 2) Fallback to verified Piped / Invidious proxied extractors + live healthy registry
        val invidiousHosts = getActiveInvidiousInstances()
        val relayTasks = buildList<suspend () -> YtStreamResult?> {
            PIPED_INSTANCES.forEach { base ->
                add { verifyAndFilterStreamResult(fetchFromPipedInstance(base, videoId), cookieHeader) }
            }
            invidiousHosts.forEach { base ->
                add { verifyAndFilterStreamResult(fetchFromInvidiousInstance(base, videoId, useLocalProxy = true), cookieHeader) }
                add { fetchInvidiousDirectProxyStream(base, videoId) }
                if (!forceRelay) {
                    add { verifyAndFilterStreamResult(fetchFromInvidiousInstance(base, videoId, useLocalProxy = false), cookieHeader) }
                }
            }
        }

        raceFirstNonNull(relayTasks, timeoutMs = 12500L)?.let { return@withContext it }

        throw IllegalStateException(lastError.get())
    }

    private suspend fun fetchFromWatchHtml(videoId: String, cookieHeader: String?): YtStreamResult? {
        val reqBuilder = Request.Builder()
            .url("https://www.youtube.com/watch?v=$videoId&bpctr=9999999999&has_verified=1")
            .get()
            .header("User-Agent", HttpClientProvider.DEFAULT_USER_AGENT)
            .header("Accept-Language", "en-US,en;q=0.9")
        if (!cookieHeader.isNullOrBlank()) {
            reqBuilder.header("Cookie", cookieHeader)
        }
        val (code, html) = okHttpExecuteSuspend(reqBuilder.build())
        if (code !in 200..299 || html.isBlank()) return null
        val jsonText = extractJsonObjectAfterMarker(html, "ytInitialPlayerResponse") ?: return null
        return parseInnerTubeResponse(videoId, jsonText, HttpClientProvider.DEFAULT_USER_AGENT)
    }

    private suspend fun fetchFromEmbedHtml(videoId: String, cookieHeader: String?): YtStreamResult? {
        val reqBuilder = Request.Builder()
            .url("https://www.youtube.com/embed/$videoId")
            .get()
            .header("User-Agent", HttpClientProvider.DEFAULT_USER_AGENT)
            .header("Accept-Language", "en-US,en;q=0.9")
        if (!cookieHeader.isNullOrBlank()) {
            reqBuilder.header("Cookie", cookieHeader)
        }
        val (code, html) = okHttpExecuteSuspend(reqBuilder.build())
        if (code !in 200..299 || html.isBlank()) return null
        val jsonText = extractJsonObjectAfterMarker(html, "ytInitialPlayerResponse") ?: return null
        return parseInnerTubeResponse(videoId, jsonText, HttpClientProvider.DEFAULT_USER_AGENT)
    }

    private suspend fun fetchInvidiousDirectProxyStream(baseUrl: String, videoId: String): YtStreamResult? {
        val cleanBase = baseUrl.trimEnd('/')
        for ((itag, label) in listOf(22 to "720p", 18 to "360p")) {
            val probeUrl = "$cleanBase/latest_version?id=$videoId&itag=$itag&local=true"
            val verifiedUrl = withTimeoutOrNull(4500L) {
                probeStreamUrl(
                    url = probeUrl,
                    userAgent = HttpClientProvider.DEFAULT_USER_AGENT,
                    isHls = false,
                    cookieHeader = null
                )
            }
            if (verifiedUrl != null) {
                return YtStreamResult(
                    videoId = videoId,
                    title = "YouTube Video",
                    author = "",
                    hlsManifestUrl = null,
                    mp4Streams = listOf(label to verifiedUrl),
                    playabilityStatus = "OK",
                    userAgent = HttpClientProvider.DEFAULT_USER_AGENT,
                    adaptiveStreams = emptyList()
                )
            }
        }
        return null
    }

    private val PIPED_INSTANCES get() = EndpointVault.pipedInstances()

    private val INVIDIOUS_INSTANCES get() = EndpointVault.invidiousInstances()

    private suspend fun fetchFromPipedInstance(baseUrl: String, videoId: String): YtStreamResult? {
        val req = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/streams/$videoId")
            .get()
            .header("User-Agent", HttpClientProvider.DEFAULT_USER_AGENT)
            .header("Accept", "application/json")
            .build()
        val (code, text) = okHttpExecuteSuspend(req)
        if (code !in 200..299 || text.isBlank()) return null
        return parsePipedResponse(videoId, text, baseUrl)
    }

    private suspend fun fetchFromInvidiousInstance(
        baseUrl: String,
        videoId: String,
        useLocalProxy: Boolean = false
    ): YtStreamResult? {
        val cleanBase = baseUrl.trimEnd('/')
        val suffix = if (useLocalProxy) "?local=true" else ""
        val req = Request.Builder()
            .url("$cleanBase/api/v1/videos/$videoId$suffix")
            .get()
            .header("User-Agent", HttpClientProvider.DEFAULT_USER_AGENT)
            .header("Accept", "application/json")
            .build()
        val (code, text) = okHttpExecuteSuspend(req)
        if (code !in 200..299 || text.isBlank()) return null
        return parseInvidiousResponse(videoId, text, cleanBase)
    }

    private fun resolveRelativeStreamUrl(rawUrl: String, baseUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return ""
        return when {
            trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true) -> trimmed
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("/") -> "${baseUrl.trimEnd('/')}$trimmed"
            else -> "${baseUrl.trimEnd('/')}/$trimmed"
        }
    }

    private data class AdaptiveCandidate(
        val label: String,
        val url: String,
        val height: Int,
        val codecScore: Int
    )

    private fun selectBestAdaptiveStreams(
        candidates: List<AdaptiveCandidate>,
        audioUrl: String?
    ): List<YtAdaptiveStream> {
        if (audioUrl.isNullOrBlank() || candidates.isEmpty()) return emptyList()
        val nonAv1 = candidates.filter { it.codecScore < 3 }
        val pool = if (nonAv1.isNotEmpty()) nonAv1 else candidates
        return pool
            .groupBy { it.label }
            .values
            .mapNotNull { group -> group.minWithOrNull(compareBy<AdaptiveCandidate> { it.codecScore }.thenByDescending { it.height }) }
            .sortedWith(compareByDescending<AdaptiveCandidate> { it.height }.thenBy { it.codecScore })
            .take(4)
            .map { candidate ->
                YtAdaptiveStream(
                    label = if (candidate.label.contains("HD", true)) candidate.label else "${candidate.label} HD",
                    videoUrl = candidate.url,
                    audioUrl = audioUrl
                )
            }
    }

    internal fun parsePipedResponse(
        videoId: String,
        rawJson: String,
        baseUrl: String
    ): YtStreamResult? {
        val data = JSONObject(rawJson)
        if (data.optString("error", "").isNotBlank() && !data.has("videoStreams") && !data.has("hls")) {
            return null
        }
        val hls = resolveRelativeStreamUrl(data.optString("hls", ""), baseUrl).ifBlank { null }
        val mp4Candidates = mutableListOf<Triple<String, String, Int>>()
        val videoOnlyCandidates = mutableListOf<AdaptiveCandidate>()
        val videoStreams = data.optJSONArray("videoStreams") ?: JSONArray()
        for (i in 0 until videoStreams.length()) {
            val s = videoStreams.optJSONObject(i) ?: continue
            val url = resolveRelativeStreamUrl(s.optString("url", ""), baseUrl)
            if (url.isBlank()) continue
            val label = s.optString("quality", "").ifBlank { "HD" }
            val codec = s.optString("codec", "") + " " + s.optString("mimeType", "")
            val codecScore = codecPriorityScore(codec)
            val height = parseQualityHeight(label)
            if (s.optBoolean("videoOnly", false)) {
                val mime = s.optString("mimeType", "")
                if (mime.contains("mp4", ignoreCase = true) || mime.contains("webm", ignoreCase = true) || mime.isBlank()) {
                    videoOnlyCandidates.add(AdaptiveCandidate(label, url, height, codecScore))
                }
            } else {
                mp4Candidates.add(Triple(label, url, height * 10 - codecScore))
            }
        }
        val mp4List = mp4Candidates
            .sortedByDescending { it.third }
            .map { it.first to it.second }
            .distinctBy { it.first to it.second }

        val audioStreams = data.optJSONArray("audioStreams") ?: JSONArray()
        var bestAudioUrl: String? = null
        for (i in 0 until audioStreams.length()) {
            val a = audioStreams.optJSONObject(i) ?: continue
            val aUrl = resolveRelativeStreamUrl(a.optString("url", ""), baseUrl)
            if (aUrl.isBlank()) continue
            val mime = a.optString("mimeType", "")
            if (mime.contains("mp4", ignoreCase = true) || mime.contains("m4a", ignoreCase = true)) {
                bestAudioUrl = aUrl
                break
            } else if (bestAudioUrl == null) {
                bestAudioUrl = aUrl
            }
        }

        val adaptiveList = selectBestAdaptiveStreams(videoOnlyCandidates, bestAudioUrl)

        if (hls == null && mp4List.isEmpty() && adaptiveList.isEmpty()) return null
        return YtStreamResult(
            videoId = videoId,
            title = data.optString("title", "YouTube Video"),
            author = data.optString("uploader", ""),
            hlsManifestUrl = hls,
            mp4Streams = mp4List,
            playabilityStatus = "OK",
            userAgent = HttpClientProvider.DEFAULT_USER_AGENT,
            adaptiveStreams = adaptiveList
        )
    }

    internal fun parseInvidiousResponse(
        videoId: String,
        rawJson: String,
        baseUrl: String
    ): YtStreamResult? {
        val data = JSONObject(rawJson)
        if (data.optString("error", "").isNotBlank() && !data.has("formatStreams") && !data.has("hlsUrl")) {
            return null
        }
        val hls = resolveRelativeStreamUrl(data.optString("hlsUrl", ""), baseUrl).ifBlank { null }
        val mp4Candidates = mutableListOf<Triple<String, String, Int>>()
        val formatStreams = data.optJSONArray("formatStreams") ?: JSONArray()
        for (i in 0 until formatStreams.length()) {
            val s = formatStreams.optJSONObject(i) ?: continue
            val url = resolveRelativeStreamUrl(s.optString("url", ""), baseUrl)
            if (url.isNotBlank()) {
                val label = s.optString("qualityLabel", "").ifBlank {
                    s.optString("resolution", "").ifBlank {
                        s.optString("quality", "360p")
                    }
                }
                val type = s.optString("type", "")
                val score = parseQualityHeight(label) * 10 - codecPriorityScore(type)
                mp4Candidates.add(Triple(label, url, score))
            }
        }
        val mp4List = mp4Candidates
            .sortedByDescending { it.third }
            .map { it.first to it.second }
            .distinctBy { it.first to it.second }

        val adaptiveFormats = data.optJSONArray("adaptiveFormats") ?: JSONArray()
        var bestAudioUrl: String? = null
        val adaptiveCandidates = mutableListOf<AdaptiveCandidate>()
        for (i in 0 until adaptiveFormats.length()) {
            val af = adaptiveFormats.optJSONObject(i) ?: continue
            val url = resolveRelativeStreamUrl(af.optString("url", ""), baseUrl)
            if (url.isBlank()) continue
            val type = af.optString("type", "")
            if (type.startsWith("audio/mp4", ignoreCase = true) ||
                (bestAudioUrl == null && type.startsWith("audio/", ignoreCase = true))
            ) {
                if (bestAudioUrl == null || type.startsWith("audio/mp4", ignoreCase = true)) {
                    bestAudioUrl = url
                }
            } else if (type.startsWith("video/mp4", ignoreCase = true) ||
                type.startsWith("video/webm", ignoreCase = true)
            ) {
                val label = af.optString("qualityLabel", "").ifBlank {
                    af.optString("resolution", "HD")
                }
                adaptiveCandidates.add(
                    AdaptiveCandidate(
                        label = label,
                        url = url,
                        height = parseQualityHeight(label),
                        codecScore = codecPriorityScore(type)
                    )
                )
            }
        }
        val adaptiveList = selectBestAdaptiveStreams(adaptiveCandidates, bestAudioUrl)

        if (hls == null && mp4List.isEmpty() && adaptiveList.isEmpty()) return null
        return YtStreamResult(
            videoId = videoId,
            title = data.optString("title", "YouTube Video"),
            author = data.optString("author", ""),
            hlsManifestUrl = hls,
            mp4Streams = mp4List,
            playabilityStatus = "OK",
            userAgent = HttpClientProvider.DEFAULT_USER_AGENT,
            adaptiveStreams = adaptiveList
        )
    }

    internal fun parseInnerTubeResponse(
        videoId: String,
        rawJson: String,
        userAgent: String? = null
    ): YtStreamResult? {
        val data = JSONObject(rawJson)
        val details = data.optJSONObject("videoDetails") ?: JSONObject()
        val streaming = data.optJSONObject("streamingData") ?: JSONObject()
        val hls = streaming.optString("hlsManifestUrl", "").ifBlank { null }

        val mp4Candidates = mutableListOf<Triple<String, String, Int>>()
        val formats = streaming.optJSONArray("formats") ?: JSONArray()
        for (i in 0 until formats.length()) {
            val f = formats.optJSONObject(i) ?: continue
            val fUrl = f.optString("url", "")
            if (fUrl.isNotBlank()) {
                val label = f.optString("qualityLabel", "").ifBlank {
                    f.optString("quality", "HD")
                }
                val mime = f.optString("mimeType", "")
                val score = parseQualityHeight(label) * 10 - codecPriorityScore(mime)
                mp4Candidates.add(Triple(label, fUrl, score))
            }
        }
        val mp4List = mp4Candidates
            .sortedByDescending { it.third }
            .map { it.first to it.second }
            .distinctBy { it.first to it.second }

        val adaptiveFormats = streaming.optJSONArray("adaptiveFormats") ?: JSONArray()
        var bestAudioUrl: String? = null
        val adaptiveCandidates = mutableListOf<AdaptiveCandidate>()
        for (i in 0 until adaptiveFormats.length()) {
            val af = adaptiveFormats.optJSONObject(i) ?: continue
            val afUrl = af.optString("url", "")
            if (afUrl.isBlank()) continue
            val mime = af.optString("mimeType", "")
            if (mime.startsWith("audio/mp4", ignoreCase = true) ||
                (bestAudioUrl == null && mime.startsWith("audio/", ignoreCase = true))
            ) {
                if (bestAudioUrl == null || mime.startsWith("audio/mp4", ignoreCase = true)) {
                    bestAudioUrl = afUrl
                }
            } else if (mime.startsWith("video/mp4", ignoreCase = true) ||
                mime.startsWith("video/webm", ignoreCase = true)
            ) {
                val label = af.optString("qualityLabel", "").ifBlank {
                    af.optString("quality", "HD")
                }
                adaptiveCandidates.add(
                    AdaptiveCandidate(
                        label = label,
                        url = afUrl,
                        height = parseQualityHeight(label),
                        codecScore = codecPriorityScore(mime)
                    )
                )
            }
        }
        val adaptiveList = selectBestAdaptiveStreams(adaptiveCandidates, bestAudioUrl)

        if (hls == null && mp4List.isEmpty() && adaptiveList.isEmpty()) return null
        return YtStreamResult(
            videoId = videoId,
            title = details.optString("title", "YouTube Video"),
            author = details.optString("author", ""),
            hlsManifestUrl = hls,
            mp4Streams = mp4List,
            playabilityStatus = data.optJSONObject("playabilityStatus")?.optString("status") ?: "OK",
            userAgent = userAgent,
            adaptiveStreams = adaptiveList
        )
    }

    fun extractVideoId(input: String): String? {
        val trimmed = input.trim()
        if (Regex("^[\\w-]{11}$").matches(trimmed)) return trimmed
        val match = Regex("(?:youtu\\.be/|v=|embed/|shorts/|live/)([\\w-]{11})").find(trimmed)
        return match?.groupValues?.getOrNull(1)
    }

    fun formatDuration(seconds: Int): String {
        if (seconds <= 0) return ""
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return if (h > 0) {
            "%d:%02d:%02d".format(h, m, s)
        } else {
            "%d:%02d".format(m, s)
        }
    }

    fun formatViewCount(views: Long): String {
        return when {
            views >= 1_000_000_000L -> "%.1fB views".format(views / 1_000_000_000.0)
            views >= 1_000_000L -> "%.1fM views".format(views / 1_000_000.0)
            views >= 1_000L -> "%.1fK views".format(views / 1_000.0)
            views > 0L -> "$views views"
            else -> ""
        }
    }

    fun formatTimeAgo(isoOrText: String): String {
        val trimmed = isoOrText.trim()
        if (trimmed.isEmpty()) return ""
        val parsedMillis = parseIsoTimestampMillis(trimmed) ?: return trimmed
        val diffSec = ((System.currentTimeMillis() - parsedMillis) / 1000L).coerceAtLeast(0L)
        return when {
            diffSec < 3600L -> "${(diffSec / 60L).coerceAtLeast(1L)}m ago"
            diffSec < 86_400L -> "${diffSec / 3600L}h ago"
            diffSec < 2_592_000L -> "${diffSec / 86_400L}d ago"
            diffSec < 31_536_000L -> "${diffSec / 2_592_000L}mo ago"
            else -> "${diffSec / 31_536_000L}y ago"
        }
    }

    private fun parseIsoTimestampMillis(raw: String): Long? {
        val normalized = raw.trim().replace(Regex("\\.(\\d{3})\\d+"), ".$1")
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX"
        )
        val utc = java.util.TimeZone.getTimeZone("UTC")
        for (pattern in patterns) {
            val parsed = runCatching {
                java.text.SimpleDateFormat(pattern, Locale.US).apply {
                    isLenient = false
                    timeZone = utc
                }.parse(normalized)?.time
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    private fun callDataApi(
        path: String,
        params: Map<String, String>,
        keys: List<String>
    ): JSONObject {
        var lastError = "YouTube API request failed"
        for (key in keys) {
            val qs = (params + ("key" to key)).entries.joinToString("&") { (k, v) ->
                "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
            }
            val conn = (URL("$YT_V3_BASE/$path?$qs").openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code in 200..299) return JSONObject(text)
            lastError = "HTTP $code: $text"
            if (code !in listOf(400, 403, 429)) break
        }
        throw IllegalStateException(lastError)
    }

    internal fun parseVideoArray(arr: JSONArray?, filterEmbeddable: Boolean = false): List<YtVideoItem> {
        if (arr == null) return emptyList()
        val list = mutableListOf<YtVideoItem>()
        for (i in 0 until arr.length()) {
            val v = arr.optJSONObject(i) ?: continue
            if (filterEmbeddable) {
                val embeddable = v.optJSONObject("status")?.optBoolean("embeddable", true) ?: true
                if (!embeddable) continue
            }
            val snippet = v.optJSONObject("snippet") ?: continue
            val id = v.optString("id", "").trim()
            if (id.isEmpty()) continue
            val thumbs = snippet.optJSONObject("thumbnails")
            val rawThumb = thumbs?.optJSONObject("maxres")?.optString("url")
                ?.ifBlank { null }
                ?: thumbs?.optJSONObject("standard")?.optString("url")?.ifBlank { null }
                ?: thumbs?.optJSONObject("high")?.optString("url")?.ifBlank { null }
                ?: thumbs?.optJSONObject("medium")?.optString("url")?.ifBlank { null }
                ?: thumbs?.optJSONObject("default")?.optString("url")
                ?: ""
            val thumb = normalizeThumbUrl(rawThumb, id)

            list.add(
                YtVideoItem(
                    id = id,
                    title = snippet.optString("title", "YouTube Video"),
                    channel = snippet.optString("channelTitle", ""),
                    thumb = thumb,
                    durationSec = parseIsoDuration(
                        v.optJSONObject("contentDetails")?.optString("duration").orEmpty()
                    ),
                    views = v.optJSONObject("statistics")?.optString("viewCount")?.toLongOrNull() ?: 0L,
                    isLive = snippet.optString("liveBroadcastContent") == "live",
                    publishedText = formatTimeAgo(snippet.optString("publishedAt", "")),
                    description = snippet.optString("description", "").trim()
                )
            )
        }
        return list
    }

    internal fun parseClockDuration(clock: String): Int {
        val parts = clock.trim().split(":").mapNotNull { it.toIntOrNull() }
        return when (parts.size) {
            2 -> parts[0] * 60 + parts[1]
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            else -> 0
        }
    }

    internal fun parseCompactViewCount(text: String): Long {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return 0L
        val compact = Regex("([\\d.]+)\\s*([KMB])", RegexOption.IGNORE_CASE).find(trimmed)
        if (compact != null) {
            val num = compact.groupValues[1].toDoubleOrNull() ?: return 0L
            return when (compact.groupValues[2].uppercase()) {
                "B" -> (num * 1_000_000_000).toLong()
                "M" -> (num * 1_000_000).toLong()
                "K" -> (num * 1_000).toLong()
                else -> num.toLong()
            }
        }
        return trimmed.filter { it.isDigit() }.toLongOrNull() ?: 0L
    }

    internal fun parseIsoDuration(iso: String): Int {
        val m = Regex("^P(?:(\\d+)D)?T?(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?$").find(iso) ?: return 0
        val d = m.groupValues[1].toIntOrNull() ?: 0
        val h = m.groupValues[2].toIntOrNull() ?: 0
        val min = m.groupValues[3].toIntOrNull() ?: 0
        val s = m.groupValues[4].toIntOrNull() ?: 0
        return d * 86400 + h * 3600 + min * 60 + s
    }
}
