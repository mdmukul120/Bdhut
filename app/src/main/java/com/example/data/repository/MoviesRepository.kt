package com.example.data.repository

import com.example.data.model.MovieCategory
import com.example.data.model.MovieDetail
import com.example.data.model.MovieHomeSection
import com.example.data.model.MovieItem
import com.example.data.model.MovieStream
import com.example.data.network.HttpClientProvider
import com.example.data.network.M3uParser
import com.example.security.EndpointVault
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

class MoviesRepository {
    companion object {
        private val ELOCHKA_BASE get() = EndpointVault.elochka_base()
        val ELOCHKA_CATALOG_URL get() = "$ELOCHKA_BASE/catalog"
        val ELOCHKA_BOLLYWOOD_URL get() = "$ELOCHKA_BASE/catalog/bollywood"
        val ELOCHKA_HOLLYWOOD_URL get() = "$ELOCHKA_BASE/catalog/hollywood"
        val ELOCHKA_SERIALS_URL get() = "$ELOCHKA_BASE/catalog/serials"
        val ELOCHKA_SEARCH_URL get() = "$ELOCHKA_BASE/new-search/movies"
        val ELOCHKA_MOVIE_DETAIL_URL get() = "$ELOCHKA_BASE/movies"

        private val ELOCHKA_HEADERS get() = mapOf(
            "Accept" to "application/json, text/plain, */*",
            "Origin" to EndpointVault.elochka_origin(),
            "Referer" to EndpointVault.elochka_ref()
        )

        private val CTG_SITE_BASE get() = EndpointVault.ctg_site()
        private val CTG_BASE_URL get() = "$CTG_SITE_BASE/api"
        private val CTG_LATEST_MOVIES_URL get() =
            "$CTG_BASE_URL/movies?library=1&fields=id,title,original_title,year,poster_path,release_date,rating,online_rating&sort=createdAt&sort_order=DESC"

        private val CTG_HEADERS get() = mapOf(
            "Referer" to "$CTG_SITE_BASE/",
            "Origin" to CTG_SITE_BASE
        )

        private const val SECTION_POPULAR = 22
        private const val SECTION_LATEST = 4
        private const val SECTION_BOLLYWOOD = 15
        private const val SECTION_HOLLYWOOD = 16
        private const val SECTION_BOLLYWOOD_SERIES = 19
        private const val SECTION_HOLLYWOOD_SERIES = 20
        private const val SECTION_CARTOONS = 21
        private const val SECTION_EXCLUDED_ADULT = 25

        private val IMAGE_EXTENSIONS = listOf(".png", ".jpg", ".jpeg", ".webp", ".svg", ".gif", ".ico")
        private val VIDEO_EXTENSIONS = listOf(".m3u8", ".mp4", ".mkv", ".webm", ".ts", ".mov", ".avi")
    }

    private val cachedMoviesById = ConcurrentHashMap<String, MovieItem>()
    @Volatile
    private var cachedSections: Map<Int, List<MovieItem>> = emptyMap()
    @Volatile
    private var cachedMlbdSections: List<MovieHomeSection> = emptyList()

    suspend fun fetchMovieHomeShelves(forceRefresh: Boolean = false): List<MovieHomeSection> = coroutineScope {
        val mlbdJob = async { fetchAndCacheMlbdHomeSections(forceRefresh) }
        val elochkaJob = async {
            if (forceRefresh || cachedSections.isEmpty()) fetchAndCacheCatalogSections() else cachedSections
        }
        val banglaJob = async {
            runCatching {
                fetchMlbdSectionList("lang-bangla", page = 1) +
                    fetchElochkaPaged("$ELOCHKA_SEARCH_URL?title=Bangla&page=1&limit=16")
            }.getOrDefault(emptyList())
        }
        val bollywoodMlbdJob = async {
            runCatching { fetchMlbdSectionList("bollywood", page = 1) }.getOrDefault(emptyList())
        }
        val englishMlbdJob = async {
            runCatching { fetchMlbdSectionList("lang-english", page = 1) }.getOrDefault(emptyList())
        }

        val mlbdSections = mlbdJob.await()
        val elochka = elochkaJob.await()
        val banglaExtra = banglaJob.await()
        val bollywoodMlbd = bollywoodMlbdJob.await()
        val englishMlbd = englishMlbdJob.await()

        val allPool = (mlbdSections.flatMap { it.items } +
            elochka.values.flatten() +
            banglaExtra + bollywoodMlbd + englishMlbd)
            .distinctBy { it.id }
        allPool.forEach { cachedMoviesById[it.id] = it }

        fun findMlbd(vararg keywords: String): List<MovieItem> {
            return mlbdSections
                .filter { sec -> keywords.any { kw -> sec.title.contains(kw, ignoreCase = true) } }
                .flatMap { it.items }
        }

        fun buildShelf(
            key: String,
            title: String,
            subtitle: String,
            category: MovieCategory?,
            primary: List<MovieItem>,
            secondary: List<MovieItem> = emptyList(),
            preserveRank: Boolean = false
        ): MovieHomeSection? {
            val combined = deduplicateMoviesPreferNewest(primary + secondary)
            if (combined.isEmpty()) return null
            val ordered = if (preserveRank) combined else MovieLinkBdParser.sortMoviesNewestFirst(combined)
            return MovieHomeSection(
                key = key,
                title = title,
                subtitle = subtitle,
                category = category,
                items = ordered.take(24)
            )
        }

        val shelves = buildList {
            buildShelf(
                key = "shelf_24h_new",
                title = "Fresh Releases & Last 24h",
                subtitle = "Newest drops added first",
                category = MovieCategory.NEW_RELEASES,
                primary = findMlbd("24 hour", "new & popular", "recently"),
                secondary = elochka[SECTION_POPULAR].orEmpty() + elochka[SECTION_LATEST].orEmpty()
            )?.let(::add)

            buildShelf(
                key = "shelf_top10",
                title = "Top 10 Trending",
                subtitle = "Most watched this week",
                category = MovieCategory.TOP_10,
                primary = findMlbd("top 10"),
                preserveRank = true
            )?.let(::add)

            buildShelf(
                key = "shelf_bangla",
                title = "Bangla Cinema & Originals",
                subtitle = "Bangla movies, natok & dubbed hits",
                category = MovieCategory.BANGLA,
                primary = banglaExtra,
                secondary = allPool.filter { matchesMovieCategory(it, MovieCategory.BANGLA) }
            )?.let(::add)

            buildShelf(
                key = "shelf_bollywood",
                title = "Bollywood Box Office",
                subtitle = "Newest Hindi blockbusters",
                category = MovieCategory.BOLLYWOOD,
                primary = bollywoodMlbd,
                secondary = elochka[SECTION_BOLLYWOOD].orEmpty()
            )?.let(::add)

            buildShelf(
                key = "shelf_hollywood",
                title = "Hollywood Premieres",
                subtitle = "English & Dual Audio cinema",
                category = MovieCategory.HOLLYWOOD,
                primary = englishMlbd + findMlbd("movies"),
                secondary = elochka[SECTION_HOLLYWOOD].orEmpty()
            )?.let(::add)

            buildShelf(
                key = "shelf_south",
                title = "South Indian Masala",
                subtitle = "Tamil, Telugu, Malayalam & Hindi dubbed",
                category = MovieCategory.SOUTH_INDIAN,
                primary = findMlbd("south indian"),
                secondary = allPool.filter { matchesMovieCategory(it, MovieCategory.SOUTH_INDIAN) }
            )?.let(::add)

            buildShelf(
                key = "shelf_kdrama",
                title = "K / J / C Drama",
                subtitle = "Korean, Japanese & Chinese hits",
                category = MovieCategory.K_DRAMA,
                primary = findMlbd("drama")
            )?.let(::add)

            buildShelf(
                key = "shelf_series",
                title = "Web Series & Ongoing",
                subtitle = "Latest episodes & binge series",
                category = MovieCategory.SERIALS,
                primary = findMlbd("series", "ongoing")
            )?.let(::add)

            buildShelf(
                key = "shelf_anime",
                title = "Anime Zone",
                subtitle = "Trending anime episodes & films",
                category = MovieCategory.ANIME,
                primary = findMlbd("anime")
            )?.let(::add)

            buildShelf(
                key = "shelf_bolly_series",
                title = "Bollywood Web Series",
                subtitle = "Hindi original series",
                category = MovieCategory.BOLLYWOOD_SERIES,
                primary = elochka[SECTION_BOLLYWOOD_SERIES].orEmpty()
            )?.let(::add)

            buildShelf(
                key = "shelf_holly_series",
                title = "Hollywood TV Series",
                subtitle = "International seasons",
                category = MovieCategory.HOLLYWOOD_SERIES,
                primary = elochka[SECTION_HOLLYWOOD_SERIES].orEmpty()
            )?.let(::add)

            buildShelf(
                key = "shelf_cartoons",
                title = "Animation & Cartoons",
                subtitle = "Family & animated features",
                category = MovieCategory.CARTOONS,
                primary = findMlbd("animation"),
                secondary = elochka[SECTION_CARTOONS].orEmpty()
            )?.let(::add)

            buildShelf(
                key = "shelf_upcoming",
                title = "Upcoming & Collections",
                subtitle = "Release soon & curated packs",
                category = null,
                primary = findMlbd("upcoming", "collections")
            )?.let(::add)
        }

        if (shelves.isEmpty()) {
            val latestFallback = fetchLatestMovies(page = 1)
            if (latestFallback.isNotEmpty()) {
                return@coroutineScope listOf(
                    MovieHomeSection(
                        key = "shelf_latest_fallback",
                        title = "Latest Movies & Series",
                        subtitle = "Newest releases first",
                        category = MovieCategory.ALL,
                        items = latestFallback
                    )
                )
            }
        }
        shelves
    }

