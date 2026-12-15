package com.example.data.local

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.model.ChannelItem
import com.example.data.network.HttpClientProvider
import com.example.data.network.M3uParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

enum class CustomSourceType(val label: String) {
    M3U_FILE("Local File"),
    M3U_URL("M3U URL"),
    DIRECT_LINK("Stream Link"),
    JSON("JSON")
}

data class CustomPlaylist(
    val id: String,
    val name: String,
    val sourceType: CustomSourceType,
    val sourceLocation: String,
    val channels: List<ChannelItem>,
    val createdAtMillis: Long = System.currentTimeMillis()
)

class LocalMediaStore(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val playlistsFile: File
        get() = File(appContext.filesDir, PLAYLISTS_FILE_NAME)

    fun isDataSaverEnabled(): Boolean = prefs.getBoolean(KEY_DATA_SAVER, false)

    fun setDataSaverEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DATA_SAVER, enabled).apply()
    }

    fun loadPlaylists(): List<CustomPlaylist> {
        val file = playlistsFile
        if (!file.exists()) return emptyList()
        return runCatching {
            val raw = com.example.security.CricPlaySecureStorage.readEncryptedFile(
                appContext,
                file,
                PLAYLISTS_FILE_NAME
            )
            decodePlaylistsJson(raw)
        }.getOrDefault(emptyList())
    }

    fun savePlaylists(playlists: List<CustomPlaylist>) {
        runCatching {
            val json = encodePlaylistsJson(playlists)
            com.example.security.CricPlaySecureStorage.writeEncryptedFile(
                appContext,
                playlistsFile,
                PLAYLISTS_FILE_NAME,
                json
            )
        }
    }

    fun addPlaylist(playlist: CustomPlaylist): List<CustomPlaylist> {
        val updated = listOf(playlist) + loadPlaylists().filterNot { it.id == playlist.id }
        savePlaylists(updated)
        return updated
    }

    fun deletePlaylist(playlistId: String): List<CustomPlaylist> {
        val updated = loadPlaylists().filterNot { it.id == playlistId }
        savePlaylists(updated)
        return updated
    }

    suspend fun importFromDocumentUri(uri: Uri, customTitle: String? = null): Result<CustomPlaylist> =
        withContext(Dispatchers.IO) {
            runCatching {
                val fileName = resolveDisplayName(uri) ?: "Local Playlist"
                val content = appContext.contentResolver.openInputStream(uri)?.use { stream ->
                    stream.bufferedReader().readText()
                } ?: throw IllegalStateException("Unable to read selected file.")

                val resolvedTitle = customTitle?.trim()?.takeIf { it.isNotEmpty() }
                    ?: fileName.substringBeforeLast('.').ifBlank { "Local Playlist" }
                val trimmed = content.trim()
                val sourceType = if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
                    CustomSourceType.JSON
                } else {
                    CustomSourceType.M3U_FILE
                }
                val channels = parseUserInputToChannels(
                    title = resolvedTitle,
                    rawInput = trimmed
                )
                if (channels.isEmpty()) {
                    throw IllegalArgumentException("No valid streams found in the selected file.")
                }
                CustomPlaylist(
                    id = UUID.randomUUID().toString(),
                    name = resolvedTitle,
                    sourceType = sourceType,
                    sourceLocation = fileName,
                    channels = channels
                )
            }
        }

    suspend fun importFromTextOrUrl(title: String, rawInput: String): Result<CustomPlaylist> =
        withContext(Dispatchers.IO) {
            runCatching {
                val trimmed = rawInput.trim()
                require(trimmed.isNotEmpty()) { "Please enter an M3U URL, m3u8 link, or JSON." }

                val cleanTitle = title.trim().ifBlank { "Custom Playlist" }
                val isSingleLineUrl = !trimmed.contains('\n') &&
                    (trimmed.startsWith("http://", true) ||
                        trimmed.startsWith("https://", true) ||
                        trimmed.startsWith("rtmp://", true) ||
                        trimmed.startsWith("rtsp://", true))

                if (isSingleLineUrl) {
                    val pipeParts = M3uParser.splitPipeHeaders(trimmed)
                    val fetched = runCatching {
                        HttpClientProvider.getString(pipeParts.cleanUrl)
                    }.getOrNull()?.trim().orEmpty()

                    val isHlsStream = fetched.contains("#EXT-X-TARGETDURATION", ignoreCase = true) ||
                        fetched.contains("#EXT-X-STREAM-INF", ignoreCase = true) ||
                        fetched.contains("#EXT-X-MEDIA-SEQUENCE", ignoreCase = true)

                    val isPlaylistBody = !isHlsStream && (
                        fetched.startsWith("#EXTM3U", ignoreCase = true) ||
                            fetched.contains("#EXTINF:", ignoreCase = true) ||
                            fetched.startsWith("[") ||
                            fetched.startsWith("{")
                        )

                    if (isPlaylistBody) {
                        val parsedChannels = parseUserInputToChannels(cleanTitle, fetched)
                        if (parsedChannels.isNotEmpty()) {
                            val type = if (fetched.startsWith("[") || fetched.startsWith("{")) {
                                CustomSourceType.JSON
                            } else {
                                CustomSourceType.M3U_URL
                            }
                            return@runCatching CustomPlaylist(
                                id = UUID.randomUUID().toString(),
                                name = cleanTitle,
                                sourceType = type,
                                sourceLocation = pipeParts.cleanUrl,
                                channels = parsedChannels
                            )
                        }
                    }

                    // Treat as a direct playable m3u8 / mpd / mp4 stream link
                    val directChannel = buildDirectChannelItem(cleanTitle, trimmed)
                    return@runCatching CustomPlaylist(
                        id = UUID.randomUUID().toString(),
                        name = cleanTitle,
                        sourceType = CustomSourceType.DIRECT_LINK,
                        sourceLocation = pipeParts.cleanUrl,
                        channels = listOf(directChannel)
                    )
                }

                val channels = parseUserInputToChannels(cleanTitle, trimmed)
                if (channels.isEmpty()) {
                    throw IllegalArgumentException("Could not parse M3U or JSON entries from input.")
                }
                val sourceType = if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
                    CustomSourceType.JSON
                } else {
                    CustomSourceType.M3U_FILE
                }
                CustomPlaylist(
                    id = UUID.randomUUID().toString(),
                    name = cleanTitle,
                    sourceType = sourceType,
                    sourceLocation = "Pasted Content",
                    channels = channels
                )
            }
        }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            appContext.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex >= 0 && cursor.moveToFirst()) {
                    cursor.getString(nameIndex)
                } else null
            }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')
    }

    companion object {
        private const val PREFS_NAME = "cricplay_local_prefs"
        private const val KEY_DATA_SAVER = "data_saver_enabled"
        private const val PLAYLISTS_FILE_NAME = "custom_playlists.json"

        fun buildDirectChannelItem(
            name: String,
            rawUrl: String,
            userAgent: String? = null,
            referrer: String? = null
        ): ChannelItem {
            val pipe = M3uParser.splitPipeHeaders(rawUrl.trim())
            val resolvedName = name.trim().ifBlank { "Custom Stream" }
            return ChannelItem(
                id = "custom_${resolvedName}_${pipe.cleanUrl.hashCode()}",
                name = resolvedName,
                group = "Custom Stream",
                logoUrl = null,
                streamUrl = pipe.cleanUrl,
                userAgent = userAgent?.trim()?.ifEmpty { null } ?: pipe.userAgent,
                referrer = referrer?.trim()?.ifEmpty { null } ?: pipe.referrer,
                origin = pipe.origin,
                headers = pipe.extraHeaders
            )
        }

        fun parseUserInputToChannels(title: String, rawInput: String): List<ChannelItem> {
            val trimmed = rawInput.trim()
            if (trimmed.isEmpty()) return emptyList()
            val groupName = title.trim().ifBlank { "My Playlist" }

            if (!trimmed.contains('\n') &&
                (trimmed.startsWith("http://", true) ||
                    trimmed.startsWith("https://", true) ||
                    trimmed.startsWith("rtmp://", true) ||
                    trimmed.startsWith("rtsp://", true))
            ) {
                return listOf(buildDirectChannelItem(groupName, trimmed))
            }

            return M3uParser.parse(trimmed, defaultGroup = groupName)
        }

        internal fun encodePlaylistsJson(playlists: List<CustomPlaylist>): String {
            val arr = JSONArray()
            playlists.forEach { playlist ->
                val obj = JSONObject().apply {
                    put("id", playlist.id)
                    put("name", playlist.name)
                    put("sourceType", playlist.sourceType.name)
                    put("sourceLocation", playlist.sourceLocation)
                    put("createdAtMillis", playlist.createdAtMillis)
                    val chArr = JSONArray()
                    playlist.channels.forEach { ch ->
                        val chObj = JSONObject().apply {
                            put("id", ch.id)
                            put("name", ch.name)
                            put("group", ch.group)
                            put("logoUrl", ch.logoUrl ?: "")
                            put("streamUrl", ch.streamUrl)
                            put("userAgent", ch.userAgent ?: "")
                            put("referrer", ch.referrer ?: "")
                            put("origin", ch.origin ?: "")
                            if (ch.headers.isNotEmpty()) {
                                put("headers", JSONObject(ch.headers))
                            }
                            put("drmScheme", ch.drmScheme ?: "")
                            put("drmLicenseUrl", ch.drmLicenseUrl ?: "")
                            put("clearKey", ch.clearKey ?: "")
                        }
                        chArr.put(chObj)
                    }
                    put("channels", chArr)
                }
                arr.put(obj)
            }
            return arr.toString()
        }

        internal fun decodePlaylistsJson(raw: String): List<CustomPlaylist> {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return emptyList()
            val arr = JSONArray(trimmed)
            val result = mutableListOf<CustomPlaylist>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").ifBlank { continue }
                val name = obj.optString("name", "Playlist")
                val sourceType = runCatching {
                    CustomSourceType.valueOf(obj.optString("sourceType", CustomSourceType.M3U_FILE.name))
                }.getOrDefault(CustomSourceType.M3U_FILE)
                val sourceLocation = obj.optString("sourceLocation", "")
                val createdAt = obj.optLong("createdAtMillis", System.currentTimeMillis())

                val chArr = obj.optJSONArray("channels") ?: JSONArray()
                val channels = mutableListOf<ChannelItem>()
                for (j in 0 until chArr.length()) {
                    val chObj = chArr.optJSONObject(j) ?: continue
                    val streamUrl = chObj.optString("streamUrl", "").trim()
                    if (streamUrl.isEmpty()) continue
                    val headersObj = chObj.optJSONObject("headers")
                    val headers = linkedMapOf<String, String>()
                    headersObj?.keys()?.forEach { key ->
                        val v = headersObj.optString(key, "").trim()
                        if (v.isNotEmpty()) headers[key] = v
                    }
                    channels.add(
                        ChannelItem(
                            id = chObj.optString("id", "").ifBlank { "ch_${i}_$j" },
                            name = chObj.optString("name", "Channel ${j + 1}"),
                            group = chObj.optString("group", name),
                            logoUrl = chObj.optString("logoUrl", "").ifBlank { null },
                            streamUrl = streamUrl,
                            userAgent = chObj.optString("userAgent", "").ifBlank { null },
                            referrer = chObj.optString("referrer", "").ifBlank { null },
                            origin = chObj.optString("origin", "").ifBlank { null },
                            headers = headers,
                            drmScheme = chObj.optString("drmScheme", "").ifBlank { null },
                            drmLicenseUrl = chObj.optString("drmLicenseUrl", "").ifBlank { null },
                            clearKey = chObj.optString("clearKey", "").ifBlank { null }
                        )
                    )
                }
                if (channels.isNotEmpty()) {
                    result.add(
                        CustomPlaylist(
                            id = id,
                            name = name,
                            sourceType = sourceType,
                            sourceLocation = sourceLocation,
                            channels = channels,
                            createdAtMillis = createdAt
                        )
                    )
                }
            }
            return result
        }
    }
}
