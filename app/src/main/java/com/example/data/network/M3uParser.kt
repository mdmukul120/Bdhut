package com.example.data.network

import com.example.data.model.ChannelItem
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.net.URLDecoder

object M3uParser {
    private val attrRegex = Regex("""([a-zA-Z0-9\-_]+)\s*=\s*(?:"([^"]*)"|'([^']*)')""")

    fun parse(content: String, defaultGroup: String = "General"): List<ChannelItem> {
        val trimmed = content.trim()
        if (trimmed.isEmpty()) return emptyList()

        if (trimmed.startsWith("[") || trimmed.startsWith("{")) {
            val jsonChannels = parseJsonChannels(trimmed, defaultGroup)
            if (jsonChannels.isNotEmpty()) return jsonChannels
        }

        val channels = mutableListOf<ChannelItem>()
        var currentName = ""
        var currentGroup = defaultGroup
        var currentLogo: String? = null
        var currentId = ""
        var currentUserAgent: String? = null
        var currentReferrer: String? = null
        var currentOrigin: String? = null
        val currentHeaders = linkedMapOf<String, String>()
        var currentDrmScheme: String? = null
        var currentDrmLicenseUrl: String? = null
        var currentClearKey: String? = null
        var hasExtInf = false

        content.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEach

            when {
                line.startsWith("#EXTM3U", ignoreCase = true) -> {
                    // Header line
                }
                line.startsWith("#EXTINF:", ignoreCase = true) -> {
                    hasExtInf = true
                    val attrs = mutableMapOf<String, String>()
                    attrRegex.findAll(line).forEach { match ->
                        val value = (match.groupValues[2].ifEmpty { match.groupValues[3] }).trim()
                        attrs[match.groupValues[1].lowercase()] = value
                    }
                    val commaIdx = findTitleCommaIndex(line)
                    val titlePart = if (commaIdx >= 0 && commaIdx + 1 < line.length) {
                        line.substring(commaIdx + 1).trim()
                    } else {
                        ""
                    }
                    currentId = attrs["tvg-id"].orEmpty()
                    currentName = titlePart.ifBlank { attrs["tvg-name"].orEmpty() }.ifBlank { "Live Channel" }
                    val rawLogo = attrs["tvg-logo"]
                        ?: attrs["logo"]
                        ?: attrs["tvg-icon"]
                        ?: attrs["icon"]
                        ?: attrs["image"]
                        ?: ""
                    currentLogo = normalizeUrl(rawLogo).takeIf { it.startsWith("http", ignoreCase = true) }
                    currentGroup = attrs["group-title"]?.takeIf { it.isNotBlank() } ?: defaultGroup
                    currentUserAgent = null
                    currentReferrer = null
                    currentOrigin = null
                    currentHeaders.clear()
                    currentDrmScheme = null
                    currentDrmLicenseUrl = null
                    currentClearKey = null
                }
                line.startsWith("#EXTVLCOPT:", ignoreCase = true) -> {
                    val opt = line.substringAfter(":").trim()
                    when {
                        opt.startsWith("http-user-agent=", ignoreCase = true) -> {
                            currentUserAgent = stripQuotes(opt.substringAfter("="))
                        }
                        opt.startsWith("http-referrer=", ignoreCase = true) ||
                        opt.startsWith("http-referer=", ignoreCase = true) -> {
                            currentReferrer = stripQuotes(opt.substringAfter("="))
                        }
                        opt.startsWith("http-origin=", ignoreCase = true) -> {
                            currentOrigin = stripQuotes(opt.substringAfter("="))
                        }
                    }
                }
                line.startsWith("#EXTHTTP:", ignoreCase = true) -> {
                    val jsonPart = line.substringAfter(":").trim()
                    val pairRegex = Regex(""""([^"]+)"\s*:\s*"([^"]*)"""")
                    pairRegex.findAll(jsonPart).forEach { match ->
                        val key = match.groupValues[1].trim()
                        val valStr = match.groupValues[2].trim()
                        if (valStr.isNotEmpty()) {
                            when {
                                key.equals("user-agent", ignoreCase = true) -> currentUserAgent = valStr
                                key.equals("referer", ignoreCase = true) ||
                                key.equals("referrer", ignoreCase = true) -> currentReferrer = valStr
                                key.equals("origin", ignoreCase = true) -> currentOrigin = valStr
                                else -> currentHeaders[key] = valStr
                            }
                        }
                    }
                }
                line.startsWith("#KODIPROP:", ignoreCase = true) -> {
                    val prop = line.substringAfter(":").trim()
                    when {
                        prop.contains("stream_headers=", ignoreCase = true) -> {
                            val headerString = prop.substringAfter("=")
                            parseQueryStyleHeaders(
                                raw = headerString,
                                onUserAgent = { currentUserAgent = it },
                                onReferrer = { currentReferrer = it },
                                onOrigin = { currentOrigin = it },
                                onOther = { k, v -> currentHeaders[k] = v }
                            )
                        }
                        prop.contains("license_type=", ignoreCase = true) -> {
                            val rawType = stripQuotes(prop.substringAfter("=")).lowercase()
                            currentDrmScheme = when {
                                rawType.contains("clearkey") -> "clearkey"
                                rawType.contains("widevine") -> "widevine"
                                rawType.isNotBlank() -> rawType
                                else -> currentDrmScheme
                            }
                        }
                        prop.contains("license_key=", ignoreCase = true) -> {
                            val rawKey = stripQuotes(prop.substringAfter("=")).trim()
                            if (rawKey.startsWith("http://", true) || rawKey.startsWith("https://", true)) {
                                currentDrmLicenseUrl = rawKey
                            } else if (
                                rawKey.isNotEmpty() &&
                                rawKey != "0" &&
                                !rawKey.equals("null", ignoreCase = true) &&
                                !rawKey.equals("none", ignoreCase = true) &&
                                (rawKey.contains(":") || rawKey.startsWith("{"))
                            ) {
                                currentClearKey = rawKey
                                if (currentDrmScheme == null) currentDrmScheme = "clearkey"
                            }
                        }
                    }
                }
                line.startsWith("#") -> {
                    // Other directive
                }
                else -> {
                    val normalizedLine = normalizeUrl(line)
                    if (
                        normalizedLine.startsWith("http://", ignoreCase = true) ||
                        normalizedLine.startsWith("https://", ignoreCase = true) ||
                        normalizedLine.startsWith("rtmp://", ignoreCase = true) ||
                        normalizedLine.startsWith("rtsp://", ignoreCase = true)
                    ) {
                        val parsedPipe = splitPipeHeaders(normalizedLine)
                        val cleanUrl = parsedPipe.cleanUrl
                        val effectiveUa = parsedPipe.userAgent ?: currentUserAgent
                        val effectiveRef = parsedPipe.referrer ?: currentReferrer
                        val effectiveOrigin = parsedPipe.origin ?: currentOrigin
                        val effectiveHeaders = LinkedHashMap<String, String>(currentHeaders).apply {
                            putAll(parsedPipe.extraHeaders)
                        }

                        val channelName = if (hasExtInf && currentName.isNotBlank()) {
                            currentName
                        } else {
                            "Channel ${channels.size + 1}"
                        }
                        val stableId = currentId.ifBlank { "${channelName}_${cleanUrl.hashCode()}" }
                        channels.add(
                            ChannelItem(
                                id = stableId,
                                name = channelName,
                                group = currentGroup,
                                logoUrl = currentLogo,
                                streamUrl = cleanUrl,
                                userAgent = effectiveUa,
                                referrer = effectiveRef,
                                origin = effectiveOrigin,
                                headers = effectiveHeaders,
                                drmScheme = currentDrmScheme,
                                drmLicenseUrl = currentDrmLicenseUrl,
                                clearKey = currentClearKey
                            )
                        )
                        hasExtInf = false
                        currentName = ""
                        currentLogo = null
                        currentGroup = defaultGroup
                        currentId = ""
                        currentUserAgent = null
                        currentReferrer = null
                        currentOrigin = null
                        currentHeaders.clear()
                        currentDrmScheme = null
                        currentDrmLicenseUrl = null
                        currentClearKey = null
                    }
                }
            }
        }
        val seenIds = mutableSetOf<String>()
        return channels
            .distinctBy { canonicalUrlKey(it.streamUrl) }
            .mapIndexed { idx, ch ->
                val uniqueId = if (seenIds.add(ch.id)) ch.id else "${ch.id}_$idx"
                if (uniqueId == ch.id) ch else ch.copy(id = uniqueId)
            }
    }