    suspend fun fetchLatestMovies(page: Int = 1): List<MovieItem> = coroutineScope {
        val mlbdLatestJob = async {
            if (page <= 1) {
                val homeItems = fetchAndCacheMlbdHomeSections(forceRefresh = false)
                    .flatMap { it.items }
                if (homeItems.isNotEmpty()) homeItems
                else runCatching { fetchMlbdSectionList("latest", page = 1) }.getOrDefault(emptyList())
            } else {
                runCatching { fetchMlbdSectionList("latest", page = page) }.getOrDefault(emptyList())
            }
        }

        val elochkaJob = async {
            if (page <= 1) {
                val sections = fetchAndCacheCatalogSections()
                buildList {
                    addAll(sections[SECTION_POPULAR].orEmpty())
                    addAll(sections[SECTION_LATEST].orEmpty())
                    addAll(sections[SECTION_BOLLYWOOD].orEmpty())
                    addAll(sections[SECTION_HOLLYWOOD].orEmpty())
                    addAll(sections[SECTION_BOLLYWOOD_SERIES].orEmpty())
                    addAll(sections[SECTION_HOLLYWOOD_SERIES].orEmpty())
                    addAll(sections[SECTION_CARTOONS].orEmpty())
                }
            } else {
                val b = async { runCatching { fetchElochkaPaged("$ELOCHKA_BOLLYWOOD_URL?page=$page&limit=15") }.getOrDefault(emptyList()) }
                val h = async { runCatching { fetchElochkaPaged("$ELOCHKA_HOLLYWOOD_URL?page=$page&limit=15") }.getOrDefault(emptyList()) }
                val s = async { runCatching { fetchElochkaPaged("$ELOCHKA_SERIALS_URL?page=$page&limit=15") }.getOrDefault(emptyList()) }
                interleaveLists(b.await(), h.await(), s.await())
            }
        }

        val combined = deduplicateMoviesPreferNewest(mlbdLatestJob.await() + elochkaJob.await())
        if (combined.isNotEmpty()) {
            combined.forEach { cachedMoviesById[it.id] = it }
            return@coroutineScope MovieLinkBdParser.sortMoviesNewestFirst(combined)
        }

        // Fallback to CtgHall if primary catalog APIs are unreachable
        val ctgUrl = if (page <= 1) CTG_LATEST_MOVIES_URL else "$CTG_LATEST_MOVIES_URL&page=$page"
        val raw = HttpClientProvider.getString(ctgUrl, CTG_HEADERS)
        val ctgList = parseCtgMovieList(raw)
        ctgList.forEach { cachedMoviesById[it.id] = it }
        MovieLinkBdParser.sortMoviesNewestFirst(ctgList)
    }

    suspend fun searchMovies(query: String, page: Int = 1): List<MovieItem> = coroutineScope {
        val trimmed = query.trim()
        val encoded = URLEncoder.encode(trimmed, "UTF-8")

        val mlbdJob = async {
            runCatching {
                val raw = HttpClientProvider.getStringOrNull("${MovieLinkBdParser.SEARCH_URL}?q=$encoded&page=$page")
                    ?: return@runCatching emptyList()
                MovieLinkBdParser.parseListPayload(raw, sectionTitle = "Search")
            }.getOrDefault(emptyList())
        }
        val elochkaJob = async {
            runCatching {
                fetchElochkaPaged("$ELOCHKA_SEARCH_URL?title=$encoded&page=$page&limit=20")
            }.getOrDefault(emptyList())
        }

        val combined = deduplicateMoviesPreferNewest(mlbdJob.await() + elochkaJob.await())
        if (combined.isNotEmpty() || page > 1) {
            combined.forEach { cachedMoviesById[it.id] = it }
            return@coroutineScope MovieLinkBdParser.sortMoviesNewestFirst(combined)
        }

        val ctgUrl = if (page <= 1) {
            "$CTG_BASE_URL/search?search=$encoded"
        } else {
            "$CTG_BASE_URL/search?search=$encoded&page=$page"
        }
        val raw = HttpClientProvider.getStringOrNull(ctgUrl, CTG_HEADERS) ?: return@coroutineScope emptyList()
        MovieLinkBdParser.sortMoviesNewestFirst(parseCtgMovieList(raw))
    }

