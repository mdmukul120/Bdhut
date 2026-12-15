package com.example.data.repository

import android.net.Uri
import com.example.data.model.MovieCastMember
import com.example.data.model.MovieCategory
import com.example.data.model.MovieDetail
import com.example.data.model.MovieEpisode
import com.example.data.model.MovieHomeSection
import com.example.data.model.MovieItem
import com.example.data.model.MovieStream
import com.example.data.model.MovieSubtitle
import com.example.data.network.HttpClientProvider
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.net.URLEncoder

internal object MovieLinkBdParser {
    val BASE_URL: String get() = com.example.security.EndpointVault.mlbd_base()
    val HOME_URL: String get() = "$BASE_URL/api/home"
    val LIST_URL: String get() = "$BASE_URL/api/list"
    val SEARCH_URL: String get() = "$BASE_URL/api/search"
    val DETAIL_URL: String get() = "$BASE_URL/api/detail"
    val PLAY_URL: String get() = "$BASE_URL/api/play"

    private val LEADING_DECORATION_REGEX = Regex("""^[^\p{L}\p{N}]+""")
    private val YEAR_REGEX = Regex("""\b(19\d{2}|20\d{2})\b""")

    fun isRestrictedSection(title: String): Boolean {
        val low = title.lowercase()
        return low.contains("18+") ||
            low.contains("adult") ||
            low.contains("erotic") ||
            low.contains("porn")
    }

    fun buildPlayUrl(path: String, episode: Int? = null): String {
        val encodedPath = runCatching { URLEncoder.encode(path, "UTF-8") }.getOrDefault(path)
        return buildString {
            append("$PLAY_URL?path=$encodedPath&ui=compact&autoplay=1&accent=%23A3E635")
            if (episode != null && episode > 0) {
                append("&ep=$episode")
            }
        }
    }

    fun parseHomeSections(raw: String): List<MovieHomeSection> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        val root = runCatching { JSONObject(trimmed) }.getOrNull() ?: return emptyList()
        if (root.has("ok") && !root.optBoolean("ok", true)) return emptyList()

        val sectionsArr = root.optJSONArray("sections") ?: return emptyList()
        val out = mutableListOf<MovieHomeSection>()