    internal fun canonicalUrlKey(rawUrl: String): String {
        val cleaned = splitPipeHeaders(rawUrl).cleanUrl.trim().substringBefore('#')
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

    private fun parseJsonChannels(raw: String, defaultGroup: String): List<ChannelItem> {
        return runCatching {
            val parsed = JSONTokener(raw).nextValue()
            val arr: JSONArray = when (parsed) {
                is JSONArray -> parsed
                is JSONObject -> {
                    val nested = parsed.optJSONArray("channels")
                        ?: parsed.optJSONArray("data")
                        ?: parsed.optJSONArray("items")
                        ?: parsed.optJSONArray("streams")
                        ?: parsed.optJSONArray("playlist")
                        ?: parsed.optJSONArray("list")
                        ?: parsed.optJSONArray("results")
                        ?: parsed.optJSONArray("links")
                    nested ?: JSONArray().put(parsed)
                }
                else -> JSONArray()
            }
            val list = mutableListOf<ChannelItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val urlRaw = listOf("url", "stream_url", "streamUrl", "stream", "m3u8", "link", "src")
                    .firstNotNullOfOrNull { k -> obj.optString(k, "").trim().takeIf { it.isNotEmpty() && it != "null" } }
                    ?: continue
                val pipe = splitPipeHeaders(normalizeUrl(urlRaw))
                val name = listOf("name", "title", "channel_name", "tvg_name")
                    .firstNotNullOfOrNull { k -> obj.optString(k, "").trim().takeIf { it.isNotEmpty() && it != "null" } }
                    ?: "Channel ${i + 1}"
                val group = listOf("group", "category", "group_title")
                    .firstNotNullOfOrNull { k -> obj.optString(k, "").trim().takeIf { it.isNotEmpty() && it != "null" } }
                    ?: defaultGroup
                val logo = listOf("logo", "logoUrl", "logo_url", "image", "imageUrl", "image_url", "tvg_logo", "icon", "poster")
                    .firstNotNullOfOrNull { k ->
                        normalizeUrl(obj.optString(k, "")).takeIf { it.startsWith("http", ignoreCase = true) }
                    }
                val ua = pipe.userAgent ?: obj.optString("user_agent", "").trim().ifEmpty { null }
                val ref = pipe.referrer ?: obj.optString("referer", "").trim().ifEmpty {
                    obj.optString("referrer", "").trim().ifEmpty { null }
                }
                val origin = pipe.origin ?: obj.optString("origin", "").trim().ifEmpty { null }
                list.add(
                    ChannelItem(
                        id = obj.optString("id", "").ifBlank { "${name}_${pipe.cleanUrl.hashCode()}" },
                        name = name,
                        group = group,
                        logoUrl = logo,
                        streamUrl = pipe.cleanUrl,
                        userAgent = ua,
                        referrer = ref,
                        origin = origin,
                        headers = pipe.extraHeaders
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }

    data class PipeStreamParts(
        val cleanUrl: String,
        val userAgent: String? = null,
        val referrer: String? = null,
        val origin: String? = null,
        val extraHeaders: Map<String, String> = emptyMap()
    )

    fun splitPipeHeaders(rawUrl: String): PipeStreamParts {
        val trimmed = rawUrl.trim()
        val pipeIdx = trimmed.indexOf('|')
        if (pipeIdx < 0) return PipeStreamParts(cleanUrl = trimmed)
        val clean = trimmed.substring(0, pipeIdx).trim()
        val headerSpec = trimmed.substring(pipeIdx + 1).trim()
        var ua: String? = null
        var ref: String? = null
        var origin: String? = null
        val extras = linkedMapOf<String, String>()
        parseQueryStyleHeaders(
            raw = headerSpec,
            onUserAgent = { ua = it },
            onReferrer = { ref = it },
            onOrigin = { origin = it },
            onOther = { k, v -> extras[k] = v }
        )
        return PipeStreamParts(
            cleanUrl = clean,
            userAgent = ua,
            referrer = ref,
            origin = origin,
            extraHeaders = extras
        )
    }

    private fun parseQueryStyleHeaders(
        raw: String,
        onUserAgent: (String) -> Unit,
        onReferrer: (String) -> Unit,
        onOrigin: (String) -> Unit,
        onOther: (String, String) -> Unit
    ) {
        raw.split('&', ';').forEach { pair ->
            val eq = pair.indexOf('=')
            if (eq > 0) {
                val key = pair.substring(0, eq).trim()
                val rawVal = stripQuotes(pair.substring(eq + 1).trim())
                val decoded = runCatching { URLDecoder.decode(rawVal, "UTF-8") }.getOrDefault(rawVal)
                if (decoded.isNotEmpty()) {
                    when {
                        key.equals("User-Agent", ignoreCase = true) -> onUserAgent(decoded)
                        key.equals("Referer", ignoreCase = true) ||
                        key.equals("Referrer", ignoreCase = true) -> onReferrer(decoded)
                        key.equals("Origin", ignoreCase = true) -> onOrigin(decoded)
                        else -> onOther(key, decoded)
                    }
                }
            }
        }
    }

    private fun findTitleCommaIndex(extInfLine: String): Int {
        var inDouble = false
        var inSingle = false
        for (i in extInfLine.indices) {
            val ch = extInfLine[i]
            when (ch) {
                '"' -> if (!inSingle) inDouble = !inDouble
                '\'' -> if (!inDouble) inSingle = !inSingle
                ',' -> if (!inDouble && !inSingle) return i
            }
        }
        return extInfLine.lastIndexOf(',')
    }

    private fun stripQuotes(value: String): String {
        val t = value.trim()
        return if ((t.startsWith("\"") && t.endsWith("\"")) || (t.startsWith("'") && t.endsWith("'"))) {
            if (t.length >= 2) t.substring(1, t.length - 1).trim() else t
        } else {
            t
        }
    }

    private fun normalizeUrl(raw: String): String {
        val t = raw.trim()
        return if (t.startsWith("//")) "https:$t" else t
    }
}