    suspend fun fetchMoviesByCategory(
        category: MovieCategory,
        cachedLatest: List<MovieItem> = emptyList(),
        page: Int = 1
    ): List<MovieItem> = coroutineScope {
        val list = when (category) {
            MovieCategory.ALL -> {
                if (page <= 1 && cachedLatest.isNotEmpty()) {
                    cachedLatest
                } else {
                    fetchLatestMovies(page)
                }
            }

            MovieCategory.NEW_RELEASES -> {
                val mlbd = async { runCatching { fetchMlbdSectionList("latest", page = page) }.getOrDefault(emptyList()) }
                val newPop = async {
                    if (page <= 1) runCatching { fetchMlbdSectionList("new", page = 1) }.getOrDefault(emptyList())
                    else emptyList()
                }
                val sections = if (page <= 1) ensureCatalogSectionsLoaded() else emptyMap()
                val elo = sections[SECTION_LATEST].orEmpty() + sections[SECTION_POPULAR].orEmpty()
                deduplicateMoviesPreferNewest(mlbd.await() + newPop.await() + elo)
            }

            MovieCategory.TOP_10 -> {
                val home = fetchAndCacheMlbdHomeSections(false)
                    .firstOrNull { it.title.contains("top 10", ignoreCase = true) }
                    ?.items.orEmpty()
                if (home.isNotEmpty() && page <= 1) return@coroutineScope home
                fetchMlbdSectionList("mostwatch", page = page)
            }

            MovieCategory.BOLLYWOOD -> {
                val mlbdJob = async { runCatching { fetchMlbdSectionList("bollywood", page = page) }.getOrDefault(emptyList()) }
                val elochkaJob = async {
                    runCatching { fetchElochkaPaged("$ELOCHKA_BOLLYWOOD_URL?page=$page&limit=20") }.getOrDefault(emptyList())
                }
                val combined = deduplicateMoviesPreferNewest(mlbdJob.await() + elochkaJob.await())
                if (combined.isNotEmpty()) combined
                else if (page <= 1) ensureCatalogSectionsLoaded()[SECTION_BOLLYWOOD].orEmpty()
                else emptyList()
            }

            MovieCategory.HOLLYWOOD -> {
                val mlbdJob = async { runCatching { fetchMlbdSectionList("lang-english", page = page) }.getOrDefault(emptyList()) }
                val elochkaJob = async {
                    runCatching { fetchElochkaPaged("$ELOCHKA_HOLLYWOOD_URL?page=$page&limit=20") }.getOrDefault(emptyList())
                }
                val combined = deduplicateMoviesPreferNewest(mlbdJob.await() + elochkaJob.await())
                if (combined.isNotEmpty()) combined
                else if (page <= 1) ensureCatalogSectionsLoaded()[SECTION_HOLLYWOOD].orEmpty()
                else emptyList()
            }

            MovieCategory.SOUTH_INDIAN -> {
                val mlbdJob = async { runCatching { fetchMlbdSectionList("south-indian", page = page) }.getOrDefault(emptyList()) }
                val queries = listOf("Tamil", "Telugu", "Malayalam", "South")
                val eloJobs = queries.map { q ->
                    async {
                        val enc = URLEncoder.encode(q, "UTF-8")
                        runCatching {
                            fetchElochkaPaged("$ELOCHKA_SEARCH_URL?title=$enc&page=$page&limit=15")
                        }.getOrDefault(emptyList())
                    }
                }
                val combined = mlbdJob.await() +
                    eloJobs.awaitAll().flatten() +
                    cachedLatest.filter { matchesMovieCategory(it, MovieCategory.SOUTH_INDIAN) }
                deduplicateMoviesPreferNewest(combined)
            }

            MovieCategory.BANGLA -> {
                val mlbdBanglaJob = async { runCatching { fetchMlbdSectionList("lang-bangla", page = page) }.getOrDefault(emptyList()) }
                val mlbdDubJob = async {
                    if (page <= 1) runCatching { fetchMlbdSectionList("lang-bangla-dubbed", page = 1) }.getOrDefault(emptyList())
                    else emptyList()
                }
                val banglaJob = async {
                    runCatching { fetchElochkaPaged("$ELOCHKA_SEARCH_URL?title=Bangla&page=$page&limit=20") }.getOrDefault(emptyList())
                }
                val bengaliJob = async {
                    if (page <= 1) runCatching { fetchElochkaPaged("$ELOCHKA_SEARCH_URL?title=Bengali&page=1&limit=15") }.getOrDefault(emptyList())
                    else emptyList()
                }
                val combined = mlbdBanglaJob.await() + mlbdDubJob.await() + banglaJob.await() + bengaliJob.await() +
                    cachedLatest.filter { matchesMovieCategory(it, MovieCategory.BANGLA) }
                deduplicateMoviesPreferNewest(combined)
            }

            MovieCategory.K_DRAMA -> {
                fetchMlbdSectionList("drama", page = page)
            }

            MovieCategory.ANIME -> {
                fetchMlbdSectionList("anime", page = page)
            }

            MovieCategory.SERIALS -> {
                val mlbdSeriesJob = async { runCatching { fetchMlbdSectionList("series", page = page) }.getOrDefault(emptyList()) }
                val mlbdOngoingJob = async {
                    if (page <= 1) runCatching { fetchMlbdSectionList("ongoing", page = 1) }.getOrDefault(emptyList())
                    else emptyList()
                }
                val elochkaJob = async {
                    runCatching { fetchElochkaPaged("$ELOCHKA_SERIALS_URL?page=$page&limit=20") }.getOrDefault(emptyList())
                }
                val combined = deduplicateMoviesPreferNewest(mlbdSeriesJob.await() + mlbdOngoingJob.await() + elochkaJob.await())
                if (combined.isNotEmpty()) combined
                else if (page <= 1) {
                    val sections = ensureCatalogSectionsLoaded()
                    interleaveLists(sections[SECTION_BOLLYWOOD_SERIES].orEmpty(), sections[SECTION_HOLLYWOOD_SERIES].orEmpty())
                } else emptyList()
            }

            MovieCategory.BOLLYWOOD_SERIES -> {
                val direct = if (page <= 1) ensureCatalogSectionsLoaded()[SECTION_BOLLYWOOD_SERIES].orEmpty() else emptyList()
                val mlbdHindi = runCatching { fetchMlbdSectionList("series", page = page) }.getOrDefault(emptyList())
                    .filter { it.language?.contains("hindi", ignoreCase = true) == true }
                val serialPage = if (direct.isEmpty()) {
                    runCatching { fetchElochkaPaged("$ELOCHKA_SERIALS_URL?page=$page&limit=20") }.getOrDefault(emptyList())
                        .filter { item ->
                            val combined = "${item.language.orEmpty()} ${item.countries.joinToString(" ")} ${item.title}".lowercase()
                            combined.contains("hindi") || combined.contains("india") || combined.contains("bollywood")
                        }
                } else emptyList()
                deduplicateMoviesPreferNewest(mlbdHindi + direct + serialPage)
            }

            MovieCategory.HOLLYWOOD_SERIES -> {
                val direct = if (page <= 1) ensureCatalogSectionsLoaded()[SECTION_HOLLYWOOD_SERIES].orEmpty() else emptyList()
                val mlbdEng = runCatching { fetchMlbdSectionList("series", page = page) }.getOrDefault(emptyList())
                    .filter { it.language?.contains("english", ignoreCase = true) == true }
                val serialPage = if (direct.isEmpty()) {
                    runCatching { fetchElochkaPaged("$ELOCHKA_SERIALS_URL?page=$page&limit=20") }.getOrDefault(emptyList())
                        .filter { item ->
                            val combined = "${item.language.orEmpty()} ${item.countries.joinToString(" ")} ${item.title}".lowercase()
                            combined.contains("english") || combined.contains("usa") || combined.contains("uk") ||
                                combined.contains("united states") || combined.contains("hollywood")
                        }
                } else emptyList()
                deduplicateMoviesPreferNewest(mlbdEng + direct + serialPage)
            }

            MovieCategory.CARTOONS -> {
                val mlbdAnim = async { runCatching { fetchMlbdSectionList("anime", page = page) }.getOrDefault(emptyList()) }
                val sections = if (page <= 1) ensureCatalogSectionsLoaded() else emptyMap()
                val direct = sections[SECTION_CARTOONS].orEmpty()
                val animationJob = async {
                    runCatching { fetchElochkaPaged("$ELOCHKA_SEARCH_URL?title=Animation&page=$page&limit=20") }.getOrDefault(emptyList())
                }
                val cartoonJob = async {
                    if (page <= 1) runCatching { fetchElochkaPaged("$ELOCHKA_SEARCH_URL?title=Cartoon&page=1&limit=15") }.getOrDefault(emptyList())
                    else emptyList()
                }
                val mlbdAnimationHome = if (page <= 1) {
                    fetchAndCacheMlbdHomeSections(false)
                        .filter { it.title.contains("animation", ignoreCase = true) }
                        .flatMap { it.items }
                } else emptyList()
                deduplicateMoviesPreferNewest(mlbdAnimationHome + direct + animationJob.await() + cartoonJob.await() + mlbdAnim.await())
            }
        }

        list.forEach { cachedMoviesById[it.id] = it }
        MovieLinkBdParser.sortMoviesNewestFirst(list)
    }

