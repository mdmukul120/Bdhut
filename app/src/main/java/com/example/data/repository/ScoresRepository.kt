package com.example.data.repository

import com.example.data.model.MatchCategory
import com.example.data.model.ScoreMatchItem
import com.example.data.model.ScoreSportType
import com.example.data.model.ScoreStageChip
import com.example.data.model.ScoreStatus
import com.example.data.model.SportMatch
import com.example.data.network.HttpClientProvider
import com.example.security.EndpointVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap

data class CombinedScoresFeed(
    val cricket: List<ScoreMatchItem>,
    val football: List<ScoreMatchItem>
)

class ScoresRepository(
    private val matchesRepository: MatchesRepository = MatchesRepository()
) {
    companion object {
        val COCKPIT_SCORES_URL get() = EndpointVault.cockpit_url()
        private val COCKPIT_ORIGIN get() = EndpointVault.cockpit_origin()
        private const val COCKPIT_CACHE_TTL_MS = 20_000L
        private const val BACKUP_CACHE_TTL_MS = 15_000L
        private const val LIVESCORE_DEFAULT_BUILD_ID = "Zc6IAFLxfZOlFnAC33ST6"
        val LIVESCORE_CRICKET_URL get() = EndpointVault.ls_cricket()
        val LIVESCORE_TENNIS_URL get() = EndpointVault.ls_tennis()
        val LIVESCORE_BASKETBALL_URL get() = EndpointVault.ls_bball()
        val LIVESCORE_HOCKEY_URL get() = EndpointVault.ls_hockey()
        val LIVESCORE_FOOTBALL_URL get() = EndpointVault.ls_football()
        val LIVESCORE_SOCCER_STAGE_SEARCH_URL get() = EndpointVault.ls_stage()

        private val CRICINFO_LIVE_RSS_URL get() = EndpointVault.cricinfo_rss()
        private val ESPN_SOCCER_SCOREBOARD_URL get() = EndpointVault.espn_soccer()
        private val ESPN_NBA_SCOREBOARD_URL get() = EndpointVault.espn_nba()
        private val ESPN_NHL_SCOREBOARD_URL get() = EndpointVault.espn_nhl()
        private val ESPN_TENNIS_ATP_URL get() = EndpointVault.espn_tennis()

        private val COCKPIT_HEADERS get() = mapOf(
            "Accept" to "application/json, text/plain, */*",
            "Referer" to EndpointVault.cockpit_ref(),
            "Origin" to EndpointVault.cockpit_hdr_origin()
        )

        private val LIVESCORE_HEADERS get() = mapOf(
            "Accept" to "application/json, text/plain, */*",
            "Referer" to EndpointVault.ls_ref(),
            "Origin" to EndpointVault.ls_origin(),
            "x-nextjs-data" to "1"
        )
    }

    private val cockpitMutex = Mutex()
    private var cachedCockpitFeed: CombinedScoresFeed? = null
    private var cachedCockpitAtMs: Long = 0L

    private val backupMutex = Mutex()
    private var cachedCricketBackup: List<ScoreMatchItem>? = null
    private var cachedCricketBackupAtMs: Long = 0L
    private var cachedFootballBackup: List<ScoreMatchItem>? = null
    private var cachedFootballBackupAtMs: Long = 0L

    @Volatile
    private var activeLiveScoreBuildId: String = LIVESCORE_DEFAULT_BUILD_ID
    private val liveScoreCache = ConcurrentHashMap<ScoreSportType, Pair<Long, List<ScoreMatchItem>>>()
    private val stageSearchCache = ConcurrentHashMap<String, Pair<Long, List<ScoreStageChip>>>()

    suspend fun fetchScores(
        sport: ScoreSportType,
        cachedMatches: List<SportMatch> = emptyList(),
        forceRefresh: Boolean = false
    ): List<ScoreMatchItem> = withContext(Dispatchers.IO) {
        coroutineScope {
            val liveScoreDeferred = async {
                runCatching { fetchFromLiveScore(sport = sport, forceRefresh = forceRefresh) }
            }
            val secondaryDeferred = async {
                runCatching {
                    when (sport) {
                        ScoreSportType.CRICKET -> {
                            val cockpit = runCatching { fetchCockpitFeed(forceRefresh) }.getOrNull()?.cricket.orEmpty()
                            cockpit.ifEmpty { fetchBackupScoreboard(sport, forceRefresh) }
                        }
                        ScoreSportType.FOOTBALL -> {
                            val cockpit = runCatching { fetchCockpitFeed(forceRefresh) }.getOrNull()?.football.orEmpty()
                            cockpit.ifEmpty { fetchBackupScoreboard(sport, forceRefresh) }
                        }
                        else -> fetchBackupScoreboard(sport, forceRefresh)
                    }
                }
            }

            val liveScoreResult = liveScoreDeferred.await()
            val secondaryResult = secondaryDeferred.await()
            val liveScoreList = liveScoreResult.getOrDefault(emptyList())
            val secondaryList = secondaryResult.getOrDefault(emptyList())

            val resolved = when {
                liveScoreList.isNotEmpty() -> liveScoreList
                secondaryList.isNotEmpty() -> secondaryList
                else -> {
                    val localStreamMatches = cachedMatches.ifEmpty {
                        if (liveScoreResult.isFailure && secondaryResult.isFailure) {
                            emptyList()
                        } else {
                            runCatching { matchesRepository.fetchMatchesFeed().matches }.getOrDefault(emptyList())
                        }
                    }
                    val fromStreams = mapStreamMatchesToScores(sport, localStreamMatches)
                    if (fromStreams.isNotEmpty()) {
                        fromStreams
                    } else if (liveScoreResult.isFailure && secondaryResult.isFailure) {
                        throw IllegalStateException("Could not load live scores. Check your connection and try again.")
                    } else {
                        emptyList()
                    }
                }
            }

            val withLogos = attachLogosFromMatches(resolved, cachedMatches)
            withLogos.sortedWith(
                compareBy<ScoreMatchItem>(
                    {
                        when (it.status) {
                            ScoreStatus.LIVE -> 0
                            ScoreStatus.UPCOMING -> 1
                            ScoreStatus.FINISHED -> 2
                        }
                    },
                    { it.team1Score.isNullOrBlank() && it.team2Score.isNullOrBlank() }
                )
            )
        }
    }

    suspend fun fetchSoccerStageChips(
        query: String = "",
        forceRefresh: Boolean = false
    ): List<ScoreStageChip> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            val cached = stageSearchCache[cleanQuery]
            if (cached != null && (now - cached.first) < BACKUP_CACHE_TTL_MS * 4) {
                return@withContext cached.second
            }
        }

        val url = if (cleanQuery.isBlank()) {
            LIVESCORE_SOCCER_STAGE_SEARCH_URL
        } else {
            val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
            "$LIVESCORE_SOCCER_STAGE_SEARCH_URL&query=$encoded"
        }

        val parsed = runCatching {
            val raw = HttpClientProvider.getString(
                url = url,
                headers = mapOf(
                    "Accept" to "application/json, text/plain, */*",
                    "Origin" to EndpointVault.ls_origin(),
                    "Referer" to "${EndpointVault.ls_origin()}/"
                ),
                useFastClient = true
            )
            LiveScoreApiParser.parseSoccerStageSearchJson(raw)
        }.getOrDefault(emptyList())

        if (parsed.isNotEmpty()) {
            stageSearchCache[cleanQuery] = now to parsed
        }
        parsed
    }

    private suspend fun fetchFromLiveScore(
        sport: ScoreSportType,
        forceRefresh: Boolean
    ): List<ScoreMatchItem> {
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            val cached = liveScoreCache[sport]
            if (cached != null && (now - cached.first) < BACKUP_CACHE_TTL_MS) {
                return cached.second
            }
        }

        val endpointUrl = buildLiveScoreEndpoint(sport, activeLiveScoreBuildId)
        val directResult = runCatching {
            val raw = HttpClientProvider.getString(
                url = endpointUrl,
                headers = LIVESCORE_HEADERS,
                useFastClient = true
            )
            LiveScoreApiParser.parseLiveScorePayload(raw, sport)
        }.getOrNull()

        if (!directResult.isNullOrEmpty()) {
            liveScoreCache[sport] = now to directResult
            return directResult
        }

        // Dynamic Next.js buildId recovery + __NEXT_DATA__ HTML fallback when LiveScore rotates buildId
        val lsOrigin = EndpointVault.ls_origin()
        val htmlUrl = when (sport) {
            ScoreSportType.FOOTBALL -> "$lsOrigin/en/"
            else -> "$lsOrigin/en/${sport.slug}/"
        }
        val html = HttpClientProvider.getString(
            url = htmlUrl,
            headers = mapOf(
                "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
                "Referer" to EndpointVault.ls_ref()
            ),
            useFastClient = true
        )
        LiveScoreApiParser.extractBuildIdFromHtml(html)?.let { freshId ->
            if (freshId != activeLiveScoreBuildId) {
                activeLiveScoreBuildId = freshId
            }
        }
        val embeddedJson = LiveScoreApiParser.extractNextDataJsonFromHtml(html)
        val parsedFromHtml = embeddedJson?.let {
            LiveScoreApiParser.parseLiveScorePayload(it, sport)
        }.orEmpty()

        if (parsedFromHtml.isNotEmpty()) {
            liveScoreCache[sport] = now to parsedFromHtml
            return parsedFromHtml
        }

        val retried = runCatching {
            val freshUrl = buildLiveScoreEndpoint(sport, activeLiveScoreBuildId)
            if (freshUrl != endpointUrl) {
                val raw = HttpClientProvider.getString(
                    url = freshUrl,
                    headers = LIVESCORE_HEADERS,
                    useFastClient = true
                )
                LiveScoreApiParser.parseLiveScorePayload(raw, sport)
            } else {
                emptyList()
            }
        }.getOrDefault(emptyList())

        if (retried.isNotEmpty()) {
            liveScoreCache[sport] = now to retried
        }
        return retried
    }

    internal fun buildLiveScoreEndpoint(sport: ScoreSportType, buildId: String = LIVESCORE_DEFAULT_BUILD_ID): String {
        val cleanId = buildId.ifBlank { LIVESCORE_DEFAULT_BUILD_ID }
        val lsOrigin = EndpointVault.ls_origin()
        return when (sport) {
            ScoreSportType.CRICKET -> "$lsOrigin/_next/data/$cleanId/en/cricket.json?sport=cricket"
            ScoreSportType.TENNIS -> "$lsOrigin/_next/data/$cleanId/en/tennis.json?sport=tennis"
            ScoreSportType.BASKETBALL -> "$lsOrigin/_next/data/$cleanId/en/basketball.json?sport=basketball"
            ScoreSportType.HOCKEY -> "$lsOrigin/_next/data/$cleanId/en/hockey.json?sport=hockey"
            ScoreSportType.FOOTBALL -> "$lsOrigin/_next/data/$cleanId/en.json"
        }
    }

    private suspend fun fetchCockpitFeed(forceRefresh: Boolean): CombinedScoresFeed {
        return cockpitMutex.withLock {
            val now = System.currentTimeMillis()
            val cached = cachedCockpitFeed
            if (!forceRefresh && cached != null && (now - cachedCockpitAtMs) < COCKPIT_CACHE_TTL_MS) {
                return@withLock cached
            }

            val raw = try {
                HttpClientProvider.getString(
                    url = COCKPIT_SCORES_URL,
                    headers = COCKPIT_HEADERS,
                    useFastClient = true
                )
            } catch (httpErr: HttpClientProvider.HttpStatusException) {
                if (httpErr.code == 401 || httpErr.code == 403 || httpErr.code == 400) {
                    HttpClientProvider.getString(
                        url = COCKPIT_SCORES_URL,
                        headers = emptyMap(),
                        useFastClient = true
                    )
                } else {
                    throw httpErr
                }
            }

            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("<")) {
                throw IllegalStateException("Unexpected response from live scores API")
            }

            val parsed = parseCockpitScoresJson(trimmed)
            if (parsed.cricket.isNotEmpty() || parsed.football.isNotEmpty()) {
                cachedCockpitFeed = parsed
                cachedCockpitAtMs = now
            }
            parsed
        }
    }

    private suspend fun fetchBackupScoreboard(
        sport: ScoreSportType,
        forceRefresh: Boolean
    ): List<ScoreMatchItem> {
        return backupMutex.withLock {
            val now = System.currentTimeMillis()
            when (sport) {
                ScoreSportType.CRICKET -> {
                    val cached = cachedCricketBackup
                    if (!forceRefresh && cached != null && (now - cachedCricketBackupAtMs) < BACKUP_CACHE_TTL_MS) {
                        return@withLock cached
                    }
                    val xml = HttpClientProvider.getString(CRICINFO_LIVE_RSS_URL, useFastClient = true)
                    val parsed = parseCricinfoRssXml(xml)
                    if (parsed.isNotEmpty()) {
                        cachedCricketBackup = parsed
                        cachedCricketBackupAtMs = now
                    }
                    parsed
                }
                ScoreSportType.FOOTBALL -> {
                    val cached = cachedFootballBackup
                    if (!forceRefresh && cached != null && (now - cachedFootballBackupAtMs) < BACKUP_CACHE_TTL_MS) {
                        return@withLock cached
                    }
                    val raw = HttpClientProvider.getString(ESPN_SOCCER_SCOREBOARD_URL, useFastClient = true)
                    val parsed = parseEspnScoreboardJson(raw, ScoreSportType.FOOTBALL, "World Football").take(60)
                    if (parsed.isNotEmpty()) {
                        cachedFootballBackup = parsed
                        cachedFootballBackupAtMs = now
                    }
                    parsed
                }
                ScoreSportType.BASKETBALL -> {
                    val raw = HttpClientProvider.getString(ESPN_NBA_SCOREBOARD_URL, useFastClient = true)
                    parseEspnScoreboardJson(raw, ScoreSportType.BASKETBALL, "NBA")
                }
                ScoreSportType.HOCKEY -> {
                    val raw = HttpClientProvider.getString(ESPN_NHL_SCOREBOARD_URL, useFastClient = true)
                    parseEspnScoreboardJson(raw, ScoreSportType.HOCKEY, "NHL")
                }
                ScoreSportType.TENNIS -> {
                    val raw = HttpClientProvider.getString(ESPN_TENNIS_ATP_URL, useFastClient = true)
                    parseEspnScoreboardJson(raw, ScoreSportType.TENNIS, "ATP Tour")
                }
            }
        }
    }

    private fun mapStreamMatchesToScores(
        sport: ScoreSportType,
        streamMatches: List<SportMatch>
    ): List<ScoreMatchItem> {
        return streamMatches
            .filter { match ->
                when (sport) {
                    ScoreSportType.CRICKET -> match.sportType.contains("cricket", ignoreCase = true)
                    ScoreSportType.FOOTBALL ->
                        match.sportType.contains("football", ignoreCase = true) ||
                            match.sportType.contains("soccer", ignoreCase = true)
                    ScoreSportType.TENNIS -> match.sportType.contains("tennis", ignoreCase = true)
                    ScoreSportType.BASKETBALL -> match.sportType.contains("basketball", ignoreCase = true)
                    ScoreSportType.HOCKEY -> match.sportType.contains("hockey", ignoreCase = true)
                }
            }
            .map { match ->
                ScoreMatchItem(
                    id = "stream_${match.id}",
                    sport = sport,
                    tournament = match.tournament,
                    team1 = match.team1,
                    team2 = match.team2,
                    team1Logo = match.team1Logo,
                    team2Logo = match.team2Logo,
                    team1Score = match.team1Score,
                    team2Score = match.team2Score,
                    status = when (match.category) {
                        MatchCategory.LIVE -> ScoreStatus.LIVE
                        MatchCategory.ENDED -> ScoreStatus.FINISHED
                        else -> ScoreStatus.UPCOMING
                    },
                    statusText = match.statusLabel ?: match.statusText,
                    timeLabel = match.timeLabel,
                    matchNote = match.statusText.takeIf { it.isNotBlank() },
                    sourceLabel = "CricPlay Matches"
                )
            }
    }

    private fun attachLogosFromMatches(
        scores: List<ScoreMatchItem>,
        streamMatches: List<SportMatch>
    ): List<ScoreMatchItem> {
        if (streamMatches.isEmpty()) return scores
        return scores.map { item ->
            if (item.team1Logo != null && item.team2Logo != null) return@map item
            val matched = streamMatches.firstOrNull { sm ->
                teamsMatch(item.team1, item.team2, sm.team1, sm.team2)
            }
            if (matched != null) {
                item.copy(
                    team1Logo = item.team1Logo ?: matched.team1Logo,
                    team2Logo = item.team2Logo ?: matched.team2Logo
                )
            } else {
                item
            }
        }
    }

    internal fun teamsMatch(a1: String, a2: String, b1: String, b2: String): Boolean {
        fun norm(s: String) = s.lowercase().replace(Regex("[^a-z0-9]"), "")
        val na1 = norm(a1)
        val na2 = norm(a2)
        val nb1 = norm(b1)
        val nb2 = norm(b2)
        if (na1.length < 3 || na2.length < 3 || nb1.length < 3 || nb2.length < 3) return false
        val direct = (na1.contains(nb1) || nb1.contains(na1)) && (na2.contains(nb2) || nb2.contains(na2))
        val swapped = (na1.contains(nb2) || nb2.contains(na1)) && (na2.contains(nb1) || nb1.contains(na2))
        return direct || swapped
    }

    internal fun parseCockpitScoresJson(raw: String): CombinedScoresFeed {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return CombinedScoresFeed(emptyList(), emptyList())
        val cricket = mutableListOf<ScoreMatchItem>()
        val football = mutableListOf<ScoreMatchItem>()

        when (val root = JSONTokener(trimmed).nextValue()) {
            is JSONArray -> {
                collectScoreObjectsFromArray(root, hintedSport = null, hintedStatus = null, cricket, football)
            }
            is JSONObject -> {
                val direct = parseFlexibleScoreItem(root, hintedSport = null, hintedStatus = null, index = 0)
                if (direct != null) {
                    if (direct.sport == ScoreSportType.CRICKET) cricket.add(direct)
                    else football.add(direct)
                } else {
                    collectScoreObjectsFromObject(root, hintedSport = null, hintedStatus = null, cricket, football)
                }
            }
        }

        return CombinedScoresFeed(
            cricket = cricket.distinctBy { it.id },
            football = football.distinctBy { it.id }
        )
    }

    private fun collectScoreObjectsFromObject(
        obj: JSONObject,
        hintedSport: ScoreSportType?,
        hintedStatus: ScoreStatus?,
        cricket: MutableList<ScoreMatchItem>,
        football: MutableList<ScoreMatchItem>
    ) {
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val low = key.lowercase()
            val sportHint = when {
                low.contains("cricket") || low.contains("cric") || low.contains("t20") || low.contains("odi") ->
                    ScoreSportType.CRICKET
                low.contains("football") || low.contains("soccer") || low.contains("fifa") ||
                    low.contains("epl") || low.contains("ucl") || low.contains("laliga") ->
                    ScoreSportType.FOOTBALL
                else -> hintedSport
            }
            val statusHint = when {
                low == "live" || low.contains("live_") || low.contains("inprogress") ||
                    low.contains("running") || low == "ongoing" ->
                    ScoreStatus.LIVE
                low == "upcoming" || low.contains("fixture") || low.contains("schedule") ->
                    ScoreStatus.UPCOMING
                low == "finished" || low == "completed" || low == "recent" || low == "results" || low == "ended" ->
                    ScoreStatus.FINISHED
                else -> hintedStatus
            }

            when (val value = obj.opt(key)) {
                is JSONArray -> collectScoreObjectsFromArray(value, sportHint, statusHint, cricket, football)
                is JSONObject -> {
                    val parsedDirect = parseFlexibleScoreItem(value, sportHint, statusHint, index = 0)
                    if (parsedDirect != null) {
                        if (parsedDirect.sport == ScoreSportType.CRICKET) cricket.add(parsedDirect)
                        else football.add(parsedDirect)
                    } else {
                        collectScoreObjectsFromObject(value, sportHint, statusHint, cricket, football)
                    }
                }
            }
        }
    }

    private fun collectScoreObjectsFromArray(
        arr: JSONArray,
        hintedSport: ScoreSportType?,
        hintedStatus: ScoreStatus?,
        cricket: MutableList<ScoreMatchItem>,
        football: MutableList<ScoreMatchItem>
    ) {
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val item = parseFlexibleScoreItem(obj, hintedSport, hintedStatus, i)
            if (item != null) {
                if (item.sport == ScoreSportType.CRICKET) cricket.add(item)
                else football.add(item)
            } else {
                collectScoreObjectsFromObject(obj, hintedSport, hintedStatus, cricket, football)
            }
        }
    }

    private fun parseFlexibleScoreItem(
        obj: JSONObject,
        hintedSport: ScoreSportType?,
        hintedStatus: ScoreStatus?,
        index: Int
    ): ScoreMatchItem? {
        val team1Obj = obj.optJSONObject("team1")
            ?: obj.optJSONObject("teamA")
            ?: obj.optJSONObject("team_a")
            ?: obj.optJSONObject("team_1")
            ?: obj.optJSONObject("t1")
            ?: obj.optJSONObject("home")
            ?: obj.optJSONObject("homeTeam")
            ?: obj.optJSONObject("home_team")
            ?: obj.optJSONObject("localteam")
        val team2Obj = obj.optJSONObject("team2")
            ?: obj.optJSONObject("teamB")
            ?: obj.optJSONObject("team_b")
            ?: obj.optJSONObject("team_2")
            ?: obj.optJSONObject("t2")
            ?: obj.optJSONObject("away")
            ?: obj.optJSONObject("awayTeam")
            ?: obj.optJSONObject("away_team")
            ?: obj.optJSONObject("visitorteam")

        val competitors = obj.optJSONArray("teams") ?: obj.optJSONArray("competitors")
        val comp1Obj = team1Obj ?: competitors?.optJSONObject(0)
        val comp2Obj = team2Obj ?: competitors?.optJSONObject(1)
        val stringTeam1 = if (comp1Obj == null && competitors != null && competitors.length() >= 1) {
            competitors.optString(0).takeIf { it.isNotBlank() && !it.startsWith("{") }
        } else null
        val stringTeam2 = if (comp2Obj == null && competitors != null && competitors.length() >= 2) {
            competitors.optString(1).takeIf { it.isNotBlank() && !it.startsWith("{") }
        } else null

        var team1 = comp1Obj?.optStringAny("name", "shortName", "short_name", "title", "team", "country", "code")
            ?.takeIf { it.isNotBlank() }
            ?: stringTeam1
            ?: obj.optStringAny(
                "team1", "teamA", "team_a", "team1_name", "team1Name", "team_1", "t1",
                "team1_short", "home_name", "homeTeamName", "home", "localteam_name"
            )
        var team2 = comp2Obj?.optStringAny("name", "shortName", "short_name", "title", "team", "country", "code")
            ?.takeIf { it.isNotBlank() }
            ?: stringTeam2
            ?: obj.optStringAny(
                "team2", "teamB", "team_b", "team2_name", "team2Name", "team_2", "t2",
                "team2_short", "away_name", "awayTeamName", "away", "visitorteam_name"
            )

        if (team1.isBlank() || team2.isBlank()) {
            val title = obj.optStringAny("title", "match", "name", "matchTitle", "match_title")
            val vsSplit = title.split(Regex("\\s+(?:vs?\\.?|@)\\s+", RegexOption.IGNORE_CASE), limit = 2)
            if (vsSplit.size == 2) {
                if (team1.isBlank()) team1 = vsSplit[0].trim()
                if (team2.isBlank()) team2 = vsSplit[1].trim()
            } else if (title.contains(" - ")) {
                val dashSplit = title.split(" - ", limit = 2)
                if (dashSplit.size == 2 &&
                    dashSplit[0].any { it.isLetter() } &&
                    dashSplit[1].any { it.isLetter() }
                ) {
                    if (team1.isBlank()) team1 = dashSplit[0].trim()
                    if (team2.isBlank()) team2 = dashSplit[1].trim()
                }
            }
        }
        if (team1.isBlank() || team2.isBlank()) return null

        val scoreObj = obj.optJSONObject("score") ?: obj.optJSONObject("scores")
        var team1Score = extractNestedScore(
            comp = comp1Obj,
            scoreObj = scoreObj,
            scoreKeys = listOf("team1", "score1", "home", "a", "t1"),
            direct = obj.optStringAny(
                "team1_score", "team1Score", "teamA_score", "teamAScore",
                "home_score", "homeScore", "score1", "score_a"
            ),
            extraRuns = obj.optStringAny("team1_runs", "team1Runs", "home_runs"),
            extraWkts = obj.optStringAny("team1_wickets", "team1Wickets"),
            extraOvers = obj.optStringAny("team1_overs", "team1Overs", "teamA_overs", "overs1")
        )
        var team2Score = extractNestedScore(
            comp = comp2Obj,
            scoreObj = scoreObj,
            scoreKeys = listOf("team2", "score2", "away", "b", "t2"),
            direct = obj.optStringAny(
                "team2_score", "team2Score", "teamB_score", "teamBScore",
                "away_score", "awayScore", "score2", "score_b"
            ),
            extraRuns = obj.optStringAny("team2_runs", "team2Runs", "away_runs"),
            extraWkts = obj.optStringAny("team2_wickets", "team2Wickets"),
            extraOvers = obj.optStringAny("team2_overs", "team2Overs", "teamB_overs", "overs2")
        )

        if (team1Score == null && team2Score == null && scoreObj == null) {
            val combinedScoreStr = obj.optStringAny("score", "short_score", "score_str")
            val scoreParts = combinedScoreStr.split(Regex("\\s*(?:-|vs)\\s*", RegexOption.IGNORE_CASE), limit = 2)
            if (scoreParts.size == 2 && scoreParts[0].isNotBlank() && scoreParts[1].isNotBlank()) {
                team1Score = scoreParts[0].trim()
                team2Score = scoreParts[1].trim()
            }
        }

        val tournament = obj.optStringAny(
            "tournament", "league", "series", "seriesName", "series_name",
            "competition", "cup", "group", "stage"
        ).ifBlank { "World Cup & International" }

        val rawSport = obj.optStringAny("sport", "sportType", "sport_type", "game", "category", "type")
        val hasCricketCues = obj.has("overs") || obj.has("wickets") || obj.has("innings") ||
            obj.has("toss") || obj.has("crr") || obj.has("target") ||
            obj.has("team1_overs") || obj.has("team1_wickets") ||
            comp1Obj?.has("overs") == true || comp1Obj?.has("runs") == true ||
            comp1Obj?.has("wickets") == true || comp1Obj?.has("innings") == true ||
            comp2Obj?.has("overs") == true || comp2Obj?.has("runs") == true ||
            comp2Obj?.has("wickets") == true || comp2Obj?.has("innings") == true
        val hasFootballCues = obj.has("minute") || obj.has("clock") || obj.has("halftime") ||
            obj.has("red_card") || obj.has("penalty") ||
            comp1Obj?.has("goals") == true || comp2Obj?.has("goals") == true

        val sport = detectSportWithCues(
            rawSport = rawSport,
            hinted = hintedSport,
            tournament = tournament,
            score1 = team1Score,
            score2 = team2Score,
            team1 = team1,
            team2 = team2,
            hasCricketCues = hasCricketCues,
            hasFootballCues = hasFootballCues
        )

        val rawStatus = obj.optStringAny(
            "status", "state", "matchStatus", "match_status", "statusLabel", "status_label"
        )
        val rawStatusText = obj.optStringAny(
            "statusText", "status_text", "statusDetail", "status_detail", "result", "note",
            "match_note", "summary", "minute", "clock"
        )
        val status = detectStatus(rawStatus, rawStatusText, hintedStatus, team1Score, team2Score)
        val statusText = normalizeStatusText(rawStatusText.ifBlank { rawStatus }, status)

        val id = obj.optStringAny("id", "_id", "match_id", "matchId", "fixture_id")
            .ifBlank { "${sport.name}_${team1}_${team2}_$index".lowercase().replace(Regex("[^a-z0-9]+"), "_") }

        val team1Logo = resolveScoreLogoUrl(
            comp1Obj?.optStringAny("logo", "flag", "image", "img", "badge", "crest", "icon")
                ?.takeIf { it.isNotBlank() }
                ?: obj.optStringAny(
                    "team1_logo", "team1Logo", "teamA_logo", "home_logo", "homeLogo",
                    "team1_flag", "team1Flag", "flag1", "logo1", "team1_img"
                )
        )
        val team2Logo = resolveScoreLogoUrl(
            comp2Obj?.optStringAny("logo", "flag", "image", "img", "badge", "crest", "icon")
                ?.takeIf { it.isNotBlank() }
                ?: obj.optStringAny(
                    "team2_logo", "team2Logo", "teamB_logo", "away_logo", "awayLogo",
                    "team2_flag", "team2Flag", "flag2", "logo2", "team2_img"
                )
        )

        val rawTimeLabel = obj.optStringAny(
            "timeLabel", "time_label", "dhakaTime", "startTime", "start_time", "kickoff", "date", "time"
        )
        val timeLabel = normalizeTimeLabel(rawTimeLabel)
        val venue = obj.optStringAny("venue", "stadium", "ground", "city").ifBlank { null }
        val note = obj.optStringAny("result", "match_note", "note", "toss", "commentary")
            .takeIf { it.isNotBlank() && !it.equals(statusText, ignoreCase = true) }

        return ScoreMatchItem(
            id = id,
            sport = sport,
            tournament = tournament,
            team1 = team1,
            team2 = team2,
            team1Logo = team1Logo,
            team2Logo = team2Logo,
            team1Score = team1Score,
            team2Score = team2Score,
            team1Active = comp1Obj?.optBoolean("isBatting", false) == true ||
                comp1Obj?.optBoolean("batting", false) == true,
            team2Active = comp2Obj?.optBoolean("isBatting", false) == true ||
                comp2Obj?.optBoolean("batting", false) == true,
            status = status,
            statusText = statusText,
            timeLabel = timeLabel,
            venue = venue,
            matchNote = note,
            sourceLabel = "CricPlay Live Scores"
        )
    }

    private fun resolveScoreLogoUrl(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isBlank() || trimmed.equals("null", ignoreCase = true)) return null
        return when {
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) -> trimmed
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("/") -> "$COCKPIT_ORIGIN$trimmed"
            trimmed.contains(".") && !trimmed.contains(" ") -> "$COCKPIT_ORIGIN/$trimmed"
            else -> null
        }
    }

    private fun normalizeStatusText(raw: String, status: ScoreStatus): String {
        val cleaned = raw.trim()
        if (cleaned.isBlank() || cleaned.equals("null", ignoreCase = true)) return status.label
        return when (cleaned.lowercase().replace("_", " ").replace("-", " ")) {
            "in progress", "inprogress", "running", "ongoing", "in" -> "LIVE"
            "not started", "notstarted", "scheduled", "pre", "fixture" -> "Upcoming"
            "post", "ended", "completed", "finished" -> "Completed"
            "ft", "full time", "fulltime" -> "Full Time"
            "ht", "half time", "halftime" -> "Half Time"
            else -> cleaned
        }
    }

    private fun normalizeTimeLabel(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank() || trimmed.equals("null", ignoreCase = true)) return ""
        val numeric = trimmed.toLongOrNull()
        if (numeric != null) {
            val epochMs = if (numeric < 100_000_000_000L) numeric * 1000L else numeric
            return runCatching {
                SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(epochMs))
            }.getOrDefault(trimmed)
        }
        val isoFormatted = formatIsoToLocalTime(trimmed)
        return isoFormatted.ifBlank { trimmed }
    }

    private fun extractNestedScore(
        comp: JSONObject?,
        scoreObj: JSONObject?,
        scoreKeys: List<String>,
        direct: String,
        extraRuns: String,
        extraWkts: String,
        extraOvers: String
    ): String? {
        if (direct.isNotBlank() && direct != "null") {
            return formatTeamScore(comp = comp, direct = direct, extraOvers = extraOvers)
        }
        if (extraRuns.isNotBlank() && extraRuns != "null") {
            val base = if (extraWkts.isNotBlank() && extraWkts != "null") "$extraRuns/$extraWkts" else extraRuns
            return if (extraOvers.isNotBlank()) "$base ($extraOvers ov)" else base
        }
        if (scoreObj != null) {
            for (k in scoreKeys) {
                val nestedObj = scoreObj.optJSONObject(k)
                if (nestedObj != null) {
                    val formatted = formatTeamScore(comp = nestedObj, direct = "", extraOvers = extraOvers)
                    if (!formatted.isNullOrBlank()) return formatted
                } else {
                    val primitive = scoreObj.optStringAny(k)
                    if (primitive.isNotBlank() && !primitive.startsWith("{")) {
                        return formatTeamScore(comp = comp, direct = primitive, extraOvers = extraOvers)
                    }
                }
            }
        }
        return formatTeamScore(comp = comp, direct = "", extraOvers = extraOvers)
    }

    private fun formatTeamScore(
        comp: JSONObject?,
        direct: String,
        extraOvers: String = ""
    ): String? {
        if (direct.isNotBlank() && direct != "null") {
            return if (extraOvers.isNotBlank() && !direct.contains("(") && !direct.contains("ov", true)) {
                "$direct ($extraOvers ov)"
            } else {
                direct
            }
        }
        if (comp == null) return null
        val simple = comp.optStringAny("score", "displayScore", "goals", "points", "total")
        val overs = comp.optStringAny("overs", "over").ifBlank { extraOvers }
        if (simple.isNotBlank() && simple != "null" && !simple.startsWith("{")) {
            return if (overs.isNotBlank() && !simple.contains("(") && !simple.contains("ov", true)) {
                "$simple ($overs ov)"
            } else {
                simple
            }
        }
        val runs = comp.optStringAny("runs", "r")
        val wickets = comp.optStringAny("wickets", "w")
        if (runs.isNotBlank() && runs != "null") {
            val base = if (wickets.isNotBlank() && wickets != "null") "$runs/$wickets" else runs
            return if (overs.isNotBlank() && overs != "null") "$base ($overs ov)" else base
        }
        val inningsArr = comp.optJSONArray("innings")
        if (inningsArr != null && inningsArr.length() > 0) {
            val latest = inningsArr.optJSONObject(inningsArr.length() - 1)
            if (latest != null) {
                val iRuns = latest.optStringAny("runs", "r", "score")
                val iWkts = latest.optStringAny("wickets", "w")
                val iOvers = latest.optStringAny("overs", "over")
                if (iRuns.isNotBlank() && iRuns != "null") {
                    val base = if (iWkts.isNotBlank() && !iRuns.contains("/")) "$iRuns/$iWkts" else iRuns
                    return if (iOvers.isNotBlank()) "$base ($iOvers ov)" else base
                }
            }
        }
        return null
    }

    internal fun detectSportWithCues(
        rawSport: String,
        hinted: ScoreSportType?,
        tournament: String,
        score1: String?,
        score2: String?,
        team1: String = "",
        team2: String = "",
        hasCricketCues: Boolean = false,
        hasFootballCues: Boolean = false
    ): ScoreSportType {
        val explicit = "$rawSport $tournament".lowercase()
        if (explicit.contains("cricket") || explicit.contains("ipl") || explicit.contains("bpl") ||
            explicit.contains("psl") || explicit.contains("bbl") || explicit.contains("cpl") ||
            explicit.contains("sa20") || explicit.contains("t20") || explicit.contains("t10") ||
            explicit.contains("odi") || explicit.contains("test match") || explicit.contains("icc") ||
            explicit.contains("asia cup") || explicit.contains("champions trophy") ||
            explicit.contains("the hundred") || explicit.contains("vitality blast")
        ) {
            return ScoreSportType.CRICKET
        }
        if (explicit.contains("football") || explicit.contains("soccer") || explicit.contains("fifa") ||
            explicit.contains("uefa") || explicit.contains("premier league") || explicit.contains("epl") ||
            explicit.contains("la liga") || explicit.contains("champions league") ||
            explicit.contains("europa league") || explicit.contains("bundesliga") ||
            explicit.contains("serie a") || explicit.contains("ligue 1") || explicit.contains("copa america") ||
            explicit.contains("afcon") || explicit.contains("mls")
        ) {
            return ScoreSportType.FOOTBALL
        }
        val sCombined = "${score1.orEmpty()} ${score2.orEmpty()}"
        if (sCombined.contains("/") || sCombined.contains("ov", true) || hasCricketCues) {
            return ScoreSportType.CRICKET
        }
        if (hasFootballCues) {
            return ScoreSportType.FOOTBALL
        }
        if (hinted != null) return hinted

        val teamsLower = "$team1 $team2".lowercase()
        val strongCricketTeams = listOf(
            "india", "bangladesh", "pakistan", "sri lanka", "afghanistan",
            "west indies", "ireland", "zimbabwe", "scotland", "nepal", "namibia", "oman",
            "royal challengers", "mumbai indians", "chennai super kings", "kolkata knight",
            "sunrisers", "fortune barishal", "comilla", "rangpur"
        )
        if (strongCricketTeams.any { teamsLower.contains(it) } &&
            !explicit.contains("olympic") &&
            !explicit.contains("futsal")
        ) {
            return ScoreSportType.CRICKET
        }
        return ScoreSportType.FOOTBALL
    }

    internal fun detectSport(
        rawSport: String,
        hinted: ScoreSportType?,
        tournament: String,
        score1: String?,
        score2: String?
    ): ScoreSportType = detectSportWithCues(
        rawSport = rawSport,
        hinted = hinted,
        tournament = tournament,
        score1 = score1,
        score2 = score2
    )

    internal fun detectStatus(
        rawStatus: String,
        rawDetail: String,
        hinted: ScoreStatus?,
        score1: String?,
        score2: String?
    ): ScoreStatus {
        val s = "$rawStatus $rawDetail".lowercase().trim()
        return when {
            s.contains("live") || s.contains("in progress") || s.contains("in_progress") ||
                s.contains("in_play") || s.contains("in play") || s.contains("paused") ||
                s.contains("1st half") || s.contains("2nd half") || s.contains("halftime") ||
                s.contains("half time") || Regex("\\b(ht|1h|2h|et|pen)\\b").containsMatchIn(s) ||
                s.contains("innings") || s.contains("stumps") || s.contains("day ") ||
                s.contains("break") || s.contains("need ") || s.contains("opt to") ||
                s.contains("chose to") || s.contains("trail") || s.contains("lead") ||
                s.contains("চলছে") || Regex("\\b\\d{1,3}(?:\\+\\d+)?'").containsMatchIn(s) -> ScoreStatus.LIVE
            s.contains("finish") || s.contains("full time") || s.contains("fulltime") ||
                Regex("\\b(ft|aet|ap)\\b").containsMatchIn(s) || s.contains("complete") ||
                s.contains("ended") || s.contains("won by") || s.contains("drawn") ||
                s.contains("tie") || s.contains("abandoned") || s.contains("no result") -> ScoreStatus.FINISHED
            s.contains("upcoming") || s.contains("scheduled") || s.contains("fixture") ||
                s.contains("not started") || s.contains("not_started") ||
                Regex("\\b(ns|tbd|pre)\\b").containsMatchIn(s) ||
                s.contains("আপকামিং") -> ScoreStatus.UPCOMING
            hinted != null -> hinted
            !score1.isNullOrBlank() || !score2.isNullOrBlank() -> ScoreStatus.LIVE
            else -> ScoreStatus.UPCOMING
        }
    }

    internal fun parseCricinfoRssXml(raw: String): List<ScoreMatchItem> {
        val results = mutableListOf<ScoreMatchItem>()
        if (raw.isBlank()) return results
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        parser.setInput(StringReader(raw))

        var insideItem = false
        var title = ""
        var desc = ""
        var link = ""
        var guid = ""
        var idx = 0

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    when (parser.name.lowercase()) {
                        "item" -> {
                            insideItem = true
                            title = ""
                            desc = ""
                            link = ""
                            guid = ""
                        }
                        "title" -> if (insideItem) title = parser.nextText().trim()
                        "description" -> if (insideItem) desc = parser.nextText().trim()
                        "link" -> if (insideItem) link = parser.nextText().trim()
                        "guid" -> if (insideItem) guid = parser.nextText().trim()
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name.equals("item", ignoreCase = true) && insideItem) {
                        insideItem = false
                        parseCricinfoTitleToScore(title, desc, guid.ifBlank { link }, idx++)?.let {
                            results.add(it)
                        }
                    }
                }
            }
            eventType = parser.next()
        }
        return results
    }

    private fun decodeXmlEntities(text: String): String = text
        .replace("&amp;", "&")
        .replace("&apos;", "'")
        .replace("&#39;", "'")
        .replace("&quot;", "\"")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun parseCricinfoTitleToScore(
        rawTitle: String,
        rawDesc: String,
        rawId: String,
        index: Int
    ): ScoreMatchItem? {
        val clean = decodeXmlEntities(rawTitle)
        val cleanDesc = decodeXmlEntities(rawDesc)
        if (clean.isBlank()) return null
        val sides = clean.split(Regex("\\s+vs?\\.?\\s+", RegexOption.IGNORE_CASE), limit = 2)
        if (sides.size != 2) return null

        val (team1, score1, active1) = splitCricketSideAndScore(sides[0])
        val (team2, score2, active2) = splitCricketSideAndScore(sides[1])
        if (team1.isBlank() || team2.isBlank()) return null

        val hasAnyScore = !score1.isNullOrBlank() || !score2.isNullOrBlank()
        val isActivePlay = active1 || active2
        val status = when {
            isActivePlay -> ScoreStatus.LIVE
            cleanDesc.isNotBlank() -> detectStatus("", cleanDesc, hinted = if (hasAnyScore) ScoreStatus.FINISHED else ScoreStatus.UPCOMING, score1, score2)
            hasAnyScore -> ScoreStatus.FINISHED
            else -> ScoreStatus.UPCOMING
        }
        val statusText = when {
            active1 -> "$team1 batting"
            active2 -> "$team2 batting"
            cleanDesc.isNotBlank() && !cleanDesc.equals(clean, ignoreCase = true) -> cleanDesc
            status == ScoreStatus.FINISHED -> "Result"
            else -> "Scheduled"
        }

        val id = rawId.substringAfterLast('/').substringBefore('?').ifBlank { "cric_$index" }
        return ScoreMatchItem(
            id = "cric_$id",
            sport = ScoreSportType.CRICKET,
            tournament = inferCricketTournament(team1, team2),
            team1 = team1,
            team2 = team2,
            team1Score = score1,
            team2Score = score2,
            team1Active = active1,
            team2Active = active2,
            status = status,
            statusText = statusText,
            matchNote = cleanDesc.takeIf { it.isNotBlank() && !it.equals(clean, ignoreCase = true) },
            sourceLabel = "Live Cricket Feed"
        )
    }

    internal fun splitCricketSideAndScore(side: String): Triple<String, String?, Boolean> {
        val trimmed = side.trim()
        val isActive = trimmed.endsWith("*") || trimmed.contains(" *")
        val withoutStar = trimmed.replace("*", "").replace(Regex("\\s+"), " ").trim()
        // Score pattern starts at the first token containing digits + '/' or standalone innings total before '&' + optional '(20 ov)'
        val match = Regex("""^(.*?)\s+(\d+(?:/\d+)?(?:\s*&\s*\d+(?:/\d+)?)*(?:\s*\([^)]+\))?)$""").find(withoutStar)
        return if (match != null) {
            val name = match.groupValues[1].trim()
            val score = match.groupValues[2].trim() + if (isActive) " *" else ""
            Triple(name, score, isActive)
        } else {
            Triple(withoutStar, null, isActive)
        }
    }

    private fun inferCricketTournament(team1: String, team2: String): String {
        val t = "$team1 $team2".lowercase()
        return when {
            t.contains("under-19") || t.contains("u19") -> "U19 Cricket"
            t.contains("women") -> "Women's Cricket"
            t.contains("knight riders") || t.contains("vipers") || t.contains("giants") ||
                t.contains("warriorz") || t.contains("capitals") -> "T20 Franchise League"
            t.endsWith(" a") || t.contains(" a ") -> "A-Team Series"
            listOf("india", "bangladesh", "australia", "england", "pakistan", "new zealand", "south africa", "sri lanka", "west indies", "afghanistan")
                .any { t.contains(it) } -> "International Cricket"
            else -> "Cricket Live"
        }
    }

    internal fun parseEspnSoccerJson(raw: String): List<ScoreMatchItem> =
        parseEspnScoreboardJson(raw, ScoreSportType.FOOTBALL, "World Football")

    internal fun parseEspnScoreboardJson(
        raw: String,
        sport: ScoreSportType,
        defaultLeague: String
    ): List<ScoreMatchItem> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        val root = JSONObject(trimmed)
        val events = root.optJSONArray("events") ?: return emptyList()

        val leagueNameById = mutableMapOf<String, String>()
        root.optJSONArray("leagues")?.let { leagues ->
            for (i in 0 until leagues.length()) {
                val l = leagues.optJSONObject(i) ?: continue
                val lid = l.optString("id")
                val lname = l.optStringAny("name", "abbreviation", "shortName")
                if (lid.isNotBlank() && lname.isNotBlank()) leagueNameById[lid] = lname
            }
        }

        val out = mutableListOf<ScoreMatchItem>()
        for (i in 0 until events.length()) {
            val ev = events.optJSONObject(i) ?: continue
            val comp = ev.optJSONArray("competitions")?.optJSONObject(0) ?: continue
            val competitors = comp.optJSONArray("competitors") ?: continue
            if (competitors.length() < 2) continue

            val homeObj = (0 until competitors.length())
                .mapNotNull { competitors.optJSONObject(it) }
                .firstOrNull { it.optString("homeAway") == "home" }
                ?: competitors.optJSONObject(0)
                ?: continue
            val awayObj = (0 until competitors.length())
                .mapNotNull { competitors.optJSONObject(it) }
                .firstOrNull { it.optString("homeAway") == "away" }
                ?: competitors.optJSONObject(1)
                ?: continue

            val homeTeam = homeObj.optJSONObject("team") ?: homeObj.optJSONObject("athlete") ?: continue
            val awayTeam = awayObj.optJSONObject("team") ?: awayObj.optJSONObject("athlete") ?: continue

            val team1 = homeTeam.optStringAny("shortDisplayName", "displayName", "name")
            val team2 = awayTeam.optStringAny("shortDisplayName", "displayName", "name")
            if (team1.isBlank() || team2.isBlank()) continue

            val statusObj = comp.optJSONObject("status") ?: ev.optJSONObject("status")
            val statusTypeObj = statusObj?.optJSONObject("type")
            val state = statusTypeObj?.optString("state", "").orEmpty().lowercase()
            val detail = statusTypeObj?.optStringAny("shortDetail", "detail", "description").orEmpty()

            val status = when (state) {
                "in" -> ScoreStatus.LIVE
                "post" -> ScoreStatus.FINISHED
                else -> ScoreStatus.UPCOMING
            }

            val showScore = status != ScoreStatus.UPCOMING
            val score1 = homeObj.optString("score", "").takeIf { showScore && it.isNotBlank() }
            val score2 = awayObj.optString("score", "").takeIf { showScore && it.isNotBlank() }

            val leagueFromSeason = ev.optJSONObject("season")?.optString("slug")
                ?.replace(Regex("^\\d{4}(?:-\\d{2})?-"), "")
                ?.split("-")
                ?.filter { it.isNotBlank() }
                ?.joinToString(" ") { word ->
                    word.replaceFirstChar { ch -> ch.uppercase() }
                }
            val league = comp.optStringAny("leagueName")
                .ifBlank { leagueFromSeason.orEmpty() }
                .ifBlank { leagueNameById.values.firstOrNull().orEmpty() }
                .ifBlank { defaultLeague }

            val venue = comp.optJSONObject("venue")?.optStringAny("fullName", "shortName")
                ?.takeIf { it.isNotBlank() }
            val dateStr = ev.optString("date", "")
            val formattedTime = formatIsoToLocalTime(dateStr)

            out.add(
                ScoreMatchItem(
                    id = "espn_${sport.slug}_${ev.optString("id", "$i")}",
                    sport = sport,
                    tournament = league,
                    team1 = team1,
                    team2 = team2,
                    team1Logo = homeTeam.optString("logo").takeIf { it.startsWith("http", true) },
                    team2Logo = awayTeam.optString("logo").takeIf { it.startsWith("http", true) },
                    team1Score = score1,
                    team2Score = score2,
                    status = status,
                    statusText = detail.ifBlank { status.label },
                    timeLabel = formattedTime,
                    venue = venue,
                    sourceLabel = "ESPN Scoreboard"
                )
            )
        }
        return out
    }

    private fun formatIsoToLocalTime(iso: String): String {
        if (iso.isBlank()) return ""
        val patterns = listOf("yyyy-MM-dd'T'HH:mm'Z'", "yyyy-MM-dd'T'HH:mm:ss'Z'")
        for (p in patterns) {
            val parsed = runCatching {
                SimpleDateFormat(p, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }.parse(iso)
            }.getOrNull()
            if (parsed != null) {
                return SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(parsed)
            }
        }
        return ""
    }
}