        for (i in 0 until sectionsArr.length()) {
            val secObj = sectionsArr.optJSONObject(i) ?: continue
            val rawTitle = secObj.optStringAny("title", "label", "name").trim()
            if (rawTitle.isBlank() || isRestrictedSection(rawTitle)) continue

            val itemsArr = secObj.optJSONArray("items") ?: secObj.optJSONArray("movies") ?: continue
            val parsedItems = mutableListOf<MovieItem>()
            for (j in 0 until itemsArr.length()) {
                val itemObj = itemsArr.optJSONObject(j) ?: continue
                parseMovieItem(itemObj, sectionTitle = rawTitle, markNew = i <= 1)?.let { parsedItems.add(it) }
            }
            if (parsedItems.isEmpty()) continue

            val cleanTitle = cleanSectionTitle(rawTitle)
            val category = mapSectionTitleToCategory(cleanTitle)
            val sortedItems = if (cleanTitle.contains("top 10", ignoreCase = true)) {
                parsedItems.distinctBy { it.id }
            } else {
                sortMoviesNewestFirst(parsedItems.distinctBy { it.id })
            }

            val key = cleanTitle.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
                .ifBlank { "section_$i" }

            out.add(
                MovieHomeSection(
                    key = "mlbd_$key",
                    title = cleanTitle,
                    subtitle = buildSectionSubtitle(cleanTitle, sortedItems.size),
                    category = category,
                    items = sortedItems
                )
            )
        }
        return out
    }

    fun parseListPayload(raw: String, sectionTitle: String? = null): List<MovieItem> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        val parsed = runCatching { JSONTokener(trimmed).nextValue() }.getOrNull() ?: return emptyList()
        val arr = when (parsed) {
            is JSONArray -> parsed
            is JSONObject -> {
                if (parsed.has("ok") && !parsed.optBoolean("ok", true)) return emptyList()
                parsed.optJSONArray("items")
                    ?: parsed.optJSONArray("results")
                    ?: parsed.optJSONArray("all")
                    ?: parsed.optJSONArray("movies")
                    ?: parsed.optJSONArray("data")
                    ?: JSONArray()
            }
            else -> JSONArray()
        }

        val items = mutableListOf<MovieItem>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            parseMovieItem(obj, sectionTitle = sectionTitle)?.let { items.add(it) }
        }
        return sortMoviesNewestFirst(items.distinctBy { it.id })
    }

    fun parseMovieItem(
        obj: JSONObject,
        sectionTitle: String? = null,
        markNew: Boolean = false
    ): MovieItem? {
        val path = obj.optStringAny("path").ifBlank { null }
        val id = obj.optStringAny("id", "_id")
            .ifBlank { path?.substringAfterLast('/')?.trim().orEmpty() }
            .ifBlank { return null }
        val rawTitle = sanitizeTitle(obj.optStringAny("title", "name")).ifBlank { "Untitled" }
        val yearFromField = obj.optStringAny("year").take(4).takeIf { it.all(Char::isDigit) && it.length == 4 }.orEmpty()
        val yearFromTitle = YEAR_REGEX.find(rawTitle)?.groupValues?.getOrNull(1).orEmpty()
        val year = yearFromField.ifBlank { yearFromTitle }

        val typeRaw = obj.optStringAny("type").lowercase().ifBlank {
            when {
                path?.contains("/series", true) == true -> "series"
                path?.contains("/anime", true) == true -> "anime"
                else -> "movie"
            }
        }
        val normalizedType = if (typeRaw == "series" || typeRaw == "anime" || typeRaw == "serial") "serial" else "movie"

        val posterUrl = normalizeUrl(obj.optStringAny("poster", "posterUrl", "image"))
        val rating = parseRating(obj.opt("rating"))
        val langs = sanitizeLanguages(obj.optStringAny("langs", "language", "lang"))
        val quality = sanitizeQuality(obj.optStringAny("quality", "resolution"))
        val note = sanitizeBadgeNote(obj.optStringAny("note"))
        val releaseDate = sanitizeReleaseDate(obj.optStringAny("releaseDate", "released")) ?: year
        val ts = obj.optLong("ts", 0L)

        val genres = mutableListOf<String>()
        if (typeRaw == "anime") genres.add("Anime")
        if (sectionTitle?.contains("drama", true) == true) genres.add("Drama")
        if (sectionTitle?.contains("animation", true) == true) genres.add("Animation")

        val lowCheck = "$rawTitle ${genres.joinToString(" ")} ${sectionTitle.orEmpty()}".lowercase()
        if (lowCheck.contains("18+ adult") || lowCheck.contains("erotic") || lowCheck.contains("porn")) {
            return null
        }

        val streams = emptyList<MovieStream>()

        val derivedCategory = buildList {
            if (!sectionTitle.isNullOrBlank()) add(cleanSectionTitle(sectionTitle))
            if (typeRaw == "anime") add("Anime")
        }.distinct().joinToString(" • ").ifBlank { null }

        return MovieItem(
            id = id,
            title = rawTitle,
            originalTitle = null,
            year = year,
            posterUrl = posterUrl,
            releaseDate = releaseDate,
            rating = rating,
            onlineRating = rating,
            language = langs,
            category = derivedCategory,
            genres = genres.distinct(),
            type = normalizedType,
            description = note,
            streams = streams,
            quality = quality,
            badgeNote = note,
            path = path,
            timestamp = ts,
            isNew = markNew || (note?.contains("added", true) == true) || ts > 0L
        )
    }

    fun parseDetailPayload(movieId: String, raw: String): MovieDetail {
        val root = JSONObject(raw.trim())
        if (root.has("ok") && !root.optBoolean("ok", true)) {
            throw IllegalStateException(root.optString("error", "Could not load movie details"))
        }

        val title = sanitizeTitle(root.optStringAny("title", "name")).ifBlank { "Movie" }
        val yearFromField = root.optStringAny("year").take(4).takeIf { it.all(Char::isDigit) && it.length == 4 }.orEmpty()
        val year = yearFromField.ifBlank { YEAR_REGEX.find(title)?.groupValues?.getOrNull(1).orEmpty() }
        val path = root.optStringAny("path").ifBlank { null }

        val metaObj = root.optJSONObject("meta")
        val rating = parseRating(metaObj?.opt("imdb") ?: root.opt("rating"))
        val quality = sanitizeQuality(
            metaObj?.optStringAny("resolution", "quality")?.ifBlank { null }
                ?: root.optStringAny("quality").ifBlank { null }
        )
        val languages = sanitizeLanguages(
            metaObj?.optStringAny("language", "langs")?.ifBlank { null }
                ?: root.optJSONObject("stream")?.optStringAny("langs")?.ifBlank { null }
        )
        val releaseInfo = sanitizeReleaseDate(metaObj?.optStringAny("released")?.ifBlank { null })

        val genres = mutableListOf<String>()
        val genresArr = root.optJSONArray("genres")
        if (genresArr != null) {
            for (i in 0 until genresArr.length()) {
                val g = stripBoilerplate(genresArr.optString(i, "")).trim()
                if (g.isNotBlank() && g.length <= 28) genres.add(g)
            }
        }
        if (genres.isEmpty()) {
            stripBoilerplate(metaObj?.optStringAny("genre")).split(",")
                .map { it.trim() }
                .filter { it.isNotBlank() && it.length <= 28 }
                .let { genres.addAll(it) }
        }

        val posterUrl = normalizeUrl(root.optStringAny("poster"))
        val screenshots = mutableListOf<String>()
        val ssArr = root.optJSONArray("screenshots")
        if (ssArr != null) {
            for (i in 0 until ssArr.length()) {
                normalizeUrl(ssArr.optString(i, ""))?.let { screenshots.add(it) }
            }
        }
        val backdropUrl = screenshots.firstOrNull() ?: posterUrl

        val castList = mutableListOf<MovieCastMember>()
        val castArr = root.optJSONArray("cast")
        if (castArr != null) {
            for (i in 0 until castArr.length()) {
                val c = castArr.optJSONObject(i) ?: continue
                val name = stripBoilerplate(c.optStringAny("name")).take(48).ifBlank { continue }
                val character = stripBoilerplate(c.optStringAny("character")).take(48).ifBlank { null }
                val photo = normalizeUrl(c.optStringAny("photo"))
                castList.add(MovieCastMember(name = name, character = character, photoUrl = photo))
            }
        }

        val streamObj = root.optJSONObject("stream")
        val hlsPool = mutableListOf<String>()
        val poolArr = streamObj?.optJSONArray("hlsPool")
        if (poolArr != null) {
            for (i in 0 until poolArr.length()) {
                val host = poolArr.optString(i, "").trim().trimEnd('/')
                if (host.startsWith("http")) hlsPool.add(host)
            }
        }

        val streams = mutableListOf<MovieStream>()
        val masterUrl = streamObj?.optStringAny("master")?.ifBlank { null }
        if (masterUrl != null && masterUrl.startsWith("http")) {
            val resLabel = quality
                ?.substringBefore('|')
                ?.substringBefore('•')
                ?.trim()
                ?.takeIf { it.isNotBlank() } ?: "HD"
            streams.add(
                MovieStream(
                    label = "Fast Stream • $resLabel (HLS)",
                    url = masterUrl,
                    userAgent = HttpClientProvider.DEFAULT_USER_AGENT,
                    isWebEmbed = false,
                    streamType = "hls"
                )
            )
            // Add alternate CDN mirrors from hlsPool
            val masterHost = runCatching {
                val uri = Uri.parse(masterUrl)
                "${uri.scheme}://${uri.authority}"
            }.getOrNull()
            hlsPool.filter { !it.equals(masterHost, ignoreCase = true) }.forEachIndexed { idx, mirrorHost ->
                if (masterHost != null && masterUrl.startsWith(masterHost)) {
                    val mirroredUrl = mirrorHost + masterUrl.removePrefix(masterHost)
                    streams.add(
                        MovieStream(
                            label = "Mirror CDN ${idx + 1} (HLS)",
                            url = mirroredUrl,
                            userAgent = HttpClientProvider.DEFAULT_USER_AGENT,
                            isWebEmbed = false,
                            streamType = "hls"
                        )
                    )
                }
            }
        }

        val mp4Url = streamObj?.optStringAny("mp4")?.ifBlank { null }
        if (mp4Url != null && mp4Url.startsWith("http")) {
            streams.add(
                MovieStream(
                    label = "Direct MP4 Stream",
                    url = mp4Url,
                    userAgent = HttpClientProvider.DEFAULT_USER_AGENT,
                    isWebEmbed = false,
                    streamType = "mp4"
                )
            )
        }

        val episodes = mutableListOf<MovieEpisode>()
        val streamEpArr = streamObj?.optJSONArray("episodes")
        if (streamEpArr != null && streamEpArr.length() > 0) {
            for (i in 0 until streamEpArr.length()) {
                val epObj = streamEpArr.optJSONObject(i) ?: continue
                val num = epObj.optInt("number", i + 1)
                val label = sanitizeEpisodeLabel(epObj.optStringAny("label", "title"), num)
                val epMaster = epObj.optStringAny("master").ifBlank { null }
                val epStreams = mutableListOf<MovieStream>()
                if (epMaster != null && epMaster.startsWith("http")) {
                    epStreams.addAll(buildMirroredHlsStreams(epMaster, "$label • Fast HLS", hlsPool))
                }
                if (epStreams.isNotEmpty()) {
                    episodes.add(MovieEpisode(number = num, title = label, streams = epStreams))
                }
            }
        }

        // If it's a series and main stream list is empty, attach first episode streams so Play Now works instantly
        if (streams.isEmpty() && episodes.isNotEmpty()) {
            streams.addAll(episodes.first().streams)
        }

        val relatedList = mutableListOf<MovieItem>()
        val relArr = root.optJSONArray("related")
        if (relArr != null) {
            for (i in 0 until relArr.length()) {
                val relObj = relArr.optJSONObject(i) ?: continue
                parseMovieItem(relObj, sectionTitle = "Related")?.let { relatedList.add(it) }
            }
        }

        val storyline = sanitizeStoryline(root.optStringAny("storyline", "overview", "description"))
        val subtitles = parseDetailSubtitles(root, streamObj)

        return MovieDetail(
            id = movieId,
            title = title,
            overview = storyline,
            year = year,
            runtime = releaseInfo.orEmpty(),
            genres = genres.distinct(),
            posterUrl = posterUrl,
            backdropUrl = backdropUrl,
            rating = rating,
            streams = streams.distinctBy { it.url },
            quality = quality,
            languages = languages,
            releaseInfo = releaseInfo,
            screenshots = screenshots,
            cast = castList,
            episodes = episodes,
            subtitles = subtitles,
            related = sortMoviesNewestFirst(relatedList.distinctBy { it.id })
        )
    }

    private fun parseDetailSubtitles(root: JSONObject, streamObj: JSONObject?): List<MovieSubtitle> {
        val out = mutableListOf<MovieSubtitle>()
        val arrays = listOfNotNull(
            streamObj?.optJSONArray("subtitles"),
            streamObj?.optJSONArray("subs"),
            root.optJSONArray("subtitles"),
            root.optJSONArray("subs")
        )
        arrays.forEach { arr ->
            for (i in 0 until arr.length()) {
                when (val entry = arr.opt(i)) {
                    is JSONObject -> {
                        val url = normalizeUrl(entry.optStringAny("url", "src", "file", "link")) ?: continue
                        if (!url.startsWith("http", true)) continue
                        val label = stripBoilerplate(entry.optStringAny("label", "lang", "language", "name"))
                            .ifBlank { "Subtitle ${out.size + 1}" }
                        val langCode = entry.optStringAny("srclang", "code", "lang").take(8).ifBlank { guessSubtitleLang(label) }
                        val mime = if (url.contains(".srt", true)) "application/x-subrip" else "text/vtt"
                        out.add(MovieSubtitle(label = label, url = url, language = langCode, mimeType = mime))
                    }
                    is String -> {
                        val url = normalizeUrl(entry) ?: continue
                        if (!url.startsWith("http", true)) continue
                        val mime = if (url.contains(".srt", true)) "application/x-subrip" else "text/vtt"
                        out.add(MovieSubtitle(label = "Subtitle ${out.size + 1}", url = url, language = "en", mimeType = mime))
                    }
                }
            }
        }
        return out.distinctBy { it.url }
    }

    private fun guessSubtitleLang(label: String): String {
        val low = label.lowercase()
        return when {
            low.contains("bangla") || low.contains("bengali") -> "bn"
            low.contains("hindi") -> "hi"
            low.contains("spanish") -> "es"
            low.contains("arabic") -> "ar"
            low.contains("korean") -> "ko"
            low.contains("japanese") -> "ja"
            else -> "en"
        }
    }

    private fun buildMirroredHlsStreams(
        masterUrl: String,
        primaryLabel: String,
        hlsPool: List<String> = listOf(
            "https://hls.newcdn.autos",
            "https://hls.newcdn.site",
            "https://mlbd-hls.edge-delivery.workers.dev"
        )
    ): List<MovieStream> {
        val list = mutableListOf(
            MovieStream(
                label = primaryLabel,
                url = masterUrl,
                userAgent = HttpClientProvider.DEFAULT_USER_AGENT,
                isWebEmbed = false,
                streamType = "hls"
            )
        )
        val masterHost = runCatching {
            val uri = Uri.parse(masterUrl)
            "${uri.scheme}://${uri.authority}"
        }.getOrNull()
        if (masterHost != null && masterUrl.startsWith(masterHost)) {
            hlsPool.filter { !it.equals(masterHost, ignoreCase = true) }.forEachIndexed { idx, mirrorHost ->
                list.add(
                    MovieStream(
                        label = "Mirror CDN ${idx + 1} (HLS)",
                        url = mirrorHost.trimEnd('/') + masterUrl.removePrefix(masterHost),
                        userAgent = HttpClientProvider.DEFAULT_USER_AGENT,
                        isWebEmbed = false,
                        streamType = "hls"
                    )
                )
            }
        }
        return list.distinctBy { it.url }
    }

    data class PlayHtmlResult(
        val streams: List<MovieStream>,
        val episodes: List<MovieEpisode>,
        val subtitles: List<MovieSubtitle>
    )

    fun parsePlayHtmlForStreams(html: String): Pair<List<MovieStream>, List<MovieEpisode>> {
        val full = parsePlayHtmlFull(html)
        return full.streams to full.episodes
    }

    fun parsePlayHtmlFull(html: String): PlayHtmlResult {
        if (html.isBlank()) return PlayHtmlResult(emptyList(), emptyList(), emptyList())
        val streams = mutableListOf<MovieStream>()
        val episodes = mutableListOf<MovieEpisode>()
        val subtitles = mutableListOf<MovieSubtitle>()

        val primaryRegex = Regex("""(?:var\s+\w+\s*,\s*)*\bU\s*=\s*["'](https?://[^"']+)["']""")
        val genericStreamRegex = Regex("""(?:master|hls|src|file|mp4|streamUrl)\s*[:=]\s*["'](https?://[^"']+)["']""", RegexOption.IGNORE_CASE)

        fun isSubtitleUrl(url: String): Boolean {
            val low = url.lowercase()
            return low.contains("/vsub/") || low.endsWith(".vtt") || low.endsWith(".srt")
        }

        fun isNonVideoAsset(url: String): Boolean {
            val low = url.lowercase()
            return isSubtitleUrl(url) ||
                low.contains("jsdelivr") ||
                low.contains("hls.min.js") ||
                low.endsWith(".jpg") ||
                low.endsWith(".jpeg") ||
                low.endsWith(".png") ||
                low.endsWith(".webp") ||
                low.endsWith(".js") ||
                low.endsWith(".css")
        }

        primaryRegex.findAll(html).forEach { match ->
            val u = match.groupValues[1].trim()
            if (u.startsWith("http") && !isNonVideoAsset(u)) {
                val isMp4 = u.lowercase().contains(".mp4")
                if (isMp4) {
                    streams.add(
                        MovieStream(
                            label = "Direct MP4 Stream",
                            url = u,
                            userAgent = HttpClientProvider.DEFAULT_USER_AGENT,
                            isWebEmbed = false,
                            streamType = "mp4"
                        )
                    )
                } else {
                    streams.addAll(buildMirroredHlsStreams(u, "Fast Stream • HD (HLS)"))
                }
            }
        }

        genericStreamRegex.findAll(html).forEach { match ->
            val u = match.groupValues[1].trim()
            if (u.startsWith("http") && !isNonVideoAsset(u) && streams.none { it.url == u }) {
                val isMp4 = u.lowercase().contains(".mp4")
                if (isMp4) {
                    streams.add(
                        MovieStream(
                            label = "Direct MP4 Stream",
                            url = u,
                            userAgent = HttpClientProvider.DEFAULT_USER_AGENT,
                            isWebEmbed = false,
                            streamType = "mp4"
                        )
                    )
                } else {
                    streams.addAll(buildMirroredHlsStreams(u, "Stream • HD (HLS)"))
                }
            }
        }

        val optionRegex = Regex("""<option[^>]*value=["'](https?://[^"']+)["'][^>]*>([^<]+)</option>""", RegexOption.IGNORE_CASE)
        var epIdx = 1
        optionRegex.findAll(html).forEach { match ->
            val u = match.groupValues[1].trim()
            val label = stripBoilerplate(match.groupValues[2]).ifBlank { match.groupValues[2].trim() }
            if (u.startsWith("http")) {
                if (isSubtitleUrl(u)) {
                    val mime = if (u.lowercase().endsWith(".srt")) "application/x-subrip" else "text/vtt"
                    subtitles.add(
                        MovieSubtitle(
                            label = label.ifBlank { "Subtitle ${subtitles.size + 1}" },
                            url = u,
                            language = guessSubtitleLang(label),
                            mimeType = mime
                        )
                    )
                } else if (!isNonVideoAsset(u)) {
                    val epStreams = if (u.lowercase().contains(".mp4")) {
                        listOf(
                            MovieStream(
                                label = "$label • MP4",
                                url = u,
                                userAgent = HttpClientProvider.DEFAULT_USER_AGENT,
                                isWebEmbed = false,
                                streamType = "mp4"
                            )
                        )
                    } else {
                        buildMirroredHlsStreams(u, "$label • Direct HLS")
                    }
                    episodes.add(MovieEpisode(number = epIdx++, title = label, streams = epStreams))
                }
            }
        }

        val trackRegex = Regex("""<track[^>]*src=["'](https?://[^"']+)["'][^>]*>""", RegexOption.IGNORE_CASE)
        trackRegex.findAll(html).forEach { match ->
            val tag = match.groupValues[0]
            val u = match.groupValues[1].trim()
            val label = Regex("""label=["']([^"']+)["']""", RegexOption.IGNORE_CASE).find(tag)?.groupValues?.get(1)?.trim()
                ?: "Subtitle ${subtitles.size + 1}"
            val srclang = Regex("""srclang=["']([^"']+)["']""", RegexOption.IGNORE_CASE).find(tag)?.groupValues?.get(1)?.trim()
                ?: guessSubtitleLang(label)
            val mime = if (u.lowercase().endsWith(".srt")) "application/x-subrip" else "text/vtt"
            if (u.startsWith("http") && subtitles.none { it.url == u }) {
                subtitles.add(MovieSubtitle(label = label, url = u, language = srclang, mimeType = mime))
            }
        }

        if (streams.isEmpty() && episodes.isNotEmpty()) {
            streams.addAll(episodes.first().streams)
        }
        return PlayHtmlResult(
            streams = streams.distinctBy { it.url },
            episodes = episodes,
            subtitles = subtitles.distinctBy { it.url }
        )
    }

    fun sortMoviesNewestFirst(items: List<MovieItem>): List<MovieItem> {
        return items.sortedWith(
            compareByDescending<MovieItem> { it.timestamp }
                .thenByDescending { parseSortableYear(it.year, it.releaseDate) }
                .thenByDescending { if (it.isNew) 1 else 0 }
                .thenByDescending { if (it.onlineRating > 0) it.onlineRating else it.rating }
        )
    }

    private fun parseSortableYear(year: String, releaseDate: String): Int {
        val y = year.trim().take(4).toIntOrNull()
        if (y != null && y in 1900..2100) return y * 10_000 + parseMonthDay(releaseDate)
        val r = YEAR_REGEX.find(releaseDate)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        return r * 10_000 + parseMonthDay(releaseDate)
    }

    private fun parseMonthDay(releaseDate: String): Int {
        val m = Regex("""\b(\d{4})-(\d{2})-(\d{2})\b""").find(releaseDate) ?: return 0
        val month = m.groupValues[2].toIntOrNull() ?: 0
        val day = m.groupValues[3].toIntOrNull() ?: 0
        return month * 100 + day
    }

    private fun cleanSectionTitle(raw: String): String {
        val stripped = LEADING_DECORATION_REGEX.replace(raw.trim(), "").trim()
        return stripped.ifBlank { raw.trim() }
    }

    private fun mapSectionTitleToCategory(title: String): MovieCategory? {
        val low = title.lowercase()
        return when {
            low.contains("24 hour") || low.contains("new & popular") || low.contains("recently updated") ->
                MovieCategory.NEW_RELEASES
            low.contains("top 10") -> MovieCategory.TOP_10
            low.contains("south indian") -> MovieCategory.SOUTH_INDIAN
            low.contains("k/j/c drama") || low.contains("drama") -> MovieCategory.K_DRAMA
            low.contains("anime") -> MovieCategory.ANIME
            low.contains("animation") || low.contains("cartoon") -> MovieCategory.CARTOONS
            low.contains("bollywood series") -> MovieCategory.BOLLYWOOD_SERIES
            low.contains("hollywood series") -> MovieCategory.HOLLYWOOD_SERIES
            low.contains("bollywood") -> MovieCategory.BOLLYWOOD
            low.contains("hollywood") -> MovieCategory.HOLLYWOOD
            low.contains("bangla") -> MovieCategory.BANGLA
            low.contains("series") -> MovieCategory.SERIALS
            low.contains("movies") -> MovieCategory.ALL
            else -> null
        }
    }

    private fun buildSectionSubtitle(title: String, count: Int): String {
        val low = title.lowercase()
        return when {
            low.contains("24 hour") -> "Freshly added today • $count titles"
            low.contains("top 10") -> "Trending hits this week"
            low.contains("recently") -> "Latest updated releases • $count"
            low.contains("upcoming") -> "Coming soon"
            else -> "$count titles • Newest first"
        }
    }

    private fun parseRating(raw: Any?): Double {
        return when (raw) {
            is Number -> raw.toDouble().let { if (it.isNaN()) 0.0 else it }
            is String -> {
                val cleaned = raw.trim().substringBefore('/').trim()
                cleaned.toDoubleOrNull() ?: 0.0
            }
            else -> 0.0
        }
    }

    private val BOILERPLATE_CUT_MARKERS = listOf(
        "movielinkbd",
        "community verdict",
        "watch online",
        "download links",
        "episode-wise links",
        "download your favorite",
        "also download",
        "unlimited downloads",
        "screenshots",
        "preview ",
        "resources ",
        "complete series",
        "zip file",
        "এই কনটেন্ট কেমন",
        "মতামত জানান",
        "পরামর্শ দিয়েছেন",
        "অবশ্যই দেখুন",
        "ভালো লেগেছে",
        "সম্পূর্ণ ফ্রি",
        "আনজিপ",
        "ডাউনলোড",
        "ads ছাড়াই",
        "ready হচ্ছে",
        "oldest first",
        "highly recommended"
    )

    private val HTML_TAG_REGEX = Regex("""<[^>]+>""")
    private val MULTI_SPACE_REGEX = Regex("""\s+""")
    private val QUALITY_TOKEN_REGEX = Regex(
        """\b(4K|2160p|1080p|720p|480p|360p|WEB-DL|WEBRip|HDRip|BluRay|BRRip|HDTC|HDCAM|CAM|HEVC|x264|x265|10bit|HD)\b""",
        RegexOption.IGNORE_CASE
    )
    private val DATE_TOKEN_REGEX = Regex("""\b(\d{4}-\d{2}-\d{2}|\d{1,2}\s+[A-Za-z]{3,9}\s+\d{4}|(?:19|20)\d{2})\b""")

    private fun stripBoilerplate(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        var text = HTML_TAG_REGEX.replace(raw, " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
        text = MULTI_SPACE_REGEX.replace(text, " ").trim()
        if (text.isBlank()) return ""

        val lower = text.lowercase()
        var cutIdx = text.length
        for (marker in BOILERPLATE_CUT_MARKERS) {
            val idx = lower.indexOf(marker)
            if (idx >= 0 && idx < cutIdx) {
                cutIdx = idx
            }
        }
        return text.substring(0, cutIdx).trim().trimEnd('|', '-', '•', ':', ',')
    }

    private fun sanitizeTitle(raw: String?): String {
        val stripped = stripBoilerplate(raw)
        if (stripped.isNotBlank()) return stripped
        return HTML_TAG_REGEX.replace(raw.orEmpty(), " ")
            .let { MULTI_SPACE_REGEX.replace(it, " ").trim() }
            .take(80)
    }

    private fun sanitizeQuality(raw: String?): String? {
        val stripped = stripBoilerplate(raw)
        if (stripped.isBlank()) return null
        val tokens = QUALITY_TOKEN_REGEX.findAll(stripped)
            .map { it.value }
            .distinctBy { it.lowercase() }
            .take(3)
            .toList()
        if (tokens.isNotEmpty()) {
            return tokens.joinToString(" | ")
        }
        return stripped.takeIf { it.length <= 24 && !it.contains("?") && !it.contains("।") }
    }

    private fun sanitizeLanguages(raw: String?): String? {
        val stripped = stripBoilerplate(raw)
        if (stripped.isBlank()) return null
        val parts = stripped.split(',', '|', '/')
            .map { it.trim() }
            .filter { it.isNotBlank() && it.length <= 24 }
            .distinct()
            .take(3)
        if (parts.isEmpty()) return null
        val joined = parts.joinToString(", ")
        return joined.takeIf { it.length <= 48 }
    }

    private fun sanitizeReleaseDate(raw: String?): String? {
        val stripped = stripBoilerplate(raw)
        if (stripped.isBlank()) return null
        if (stripped.length <= 24 && !stripped.contains("?") && !stripped.contains("।")) {
            return stripped
        }
        return DATE_TOKEN_REGEX.find(stripped)?.value
    }

    private fun sanitizeBadgeNote(raw: String?): String? {
        val stripped = stripBoilerplate(raw)
        return stripped.takeIf { it.isNotBlank() && it.length <= 24 }
    }

    private fun sanitizeEpisodeLabel(raw: String?, number: Int): String {
        val stripped = stripBoilerplate(raw)
        val clean = stripped.takeIf { it.isNotBlank() && it.length <= 36 }
        return clean ?: "Episode $number"
    }

    private fun sanitizeStoryline(raw: String?): String {
        val stripped = stripBoilerplate(raw)
        return stripped.takeIf { it.isNotBlank() } ?: ""
    }

    private fun normalizeUrl(raw: String?): String? {
        val clean = raw?.trim().orEmpty()
        if (clean.isBlank() || clean.equals("null", true)) return null
        return when {
            clean.startsWith("https://", true) -> clean
            clean.startsWith("http://", true) -> "https://${clean.removePrefix("http://")}"
            clean.startsWith("//") -> "https:$clean"
            clean.startsWith("/") -> "$BASE_URL$clean"
            else -> clean
        }
    }
}