    suspend fun fetchMovieDetail(movieId: String): MovieDetail {
        val cachedItem = cachedMoviesById[movieId]
        val mlbdPath = cachedItem?.path ?: inferMlbdPathFromId(movieId)
        if (mlbdPath != null) {
            val pathsToTry = if (cachedItem?.path != null) {
                listOf(mlbdPath)
            } else {
                listOf("/movie/$movieId", "/series/$movieId", "/anime/$movieId", "/drama/$movieId")
            }
            for (candidatePath in pathsToTry) {
                val encodedPath = URLEncoder.encode(candidatePath, "UTF-8")
                val raw = HttpClientProvider.getStringOrNull("${MovieLinkBdParser.DETAIL_URL}?path=$encodedPath")
                if (!raw.isNullOrBlank()) {
                    var detail = runCatching { MovieLinkBdParser.parseDetailPayload(movieId, raw) }.getOrNull()
                    if (detail != null && (detail.streams.isNotEmpty() || detail.episodes.isNotEmpty() || detail.title != "Movie")) {
                        if (detail.streams.isEmpty() ||
                            detail.episodes.any { it.streams.isEmpty() } ||
                            detail.subtitles.isEmpty()
                        ) {
                            val playHtml = HttpClientProvider.getStringOrNull(
                                "${MovieLinkBdParser.PLAY_URL}?path=$encodedPath",
                                mapOf("Referer" to "${MovieLinkBdParser.BASE_URL}/")
                            )
                            if (!playHtml.isNullOrBlank()) {
                                val playResult = MovieLinkBdParser.parsePlayHtmlFull(playHtml)
                                val mergedStreams = (detail.streams + playResult.streams)
                                    .distinctBy { canonicalStreamKey(it.url) }
                                val mergedEpisodes = if (playResult.episodes.isNotEmpty() &&
                                    (detail.episodes.isEmpty() || detail.episodes.any { it.streams.isEmpty() })
                                ) {
                                    playResult.episodes
                                } else {
                                    detail.episodes
                                }
                                val mergedSubtitles = (detail.subtitles + playResult.subtitles)
                                    .distinctBy { canonicalStreamKey(it.url) }
                                detail = detail.copy(
                                    streams = mergedStreams,
                                    episodes = mergedEpisodes,
                                    subtitles = mergedSubtitles
                                )
                            }
                        }
                        detail.related.forEach { cachedMoviesById[it.id] = it }
                        return detail
                    }
                }
            }
        }

        val elochkaRaw = HttpClientProvider.getStringOrNull("$ELOCHKA_MOVIE_DETAIL_URL/$movieId", ELOCHKA_HEADERS)
        if (!elochkaRaw.isNullOrBlank()) {
            val detail = parseMovieDetail(movieId, elochkaRaw)
            if (detail.streams.isNotEmpty() || detail.title != "Movie") {
                var mergedStreams = (detail.streams + cachedItem?.streams.orEmpty())
                    .filter { !it.isWebEmbed }
                    .distinctBy { canonicalStreamKey(it.url) }
                var extraEpisodes = detail.episodes
                if (mergedStreams.isEmpty() && detail.title.isNotBlank() && detail.title != "Movie") {
                    val mlbdMatched = resolveNativeStreamsFromMlbdByTitle(detail.title, detail.year)
                    if (mlbdMatched != null) {
                        mergedStreams = mlbdMatched.streams.filter { !it.isWebEmbed }
                        if (extraEpisodes.isEmpty()) extraEpisodes = mlbdMatched.episodes
                    }
                }
                return detail.copy(
                    streams = mergedStreams,
                    episodes = extraEpisodes,
                    overview = detail.overview.ifBlank {
                        cachedItem?.description ?: "Stream in HD on CricPlay Cinema."
                    }
                )
            }
        }

        if (cachedItem != null && cachedItem.streams.any { !it.isWebEmbed }) {
            return MovieDetail(
                id = cachedItem.id,
                title = cachedItem.title,
                overview = cachedItem.description?.takeIf { it.isNotBlank() }
                    ?: buildMetadataSummary(cachedItem),
                year = cachedItem.year,
                runtime = cachedItem.duration.orEmpty(),
                genres = cachedItem.genres,
                posterUrl = cachedItem.posterUrl,
                backdropUrl = null,
                rating = cachedItem.rating,
                streams = cachedItem.streams.filter { !it.isWebEmbed },
                quality = cachedItem.quality,
                languages = cachedItem.language
            )
        }

        // Legacy CtgHall detail fallback
        val raw = HttpClientProvider.getString("$CTG_BASE_URL/movies/$movieId", CTG_HEADERS)
        val initial = parseMovieDetail(movieId, raw)
        val initialDirect = initial.streams.filter { !it.isWebEmbed }
        if (initialDirect.isNotEmpty()) {
            return initial.copy(streams = initialDirect)
        }

        val extraStreams = mutableListOf<MovieStream>()
        val candidateEndpoints = listOf(
            "$CTG_BASE_URL/movies/$movieId/streams",
            "$CTG_BASE_URL/movies/$movieId/files",
            "$CTG_BASE_URL/movies/$movieId/links",
            "$CTG_BASE_URL/streams/$movieId"
        )
        for (endpoint in candidateEndpoints) {
            val extraRaw = HttpClientProvider.getStringOrNull(endpoint, CTG_HEADERS) ?: continue
            if (extraRaw.isNotBlank()) {
                extractStreamsFromRawPayload(extraRaw, extraStreams)
                if (extraStreams.any { !it.isWebEmbed }) break
            }
        }

        var resolvedStreams = extraStreams.filter { !it.isWebEmbed }.distinctBy { canonicalStreamKey(it.url) }
        var fallbackEpisodes = initial.episodes
        if (resolvedStreams.isEmpty() && initial.title.isNotBlank() && initial.title != "Movie") {
            val mlbdMatched = resolveNativeStreamsFromMlbdByTitle(initial.title, initial.year)
            if (mlbdMatched != null) {
                resolvedStreams = mlbdMatched.streams.filter { !it.isWebEmbed }
                fallbackEpisodes = mlbdMatched.episodes
            }
        }
        return initial.copy(streams = resolvedStreams, episodes = fallbackEpisodes)
    }

    private suspend fun resolveNativeStreamsFromMlbdByTitle(title: String, year: String): MovieDetail? {
        val cleanTitle = title.replace(Regex("""\(\d{4}\)"""), "").trim()
        if (cleanTitle.isBlank()) return null
        val enc = URLEncoder.encode(cleanTitle, "UTF-8")
        val raw = HttpClientProvider.getStringOrNull("${MovieLinkBdParser.SEARCH_URL}?q=$enc&page=1")
            ?: return null
        val matches = runCatching { MovieLinkBdParser.parseListPayload(raw) }.getOrDefault(emptyList())
        val best = matches.firstOrNull { year.isNotBlank() && it.year == year } ?: matches.firstOrNull() ?: return null
        val p = best.path ?: return null
        val encPath = URLEncoder.encode(p, "UTF-8")
        val detailRaw = HttpClientProvider.getStringOrNull("${MovieLinkBdParser.DETAIL_URL}?path=$encPath")
        val parsed = detailRaw?.let { runCatching { MovieLinkBdParser.parseDetailPayload(best.id, it) }.getOrNull() }
        if (parsed != null && parsed.streams.any { !it.isWebEmbed }) {
            return parsed
        }
        val playHtml = HttpClientProvider.getStringOrNull(
            "${MovieLinkBdParser.PLAY_URL}?path=$encPath",
            mapOf("Referer" to "${MovieLinkBdParser.BASE_URL}/")
        ) ?: return parsed
        val playResult = MovieLinkBdParser.parsePlayHtmlFull(playHtml)
        return (parsed ?: MovieDetail(
            id = best.id,
            title = best.title,
            overview = "",
            year = best.year,
            runtime = "",
            genres = best.genres,
            posterUrl = best.posterUrl,
            backdropUrl = best.posterUrl,
            rating = best.rating,
            streams = emptyList()
        )).copy(
            streams = ((parsed?.streams.orEmpty()) + playResult.streams).distinctBy { canonicalStreamKey(it.url) },
            episodes = playResult.episodes.ifEmpty { parsed?.episodes.orEmpty() },
            subtitles = ((parsed?.subtitles.orEmpty()) + playResult.subtitles).distinctBy { canonicalStreamKey(it.url) }
        )
    }

