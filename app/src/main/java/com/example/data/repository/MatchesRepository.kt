package com.example.data.repository

import com.example.data.model.MatchCategory
import com.example.data.model.MatchCategoryCounts
import com.example.data.model.MatchStream
import com.example.data.model.MatchesFeedResult
import com.example.data.model.SportMatch
import com.example.data.network.HttpClientProvider
import com.example.data.network.M3uParser
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class MatchesRepository {
    companion object {
        val MATCHES_URL: String get() = com.example.security.EndpointVault.matches_api()
        private val IMAGE_EXTENSIONS = listOf(".png", ".jpg", ".jpeg", ".webp", ".svg", ".gif", ".ico")
        private val CONTAINER_KEYS = listOf(
            "streams", "links", "channels", "servers", "sources",
            "stream_links", "streamLinks", "video_links", "watch_links",
            "urls", "live_streams", "broadcasts", "tv_channels", "qualities",
            "formats", "players", "options", "stream", "media", "video", "watch"
        )
        private val NON_STREAM_KEY_HINTS = listOf(
            "logo", "flag", "image", "img", "icon", "avatar", "poster", "banner", "thumb", "backdrop",
            "referer", "referrer", "origin", "user_agent", "useragent", "ua", "cookie", "header",
            "license", "drm", "clearkey", "key_id", "kid", "secret",
            "proxyurl", "proxy_url", "rawlink", "raw_link", "tokenapi", "token_api",
            "share", "website", "web_url", "home_url", "epg", "api", "callback",
            "telegram", "whatsapp", "facebook", "twitter", "instagram", "sponsor", "ads", "ad_url"
        )
        private val EXPLICIT_STREAM_KEYS = setOf(
            "mpd", "mpd_url", "mpdurl", "dash", "dash_url", "dashurl",
            "m3u8", "m3u8_url", "m3u8url", "hls", "hls_url", "hlsurl",
            "stream_url", "streamurl", "play_url", "playurl", "video_url", "videourl",
            "live_url", "liveurl", "watch_url", "watchurl", "embed_url", "embedurl",
            "iframe", "channel_url", "channelurl", "stream_link", "streamlink", "hd_url", "sd_url",
            "directurl", "direct_url"
        )
        private val COMPOUND_HEADER_SPLIT_REGEX = Regex(
            "&(?=(?:User-Agent|Referer|Referrer|Origin|Cookie|Authorization|X-[A-Za-z0-9-]+)=)",
            RegexOption.IGNORE_CASE
        )

        internal fun normalizeHeaderPairs(key: String, rawValue: String): List<Pair<String, String>> {
            val trimmed = rawValue.trim()
            if (trimmed.isEmpty()) return emptyList()
            val cleaned = if (key.equals("user-agent", ignoreCase = true) &&
                trimmed.startsWith("user-agent=", ignoreCase = true)
            ) {
                trimmed.substringAfter("=")
            } else {
                trimmed
            }
            val normalizedAmp = if (cleaned.contains("%26") &&
                (cleaned.contains("Referer=", ignoreCase = true) || cleaned.contains("Origin=", ignoreCase = true))
            ) {
                cleaned.replace("%26", "&")
            } else {
                cleaned
            }
            if (!normalizedAmp.contains(COMPOUND_HEADER_SPLIT_REGEX)) {
                return listOf(key to normalizedAmp.trim())
            }
            val segments = normalizedAmp.split(COMPOUND_HEADER_SPLIT_REGEX)
            val result = mutableListOf<Pair<String, String>>()
            segments.forEachIndexed { idx, part ->
                val p = part.trim()
                if (p.isEmpty()) return@forEachIndexed
                if (idx == 0 && !p.startsWith("user-agent=", true) && !p.startsWith("referer=", true) && !p.startsWith("origin=", true)) {
                    result.add(key to p)
                } else {
                    val eq = p.indexOf('=')
                    if (eq > 0) {
                        val k = p.substring(0, eq).trim()
                        val v = p.substring(eq + 1).trim()
                        if (k.isNotEmpty() && v.isNotEmpty()) {
                            result.add(k to v)
                        }
                    }
                }
            }
            return result.ifEmpty { listOf(key to normalizedAmp.trim()) }
        }
    }

    suspend fun fetchMatchesFeed(): MatchesFeedResult {
        val origin = com.example.security.EndpointVault.matches_origin()
        val raw = HttpClientProvider.getString(
            url = MATCHES_URL,
            headers = mapOf(
                "Referer" to "$origin/",
                "Origin" to origin
            )
        )
        return parseMatchesFeedJson(raw)
    }

    suspend fun fetchMatches(): List<SportMatch> = fetchMatchesFeed().matches

    internal fun parseMatchesJson(raw: String): List<SportMatch> = parseMatchesFeedJson(raw).matches

    internal fun parseMatchesFeedJson(raw: String): MatchesFeedResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return MatchesFeedResult(emptyList(), null)
        val parsed = JSONTokener(trimmed).nextValue()
        val results = mutableListOf<SportMatch>()
        var rootCounts: MatchCategoryCounts? = null

        when (parsed) {
            is JSONArray -> {
                for (i in 0 until parsed.length()) {
                    val obj = parsed.optJSONObject(i) ?: continue
                    results.add(parseMatchObject(obj, null, i))
                }
            }
            is JSONObject -> {
                rootCounts = parseCountsObject(parsed.optJSONObject("counts"))

                val categoryMap = listOf(
                    "live" to MatchCategory.LIVE,
                    "live_matches" to MatchCategory.LIVE,
                    "liveMatches" to MatchCategory.LIVE,
                    "live_events" to MatchCategory.LIVE,
                    "today" to MatchCategory.TODAY,
                    "todays" to MatchCategory.TODAY,
                    "today's" to MatchCategory.TODAY,
                    "today_matches" to MatchCategory.TODAY,
                    "todayMatches" to MatchCategory.TODAY,
                    "today_events" to MatchCategory.TODAY,
                    "tomorrow" to MatchCategory.TOMORROW,
                    "tomorrows" to MatchCategory.TOMORROW,
                    "tomorrow's" to MatchCategory.TOMORROW,
                    "tomorrow_matches" to MatchCategory.TOMORROW,
                    "tomorrowMatches" to MatchCategory.TOMORROW,
                    "tomorrow_events" to MatchCategory.TOMORROW,
                    "upcoming" to MatchCategory.UPCOMING,
                    "upcoming_matches" to MatchCategory.UPCOMING,
                    "upcomingMatches" to MatchCategory.UPCOMING,
                    "upcoming_events" to MatchCategory.UPCOMING,
                    "ended" to MatchCategory.ENDED,
                    "ended_matches" to MatchCategory.ENDED,
                    "endedMatches" to MatchCategory.ENDED,
                    "finished" to MatchCategory.ENDED,
                    "finished_matches" to MatchCategory.ENDED,
                    "finishedMatches" to MatchCategory.ENDED,
                    "completed" to MatchCategory.ENDED,
                    "past" to MatchCategory.ENDED,
                    "past_matches" to MatchCategory.ENDED,
                    "pastMatches" to MatchCategory.ENDED,
                    "previous" to MatchCategory.ENDED,
                    "results" to MatchCategory.ENDED
                )

                for ((key, cat) in categoryMap) {
                    val arr = parsed.optJSONArray(key)
                    if (arr != null && arr.length() > 0) {
                        for (i in 0 until arr.length()) {
                            val obj = arr.optJSONObject(i) ?: continue
                            results.add(parseMatchObject(obj, cat, results.size))
                        }
                    }
                }

                listOf("matches", "data", "items", "events", "fixtures", "all", "all_matches", "allMatches")
                    .forEach { key ->
                        val arr = parsed.optJSONArray(key)
                        if (arr != null && arr.length() > 0) {
                            for (i in 0 until arr.length()) {
                                val obj = arr.optJSONObject(i) ?: continue
                                results.add(parseMatchObject(obj, null, results.size))
                            }
                        }
                    }

                if (results.isEmpty() && parsed.has("data") && parsed.optJSONObject("data") != null) {
                    val nested = parsed.getJSONObject("data")
                    return parseMatchesFeedJson(nested.toString())
                }

                // Final sweep: check any JSONArray top-level keys if still empty
                if (results.isEmpty()) {
                    parsed.keys().forEach { topKey ->
                        val arr = parsed.optJSONArray(topKey)
                        if (arr != null) {
                            for (i in 0 until arr.length()) {
                                val obj = arr.optJSONObject(i) ?: continue
                                results.add(parseMatchObject(obj, null, results.size))
                            }
                        }
                    }
                }
            }
        }
        val seenIds = mutableSetOf<String>()
        val finalMatches = results
            .distinctBy { "${it.id.lowercase()}_${it.team1.lowercase()}_${it.team2.lowercase()}" }
            .mapIndexed { idx, match ->
                val uniqueId = if (seenIds.add(match.id)) match.id else "${match.id}_$idx"
                if (uniqueId == match.id) match else match.copy(id = uniqueId)
            }
        return MatchesFeedResult(matches = finalMatches, counts = rootCounts)
    }

    private fun parseCountsObject(obj: JSONObject?): MatchCategoryCounts? {
        if (obj == null) return null
        return MatchCategoryCounts(
            live = obj.optInt("live", 0),
            upcoming = obj.optInt("upcoming", 0),
            today = obj.optInt("today", 0),
            tomorrow = obj.optInt("tomorrow", 0),
            finished = obj.optInt("finished", obj.optInt("ended", 0)),
            returned = obj.optInt("returned", obj.optInt("total", 0))
        )
    }

    private fun parseMatchObject(
        obj: JSONObject,
        forcedCategory: MatchCategory?,
        index: Int
    ): SportMatch {
        val id = obj.optStringAny("id", "_id", "match_id", "matchId", "event_id", "fixture_id", "slug")
            .ifBlank { "match_$index" }

        val teamsArr = obj.optJSONArray("teams") ?: obj.optJSONArray("competitors")
        val team1Obj = obj.optJSONObject("team1")
            ?: obj.optJSONObject("home_team")
            ?: obj.optJSONObject("homeTeam")
            ?: obj.optJSONObject("teamA")
            ?: teamsArr?.optJSONObject(0)
        val team2Obj = obj.optJSONObject("team2")
            ?: obj.optJSONObject("away_team")
            ?: obj.optJSONObject("awayTeam")
            ?: obj.optJSONObject("teamB")
            ?: teamsArr?.optJSONObject(1)

        val team1 = team1Obj?.optStringAny("name", "short_name", "shortName", "title")
            ?.takeIf { it.isNotBlank() }
            ?: obj.optStringAny("team1_name", "team1Name", "team_a", "teamA", "home", "team1", "team_1")
                .ifBlank { "Team A" }

        val team2 = team2Obj?.optStringAny("name", "short_name", "shortName", "title")
            ?.takeIf { it.isNotBlank() }
            ?: obj.optStringAny("team2_name", "team2Name", "team_b", "teamB", "away", "team2", "team_2")
                .ifBlank { "Team B" }

        val team1Logo = normalizeStreamOrImageUrl(
            team1Obj?.optStringAny("logo", "flag", "image", "img", "icon", "logo_url")
                ?.takeIf { it.isNotBlank() }
                ?: obj.optStringAny("team1_logo", "team1Logo", "team1_flag", "team_a_logo", "home_logo", "logo1", "team1_img")
        )?.takeIf { it.startsWith("http") }

        val team2Logo = normalizeStreamOrImageUrl(
            team2Obj?.optStringAny("logo", "flag", "image", "img", "icon", "logo_url")
                ?.takeIf { it.isNotBlank() }
                ?: obj.optStringAny("team2_logo", "team2Logo", "team2_flag", "team_b_logo", "away_logo", "logo2", "team2_img")
        )?.takeIf { it.startsWith("http") }

        val team1Score = team1Obj?.optStringAny("score", "runs", "current_score")
            ?.takeIf { it.isNotBlank() }
            ?: obj.optStringAny("team1_score", "team1Score", "score1", "score_a", "home_score")
                .takeIf { it.isNotBlank() }

        val team2Score = team2Obj?.optStringAny("score", "runs", "current_score")
            ?.takeIf { it.isNotBlank() }
            ?: obj.optStringAny("team2_score", "team2Score", "score2", "score_b", "away_score")
                .takeIf { it.isNotBlank() }

        val title = obj.optStringAny("title", "match_title", "name", "matchName")
            .ifBlank { "$team1 vs $team2" }

        val tournament = obj.optStringAny(
            "tournament", "series", "league", "competition",
            "series_name", "league_name", "match_type", "event_name"
        ).ifBlank { "Cricket Live" }

        val sportRaw = obj.optStringAny("sport", "sport_name", "sport_type", "discipline")
        val sportType = inferSportType(sportRaw, tournament, title)

        val timingObj = obj.optJSONObject("timing")
            ?: obj.optJSONObject("schedule")
            ?: obj.optJSONObject("time_info")
            ?: obj.optJSONObject("date_info")

        val statusRaw = obj.optStringAny(
            "status", "match_status", "matchStatus", "state",
            "status_text", "statusText", "status_message", "statusMessage",
            "time_status", "timeStatus", "live_status", "liveStatus",
            "result", "note"
        ).ifBlank {
            timingObj?.optStringAny("status", "status_text", "time_status", "note").orEmpty()
        }
        val statusLabelRaw = obj.optStringAny("statusLabel", "status_label").ifBlank { null }
        val statusDetailRaw = obj.optStringAny("statusDetail", "status_detail")
        val dayBucketRaw = obj.optStringAny("dayBucket", "day_bucket").lowercase().ifBlank { null }
        val dayLabelRaw = obj.optStringAny("dayLabel", "day_label").ifBlank { null }

        val elapsedRaw = obj.optStringAny(
            "elapsed", "elapsed_time", "elapsedTime", "running_time", "runningTime",
            "live_time", "liveTime", "time_elapsed", "timeElapsed", "playing_time", "playingTime",
            "started_ago", "startedAgo", "duration", "match_duration", "matchDuration",
            "elapsed_minutes", "elapsedMinutes"
        ).ifBlank {
            timingObj?.optStringAny("elapsed", "elapsed_time", "running_time", "live_time", "started_ago", "duration").orEmpty()
        }
        val startsInRaw = obj.optStringAny(
            "starts_in", "startsIn", "starting_in", "startingIn", "countdown",
            "time_left", "timeLeft", "remaining_time", "remainingTime", "starts_after", "startsAfter"
        ).ifBlank {
            timingObj?.optStringAny("starts_in", "starting_in", "countdown", "time_left", "remaining_time").orEmpty()
        }
        val categoryRaw = obj.optStringAny("dayBucket", "day_bucket", "category", "tab", "bucket", "type", "day", "day_label", "dayLabel", "status")
        val isLiveFlag = obj.optBooleanAny("is_live", "isLive", "live", "is_playing", "isPlaying")
        val isEndedFlag = obj.optBooleanAny("is_ended", "isEnded", "ended", "is_finished", "isFinished", "finished", "completed")

        val initialCategory = forcedCategory ?: inferCategory(
            categoryRaw = categoryRaw,
            statusRaw = statusRaw,
            startTimeMillis = null,
            isLiveFlag = isLiveFlag,
            isEndedFlag = isEndedFlag
        )

        val (startTimeMillis, timeLabel) = resolveMatchTiming(
            obj = obj,
            category = initialCategory,
            statusRaw = statusRaw
        )

        val category = when {
            forcedCategory != null && forcedCategory != MatchCategory.UPCOMING -> forcedCategory
            else -> inferCategory(
                categoryRaw = categoryRaw,
                statusRaw = statusRaw,
                startTimeMillis = startTimeMillis,
                isLiveFlag = isLiveFlag,
                isEndedFlag = isEndedFlag
            )
        }
        val nowMillis = System.currentTimeMillis()
        val displayStatus = resolveDisplayStatusText(
            category = category,
            statusRaw = statusRaw,
            statusDetailRaw = statusDetailRaw,
            statusLabelRaw = statusLabelRaw,
            elapsedRaw = elapsedRaw,
            startsInRaw = startsInRaw,
            startTimeMillis = startTimeMillis,
            nowMillis = nowMillis
        )
        val streams = extractStreams(obj)

        return SportMatch(
            id = id,
            title = title,
            tournament = tournament,
            sportType = sportType,
            team1 = team1,
            team2 = team2,
            team1Logo = team1Logo,
            team2Logo = team2Logo,
            team1Score = team1Score,
            team2Score = team2Score,
            statusText = displayStatus,
            timeLabel = timeLabel,
            startTimeMillis = startTimeMillis,
            category = category,
            streams = streams,
            dayBucket = dayBucketRaw,
            dayLabel = dayLabelRaw,
            statusLabel = statusLabelRaw
        )
    }

    internal fun resolveMatchTiming(
        obj: JSONObject,
        category: MatchCategory,
        statusRaw: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Pair<Long?, String> {
        val timingObj = obj.optJSONObject("timing")
            ?: obj.optJSONObject("schedule")
            ?: obj.optJSONObject("time_info")
            ?: obj.optJSONObject("date_info")

        // 1. Numeric epoch timestamps (seconds or milliseconds)
        val numericTsKeys = listOf(
            "start_timestamp", "startTimestamp", "timestamp", "start_ts", "startTs",
            "kickoff_timestamp", "kickoffTimestamp", "epoch", "unix_time", "match_start_ts",
            "start_time", "startTime", "starts_at", "startsAt", "start_at", "startAt",
            "kickoff_at", "kickoffAt", "match_start", "matchStart", "event_time", "eventTime",
            "scheduled_at", "scheduledAt", "time_ms", "ts", "time", "kickoff", "start"
        )
        var parsedMillis: Long? = null
        val sources = listOfNotNull(obj, timingObj)
        for (src in sources) {
            for (key in numericTsKeys) {
                if (!src.has(key) || src.isNull(key)) continue
                val rawVal = src.opt(key)
                val num = when (rawVal) {
                    is Number -> rawVal.toLong()
                    is String -> {
                        val t = rawVal.trim()
                        if (t.matches(Regex("^\\d+(\\.\\d+)?$")) && t.substringBefore('.').length >= 9) {
                            t.toDoubleOrNull()?.toLong()
                        } else null
                    }
                    else -> null
                }
                if (num != null && num > 1_000_000_000L) {
                    parsedMillis = if (num < 100_000_000_000L) num * 1000L else num
                    break
                }
            }
            if (parsedMillis != null) break
        }

        val dateRaw = obj.optStringAny(
            "date", "match_date", "matchDate", "start_date", "startDate",
            "fixture_date", "fixtureDate", "formatted_date", "formattedDate", "date_str", "dateUtc", "date_utc"
        ).ifBlank {
            timingObj?.optStringAny("date", "match_date", "start_date", "dateUtc").orEmpty()
        }
        val timeRaw = obj.optStringAny(
            "startsAtUtc", "starts_at_utc",
            "time", "start_time", "startTime", "starts_at", "startsAt", "start_at", "startAt",
            "match_time", "matchTime", "date_time", "dateTime", "datetime",
            "kickoff", "kickoff_time", "kickoffTime", "kickoff_at", "kickoffAt",
            "scheduled_at", "scheduledAt", "schedule_time", "scheduleTime",
            "event_time", "eventTime", "utc_time", "utcTime", "gmt_time", "gmtTime",
            "timeUtc", "time_utc", "iso_date", "isoDate", "time_str"
        ).ifBlank {
            timingObj?.optStringAny("startsAtUtc", "time", "start_time", "datetime", "utc_time", "timeUtc").orEmpty()
        }
        val apiDisplayTime = obj.optStringAny(
            "dhakaTime", "dhaka_time", "localTime", "local_time", "displayTime", "display_time"
        ).ifBlank {
            timingObj?.optStringAny("dhakaTime", "dhaka_time", "localTime", "displayTime").orEmpty()
        }
        val hasExplicitUtcField = obj.optStringAny("dateUtc", "timeUtc", "utc_time", "gmt_time").isNotBlank()

        // 2. Full datetime string or combined date + time string (with explicit date)
        if (parsedMillis == null) {
            val candidates = buildList {
                if (timeRaw.isNotBlank() && looksLikeFullDateTime(timeRaw)) add(timeRaw)
                if (dateRaw.isNotBlank() && timeRaw.isNotBlank() && !timeRaw.contains(dateRaw) && !looksLikeFullDateTime(timeRaw)) {
                    val combined = "$dateRaw $timeRaw"
                    if (hasExplicitUtcField && !combined.endsWith("UTC", true) && !combined.endsWith("GMT", true) && !combined.endsWith("Z", true)) {
                        add("$combined UTC")
                    } else {
                        add(combined)
                    }
                }
                if (dateRaw.isNotBlank() && looksLikeFullDateTime(dateRaw)) add(dateRaw)
            }
            for (candidate in candidates) {
                parsedMillis = parseDateTimeString(candidate, category, nowMillis)
                if (parsedMillis != null) break
            }
        }

        // 3. Relative countdown fields (e.g. "starts_in": "2h 15m", "Match Starting in 1:09:39")
        if (parsedMillis == null) {
            val countdownRaw = obj.optStringAny(
                "starts_in", "startsIn", "countdown", "time_left", "timeLeft",
                "remaining_time", "starting_in", "startingIn"
            ).ifBlank { statusRaw }
            if (countdownRaw.isNotBlank()) {
                val offset = parseRelativeCountdownMillis(countdownRaw)
                if (offset != null && offset > 0L) {
                    parsedMillis = nowMillis + offset
                }
            }
        }

        // 4. Time-only strings (e.g. "7:30 PM", "02:15pm", "19:30", "14:00 UTC") inferred with match category day
        if (parsedMillis == null && timeRaw.isNotBlank()) {
            parsedMillis = parseDateTimeString(timeRaw, category, nowMillis)
        }

        // 5. Date-only string fallback (e.g. "2026-11-28" or "28/11/2026")
        if (parsedMillis == null && dateRaw.isNotBlank()) {
            parsedMillis = parseDateOnlyString(dateRaw, nowMillis)
        }

        val isDateHuman = dateRaw.isNotBlank() &&
            !dateRaw.all { it.isDigit() } &&
            !dateRaw.contains("T")
        val isTimeHuman = timeRaw.isNotBlank() &&
            !timeRaw.all { it.isDigit() } &&
            !Regex("^\\d+(\\.\\d+)?$").matches(timeRaw.trim()) &&
            !timeRaw.contains("T") &&
            !timeRaw.endsWith("Z", ignoreCase = true)

        val originalReadableLabel = when {
            apiDisplayTime.isNotBlank() -> apiDisplayTime
            isDateHuman && isTimeHuman && !timeRaw.contains(dateRaw) -> "$dateRaw, $timeRaw"
            isTimeHuman && timeRaw.contains(dateRaw) && isDateHuman -> timeRaw
            else -> null
        }

        val fallbackLabel = listOf(
            originalReadableLabel.orEmpty(),
            if (isTimeHuman) timeRaw else "",
            if (isDateHuman) dateRaw else "",
            statusRaw
        ).firstOrNull { it.isNotBlank() && !it.all { ch -> ch.isDigit() } }
            ?: "Scheduled"

        val formattedLabel = when {
            originalReadableLabel != null -> originalReadableLabel
            parsedMillis != null -> formatMatchStartTime(parsedMillis)
            else -> fallbackLabel
        }
        return parsedMillis to formattedLabel
    }

    private fun looksLikeFullDateTime(input: String): Boolean {
        return input.contains("-") || input.contains("/") || input.contains("T") ||
            input.contains(".") ||
            Regex("\\b(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)\\b", RegexOption.IGNORE_CASE)
                .containsMatchIn(input)
    }

    private fun normalizeDateTimeInput(input: String): Pair<String, TimeZone?> {
        var clean = input.trim()
            .replace(Regex("\\s+"), " ")
            // Trim 4+ fractional digits down to 3 milliseconds so SimpleDateFormat (.SSS) parses cleanly
            .replace(Regex("\\.(\\d{3})\\d+"), ".$1")
            // Ensure space before AM/PM (e.g. "02:15pm" -> "02:15 pm")
            .replace(Regex("(?i)(\\d)(am|pm)\\b"), "$1 $2")

        var detectedTz: TimeZone? = null
        val tzAliases = mapOf(
            "IST" to "Asia/Kolkata",
            "BDT" to "Asia/Dhaka",
            "BST" to "Asia/Dhaka",
            "PKT" to "Asia/Karachi",
            "NPT" to "Asia/Kathmandu",
            "GST" to "Asia/Dubai",
            "UTC" to "UTC",
            "GMT" to "UTC",
            "EST" to "America/New_York",
            "EDT" to "America/New_York",
            "CST" to "America/Chicago",
            "PST" to "America/Los_Angeles",
            "CET" to "Europe/Berlin",
            "EET" to "Europe/Athens"
        )
        val suffixMatch = Regex("\\s+(IST|BDT|BST|PKT|NPT|GST|UTC|GMT|EST|EDT|CST|PST|CET|EET)$", RegexOption.IGNORE_CASE)
            .find(clean)
        if (suffixMatch != null) {
            val abbr = suffixMatch.groupValues[1].uppercase(Locale.US)
            detectedTz = TimeZone.getTimeZone(tzAliases[abbr] ?: abbr)
            clean = clean.removeRange(suffixMatch.range).trim()
        }
        return clean to detectedTz
    }

    private fun parseDateTimeString(
        input: String,
        category: MatchCategory,
        nowMillis: Long
    ): Long? {
        val (clean, explicitTz) = normalizeDateTimeInput(input)
        if (clean.isEmpty()) return null

        // ISO / full date-time patterns with explicit offset or Z
        val tzPatterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mmXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm'Z'",
            "yyyy-MM-dd HH:mm:ssXXX",
            "yyyy-MM-dd HH:mmXXX",
            "yyyy-MM-dd HH:mm:ss z",
            "yyyy-MM-dd HH:mm z",
            "dd MMM yyyy hh:mm a z",
            "dd MMM yyyy HH:mm z",
            "MMM dd, yyyy hh:mm a z",
            "yyyy-MM-dd hh:mm a XXX",
            "dd-MM-yyyy hh:mm a z",
            "dd/MM/yyyy hh:mm a z",
            "EEE, dd MMM yyyy HH:mm:ss z",
            "EEE, dd MMM yyyy HH:mm:ss Z"
        )
        for (pattern in tzPatterns) {
            val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                isLenient = false
                timeZone = explicitTz ?: TimeZone.getTimeZone("UTC")
            }
            val parsed = runCatching { sdf.parse(clean) }.getOrNull()
            if (parsed != null) return parsed.time
        }

        // Date-time patterns using explicitTz if provided, else device local timezone
        val localDateTimePatterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd'T'HH:mm",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd HH:mm",
            "yyyy-MM-dd hh:mm a",
            "yyyy/MM/dd HH:mm:ss",
            "yyyy/MM/dd HH:mm",
            "yyyy/MM/dd hh:mm a",
            "dd-MM-yyyy HH:mm:ss",
            "dd-MM-yyyy HH:mm",
            "dd-MM-yyyy hh:mm:ss a",
            "dd-MM-yyyy hh:mm a",
            "dd/MM/yyyy HH:mm:ss",
            "dd/MM/yyyy HH:mm",
            "dd/MM/yyyy hh:mm:ss a",
            "dd/MM/yyyy hh:mm a",
            "dd.MM.yyyy HH:mm",
            "dd.MM.yyyy hh:mm a",
            "dd MMM yyyy hh:mm a",
            "dd MMM yyyy HH:mm",
            "dd MMM, yyyy hh:mm a",
            "dd MMM, yyyy HH:mm",
            "dd MMM yyyy, hh:mm a",
            "MMM dd, yyyy hh:mm a",
            "MMM dd, yyyy HH:mm",
            "MMM dd yyyy hh:mm a",
            "dd MMM hh:mm a",
            "dd MMM HH:mm",
            "MMM dd hh:mm a",
            "MMM dd HH:mm"
        )
        for (pattern in localDateTimePatterns) {
            val tz = explicitTz ?: TimeZone.getDefault()
            val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                isLenient = false
                timeZone = tz
            }
            val parsed = runCatching { sdf.parse(clean) }.getOrNull()
            if (parsed != null) {
                if (!pattern.contains("yyyy")) {
                    val cal = Calendar.getInstance(tz).apply { time = parsed }
                    val nowCal = Calendar.getInstance(tz).apply { timeInMillis = nowMillis }
                    cal.set(Calendar.YEAR, nowCal.get(Calendar.YEAR))
                    return cal.timeInMillis
                }
                return parsed.time
            }
        }

        // Time-only patterns with inline timezone (e.g. "14:00 +05:30")
        val timeOnlyWithTz = listOf("hh:mm a XXX", "h:mm a XXX", "HH:mm:ss XXX", "HH:mm XXX", "hh:mm a z", "h:mm a z", "HH:mm:ss z", "HH:mm z")
        for (pattern in timeOnlyWithTz) {
            val sdf = SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }
            val parsed = runCatching { sdf.parse(clean) }.getOrNull()
            if (parsed != null) {
                return attachCalendarDay(parsed, explicitTz ?: sdf.timeZone, category, nowMillis)
            }
        }

        val timeOnlyLocal = listOf("hh:mm:ss a", "h:mm:ss a", "hh:mm a", "h:mm a", "HH:mm:ss", "HH:mm")
        for (pattern in timeOnlyLocal) {
            val tz = explicitTz ?: TimeZone.getDefault()
            val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                isLenient = false
                timeZone = tz
            }
            val parsed = runCatching { sdf.parse(clean) }.getOrNull()
            if (parsed != null) {
                return attachCalendarDay(parsed, tz, category, nowMillis)
            }
        }

        return null
    }

    private fun parseDateOnlyString(input: String, nowMillis: Long): Long? {
        val (clean, explicitTz) = normalizeDateTimeInput(input)
        if (clean.isEmpty()) return null
        val tz = explicitTz ?: TimeZone.getDefault()
        val dateOnlyPatterns = listOf(
            "yyyy-MM-dd",
            "yyyy/MM/dd",
            "dd/MM/yyyy",
            "dd-MM-yyyy",
            "dd.MM.yyyy",
            "dd MMM yyyy",
            "dd MMM, yyyy",
            "MMM dd, yyyy",
            "dd MMM",
            "MMM dd"
        )
        for (pattern in dateOnlyPatterns) {
            val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                isLenient = false
                timeZone = tz
            }
            val parsed = runCatching { sdf.parse(clean) }.getOrNull()
            if (parsed != null) {
                val cal = Calendar.getInstance(tz).apply {
                    time = parsed
                    if (!pattern.contains("yyyy")) {
                        val nowCal = Calendar.getInstance(tz).apply { timeInMillis = nowMillis }
                        set(Calendar.YEAR, nowCal.get(Calendar.YEAR))
                    }
                    set(Calendar.HOUR_OF_DAY, 12)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                return cal.timeInMillis
            }
        }
        return null
    }

    private fun attachCalendarDay(
        parsedTime: Date,
        tz: TimeZone,
        category: MatchCategory,
        nowMillis: Long
    ): Long {
        val timeCal = Calendar.getInstance(tz).apply { time = parsedTime }
        val target = Calendar.getInstance(tz).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, timeCal.get(Calendar.HOUR_OF_DAY))
            set(Calendar.MINUTE, timeCal.get(Calendar.MINUTE))
            set(Calendar.SECOND, timeCal.get(Calendar.SECOND))
            set(Calendar.MILLISECOND, 0)
        }
        when (category) {
            MatchCategory.TOMORROW -> target.add(Calendar.DAY_OF_YEAR, 1)
            MatchCategory.UPCOMING -> {
                if (target.timeInMillis <= nowMillis) {
                    target.add(Calendar.DAY_OF_YEAR, 1)
                }
            }
            else -> Unit
        }
        return target.timeInMillis
    }

    private fun parseRelativeCountdownMillis(raw: String): Long? {
        val trimmed = raw.trim()
        trimmed.toLongOrNull()?.let { secs ->
            return if (secs > 0L) secs * 1000L else null
        }

        // Handle "HH:MM:SS" or "MM:SS" anywhere inside strings like "Match Starting in 1:09:39"
        val colonMatch = Regex("\\b(\\d{1,2}):(\\d{2})(?::(\\d{2}))?\\b").find(trimmed)
        if (colonMatch != null) {
            val g1 = colonMatch.groupValues[1].toLongOrNull() ?: 0L
            val g2 = colonMatch.groupValues[2].toLongOrNull() ?: 0L
            val g3 = colonMatch.groupValues[3].toLongOrNull()
            val secs = if (g3 != null) {
                g1 * 3600L + g2 * 60L + g3
            } else {
                g1 * 60L + g2
            }
            if (secs > 0L) return secs * 1000L
        }

        // Handle "2d 4h 15m", "Starts in 4 Hours", "30 mins"
        var totalSeconds = 0L
        var matched = false
        val unitRegex = Regex(
            "(\\d+)\\s*(days?|d|hours?|hrs?|hr|h|minutes?|mins?|min|m|seconds?|secs?|sec|s)\\b",
            RegexOption.IGNORE_CASE
        )
        unitRegex.findAll(trimmed).forEach { m ->
            val v = m.groupValues[1].toLongOrNull() ?: return@forEach
            val unit = m.groupValues[2].lowercase()
            matched = true
            totalSeconds += when {
                unit.startsWith("d") -> v * 86400L
                unit.startsWith("h") -> v * 3600L
                unit.startsWith("m") -> v * 60L
                else -> v
            }
        }
        if (matched && totalSeconds > 0L) return totalSeconds * 1000L

        return null
    }

    private fun formatMatchStartTime(startMillis: Long): String {
        return SimpleDateFormat("dd/MM/yyyy, hh:mm a", Locale.US).format(Date(startMillis))
    }

    private fun resolveDisplayStatusText(
        category: MatchCategory,
        statusRaw: String,
        statusDetailRaw: String,
        statusLabelRaw: String?,
        elapsedRaw: String,
        startsInRaw: String,
        startTimeMillis: Long?,
        nowMillis: Long
    ): String {
        if (statusDetailRaw.isNotBlank()) {
            return statusDetailRaw.trim()
        }

        val genericStatuses = setOf(
            "", "live", "live now", "today", "todays", "today's",
            "tomorrow", "tomorrows", "tomorrow's", "upcoming", "scheduled",
            "fixture", "upcoming match", "match"
        )
        val statusLow = statusRaw.trim().lowercase()
        val hasRichStatus = statusLow !in genericStatuses

        return when (category) {
            MatchCategory.LIVE -> {
                val formattedElapsed = formatElapsedRaw(elapsedRaw)
                when {
                    hasRichStatus && formattedElapsed != null && !statusRaw.contains(formattedElapsed, ignoreCase = true) ->
                        "$statusRaw • $formattedElapsed"
                    hasRichStatus -> statusRaw
                    formattedElapsed != null -> formattedElapsed
                    !statusLabelRaw.isNullOrBlank() -> statusLabelRaw
                    startTimeMillis != null && startTimeMillis <= nowMillis && (nowMillis - startTimeMillis) in 60_000L..(12 * 3_600_000L) ->
                        "Running ${formatHumanDuration(nowMillis - startTimeMillis)}"
                    else -> statusRaw.ifBlank { "Live Now" }
                }
            }
            MatchCategory.ENDED -> statusRaw.ifBlank { statusLabelRaw ?: "Ended" }
            MatchCategory.TODAY, MatchCategory.TOMORROW, MatchCategory.UPCOMING -> {
                val formattedStartsIn = formatStartsInRaw(startsInRaw)
                when {
                    hasRichStatus -> statusRaw
                    formattedStartsIn != null -> formattedStartsIn
                    !statusLabelRaw.isNullOrBlank() -> statusLabelRaw
                    startTimeMillis != null && startTimeMillis > nowMillis ->
                        "Starts in ${formatHumanDuration(startTimeMillis - nowMillis)}"
                    else -> statusRaw.ifBlank { category.label }
                }
            }
        }
    }

    private fun formatElapsedRaw(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        trimmed.toLongOrNull()?.let { num ->
            if (num <= 0L) return null
            val millis = if (num > 10_000L) num * 1000L else num * 60_000L
            return "Running ${formatHumanDuration(millis)}"
        }
        val low = trimmed.lowercase()
        return if (low.contains("run") || low.contains("ago") || low.contains("elapsed") || low.contains("live") || low.contains("min") || low.contains("hour") || low.contains("hr")) {
            if (low.contains("run") || low.contains("ago") || low.contains("elapsed")) trimmed else "Running $trimmed"
        } else {
            "Running $trimmed"
        }
    }

    private fun formatStartsInRaw(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        trimmed.toLongOrNull()?.let { num ->
            if (num <= 0L) return null
            val millis = if (num > 3_600L) num * 1000L else num * 60_000L
            return "Starts in ${formatHumanDuration(millis)}"
        }
        val low = trimmed.lowercase()
        return if (low.contains("start") || low.contains("left") || low.contains("in ")) {
            trimmed
        } else {
            "Starts in $trimmed"
        }
    }

    private fun formatHumanDuration(diffMillis: Long): String {
        val totalMinutes = (diffMillis / 60_000L).coerceAtLeast(1L)
        val days = totalMinutes / 1440L
        val hours = (totalMinutes % 1440L) / 60L
        val minutes = totalMinutes % 60L
        return when {
            days > 0L && hours > 0L -> "${days}d ${hours}h"
            days > 0L -> "$days Day${if (days > 1L) "s" else ""}"
            hours > 0L && minutes == 0L -> "$hours Hour${if (hours > 1L) "s" else ""}"
            hours > 0L -> "${hours}h ${minutes}m"
            else -> "$minutes min${if (minutes > 1L) "s" else ""}"
        }
    }

    private fun inferSportType(sportRaw: String, tournament: String, title: String): String {
        val combined = "$sportRaw $tournament $title".lowercase()
        return when {
            combined.contains("cricket") || combined.contains("t20") || combined.contains("odi") ||
                combined.contains("ipl") || combined.contains("bpl") || combined.contains("psl") ||
                combined.contains("wbbl") || combined.contains("t10") || combined.contains("test") ||
                combined.contains("asia cup") -> "Cricket"
            combined.contains("football") || combined.contains("soccer") || combined.contains("uefa") ||
                combined.contains("premier league") || combined.contains("la liga") ||
                combined.contains("champions") || combined.contains("fifa") || combined.contains("nfl") -> "Football"
            combined.contains("moto") || combined.contains("formula") || combined.contains("f1") ||
                combined.contains("racing") -> "Racing"
            combined.contains("boxing") || combined.contains("ufc") || combined.contains("mma") ||
                combined.contains("martial arts") || combined.contains("wwe") -> "Combat"
            combined.contains("tennis") || combined.contains("atp") || combined.contains("wta") -> "Tennis"
            combined.contains("nba") || combined.contains("basketball") -> "Basketball"
            sportRaw.isNotBlank() -> sportRaw.replaceFirstChar { it.uppercase() }
            else -> "Cricket"
        }
    }

    private fun inferCategory(
        categoryRaw: String,
        statusRaw: String,
        startTimeMillis: Long?,
        isLiveFlag: Boolean? = null,
        isEndedFlag: Boolean? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): MatchCategory {
        if (isLiveFlag == true) return MatchCategory.LIVE
        if (isEndedFlag == true) return MatchCategory.ENDED

        val combined = "$categoryRaw $statusRaw".lowercase()
        val looksScheduledFuture = combined.contains("starts in") || combined.contains("starting in") ||
            combined.contains("starting soon") || combined.contains("live in ") ||
            combined.contains("not started") || combined.contains("scheduled")
        val isExplicitLive = !looksScheduledFuture && (
            Regex("\\blive\\b").containsMatchIn(combined) ||
                combined.contains("in progress") ||
                combined.contains("inplay") || combined.contains("in-play") ||
                combined.contains("playing") || combined.contains("streaming") ||
                combined.contains("1st innings") || combined.contains("2nd innings") ||
                combined.contains("halftime") || combined.contains("half time")
            )
        if (isExplicitLive) return MatchCategory.LIVE

        val isExplicitEnded = Regex(
            "\\b(end|ended|ends|finish|finished|complete|completed|won|beat|result|full time|full-time|stumps|drawn|abandon|abandoned|cancel|canceled|cancelled|expired|closed|ft|aet|pen|past|over)\\b"
        ).containsMatchIn(combined)
        if (isExplicitEnded) return MatchCategory.ENDED

        if (categoryRaw.contains("today", ignoreCase = true)) return MatchCategory.TODAY
        if (categoryRaw.contains("tomorrow", ignoreCase = true)) return MatchCategory.TOMORROW
        if (categoryRaw.equals("later", ignoreCase = true)) return MatchCategory.UPCOMING

        if (startTimeMillis != null) {
            val startCal = Calendar.getInstance().apply { timeInMillis = startTimeMillis }
            val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
            val tomorrowCal = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                add(Calendar.DAY_OF_YEAR, 1)
            }
            val startDayKey = startCal.get(Calendar.YEAR) * 1000 + startCal.get(Calendar.DAY_OF_YEAR)
            val todayKey = nowCal.get(Calendar.YEAR) * 1000 + nowCal.get(Calendar.DAY_OF_YEAR)
            val tomorrowKey = tomorrowCal.get(Calendar.YEAR) * 1000 + tomorrowCal.get(Calendar.DAY_OF_YEAR)

            return when {
                startDayKey < todayKey -> MatchCategory.ENDED
                startTimeMillis < nowMillis - 4 * 3_600_000L -> MatchCategory.ENDED
                startDayKey == todayKey -> MatchCategory.TODAY
                startDayKey == tomorrowKey -> MatchCategory.TOMORROW
                else -> MatchCategory.UPCOMING
            }
        }

        return MatchCategory.UPCOMING
    }

    private fun extractStreams(obj: JSONObject): List<MatchStream> {
        val list = mutableListOf<MatchStream>()

        val directKeys = listOf(
            "mpd", "mpd_url", "mpdUrl", "dash", "dash_url", "dashUrl",
            "m3u8", "m3u8_url", "m3u8Url", "hls", "hls_url", "hlsUrl",
            "stream_url", "streamUrl", "stream", "url", "video_url", "videoUrl",
            "play_url", "playUrl", "play", "live_url", "liveUrl",
            "watch_url", "watchUrl", "embed_url", "embedUrl", "iframe",
            "src", "link", "channel_url", "stream_link", "hd_url", "sd_url"
        )
        for (key in directKeys) {
            val rawVal = obj.optStringAny(key)
            if (rawVal.isNotEmpty()) {
                val parsedJsonVal = tryParseJsonString(rawVal)
                if (parsedJsonVal != null) {
                    extractFromAnyJsonValue(parsedJsonVal, list, obj, key.uppercase())
                } else {
                    addParsedStream(
                        target = list,
                        rawUrl = rawVal,
                        defaultLabel = formatDirectLabel(key, rawVal),
                        qualityTag = inferFormatOrQualityTag(key, rawVal),
                        parentObj = obj,
                        matchFallbackObj = obj
                    )
                }
            }
        }

        for (containerKey in CONTAINER_KEYS) {
            val rawVal = obj.opt(containerKey) ?: continue
            val resolvedVal = if (rawVal is String) tryParseJsonString(rawVal) ?: rawVal else rawVal
            extractFromAnyJsonValue(resolvedVal, list, obj, null)
        }

        // Deep recursive scan across custom match keys without re-scanning structured containers
        deepScanForStreams(
            value = obj,
            currentKey = "",
            parentObj = obj,
            matchObj = obj,
            target = list,
            depth = 0
        )

        return deduplicateStreams(list)
    }

    private fun extractFromAnyJsonValue(
        value: Any,
        target: MutableList<MatchStream>,
        matchObj: JSONObject,
        fallbackLabel: String?
    ) {
        when (value) {
            is JSONArray -> {
                for (i in 0 until value.length()) {
                    when (val item = value.opt(i)) {
                        is String -> addParsedStream(
                            target = target,
                            rawUrl = item,
                            defaultLabel = fallbackLabel ?: "Server ${target.size + 1}",
                            qualityTag = inferFormatOrQualityTag("", item),
                            parentObj = matchObj,
                            matchFallbackObj = matchObj
                        )
                        is JSONObject -> extractFromStreamObject(item, target, target.size, fallbackLabel, matchObj)
                    }
                }
            }
            is JSONObject -> {
                // If this JSONObject is a single stream object (has url/mpd/m3u8/link/src), handle it cleanly
                // without iterating metadata fields like referer/origin/license_url as separate streams.
                val directInside = value.optStringAny(
                    "url", "mpd", "mpd_url", "mpdUrl", "dash", "dash_url", "dashUrl",
                    "m3u8", "m3u8_url", "m3u8Url", "hls", "hls_url", "hlsUrl",
                    "stream_url", "streamUrl", "stream", "link", "src", "file",
                    "play_url", "playUrl", "watch_url", "watchUrl", "embed_url", "embedUrl", "iframe"
                )
                if (directInside.isNotEmpty()) {
                    extractFromStreamObject(value, target, target.size, fallbackLabel, matchObj)
                    return
                }
                value.keys().forEach { mapKey ->
                    val keyLow = mapKey.lowercase()
                    if (NON_STREAM_KEY_HINTS.any { keyLow.contains(it) }) return@forEach
                    when (val item = value.opt(mapKey)) {
                        is String -> {
                            val parsedInner = tryParseJsonString(item)
                            if (parsedInner != null) {
                                extractFromAnyJsonValue(parsedInner, target, matchObj, mapKey.uppercase())
                            } else {
                                addParsedStream(
                                    target = target,
                                    rawUrl = item,
                                    defaultLabel = mapKey.uppercase(),
                                    qualityTag = inferFormatOrQualityTag(mapKey, item),
                                    parentObj = value,
                                    matchFallbackObj = matchObj
                                )
                            }
                        }
                        is JSONObject -> extractFromStreamObject(
                            item = item,
                            target = target,
                            index = target.size,
                            fallbackLabel = mapKey.uppercase(),
                            matchObj = matchObj
                        )
                        is JSONArray -> extractFromAnyJsonValue(item, target, matchObj, mapKey.uppercase())
                    }
                }
            }
            is String -> addParsedStream(
                target = target,
                rawUrl = value,
                defaultLabel = fallbackLabel ?: "Stream ${target.size + 1}",
                qualityTag = inferFormatOrQualityTag("", value),
                parentObj = matchObj,
                matchFallbackObj = matchObj
            )
        }
    }

    private fun extractFromStreamObject(
        item: JSONObject,
        target: MutableList<MatchStream>,
        index: Int,
        fallbackLabel: String? = null,
        matchObj: JSONObject = item
    ) {
        val label = item.optStringAny("name", "label", "title", "server", "channel", "quality", "format")
            .ifBlank { fallbackLabel ?: "Server ${index + 1}" }

        val urlKeys = listOf(
            "directUrl", "direct_url", "rawLink", "raw_link", "proxyUrl", "proxy_url",
            "url", "mpd", "mpd_url", "mpdUrl", "dash", "dash_url", "dashUrl",
            "m3u8", "m3u8_url", "m3u8Url", "hls", "hls_url", "hlsUrl",
            "stream_url", "streamUrl", "stream", "link", "mp4", "src", "file",
            "play_url", "play", "watch_url", "embed_url", "iframe"
        )
        val explicitType = item.optStringAny("type", "stream_type", "streamType")
            .lowercase()
            .ifBlank { null }
        val directUrl = item.optStringAny("directUrl", "direct_url")
        val rawLink = item.optStringAny("rawLink", "raw_link")
        val proxyUrlRaw = item.optStringAny("proxyUrl", "proxy_url")
        val hasServerStyleFields = item.has("directUrl") || item.has("proxyUrl") || item.has("rawLink") ||
            item.has("direct_url") || item.has("proxy_url") || item.has("raw_link")

        if (hasServerStyleFields) {
            val primaryCandidate = directUrl.ifBlank { rawLink }.ifBlank { proxyUrlRaw }
            if (primaryCandidate.isNotEmpty()) {
                val qTag = item.optStringAny("quality", "resolution", "tag", "badge")
                    .ifBlank { inferFormatOrQualityTag("$label ${explicitType.orEmpty()}", primaryCandidate) ?: "" }
                    .ifBlank { null }
                val pipeHeadersFallback = rawLink.takeIf { it.contains("|") }
                addParsedStream(
                    target = target,
                    rawUrl = primaryCandidate,
                    defaultLabel = label,
                    qualityTag = qTag,
                    parentObj = item,
                    matchFallbackObj = matchObj,
                    explicitProxyUrl = normalizeStreamOrImageUrl(proxyUrlRaw),
                    explicitStreamType = explicitType,
                    extraPipeSource = pipeHeadersFallback
                )
            }
        } else {
            for (uKey in urlKeys) {
                val candidate = item.optStringAny(uKey)
                if (candidate.isNotEmpty()) {
                    val qTag = item.optStringAny("quality", "resolution", "tag", "badge")
                        .ifBlank { inferFormatOrQualityTag("$label $uKey ${explicitType.orEmpty()}", candidate) ?: "" }
                        .ifBlank { null }
                    val finalLabel = if (urlKeys.count { item.optStringAny(it).isNotEmpty() } > 1 &&
                        (uKey.contains("mpd", true) || uKey.contains("m3u8", true) || uKey.contains("hls", true) || uKey.contains("dash", true))
                    ) {
                        "$label (${uKey.substringBefore('_').uppercase()})"
                    } else {
                        label
                    }
                    addParsedStream(
                        target = target,
                        rawUrl = candidate,
                        defaultLabel = finalLabel,
                        qualityTag = qTag,
                        parentObj = item,
                        matchFallbackObj = matchObj,
                        explicitProxyUrl = normalizeStreamOrImageUrl(proxyUrlRaw),
                        explicitStreamType = explicitType
                    )
                }
            }
        }

        // Also inspect nested containers inside the item
        listOf("links", "servers", "sources", "streams", "formats", "urls").forEach { nestedKey ->
            val nested = item.opt(nestedKey)
            if (nested != null) {
                extractFromAnyJsonValue(nested, target, matchObj, label)
            }
        }
    }

    private fun deepScanForStreams(
        value: Any,
        currentKey: String,
        parentObj: JSONObject,
        matchObj: JSONObject,
        target: MutableList<MatchStream>,
        depth: Int
    ) {
        if (depth > 5) return
        val lowKey = currentKey.lowercase()
        if (depth == 1 && CONTAINER_KEYS.any { it.equals(currentKey, ignoreCase = true) }) return
        if (NON_STREAM_KEY_HINTS.any { lowKey.contains(it) }) return

        when (value) {
            is JSONObject -> {
                value.keys().forEach { k ->
                    val child = value.opt(k) ?: return@forEach
                    deepScanForStreams(child, k, value, matchObj, target, depth + 1)
                }
            }
            is JSONArray -> {
                for (i in 0 until value.length()) {
                    val child = value.opt(i) ?: continue
                    deepScanForStreams(child, currentKey, parentObj, matchObj, target, depth + 1)
                }
            }
            is String -> {
                val trimmed = value.trim()
                if (trimmed.startsWith("[") || trimmed.startsWith("{")) {
                    val parsed = tryParseJsonString(trimmed)
                    if (parsed != null) {
                        deepScanForStreams(parsed, currentKey, parentObj, matchObj, target, depth + 1)
                        return
                    }
                }
                val lowVal = trimmed.lowercase()
                val isMediaPattern = lowVal.contains(".mpd") || lowVal.contains(".m3u8") ||
                    lowVal.contains(".mp4") || lowVal.contains(".ts") ||
                    lowVal.contains("/hls/") || lowVal.contains("/dash/") ||
                    lowVal.contains("format=mpd") || lowVal.contains("format=m3u8") ||
                    lowKey in EXPLICIT_STREAM_KEYS
                if (isMediaPattern && (lowVal.startsWith("http") || lowVal.startsWith("//") || lowVal.startsWith("/"))) {
                    val label = parentObj.optStringAny("name", "label", "title", "server", "channel")
                        .ifBlank {
                            currentKey.takeIf { it.isNotBlank() && it != "url" && it != "link" }
                                ?.uppercase() ?: "Stream ${target.size + 1}"
                        }
                    addParsedStream(
                        target = target,
                        rawUrl = trimmed,
                        defaultLabel = label,
                        qualityTag = inferFormatOrQualityTag(currentKey, trimmed),
                        parentObj = parentObj,
                        matchFallbackObj = matchObj
                    )
                }
            }
        }
    }

    private fun deduplicateStreams(streams: List<MatchStream>): List<MatchStream> {
        val merged = linkedMapOf<String, MatchStream>()
        for (stream in streams) {
            val key = canonicalStreamKey(stream.url)
            val existing = merged[key]
            if (existing == null) {
                merged[key] = stream
            } else {
                // Keep the richer entry (prefers explicit DRM/headers/https and non-generic labels)
                val existingScore = metadataRichness(existing)
                val newScore = metadataRichness(stream)
                merged[key] = if (newScore > existingScore) {
                    stream.copy(
                        headers = existing.headers + stream.headers,
                        userAgent = stream.userAgent ?: existing.userAgent,
                        referrer = stream.referrer ?: existing.referrer,
                        origin = stream.origin ?: existing.origin,
                        drmScheme = stream.drmScheme ?: existing.drmScheme,
                        drmLicenseUrl = stream.drmLicenseUrl ?: existing.drmLicenseUrl,
                        clearKey = stream.clearKey ?: existing.clearKey,
                        proxyUrl = stream.proxyUrl ?: existing.proxyUrl,
                        streamType = stream.streamType ?: existing.streamType
                    )
                } else {
                    existing.copy(
                        headers = stream.headers + existing.headers,
                        userAgent = existing.userAgent ?: stream.userAgent,
                        referrer = existing.referrer ?: stream.referrer,
                        origin = existing.origin ?: stream.origin,
                        drmScheme = existing.drmScheme ?: stream.drmScheme,
                        drmLicenseUrl = existing.drmLicenseUrl ?: stream.drmLicenseUrl,
                        clearKey = existing.clearKey ?: stream.clearKey,
                        proxyUrl = existing.proxyUrl ?: stream.proxyUrl,
                        streamType = existing.streamType ?: stream.streamType
                    )
                }
            }
        }
        return merged.values.toList()
    }

    private fun metadataRichness(s: MatchStream): Int {
        var score = 0
        if (!s.clearKey.isNullOrBlank() || !s.drmLicenseUrl.isNullOrBlank()) score += 4
        if (s.headers.isNotEmpty() || !s.referrer.isNullOrBlank()) score += 2
        if (s.url.startsWith("https://", true)) score += 1
        if (!s.label.equals("URL", true) && !s.label.equals("STREAM", true) && !s.label.equals("LINK", true)) score += 2
        return score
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
            val hostAndPath = schemeStripped.substring(0, qIdx).trimEnd('/').lowercase()
            val query = schemeStripped.substring(qIdx)
            "$hostAndPath$query"
        } else {
            schemeStripped.trimEnd('/').lowercase()
        }
    }

    private fun addParsedStream(
        target: MutableList<MatchStream>,
        rawUrl: String,
        defaultLabel: String,
        qualityTag: String?,
        parentObj: JSONObject,
        matchFallbackObj: JSONObject,
        explicitProxyUrl: String? = null,
        explicitStreamType: String? = null,
        extraPipeSource: String? = null
    ) {
        val normalized = normalizeStreamOrImageUrl(rawUrl) ?: return
        if (!normalized.startsWith("http://", true) &&
            !normalized.startsWith("https://", true) &&
            !normalized.startsWith("rtmp://", true)
        ) return

        val pipe = M3uParser.splitPipeHeaders(normalized)
        val rawPipe = extraPipeSource?.let { normalizeStreamOrImageUrl(it) }?.let { M3uParser.splitPipeHeaders(it) }
        if (isImageUrl(pipe.cleanUrl)) return

        val headerMap = linkedMapOf<String, String>()
        var ua: String? = null
        var ref: String? = null
        var origin: String? = null

        fun applyHeader(rawKey: String, rawVal: String) {
            normalizeHeaderPairs(rawKey, rawVal).forEach { (k, v) ->
                if (v.isEmpty()) return@forEach
                when {
                    k.equals("user-agent", true) -> ua = v
                    k.equals("referer", true) || k.equals("referrer", true) -> ref = v
                    k.equals("origin", true) -> origin = v
                    else -> headerMap[k] = v
                }
            }
        }

        // 1. Lowest priority: match-level fallback headers & properties
        matchFallbackObj.optStringAny("user_agent", "userAgent", "ua", "User-Agent").takeIf { it.isNotBlank() }?.let { applyHeader("User-Agent", it) }
        matchFallbackObj.optStringAny("referer", "referrer", "http_referer", "Referer", "Referrer").takeIf { it.isNotBlank() }?.let { applyHeader("Referer", it) }
        matchFallbackObj.optStringAny("origin", "http_origin", "Origin").takeIf { it.isNotBlank() }?.let { applyHeader("Origin", it) }

        val matchHeadersObj = matchFallbackObj.opt("headers")?.let { if (it is String) tryParseJsonString(it) as? JSONObject else it as? JSONObject }
        matchHeadersObj?.keys()?.forEach { hk ->
            matchHeadersObj.optString(hk, "").takeIf { it.isNotBlank() }?.let { hv -> applyHeader(hk, hv) }
        }

        // 2. Parent stream-object headers & properties
        parentObj.optStringAny("user_agent", "userAgent", "ua", "User-Agent").takeIf { it.isNotBlank() }?.let { applyHeader("User-Agent", it) }
        parentObj.optStringAny("referer", "referrer", "http_referer", "Referer", "Referrer").takeIf { it.isNotBlank() }?.let { applyHeader("Referer", it) }
        parentObj.optStringAny("origin", "http_origin", "Origin").takeIf { it.isNotBlank() }?.let { applyHeader("Origin", it) }

        val parentHeadersObj = parentObj.opt("headers")?.let { if (it is String) tryParseJsonString(it) as? JSONObject else it as? JSONObject }
        parentHeadersObj?.keys()?.forEach { hk ->
            parentHeadersObj.optString(hk, "").takeIf { it.isNotBlank() }?.let { hv -> applyHeader(hk, hv) }
        }

        val cookie = parentObj.optStringAny("cookie", "Cookie").ifBlank {
            matchFallbackObj.optStringAny("cookie", "Cookie").ifBlank { null }
        }
        if (!cookie.isNullOrBlank() && !headerMap.containsKey("Cookie")) {
            headerMap["Cookie"] = cookie
        }

        // 3. Pipe headers from rawLink or primary URL
        listOfNotNull(rawPipe, pipe).forEach { p ->
            p.extraHeaders.forEach { (k, v) -> applyHeader(k, v) }
            p.userAgent?.let { applyHeader("User-Agent", it) }
            p.referrer?.let { applyHeader("Referer", it) }
            p.origin?.let { applyHeader("Origin", it) }
        }

        val cleanStreamUrl = pipe.cleanUrl.replace(" ", "%20")
        val resolvedType = explicitStreamType?.takeIf { it != "token" } ?: when {
            cleanStreamUrl.contains(".mpd", true) || qualityTag.equals("MPD", true) -> "dash"
            cleanStreamUrl.contains(".m3u8", true) || cleanStreamUrl.contains("/hls", true) || qualityTag.equals("HLS", true) -> "hls"
            else -> null
        }
        val isHlsStream = resolvedType.equals("hls", ignoreCase = true) ||
            cleanStreamUrl.contains(".m3u8", true) ||
            cleanStreamUrl.contains("/hls", true) ||
            qualityTag.equals("HLS", ignoreCase = true)
        val isWeb = if (isHlsStream || resolvedType.equals("dash", true)) false else looksLikeWebEmbed(cleanStreamUrl)

        // Extract DRM / ClearKey / Widevine metadata.
        // Only inherit match-level DRM onto DASH/non-HLS streams so sibling HLS (.m3u8) streams
        // on the same match object do not break due to a match-level ClearKey/Widevine config.
        val allowMatchDrm = !(isHlsStream || isWeb)
        val drmSourceParent = if (parentObj === matchFallbackObj && !allowMatchDrm) null else parentObj
        val rawDrmParent = drmSourceParent?.opt("drm")
        val rawDrmMatch = if (allowMatchDrm) matchFallbackObj.opt("drm") else null
        val drmObj = (if (rawDrmParent is String) tryParseJsonString(rawDrmParent) as? JSONObject else rawDrmParent as? JSONObject)
            ?: (if (rawDrmMatch is String) tryParseJsonString(rawDrmMatch) as? JSONObject else rawDrmMatch as? JSONObject)
        var drmScheme = drmSourceParent?.optStringAny("drm_scheme", "drmScheme", "drm_type", "drmType", "scheme")
            .orEmpty()
            .ifBlank { drmObj?.optStringAny("scheme", "type", "drm_scheme", "drmScheme").orEmpty() }
            .ifBlank { null }
            ?.takeUnless { it == "0" || (isHlsStream && it.equals("clearkey", true)) }
        var drmLicenseUrl = drmSourceParent?.optStringAny("drm_license_url", "drmLicenseUrl", "license_url", "licenseUrl", "drm_license", "drmLicense", "license")
            .orEmpty()
            .ifBlank { drmObj?.optStringAny("license_url", "licenseUrl", "license", "url").orEmpty() }
            .ifBlank { null }

        var clearKey = drmSourceParent?.optStringAny("clearkey", "clearKey", "clear_key", "drm_key", "drmKey", "license_key", "licenseKey")
            .orEmpty()
            .ifBlank { drmObj?.optStringAny("clearkey", "clearKey", "clear_key", "drm_key", "drmKey", "license_key", "licenseKey", "key").orEmpty() }
            .ifBlank { null }
        if (!clearKey.isNullOrBlank() && (clearKey.startsWith("http://", true) || clearKey.startsWith("https://", true))) {
            if (drmLicenseUrl.isNullOrBlank()) drmLicenseUrl = clearKey
            clearKey = null
        }
        val keyId = drmSourceParent?.optStringAny("key_id", "keyId", "kid").orEmpty()
            .ifBlank { drmObj?.optStringAny("key_id", "keyId", "kid").orEmpty() }
        val keySecret = drmSourceParent?.optStringAny("key_value", "keyValue", "drm_secret", "drmSecret").orEmpty()
            .ifBlank { drmObj?.optStringAny("key_value", "keyValue", "key").orEmpty() }
        if (clearKey.isNullOrBlank() && keyId.isNotBlank() && keySecret.isNotBlank()) {
            clearKey = "$keyId:$keySecret"
        }
        // Support clearKey object map {"kid": "key"}
        val clearKeyMap = drmSourceParent?.optJSONObject("keys")
            ?: drmObj?.optJSONObject("keys")
            ?: drmSourceParent?.optJSONObject("clearkey")
            ?: drmSourceParent?.optJSONObject("clearKey")
            ?: drmSourceParent?.optJSONObject("clearKeys")
        if (clearKey.isNullOrBlank() && clearKeyMap != null) {
            val pairs = mutableListOf<String>()
            clearKeyMap.keys().forEach { k ->
                val v = clearKeyMap.optString(k, "").trim()
                if (v.isNotEmpty()) pairs.add("$k:$v")
            }
            if (pairs.isNotEmpty()) clearKey = pairs.joinToString(",")
        }
        if (drmScheme == null && !clearKey.isNullOrBlank()) {
            drmScheme = "clearkey"
        }

        val cleanProxy = explicitProxyUrl
            ?.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
            ?.takeUnless { it == cleanStreamUrl }

        target.add(
            MatchStream(
                label = defaultLabel,
                url = cleanStreamUrl,
                qualityTag = qualityTag,
                userAgent = ua,
                referrer = ref,
                origin = origin,
                headers = headerMap,
                drmScheme = drmScheme,
                drmLicenseUrl = drmLicenseUrl,
                clearKey = clearKey,
                isWebEmbed = isWeb,
                proxyUrl = cleanProxy,
                streamType = resolvedType
            )
        )
    }

    private fun tryParseJsonString(raw: String): Any? {
        val t = raw.trim()
        if (!t.startsWith("[") && !t.startsWith("{")) return null
        return runCatching { JSONTokener(t).nextValue() }.getOrNull()
    }

    private fun formatDirectLabel(key: String, url: String): String {
        val lowUrl = url.lowercase()
        return when {
            key.contains("mpd", true) || key.contains("dash", true) || lowUrl.contains(".mpd") -> "DASH (MPD)"
            key.contains("m3u8", true) || key.contains("hls", true) || lowUrl.contains(".m3u8") -> "HLS (M3U8)"
            key.contains("sd", true) -> "SD Stream"
            else -> "HD Stream"
        }
    }

    private fun inferFormatOrQualityTag(labelOrKey: String, url: String): String? {
        val up = labelOrKey.uppercase()
        val lowUrl = url.lowercase()
        return when {
            up.contains("4K") || up.contains("UHD") -> "4K"
            up.contains("FHD") || up.contains("1080") -> "FHD"
            up.contains("AQ") -> "AQ"
            up.contains("LQ") || up.contains("LOW") || up.contains("480") -> "LQ"
            lowUrl.contains(".mpd") || up.contains("MPD") || up.contains("DASH") -> "MPD"
            lowUrl.contains(".m3u8") || up.contains("M3U8") || up.contains("HLS") -> "HLS"
            up.contains("HD") || up.contains("720") -> "HD"
            else -> null
        }
    }

    private fun looksLikeWebEmbed(url: String): Boolean {
        val low = url.lowercase()
        if (low.contains(".mpd") || low.contains(".m3u8") || low.contains("m3u8") ||
            low.contains("/hls/") || low.contains("format=hls") ||
            low.contains(".mp4") || low.contains(".ts") || low.contains(".mkv")
        ) {
            return false
        }
        return low.contains("/embed") || low.contains("iframe") ||
            low.endsWith(".html") || low.endsWith(".php") ||
            low.contains("youtube.com/watch") || low.contains("youtu.be/")
    }

    private fun isImageUrl(url: String): Boolean {
        val pathOnly = url.substringBefore('?').lowercase()
        return IMAGE_EXTENSIONS.any { pathOnly.endsWith(it) }
    }

    private fun normalizeStreamOrImageUrl(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed == "null") return null
        return when {
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("/") -> "${com.example.security.EndpointVault.matches_origin()}$trimmed"
            else -> trimmed
        }
    }
}

internal fun JSONObject.optStringAny(vararg keys: String): String {
    for (key in keys) {
        if (has(key) && !isNull(key)) {
            val v = optString(key, "").trim()
            if (v.isNotEmpty() && v != "null") return v
        }
    }
    return ""
}

internal fun JSONObject.optBooleanAny(vararg keys: String): Boolean? {
    for (key in keys) {
        if (!has(key) || isNull(key)) continue
        when (val v = opt(key)) {
            is Boolean -> return v
            is Number -> return v.toInt() != 0
            is String -> {
                val t = v.trim().lowercase()
                if (t == "true" || t == "1" || t == "yes") return true
                if (t == "false" || t == "0" || t == "no") return false
            }
        }
    }
    return null
}
