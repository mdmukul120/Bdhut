package com.example.data.repository

import com.example.data.model.MusicPlaylist
import com.example.data.model.MusicTrack
import com.example.data.network.HttpClientProvider
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

class MusicRepository {
    companion object {
        private val BASE_URL: String get() = com.example.security.EndpointVault.music_base()

        fun upgradeImageUrl(url: String?): String? {
            val trimmed = url?.trim()?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                ?: return null
            val httpsUrl = if (trimmed.startsWith("http://") &&
                (trimmed.contains("saavncdn.com", ignoreCase = true) || trimmed.contains("jiosaavn.com", ignoreCase = true))
            ) {
                "https://" + trimmed.removePrefix("http://")
            } else {
                trimmed
            }
            return httpsUrl.replace(
                Regex("([_-])(50x50|150x150)(?=\\.[a-z0-9]+(?:\\?.*)?$)", RegexOption.IGNORE_CASE),
                "$1500x500"
            )
        }
    }

    suspend fun searchPlaylists(query: String = "Hindi top hits", limit: Int = 20): List<MusicPlaylist> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val raw = HttpClientProvider.getString("$BASE_URL/search/playlists?query=$encoded&limit=$limit")
        val root = JSONObject(raw)
        val dataObj = root.optJSONObject("data") ?: root
        val results = dataObj.optJSONArray("results") ?: root.optJSONArray("results") ?: JSONArray()
        val list = mutableListOf<MusicPlaylist>()
        for (i in 0 until results.length()) {
            val obj = results.optJSONObject(i) ?: continue
            val id = obj.optStringAny("id", "playlistId").ifBlank { continue }
            val name = obj.optStringAny("name", "title").ifBlank { "Playlist" }
            val subtitle = obj.optStringAny("subtitle", "description", "language").ifBlank { "Curated Mix" }
            val songCount = obj.optInt("songCount", 0)
            val imageUrl = extractBestImage(obj)
            list.add(
                MusicPlaylist(
                    id = id,
                    name = decodeHtmlEntities(name),
                    subtitle = decodeHtmlEntities(subtitle),
                    imageUrl = imageUrl,
                    songCount = songCount
                )
            )
        }
        return list.distinctBy { it.id }
    }

    suspend fun fetchPlaylistTracks(playlistId: String = "1167751266", page: Int = 1, limit: Int = 20): List<MusicTrack> {
        val encodedId = URLEncoder.encode(playlistId, "UTF-8")
        val raw = HttpClientProvider.getString("$BASE_URL/playlists?id=$encodedId&page=$page&limit=$limit")
        val root = JSONObject(raw)
        val dataObj = root.optJSONObject("data") ?: root
        val songsArr = dataObj.optJSONArray("songs")
            ?: dataObj.optJSONArray("results")
            ?: root.optJSONArray("songs")
            ?: JSONArray()
        val parsed = parseSongsArray(songsArr)
        if (parsed.isNotEmpty()) return parsed
        return hydrateSongsByIds(extractSongIds(songsArr))
    }

    suspend fun searchSongs(query: String): List<MusicTrack> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val encoded = URLEncoder.encode(trimmed, "UTF-8")

        // Primary: dedicated /api/search/songs returns full song objects with playable downloadUrl arrays
        var primaryError: Throwable? = null
        val directTracks = try {
            val songsRaw = HttpClientProvider.getString("$BASE_URL/search/songs?query=$encoded&limit=25")
            parseSearchSongsResponse(songsRaw)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            primaryError = e
            emptyList()
        }
        if (directTracks.isNotEmpty()) return directTracks

        // Fallback: /api/search returns summary items (often missing downloadUrl); extract & hydrate IDs via /api/songs
        val searchRaw = try {
            HttpClientProvider.getString("$BASE_URL/search?query=$encoded")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (primaryError != null) throw primaryError
            throw e
        }

        val summaryTracks = parseSearchSongsResponse(searchRaw)
        if (summaryTracks.isNotEmpty()) return summaryTracks

        val candidateIds = extractCandidateSongIdsFromGlobalSearch(searchRaw)
        if (candidateIds.isNotEmpty()) {
            val hydrated = hydrateSongsByIds(candidateIds)
            if (hydrated.isNotEmpty()) return hydrated
        }
        return emptyList()
    }

    internal fun parseSearchSongsResponse(raw: String): List<MusicTrack> {
        val root = JSONObject(raw)
        val dataNode = root.opt("data")
        val arraysToTry = mutableListOf<JSONArray>()

        when (dataNode) {
            is JSONArray -> arraysToTry.add(dataNode)
            is JSONObject -> {
                dataNode.optJSONArray("results")?.let { arraysToTry.add(it) }
                dataNode.optJSONObject("songs")?.optJSONArray("results")?.let { arraysToTry.add(it) }
                dataNode.optJSONArray("songs")?.let { arraysToTry.add(it) }
                dataNode.optJSONObject("topQuery")?.optJSONArray("results")?.let { arraysToTry.add(it) }
            }
        }
        root.optJSONArray("results")?.let { arraysToTry.add(it) }
        root.optJSONArray("songs")?.let { arraysToTry.add(it) }

        val seenIds = HashSet<String>()
        val collected = mutableListOf<MusicTrack>()
        for (arr in arraysToTry) {
            for (track in parseSongsArray(arr)) {
                if (seenIds.add(track.id)) {
                    collected.add(track)
                }
            }
        }
        return collected
    }

    private fun extractCandidateSongIdsFromGlobalSearch(raw: String): List<String> {
        val root = JSONObject(raw)
        val dataObj = root.optJSONObject("data") ?: root
        val arrays = listOfNotNull(
            dataObj.optJSONObject("songs")?.optJSONArray("results"),
            dataObj.optJSONObject("topQuery")?.optJSONArray("results"),
            dataObj.optJSONArray("results"),
            dataObj.optJSONArray("songs")
        )
        val ids = LinkedHashSet<String>()
        for (arr in arrays) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val type = obj.optString("type", "").lowercase()
                if (type.isNotBlank() && type != "song") continue
                val id = obj.optStringAny("id", "songId").trim()
                if (id.isNotBlank()) ids.add(id)
                if (ids.size >= 20) break
            }
            if (ids.size >= 20) break
        }
        return ids.toList()
    }

    private fun extractSongIds(arr: JSONArray): List<String> {
        val ids = LinkedHashSet<String>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optStringAny("id", "songId").trim()
            if (id.isNotBlank()) ids.add(id)
        }
        return ids.take(20)
    }

    private suspend fun hydrateSongsByIds(ids: List<String>): List<MusicTrack> {
        if (ids.isEmpty()) return emptyList()
        val encodedIds = URLEncoder.encode(ids.joinToString(","), "UTF-8")
        val raw = runCatching {
            HttpClientProvider.getString("$BASE_URL/songs?ids=$encodedIds")
        }.getOrElse { err ->
            if (err is CancellationException) throw err
            return emptyList()
        }
        val root = JSONObject(raw)
        val dataNode = root.opt("data")
        return when (dataNode) {
            is JSONArray -> parseSongsArray(dataNode)
            is JSONObject -> {
                val arr = dataNode.optJSONArray("songs")
                    ?: dataNode.optJSONArray("results")
                    ?: JSONArray().put(dataNode)
                parseSongsArray(arr)
            }
            else -> emptyList()
        }
    }

    private fun parseSongsArray(arr: JSONArray): List<MusicTrack> {
        val list = mutableListOf<MusicTrack>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val type = obj.optString("type", "").lowercase()
            if (type.isNotBlank() && type != "song") continue

            val id = obj.optStringAny("id", "songId").ifBlank { "track_$i" }
            val title = decodeHtmlEntities(obj.optStringAny("name", "title", "song").ifBlank { "Untitled Track" })
            val artist = decodeHtmlEntities(extractArtists(obj).ifBlank { "CricPlay Music" })
            val album = decodeHtmlEntities(
                obj.optJSONObject("album")?.optStringAny("name", "title")
                    ?: obj.optStringAny("album", "subtitle")
            )
            val duration = obj.optInt("duration", obj.optString("duration", "0").toIntOrNull() ?: 0)
            val imageUrl = extractBestImage(obj)
            val audioUrl = extractBestDownloadUrl(obj)
            if (audioUrl.isNotBlank()) {
                list.add(
                    MusicTrack(
                        id = id,
                        title = title,
                        artist = artist,
                        album = album,
                        durationSeconds = duration,
                        imageUrl = imageUrl,
                        audioUrl = audioUrl
                    )
                )
            }
        }
        return list.distinctBy { it.id }
    }

    private fun extractArtists(obj: JSONObject): String {
        val artistsObj = obj.optJSONObject("artists")
        val primaryArr = artistsObj?.optJSONArray("primary")
        if (primaryArr != null && primaryArr.length() > 0) {
            val names = mutableListOf<String>()
            for (i in 0 until primaryArr.length()) {
                val name = primaryArr.optJSONObject(i)?.optString("name", "")?.trim()
                if (!name.isNullOrEmpty()) names.add(name)
            }
            if (names.isNotEmpty()) return names.joinToString(", ")
        }
        return obj.optStringAny("primaryArtists", "singers", "artist", "subtitle")
    }

    private fun extractBestImage(obj: JSONObject): String? {
        val imgField = obj.opt("image")
        return when (imgField) {
            is JSONArray -> {
                var bestUrl: String? = null
                var bestResolution = -1
                for (i in 0 until imgField.length()) {
                    val item = imgField.optJSONObject(i)
                    val url = item?.optStringAny("url", "link")?.trim().orEmpty()
                    if (url.startsWith("http", ignoreCase = true)) {
                        val quality = item?.optString("quality", "").orEmpty()
                        val score = quality.substringBefore("x").filter { it.isDigit() }.toIntOrNull()
                            ?: Regex("[_-](\\d{2,4})x\\1", RegexOption.IGNORE_CASE)
                                .find(url)?.groupValues?.getOrNull(1)?.toIntOrNull()
                            ?: i
                        if (score >= bestResolution) {
                            bestResolution = score
                            bestUrl = upgradeImageUrl(url)
                        }
                    }
                }
                bestUrl
            }
            is String -> imgField.takeIf { it.startsWith("http", ignoreCase = true) }?.let { upgradeImageUrl(it) }
            else -> null
        }
    }

    private fun extractBestDownloadUrl(obj: JSONObject): String {
        val dlField = obj.opt("downloadUrl")
            ?: obj.opt("media_url")
            ?: obj.opt("mediaUrl")
            ?: obj.opt("streamUrl")
            ?: obj.opt("audioUrl")
            ?: obj.optJSONObject("more_info")?.opt("media_url")

        val resolved = when (dlField) {
            is JSONArray -> {
                var preferredUrl = ""
                var bestQualityScore = -1
                for (i in 0 until dlField.length()) {
                    val item = dlField.optJSONObject(i)
                    val url = item?.optStringAny("url", "link").orEmpty()
                    if (url.startsWith("http")) {
                        val quality = item?.optString("quality", "").orEmpty()
                        val score = quality.filter { it.isDigit() }.toIntOrNull() ?: i
                        if (score >= bestQualityScore) {
                            bestQualityScore = score
                            preferredUrl = url
                        }
                    }
                }
                preferredUrl
            }
            is String -> if (dlField.startsWith("http")) dlField else ""
            else -> ""
        }
        if (resolved.isNotBlank()) return normalizeMediaUrl(resolved)

        // Never treat jiosaavn.com HTML webpage URLs as playable audio streams.
        val rawUrl = obj.optString("url", "")
        return if (isLikelyPlayableAudioUrl(rawUrl)) normalizeMediaUrl(rawUrl) else ""
    }

    private fun isLikelyPlayableAudioUrl(url: String): Boolean {
        if (!url.startsWith("http")) return false
        val lower = url.lowercase()
        if (lower.contains("jiosaavn.com/song") ||
            lower.contains("jiosaavn.com/album") ||
            lower.contains("jiosaavn.com/artist") ||
            lower.contains("jiosaavn.com/featured")
        ) {
            return false
        }
        return lower.contains("saavncdn.com") ||
            lower.contains(".mp3") ||
            lower.contains(".mp4") ||
            lower.contains(".m4a") ||
            lower.contains(".aac") ||
            lower.contains(".m3u8") ||
            lower.contains(".ogg") ||
            lower.contains(".wav") ||
            lower.contains(".flac")
    }

    private fun normalizeMediaUrl(url: String): String {
        return if (url.startsWith("http://") &&
            (url.contains("saavncdn.com", ignoreCase = true) || url.contains("jiosaavn.com", ignoreCase = true))
        ) {
            "https://" + url.removePrefix("http://")
        } else {
            url
        }
    }

    private fun decodeHtmlEntities(input: String): String {
        return input
            .replace("&quot;", "\"")
            .replace("&amp;", "&")
            .replace("&#039;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
    }
}