    private suspend fun fetchAndCacheMlbdHomeSections(forceRefresh: Boolean): List<MovieHomeSection> {
        val current = cachedMlbdSections
        if (!forceRefresh && current.isNotEmpty()) return current
        val raw = HttpClientProvider.getStringOrNull(MovieLinkBdParser.HOME_URL) ?: return current
        val parsed = runCatching { MovieLinkBdParser.parseHomeSections(raw) }.getOrDefault(emptyList())
        if (parsed.isNotEmpty()) {
            cachedMlbdSections = parsed
            parsed.flatMap { it.items }.forEach { cachedMoviesById[it.id] = it }
        }
        return parsed
    }

    private suspend fun fetchMlbdSectionList(sectionKey: String, page: Int): List<MovieItem> {
        val encSection = URLEncoder.encode(sectionKey, "UTF-8")
        val raw = HttpClientProvider.getStringOrNull("${MovieLinkBdParser.LIST_URL}?section=$encSection&page=$page")
            ?: return emptyList()
        val parsed = runCatching { MovieLinkBdParser.parseListPayload(raw, sectionTitle = sectionKey) }
            .getOrDefault(emptyList())
        parsed.forEach { cachedMoviesById[it.id] = it }
        return parsed
    }

    private fun inferMlbdPathFromId(movieId: String): String? {
        return if (movieId.startsWith("mKs_")) "/movie/$movieId" else null
    }

    private fun deduplicateMoviesPreferNewest(items: List<MovieItem>): List<MovieItem> {
        val byId = items.distinctBy { it.id }
        val seenTitleYear = mutableSetOf<String>()
        val result = ArrayList<MovieItem>(byId.size)
        for (item in byId) {
            val normTitle = item.title
                .replace(Regex("""\(\d{4}\)"""), "")
                .replace(Regex("""[^a-zA-Z0-9\u0980-\u09FF]+"""), "")
                .lowercase()
            val key = if (normTitle.length >= 3 && item.year.isNotBlank()) {
                "${normTitle}_${item.year}"
            } else {
                item.id
            }
            if (seenTitleYear.add(key)) {
                result.add(item)
            }
        }
        return result
    }

    private suspend fun ensureCatalogSectionsLoaded(): Map<Int, List<MovieItem>> {
        val current = cachedSections
        if (current.isNotEmpty()) return current
        return fetchAndCacheCatalogSections()
    }

    private suspend fun fetchAndCacheCatalogSections(): Map<Int, List<MovieItem>> {
        val raw = HttpClientProvider.getStringOrNull(ELOCHKA_CATALOG_URL, ELOCHKA_HEADERS)
            ?: return emptyMap()
        val parsed = runCatching { parseElochkaCatalogSections(raw) }.getOrDefault(emptyMap())
        if (parsed.isNotEmpty()) {
            cachedSections = parsed
            parsed.values.flatten().forEach { item -> cachedMoviesById[item.id] = item }
        }
        return parsed
    }

    private suspend fun fetchElochkaPaged(url: String): List<MovieItem> {
        val raw = HttpClientProvider.getString(url, ELOCHKA_HEADERS)
        val list = parseElochkaListPayload(raw)
        list.forEach { cachedMoviesById[it.id] = it }
        return list
    }

    internal fun parseElochkaCatalogSections(raw: String): Map<Int, List<MovieItem>> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyMap()
        val root = JSONObject(trimmed)
        val resultObj = root.optJSONObject("result") ?: root
        val fullArr = resultObj.optJSONArray("full") ?: return emptyMap()

