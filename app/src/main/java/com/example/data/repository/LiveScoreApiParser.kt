package com.example.data.repository

import com.example.data.model.ScoreMatchItem
import com.example.data.model.ScoreSportType
import com.example.data.model.ScoreStageChip
import com.example.data.model.ScoreStatus
import com.example.security.EndpointVault
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

internal object LiveScoreApiParser {
    private val LIVESCORE_LOGO_BASE get() = EndpointVault.ls_logo_base()
    private val NEXT_BUILD_ID_REGEX = Regex(""""buildId"\s*:\s*"([A-Za-z0-9_-]{6,64})"""")
    private val NEXT_DATA_SCRIPT_REGEX = Regex(
        """<script[^>]*id=["']__NEXT_DATA__["'][^>]*>(.*?)</script>""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )

    fun extractBuildIdFromHtml(html: String): String? {
        return NEXT_BUILD_ID_REGEX.find(html)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
    }

    fun extractNextDataJsonFromHtml(html: String): String? {
        return NEXT_DATA_SCRIPT_REGEX.find(html)?.groupValues?.getOrNull(1)?.trim()?.takeIf {
            it.startsWith("{")
        }
    }

    fun parseLiveScorePayload(
        rawJson: String,
        sport: ScoreSportType
    ): List<ScoreMatchItem> {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty() || !trimmed.startsWith("{")) return emptyList()
        val root = runCatching { JSONObject(trimmed) }.getOrNull() ?: return emptyList()

        val stages = findStagesArray(root) ?: return emptyList()
        val out = mutableListOf<ScoreMatchItem>()

        for (sIdx in 0 until stages.length()) {
            val stage = stages.optJSONObject(sIdx) ?: continue
            val stageName = stage.optStringAny("Snm", "CompN", "Scd", "name", "title")
            val countryName = stage.optStringAny("Cnm", "CnmT", "country", "category")
                .takeIf { it.isNotBlank() && !it.equals("null", true) }
            val tournament = when {
                !countryName.isNullOrBlank() && stageName.isNotBlank() &&
                    !stageName.contains(countryName, ignoreCase = true) -> "$countryName • $stageName"
                stageName.isNotBlank() -> stageName
                !countryName.isNullOrBlank() -> countryName
                else -> "${sport.label} Live"
            }

            val events = stage.optJSONArray("Events") ?: continue
            for (eIdx in 0 until events.length()) {
                val ev = events.optJSONObject(eIdx) ?: continue
                parseLiveScoreEvent(
                    ev = ev,
                    sport = sport,
                    tournament = tournament,
                    countryName = countryName,
                    index = eIdx
                )?.let(out::add)
            }
        }

        return out.distinctBy { it.id }
    }

    fun parseSoccerStageSearchJson(raw: String): List<ScoreStageChip> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()

        val out = mutableListOf<ScoreStageChip>()
        val seenIds = mutableSetOf<String>()

        fun addStageObj(obj: JSONObject, fallbackIdx: Int) {
            val name = obj.optStringAny("Snm", "stageName", "name", "title", "Scd")
            if (name.isBlank()) return
            val id = obj.optStringAny("Sid", "stageId", "id", "Scd")
                .ifBlank { "${name}_$fallbackIdx".lowercase().replace(Regex("[^a-z0-9]+"), "_") }
            if (!seenIds.add(id)) return

            val country = obj.optStringAny("Cnm", "countryName", "country", "Ccd")
            val badgeRaw = obj.optStringAny("badgeUrl", "logo", "img", "Img", "flagUrl")
            val badgeUrl = resolveLiveScoreLogoUrl(badgeRaw)

            out.add(
                ScoreStageChip(
                    id = id,
                    name = name,
                    country = country,
                    logoUrl = badgeUrl
                )
            )
        }

        when (val root = runCatching { JSONTokener(trimmed).nextValue() }.getOrNull()) {
            is JSONArray -> {
                for (i in 0 until root.length()) {
                    root.optJSONObject(i)?.let { addStageObj(it, i) }
                }
            }
            is JSONObject -> {
                val candidateArrays = listOfNotNull(
                    root.optJSONArray("Stages"),
                    root.optJSONArray("stages"),
                    root.optJSONArray("results"),
                    root.optJSONArray("data"),
                    root.optJSONArray("items")
                )
                candidateArrays.forEach { arr ->
                    for (i in 0 until arr.length()) {
                        arr.optJSONObject(i)?.let { obj ->
                            val nestedStage = obj.optJSONObject("stage")
                            if (nestedStage != null) addStageObj(nestedStage, i)
                            else addStageObj(obj, i)
                        }
                    }
                }
                if (out.isEmpty()) {
                    val dataObj = root.optJSONObject("data") ?: root.optJSONObject("result")
                    if (dataObj != null) {
                        listOf("Stages", "stages", "results", "items").forEach { key ->
                            val arr = dataObj.optJSONArray(key) ?: return@forEach
                            for (i in 0 until arr.length()) {
                                arr.optJSONObject(i)?.let { addStageObj(it, i) }
                            }
                        }
                    }
                }
            }
        }
        return out
    }

    private fun findStagesArray(root: JSONObject): JSONArray? {
        root.optJSONArray("Stages")?.takeIf { it.length() > 0 }?.let { return it }

        val pageProps = root.optJSONObject("props")?.optJSONObject("pageProps")
            ?: root.optJSONObject("pageProps")
        val candidates = listOfNotNull(
            pageProps?.optJSONObject("initialData"),
            pageProps?.optJSONObject("initialEventData"),
            pageProps?.optJSONObject("data"),
            pageProps
        )
        for (obj in candidates) {
            val arr = obj.optJSONArray("Stages") ?: obj.optJSONArray("stages")
            if (arr != null && arr.length() > 0) return arr
        }

        // Shallow BFS fallback in case LiveScore moves initialData wrapper key
        val queue = ArrayDeque<JSONObject>()
        queue.add(pageProps ?: root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 40) {
            val current = queue.removeFirst()
            visited++
            val stages = current.optJSONArray("Stages") ?: current.optJSONArray("stages")
            if (stages != null && stages.length() > 0) return stages
            val keys = current.keys()
            while (keys.hasNext()) {
                val child = current.optJSONObject(keys.next())
                if (child != null) queue.add(child)
            }
        }
        return null
    }

    private fun parseLiveScoreEvent(
        ev: JSONObject,
        sport: ScoreSportType,
        tournament: String,
        countryName: String?,
        index: Int
    ): ScoreMatchItem? {
        val t1Obj = ev.optJSONArray("T1")?.optJSONObject(0) ?: ev.optJSONObject("T1")
        val t2Obj = ev.optJSONArray("T2")?.optJSONObject(0) ?: ev.optJSONObject("T2")

        val team1 = t1Obj?.optStringAny("Nm", "Abr", "name").orEmpty().ifBlank { return null }
        val team2 = t2Obj?.optStringAny("Nm", "Abr", "name").orEmpty().ifBlank { return null }

        val logo1 = resolveLiveScoreLogoUrl(t1Obj?.optStringAny("Img", "logo", "img"))
        val logo2 = resolveLiveScoreLogoUrl(t2Obj?.optStringAny("Img", "logo", "img"))

        val eps = ev.optStringAny("Eps", "EpsL", "status").trim()
        val epr = ev.optInt("Epr", -1)
        val esd = ev.optStringAny("Esd", "startTime").trim()
        val timeLabel = formatLiveScoreEsd(esd)

        var team1Score: String? = null
        var team2Score: String? = null
        var team1Active = false
        var team2Active = false
        var periodScores: String? = null
        var matchNote: String? = ev.optStringAny("ECo", "ErnInf", "note", "commentary")
            .takeIf { it.isNotBlank() && !it.equals("null", true) }

        when (sport) {
            ScoreSportType.CRICKET -> {
                team1Score = formatCricketSideScore(ev, side = 1)
                team2Score = formatCricketSideScore(ev, side = 2)
                val ebat = ev.optInt("Ebat", 0)
                team1Active = ebat == 1
                team2Active = ebat == 2
            }
            ScoreSportType.TENNIS -> {
                val sets1 = ev.optStringAny("Tr1").takeIf { it.isNotBlank() && !it.equals("null", true) }
                val sets2 = ev.optStringAny("Tr2").takeIf { it.isNotBlank() && !it.equals("null", true) }
                val livePts1 = ev.optStringAny("Tr1G").takeIf { it.isNotBlank() && !it.equals("null", true) }
                val livePts2 = ev.optStringAny("Tr2G").takeIf { it.isNotBlank() && !it.equals("null", true) }

                val setPairs = (1..5).mapNotNull { setIdx ->
                    val g1 = ev.optStringAny("Tr1S$setIdx").takeIf { it.isNotBlank() && !it.equals("null", true) }
                    val g2 = ev.optStringAny("Tr2S$setIdx").takeIf { it.isNotBlank() && !it.equals("null", true) }
                    if (g1 != null || g2 != null) {
                        "${g1 ?: "0"}-${g2 ?: "0"}"
                    } else {
                        null
                    }
                }
                if (setPairs.isNotEmpty()) {
                    periodScores = "Sets: " + setPairs.joinToString("  •  ")
                }

                val setGames1 = (1..5).mapNotNull { setIdx ->
                    ev.optStringAny("Tr1S$setIdx").takeIf { it.isNotBlank() && !it.equals("null", true) }
                }
                val setGames2 = (1..5).mapNotNull { setIdx ->
                    ev.optStringAny("Tr2S$setIdx").takeIf { it.isNotBlank() && !it.equals("null", true) }
                }
                team1Score = when {
                    sets1 != null && setGames1.isNotEmpty() -> "$sets1 (${setGames1.joinToString(" ")})"
                    sets1 != null -> sets1
                    setGames1.isNotEmpty() -> setGames1.joinToString(" ")
                    else -> null
                }
                team2Score = when {
                    sets2 != null && setGames2.isNotEmpty() -> "$sets2 (${setGames2.joinToString(" ")})"
                    sets2 != null -> sets2
                    setGames2.isNotEmpty() -> setGames2.joinToString(" ")
                    else -> null
                }
                if (livePts1 != null && livePts2 != null && matchNote.isNullOrBlank()) {
                    matchNote = "Current game: $livePts1 - $livePts2"
                }
                val esrv = ev.optInt("Esrv", 0)
                team1Active = esrv == 1
                team2Active = esrv == 2
            }
            ScoreSportType.BASKETBALL -> {
                team1Score = ev.optStringAny("Tr1").takeIf { it.isNotBlank() && !it.equals("null", true) }
                team2Score = ev.optStringAny("Tr2").takeIf { it.isNotBlank() && !it.equals("null", true) }
                val quarters = listOf("1" to "Q1", "2" to "Q2", "3" to "Q3", "4" to "Q4", "OT" to "OT")
                    .mapNotNull { (suffix, label) ->
                        val q1 = ev.optStringAny("Tr1Q$suffix", "Tr1$suffix").takeIf { it.isNotBlank() && !it.equals("null", true) }
                        val q2 = ev.optStringAny("Tr2Q$suffix", "Tr2$suffix").takeIf { it.isNotBlank() && !it.equals("null", true) }
                        if (q1 != null || q2 != null) "$label ${q1 ?: "0"}-${q2 ?: "0"}" else null
                    }
                if (quarters.isNotEmpty()) periodScores = quarters.joinToString(" • ")
            }
            ScoreSportType.HOCKEY -> {
                team1Score = ev.optStringAny("Tr1").takeIf { it.isNotBlank() && !it.equals("null", true) }
                team2Score = ev.optStringAny("Tr2").takeIf { it.isNotBlank() && !it.equals("null", true) }
                val periods = listOf("1" to "P1", "2" to "P2", "3" to "P3", "OT" to "OT")
                    .mapNotNull { (suffix, label) ->
                        val p1 = ev.optStringAny("Tr1P$suffix").takeIf { it.isNotBlank() && !it.equals("null", true) }
                        val p2 = ev.optStringAny("Tr2P$suffix").takeIf { it.isNotBlank() && !it.equals("null", true) }
                        if (p1 != null || p2 != null) "$label ${p1 ?: "0"}-${p2 ?: "0"}" else null
                    }
                if (periods.isNotEmpty()) periodScores = periods.joinToString(" • ")
            }
            ScoreSportType.FOOTBALL -> {
                team1Score = ev.optStringAny("Tr1").takeIf { it.isNotBlank() && !it.equals("null", true) }
                team2Score = ev.optStringAny("Tr2").takeIf { it.isNotBlank() && !it.equals("null", true) }
                val ht1 = ev.optStringAny("Trh1").takeIf { it.isNotBlank() && !it.equals("null", true) }
                val ht2 = ev.optStringAny("Trh2").takeIf { it.isNotBlank() && !it.equals("null", true) }
                val pen1 = ev.optStringAny("Trp1").takeIf { it.isNotBlank() && !it.equals("null", true) }
                val pen2 = ev.optStringAny("Trp2").takeIf { it.isNotBlank() && !it.equals("null", true) }
                periodScores = buildList {
                    if (ht1 != null && ht2 != null) add("HT $ht1-$ht2")
                    if (pen1 != null && pen2 != null) add("Pen $pen1-$pen2")
                }.takeIf { it.isNotEmpty() }?.joinToString(" • ")
            }
        }

        val status = resolveLiveScoreStatus(eps = eps, epr = epr, score1 = team1Score, score2 = team2Score)
        val statusText = when {
            status == ScoreStatus.UPCOMING && (eps.equals("NS", true) || eps.isBlank()) -> "Upcoming"
            eps.isNotBlank() -> eps
            else -> status.label
        }

        val eid = ev.optStringAny("Eid", "id").ifBlank {
            "${sport.slug}_${team1}_${team2}_$index".lowercase().replace(Regex("[^a-z0-9]+"), "_")
        }

        return ScoreMatchItem(
            id = "ls_${sport.slug}_$eid",
            sport = sport,
            tournament = tournament,
            team1 = team1,
            team2 = team2,
            team1Logo = logo1,
            team2Logo = logo2,
            team1Score = team1Score,
            team2Score = team2Score,
            team1Active = team1Active,
            team2Active = team2Active,
            status = status,
            statusText = statusText,
            timeLabel = timeLabel,
            matchNote = matchNote,
            periodScores = periodScores,
            countryName = countryName,
            sourceLabel = "LiveScore"
        )
    }

    private fun formatCricketSideScore(ev: JSONObject, side: Int): String? {
        val runs1 = ev.optStringAny("Tr${side}C1").takeIf { it.isNotBlank() && !it.equals("null", true) }
        val wkts1 = ev.optStringAny("Tr${side}CW1").takeIf { it.isNotBlank() && !it.equals("null", true) }
        val overs1 = ev.optStringAny("Tr${side}CO1").takeIf { it.isNotBlank() && !it.equals("null", true) }

        val runs2 = ev.optStringAny("Tr${side}C2").takeIf { it.isNotBlank() && !it.equals("null", true) }
        val wkts2 = ev.optStringAny("Tr${side}CW2").takeIf { it.isNotBlank() && !it.equals("null", true) }
        val overs2 = ev.optStringAny("Tr${side}CO2").takeIf { it.isNotBlank() && !it.equals("null", true) }

        val inn1 = runs1?.let { r ->
            val base = if (wkts1 != null) "$r/$wkts1" else r
            if (overs1 != null && runs2 == null) "$base ($overs1 ov)" else base
        }
        val inn2 = runs2?.let { r ->
            val base = if (wkts2 != null) "$r/$wkts2" else r
            if (overs2 != null) "$base ($overs2 ov)" else base
        }

        return when {
            inn1 != null && inn2 != null -> "$inn1 & $inn2"
            inn1 != null -> inn1
            else -> ev.optStringAny("Tr$side").takeIf { it.isNotBlank() && !it.equals("null", true) }
        }
    }

    internal fun resolveLiveScoreStatus(
        eps: String,
        epr: Int,
        score1: String?,
        score2: String?
    ): ScoreStatus {
        val low = eps.trim().lowercase()
        return when {
            epr == 1 -> ScoreStatus.LIVE
            epr == 2 -> ScoreStatus.FINISHED
            low == "ns" || low == "sched" || low == "scheduled" || low == "tbd" -> ScoreStatus.UPCOMING
            low == "ft" || low == "aet" || low == "ap" || low == "ret." || low == "w.o." ||
                low == "canc." || low == "postp." || low == "aban." || low == "finished" ||
                low.contains("won by") || low.contains("drawn") -> ScoreStatus.FINISHED
            low.contains("'") || low == "ht" || low == "live" || low == "1h" || low == "2h" ||
                low.startsWith("q") || low.startsWith("p") || low.startsWith("s") ||
                low.contains("inn") || low.contains("stump") || low.contains("break") ||
                low.contains("day") || low.contains("ot") -> ScoreStatus.LIVE
            epr == 0 -> ScoreStatus.UPCOMING
            !score1.isNullOrBlank() || !score2.isNullOrBlank() -> ScoreStatus.LIVE
            else -> ScoreStatus.UPCOMING
        }
    }

    internal fun formatLiveScoreEsd(esd: String): String {
        val digits = esd.filter { it.isDigit() }
        if (digits.length < 12) return ""
        return runCatching {
            val sdf = SimpleDateFormat("yyyyMMddHHmmss", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val parsed = sdf.parse(digits.take(14).padEnd(14, '0')) ?: return ""
            SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(parsed)
        }.getOrDefault("")
    }

    internal fun resolveLiveScoreLogoUrl(raw: String?): String? {
        val clean = raw?.trim().orEmpty()
        if (clean.isBlank() || clean.equals("null", true)) return null
        return when {
            clean.startsWith("https://", true) -> clean
            clean.startsWith("http://", true) -> "https://${clean.removePrefix("http://")}"
            clean.startsWith("//") -> "https:$clean"
            clean.startsWith("/") -> "${EndpointVault.ls_origin()}$clean"
            else -> "$LIVESCORE_LOGO_BASE$clean"
        }
    }
}