        val sections = linkedMapOf<Int, List<MovieItem>>()
        for (i in 0 until fullArr.length()) {
            val secObj = fullArr.optJSONObject(i) ?: continue
            val secId = secObj.optInt("id", -1)
            val secName = secObj.optString("name", "").trim()
            if (isAdultOrRestrictedSection(secId, secName)) continue

            val moviesArr = secObj.optJSONArray("movies") ?: continue
            val items = mutableListOf<MovieItem>()
            for (j in 0 until moviesArr.length()) {
                val movieObj = moviesArr.optJSONObject(j) ?: continue
                parseElochkaMovieItem(movieObj, sectionName = secName)?.let { items.add(it) }
            }
            if (items.isNotEmpty()) {
                sections[secId] = items.distinctBy { it.id }
            }
        }
        return sections
    }

    internal fun parseElochkaListPayload(raw: String): List<MovieItem> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        val parsed = JSONTokener(trimmed).nextValue()
        val arr: JSONArray = when (parsed) {
            is JSONArray -> parsed
            is JSONObject -> parsed.optJSONArray("results")
                ?: parsed.optJSONArray("movies")
                ?: parsed.optJSONArray("data")
                ?: parsed.optJSONArray("items")
                ?: JSONArray()
            else -> JSONArray()
        }
        val list = mutableListOf<MovieItem>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            parseElochkaMovieItem(obj)?.let { list.add(it) }
        }
        return list.distinctBy { it.id }
    }

    internal fun parseElochkaMovieItem(obj: JSONObject, sectionName: String? = null): MovieItem? {
        val id = obj.optStringAny("kinopoisk_id", "id", "_id", "movie_id").ifBlank { return null }
        val titleEn = obj.optStringAny("title_en", "title", "name")
        val titleRu = obj.optStringAny("title_ru", "original_title")
        val title = titleEn.ifBlank { titleRu }.ifBlank { "Untitled" }
        val orig = titleRu.takeIf { it.isNotBlank() && !it.equals(title, ignoreCase = true) }
        val year = obj.optStringAny("year", "release_year").take(4)
        val posterUrl = resolvePosterUrl(obj.optStringAny("poster", "poster_path", "posterUrl", "image"))
        val rating = extractElochkaRating(obj)
        val description = obj.optStringAny("description", "overview", "plot").ifBlank { null }
        val type = obj.optStringAny("type").ifBlank { null }
        val durationMin = obj.optInt("duration", 0)
        val durationText = if (durationMin > 0) "$durationMin min" else obj.optStringAny("runtime").ifBlank { null }

        val genres = extractNameList(obj.optJSONArray("genres"))
        val countries = extractNameList(obj.optJSONArray("countries"))
        val languages = extractNameList(obj.optJSONArray("languages"))
        val languageStr = languages.joinToString(", ").ifBlank {
            obj.optStringAny("original_language", "language", "lang").ifBlank { null }
        }

        if (isAdultContentItem(title, genres)) return null

        val streams = extractElochkaPlayerStreams(obj.optJSONArray("player"))

        return MovieItem(
            id = id,
            title = title,
            originalTitle = orig,
            year = year,
            posterUrl = posterUrl,
            releaseDate = year,
            rating = rating,
            onlineRating = rating,
            language = languageStr,
            category = sectionName ?: countries.firstOrNull(),
            genres = genres,
            type = type,
            duration = durationText,
            description = description,
            countries = countries,
            streams = streams
        )
    }

    private fun extractElochkaPlayerStreams(arr: JSONArray?): List<MovieStream> {
        if (arr == null) return emptyList()
        val streams = mutableListOf<MovieStream>()
        for (i in 0 until arr.length()) {
            val p = arr.optJSONObject(i) ?: continue
            val url = p.optString("url", "").trim()
            if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) continue
            val translator = p.optStringAny("translator", "label", "name").ifBlank { "Server ${i + 1}" }
            val quality = p.optStringAny("quality").trim()
            val source = p.optStringAny("source").trim().lowercase()
            val isDirectHls = source == "m3u8" ||
                url.contains(".m3u8", ignoreCase = true) ||
                url.contains("getm3u8", ignoreCase = true)
            val isDirectNative = isDirectHls || looksLikeDirectVideo(url)
            if (!isDirectNative) continue

            val label = buildString {
                append(translator)
                if (quality.isNotBlank() && !translator.contains(quality, ignoreCase = true)) {
                    append(" • ")
                    append(quality)
                }
                if (isDirectHls && !translator.contains("HLS", ignoreCase = true)) {
                    append(" (HLS)")
                }
            }

            streams.add(
                MovieStream(
                    label = label,
                    url = url,
                    userAgent = HttpClientProvider.DEFAULT_USER_AGENT,
                    referrer = EndpointVault.elochka_ref(),
                    origin = EndpointVault.elochka_origin(),
                    isWebEmbed = false,
                    streamType = if (isDirectHls) "hls" else null
                )
            )
        }
        return streams.distinctBy { canonicalStreamKey(it.url) }
    }

    private fun extractElochkaRating(obj: JSONObject): Double {
        val ratingsObj = obj.optJSONObject("ratings")
        if (ratingsObj != null) {
            for (key in listOf("imdb", "mlab", "bookmyshow", "kp", "tmdb")) {
                val r = ratingsObj.optJSONObject(key)?.optDouble("rating", 0.0) ?: 0.0
                if (!r.isNaN() && r > 0.0) return r
            }
        }
        val direct = obj.optDouble("rating", obj.optDouble("online_rating", 0.0))
        return if (direct.isNaN()) 0.0 else direct
    }

    private fun extractNameList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        val list = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            when (val el = arr.opt(i)) {
                is String -> if (el.isNotBlank()) list.add(el.trim())
                is JSONObject -> el.optStringAny("name", "title").takeIf { it.isNotBlank() }?.let { list.add(it.trim()) }
            }
        }
        return list.distinct()
    }

    internal fun isAdultOrRestrictedSection(id: Int, name: String): Boolean {
        if (id == SECTION_EXCLUDED_ADULT) return true
        val low = name.lowercase()
        return low.contains("erotic") || low.contains("adult") || low.contains("18+") || low.contains("porn")
    }

    private fun isAdultContentItem(title: String, genres: List<String>): Boolean {
        val low = (title + " " + genres.joinToString(" ")).lowercase()
        return low.contains("erotica") || low.contains("erotic") || low.contains("porn")
    }

    private fun buildMetadataSummary(item: MovieItem): String {
        val parts = mutableListOf<String>()
        if (!item.type.isNullOrBlank()) {
            parts.add(if (item.type.equals("serial", true)) "Web Series" else "Movie")
        }
        if (item.countries.isNotEmpty()) {
            parts.add(item.countries.joinToString(", "))
        }
        if (!item.language.isNullOrBlank()) {
            parts.add("Languages: ${item.language}")
        }
        return if (parts.isNotEmpty()) {
            parts.joinToString(" • ")
        } else {
            "Stream in HD on CricPlay Cinema."
        }
    }

    private fun interleaveLists(vararg lists: List<MovieItem>): List<MovieItem> {
        val maxLen = lists.maxOfOrNull { it.size } ?: 0
        val out = ArrayList<MovieItem>(lists.sumOf { it.size })
        for (i in 0 until maxLen) {
            for (list in lists) {
                if (i < list.size) out.add(list[i])
            }
        }
        return out
    }

    internal fun parseMovieDetail(movieId: String, raw: String): MovieDetail {
        val trimmed = raw.trim()
        val parsed = JSONTokener(trimmed).nextValue()
        val root = (parsed as? JSONObject) ?: JSONObject()
        val obj = root.optJSONObject("result")
            ?: root.optJSONObject("data")
            ?: root.optJSONObject("movie")
            ?: root

        val title = obj.optStringAny("title_en", "title", "original_title", "title_ru", "name")
            .ifBlank { "Movie" }
        val countries = extractNameList(obj.optJSONArray("countries"))
        val languages = extractNameList(obj.optJSONArray("languages"))
        val rawDesc = obj.optStringAny("overview", "description", "plot", "storyline")
        val overview = buildString {
            if (rawDesc.isNotBlank()) {
                append(rawDesc)
            } else {
                append("Stream in HD on CricPlay Cinema.")
            }
            val meta = mutableListOf<String>()
            if (countries.isNotEmpty()) meta.add("Country: ${countries.joinToString(", ")}")
            if (languages.isNotEmpty()) meta.add("Audio: ${languages.joinToString(", ")}")
            if (meta.isNotEmpty()) {
                if (isNotEmpty()) append("\n\n")
                append(meta.joinToString(" • "))
            }
        }
        val year = obj.optStringAny("year", "release_year")
            .ifBlank { obj.optStringAny("release_date").take(4) }
        val durationInt = obj.optInt("duration", 0)
        val runtime = if (durationInt > 0) {
            "$durationInt min"
        } else {
            obj.optStringAny("runtime", "duration")
        }
        val posterUrl = resolvePosterUrl(obj.optStringAny("poster", "poster_path", "posterUrl", "image"), "w500")
        val backdropUrl = resolvePosterUrl(obj.optStringAny("backdrop_path", "backdrop", "cover"), "w780")
            ?.takeIf { it != posterUrl }
        val rating = extractElochkaRating(obj)
        val genres = extractNameList(obj.optJSONArray("genres"))

        val streams = mutableListOf<MovieStream>()
        streams.addAll(extractElochkaPlayerStreams(obj.optJSONArray("player")))
        if (streams.isEmpty()) {
            extractMovieStreams(obj, streams, depth = 0)
            if (obj !== root) {
                extractMovieStreams(root, streams, depth = 0)
            }
        }

        if (streams.isEmpty()) {
            val watchPath = obj.optStringAny("watch_url", "player_url", "embed_url", "iframe", "slug")
            if (watchPath.isNotBlank()) {
                val resolved = if (watchPath.startsWith("http") || watchPath.startsWith("/")) {
                    resolveSiteUrl(watchPath)
                } else {
                    "$CTG_SITE_BASE/movies/$watchPath"
                }
                if (resolved != null && !isImageUrl(resolved) && looksLikeDirectVideo(resolved)) {
                    streams.add(
                        MovieStream(
                            label = "Direct HD Stream",
                            url = resolved,
                            userAgent = HttpClientProvider.DEFAULT_USER_AGENT,
                            referrer = "$CTG_SITE_BASE/",
                            origin = CTG_SITE_BASE,
                            isWebEmbed = false,
                            streamType = if (resolved.contains(".m3u8", true)) "hls" else null
                        )
                    )
                }
            }
        }

        return MovieDetail(
            id = movieId,
            title = title,
            overview = overview,
            year = year,
            runtime = runtime,
            genres = genres,
            posterUrl = posterUrl,
            backdropUrl = backdropUrl,
            rating = rating,
            streams = streams
                .filter { !it.isWebEmbed }
                .distinctBy { canonicalStreamKey(it.url) }
        )
    }

    private fun canonicalStreamKey(rawUrl: String): String {
        val cleaned = M3uParser.splitPipeHeaders(rawUrl).cleanUrl.trim().substringBefore('#')
        val schemeStripped = cleaned
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("HTTPS://")
            .removePrefix("HTTP://")
        val qIdx = schemeStripped.indexOf('?')
        return if (qIdx >= 0) {
            schemeStripped.substring(0, qIdx).trimEnd('/').lowercase() + schemeStripped.substring(qIdx)
        } else {
            schemeStripped.trimEnd('/').lowercase()
        }
    }

    private fun extractStreamsFromRawPayload(raw: String, target: MutableList<MovieStream>) {
        runCatching {
            when (val parsed = JSONTokener(raw.trim()).nextValue()) {
                is JSONObject -> extractMovieStreams(parsed, target, depth = 0)
                is JSONArray -> {
                    for (i in 0 until parsed.length()) {
                        when (val item = parsed.opt(i)) {
                            is String -> addMovieStream(target, item, "Server ${target.size + 1}", null)
                            is JSONObject -> extractStreamItemObject(item, target, target.size)
                        }
                    }
                }
            }
        }
    }

    private fun extractMovieStreams(
        obj: JSONObject,
        target: MutableList<MovieStream>,
        depth: Int
    ) {
        if (depth > 4) return

        val directStreamKeys = listOf(
            "video_url", "videoUrl", "stream_url", "streamUrl", "stream", "streaming_url",
            "play_url", "playUrl", "watch_url", "watchUrl", "embed_url", "embedUrl",
            "player_url", "playerUrl", "iframe", "iframe_url", "file_url", "fileUrl",
            "mp4_url", "mp4", "m3u8_url", "m3u8", "hls", "hls_url", "cdn_url",
            "download_url", "src", "file", "link", "url"
        )
        for (key in directStreamKeys) {
            val candidate = obj.optStringAny(key)
            if (candidate.isNotEmpty() && isLikelyStreamKeyOrVideo(key, candidate)) {
                addMovieStream(
                    target = target,
                    rawUrl = candidate,
                    defaultLabel = formatLabelFromKey(key),
                    itemObj = obj
                )
            }
        }

        val containerKeys = listOf(
            "files", "streams", "sources", "links", "videos", "servers",
            "qualities", "embeds", "players", "media", "downloads",
            "file_links", "video_links", "watch_links", "stream_links",
            "video", "source", "player", "data", "results"
        )
        for (key in containerKeys) {
            val arr = obj.optJSONArray(key)
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    when (val item = arr.opt(i)) {
                        is String -> addMovieStream(target, item, "Server ${target.size + 1}", obj)
                        is JSONObject -> extractStreamItemObject(item, target, target.size)
                    }
                }
            }
            val subObj = obj.optJSONObject(key)
            if (subObj != null) {
                var addedFromMap = false
                subObj.keys().forEach { subKey ->
                    val strVal = subObj.optString(subKey, "").trim()
                    if (strVal.isNotEmpty() && strVal != "null" &&
                        (strVal.startsWith("http") || strVal.startsWith("//") || strVal.startsWith("/api/") ||
                            VIDEO_EXTENSIONS.any { strVal.lowercase().contains(it) })
                    ) {
                        if (!isImageUrl(strVal) && !subKey.contains("poster", true) && !subKey.contains("backdrop", true)) {
                            addMovieStream(target, strVal, subKey.uppercase(), subObj)
                            addedFromMap = true
                        }
                    }
                }
                if (!addedFromMap) {
                    extractMovieStreams(subObj, target, depth + 1)
                }
            }
        }
    }

    private fun extractStreamItemObject(
        item: JSONObject,
        target: MutableList<MovieStream>,
        index: Int
    ) {
        val url = item.optStringAny(
            "url", "stream_url", "streamUrl", "file_url", "fileUrl", "video_url",
            "m3u8", "m3u8_url", "mp4", "mp4_url", "hls", "link", "src", "file",
            "embed_url", "player_url", "watch_url", "download_url", "path"
        )
        val label = item.optStringAny("translator", "quality", "label", "name", "resolution", "server", "title", "type")
            .ifBlank { "Server ${index + 1}" }
        if (url.isNotEmpty()) {
            addMovieStream(target, url, label, item)
        }
        extractMovieStreams(item, target, depth = 3)
    }

    private fun addMovieStream(
        target: MutableList<MovieStream>,
        rawUrl: String,
        defaultLabel: String,
        itemObj: JSONObject?
    ) {
        val resolved = resolveSiteUrl(rawUrl) ?: return
        val pipe = M3uParser.splitPipeHeaders(resolved)
        val cleanUrl = pipe.cleanUrl
        if (!cleanUrl.startsWith("http://", true) && !cleanUrl.startsWith("https://", true)) return
        if (isImageUrl(cleanUrl)) return
        if (cleanUrl.contains("image.tmdb.org")) return

        val ua = pipe.userAgent ?: itemObj?.optStringAny("user_agent", "userAgent")?.ifBlank { null }
            ?: HttpClientProvider.DEFAULT_USER_AGENT
        val ref = pipe.referrer ?: itemObj?.optStringAny("referer", "referrer")?.ifBlank { null }
            ?: "$CTG_SITE_BASE/"
        val origin = pipe.origin ?: itemObj?.optStringAny("origin")?.ifBlank { null }
            ?: CTG_SITE_BASE

        val headers = linkedMapOf<String, String>()
        itemObj?.optJSONObject("headers")?.let { hObj ->
            hObj.keys().forEach { hk ->
                val hv = hObj.optString(hk, "").trim()
                if (hv.isNotEmpty()) headers[hk] = hv
            }
        }
        headers.putAll(pipe.extraHeaders)

        val sourceHint = itemObj?.optStringAny("source").orEmpty().lowercase()
        val isEmbed = sourceHint == "iframe" ||
            (!looksLikeDirectVideo(cleanUrl) &&
                !cleanUrl.contains("getm3u8", ignoreCase = true) &&
                (defaultLabel.contains("embed", true) ||
                    defaultLabel.contains("player", true) ||
                    cleanUrl.contains("/embed", true) ||
                    cleanUrl.contains("/play/", true) ||
                    cleanUrl.contains("/watch", true) ||
                    cleanUrl.endsWith(".html", true) ||
                    cleanUrl.endsWith(".php", true)))

        val lowClean = cleanUrl.lowercase()
        val inferredType = when {
            isEmbed -> null
            lowClean.contains(".m3u8") || lowClean.contains("getm3u8") ||
                lowClean.contains("/hls/") || lowClean.contains("://hls.") || lowClean.contains("-hls.") -> "hls"
            lowClean.contains(".mpd") -> "dash"
            else -> null
        }

        target.add(
            MovieStream(
                label = defaultLabel,
                url = cleanUrl,
                userAgent = ua,
                referrer = ref,
                origin = origin,
                headers = headers,
                isWebEmbed = isEmbed,
                streamType = inferredType
            )
        )
    }

    private fun isLikelyStreamKeyOrVideo(key: String, value: String): Boolean {
        val lowVal = value.lowercase()
        if (isImageUrl(lowVal) || lowVal.contains("image.tmdb.org")) return false
        if (key == "url" || key == "link" || key == "src") {
            return looksLikeDirectVideo(lowVal) ||
                lowVal.contains("/stream") || lowVal.contains("/video") ||
                lowVal.contains("/embed") || lowVal.contains("/play") ||
                lowVal.contains("/watch") || lowVal.contains("getm3u8")
        }
        return true
    }

    private fun formatLabelFromKey(key: String): String {
        return when {
            key.contains("1080", true) -> "1080p HD"
            key.contains("720", true) -> "720p HD"
            key.contains("m3u8", true) || key.contains("hls", true) -> "HLS Stream"
            key.contains("mp4", true) -> "MP4 Stream"
            key.contains("embed", true) || key.contains("iframe", true) || key.contains("player", true) -> "Stream Server"
            else -> "Watch HD"
        }
    }

    private fun looksLikeDirectVideo(url: String): Boolean {
        val path = url.substringBefore('?').lowercase()
        return VIDEO_EXTENSIONS.any { path.endsWith(it) } ||
            url.lowercase().contains(".m3u8") ||
            url.lowercase().contains("getm3u8") ||
            url.lowercase().contains(".mp4")
    }

    private fun isImageUrl(url: String): Boolean {
        val path = url.substringBefore('?').lowercase()
        return IMAGE_EXTENSIONS.any { path.endsWith(it) }
    }

    private fun resolveSiteUrl(path: String): String? {
        val trimmed = path.trim()
        if (trimmed.isEmpty() || trimmed == "null") return null
        return when {
            trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true) -> trimmed
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("/") -> "$CTG_SITE_BASE$trimmed"
            else -> "$CTG_SITE_BASE/$trimmed"
        }
    }

    private fun parseCtgMovieList(raw: String): List<MovieItem> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        val parsed = JSONTokener(trimmed).nextValue()
        val arr: JSONArray = when (parsed) {
            is JSONArray -> parsed
            is JSONObject -> parsed.optJSONArray("movies")
                ?: parsed.optJSONArray("data")
                ?: parsed.optJSONArray("results")
                ?: parsed.optJSONArray("items")
                ?: JSONArray()
            else -> JSONArray()
        }

        val list = mutableListOf<MovieItem>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optStringAny("id", "_id", "movie_id").ifBlank { continue }
            val title = obj.optStringAny("title", "original_title", "name").ifBlank { "Untitled" }
            val orig = obj.optStringAny("original_title").takeIf { it.isNotBlank() && it != title }
            val releaseDate = obj.optStringAny("release_date")
            val year = obj.optStringAny("year").ifBlank { releaseDate.take(4) }
            val posterUrl = resolvePosterUrl(obj.optStringAny("poster_path", "poster", "posterUrl", "image"))
            val rating = obj.optDouble("rating", 0.0).let { if (it.isNaN()) 0.0 else it }
            val onlineRating = obj.optDouble("online_rating", 0.0).let { if (it.isNaN()) 0.0 else it }
            val language = obj.optStringAny("original_language", "language", "lang").ifBlank { null }
            val categoryTag = obj.optStringAny("category", "industry", "region", "country").ifBlank { null }
                ?: obj.optJSONArray("origin_country")?.let { countries ->
                    (0 until countries.length()).mapNotNull { idx ->
                        countries.optString(idx, "").trim().takeIf { it.isNotEmpty() }
                    }.joinToString(",").ifBlank { null }
                }
            val genres = extractNameList(obj.optJSONArray("genres"))

            list.add(
                MovieItem(
                    id = id,
                    title = title,
                    originalTitle = orig,
                    year = year,
                    posterUrl = posterUrl,
                    releaseDate = releaseDate,
                    rating = rating,
                    onlineRating = onlineRating,
                    language = language,
                    category = categoryTag,
                    genres = genres
                )
            )
        }
        return list
    }

    internal fun resolvePosterUrl(path: String, tmdbWidth: String = "w500"): String? {
        val trimmed = path.trim()
        if (trimmed.isEmpty() || trimmed.equals("null", ignoreCase = true)) return null
        val resolved = when {
            trimmed.startsWith("http://", ignoreCase = true) -> {
                if (trimmed.contains("image.tmdb.org", ignoreCase = true)) {
                    "https://" + trimmed.removePrefix("http://")
                } else {
                    trimmed
                }
            }
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("/") -> "https://image.tmdb.org/t/p/$tmdbWidth$trimmed"
            else -> "$CTG_SITE_BASE/$trimmed"
        }
        return if (resolved.contains("image.tmdb.org/t/p/", ignoreCase = true)) {
            resolved.replace(
                Regex("/t/p/(?:w92|w154|w185|w300|w342)/", RegexOption.IGNORE_CASE),
                "/t/p/$tmdbWidth/"
            )
        } else {
            resolved
        }
    }
}

internal fun matchesLanguageCode(language: String?, category: MovieCategory): Boolean {
    val norm = language?.trim()?.lowercase() ?: return false
    if (norm.isEmpty()) return false
    return when (category) {
        MovieCategory.ALL, MovieCategory.NEW_RELEASES, MovieCategory.TOP_10 -> true
        MovieCategory.BANGLA -> norm == "bn" || norm == "ben" || norm.contains("bangla") || norm.contains("bengali")
        MovieCategory.BOLLYWOOD, MovieCategory.BOLLYWOOD_SERIES ->
            norm == "hi" || norm == "hin" || norm.contains("hindi") || norm.contains("bollywood")
        MovieCategory.SOUTH_INDIAN -> norm in setOf("ta", "te", "ml", "kn", "tam", "tel", "mal", "kan") ||
            norm.contains("tamil") || norm.contains("telugu") || norm.contains("malayalam") ||
            norm.contains("kannada") || norm.contains("south")
        MovieCategory.HOLLYWOOD, MovieCategory.HOLLYWOOD_SERIES ->
            norm == "en" || norm == "eng" || norm.contains("english") || norm.contains("hollywood")
        MovieCategory.K_DRAMA -> norm.contains("korean") || norm.contains("japanese") || norm.contains("chinese") ||
            norm == "ko" || norm == "ja" || norm == "zh"
        MovieCategory.ANIME, MovieCategory.SERIALS, MovieCategory.CARTOONS -> false
    }
}

internal fun matchesMovieCategory(movie: MovieItem, category: MovieCategory): Boolean {
    if (category == MovieCategory.ALL) return true
    if (category == MovieCategory.NEW_RELEASES) return movie.isNew || movie.timestamp > 0L
    if (category == MovieCategory.TOP_10) return (if (movie.onlineRating > 0) movie.onlineRating else movie.rating) >= 7.0
    if (category == MovieCategory.ANIME) {
        val g = (movie.genres + listOfNotNull(movie.category)).joinToString(" ").lowercase()
        return movie.path?.contains("/anime", true) == true || g.contains("anime")
    }
    if (category == MovieCategory.K_DRAMA) {
        val g = (movie.genres + listOfNotNull(movie.category, movie.language)).joinToString(" ").lowercase()
        return g.contains("drama") && (g.contains("korean") || g.contains("japanese") || g.contains("chinese") || g.contains("k/j/c"))
    }
    if (category == MovieCategory.SERIALS) {
        return movie.type.equals("serial", ignoreCase = true) ||
            movie.category?.contains("series", ignoreCase = true) == true
    }
    if (category == MovieCategory.CARTOONS) {
        val g = movie.genres.joinToString(" ").lowercase()
        return g.contains("animation") || g.contains("cartoon") || g.contains("anime") ||
            movie.category?.contains("cartoon", ignoreCase = true) == true
    }
    if (matchesLanguageCode(movie.language, category)) return true

    val combined = listOfNotNull(
        movie.title,
        movie.originalTitle,
        movie.category,
        movie.genres.joinToString(" "),
        movie.countries.joinToString(" ")
    ).joinToString(" ")
    val lower = combined.lowercase()

    val hasBengaliScript = combined.any { it in '\u0980'..'\u09FF' }
    val hasDevanagariScript = combined.any { it in '\u0900'..'\u097F' }
    val hasSouthScript = combined.any {
        it in '\u0B80'..'\u0BFF' ||
            it in '\u0C00'..'\u0C7F' ||
            it in '\u0C80'..'\u0CFF' ||
            it in '\u0D00'..'\u0D7F'
    }

    return when (category) {
        MovieCategory.ALL, MovieCategory.NEW_RELEASES, MovieCategory.TOP_10 -> true
        MovieCategory.BANGLA -> hasBengaliScript ||
            lower.contains("bangla") || lower.contains("bengali") ||
            lower.contains("kolkata") || lower.contains("dhaka") ||
            lower.contains("tollywood bangla") || lower.contains("chorki") || lower.contains("hoichoi")
        MovieCategory.SOUTH_INDIAN -> hasSouthScript ||
            lower.contains("south indian") || lower.contains("south") ||
            lower.contains("tamil") || lower.contains("telugu") ||
            lower.contains("malayalam") || lower.contains("kannada") ||
            lower.contains("hindi dubbed") || lower.contains("kollywood") ||
            lower.contains("tollywood") || lower.contains("mollywood") ||
            lower.contains("sandalwood")
        MovieCategory.BOLLYWOOD -> hasDevanagariScript ||
            lower.contains("bollywood") ||
            (lower.contains("hindi") && !lower.contains("hindi dubbed")) ||
            movie.category?.lowercase()?.let { it == "in" || it.contains("bollywood") || it.contains("hindi") } == true
        MovieCategory.HOLLYWOOD ->
            lower.contains("hollywood") || lower.contains("english") ||
            lower.contains("dual audio") ||
            movie.category?.lowercase()?.let { it == "us" || it == "gb" || it.contains("hollywood") } == true
        MovieCategory.BOLLYWOOD_SERIES ->
            (movie.type.equals("serial", true) || lower.contains("series")) &&
                (lower.contains("hindi") || lower.contains("india") || lower.contains("bollywood"))
        MovieCategory.HOLLYWOOD_SERIES ->
            (movie.type.equals("serial", true) || lower.contains("series")) &&
                (lower.contains("english") || lower.contains("usa") || lower.contains("uk") || lower.contains("hollywood"))
        MovieCategory.K_DRAMA, MovieCategory.ANIME, MovieCategory.SERIALS, MovieCategory.CARTOONS -> false
    }
}
