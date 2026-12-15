package com.example.data.repository

import com.example.data.model.ChannelItem
import com.example.data.network.HttpClientProvider
import com.example.data.network.M3uParser
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class ChannelsRepository {
    private val tvCacheMutex = Mutex()
    private var cachedAllTvChannels: List<ChannelItem>? = null
    private var cachedAllTvAtMs: Long = 0L

    companion object {
        val SPORTS_M3U_URL: String get() = com.example.security.EndpointVault.ch_sports()
        val ALL_TV_M3U_URL: String get() = com.example.security.EndpointVault.ch_all_tv()
        private const val TV_CACHE_TTL_MS = 5L * 60L * 1000L

        private val SPORTS_KEYWORDS = listOf(
            "sport", "cricket", "cric", "willow", "star sports", "t sports", "tsports",
            "sony ten", "sony sports", "ptv", "ten sports", "tensports", "astro",
            "fox cricket", "fox sports", "sky sports", "bein", "tnt", "fancode",
            "espn", "dazn", "nba", "f1", "formula", "motogp", "wwe", "ufc",
            "a sports", "a-sports", "tapmad", "euro", "spotv", "tsn", "tyc",
            "dubai sports", "dd sports", "geo super", "starzplay", "supersport",
            "premier", "gtv", "gazi"
        )

        internal fun isSportsChannel(channel: ChannelItem): Boolean {
            val combined = "${channel.group} ${channel.name}".lowercase()
            return SPORTS_KEYWORDS.any { combined.contains(it) }
        }

        internal fun mergeSportsChannels(
            primary: List<ChannelItem>,
            allTvChannels: List<ChannelItem>
        ): List<ChannelItem> {
            val sportsFromAll = allTvChannels.filter { isSportsChannel(it) }
            val combined = if (primary.isNotEmpty() || sportsFromAll.isNotEmpty()) {
                primary + sportsFromAll
            } else {
                allTvChannels
            }

            val mergedByCanonical = linkedMapOf<String, ChannelItem>()
            combined.forEach { ch ->
                val key = M3uParser.canonicalUrlKey(ch.streamUrl)
                val existing = mergedByCanonical[key]
                if (existing == null) {
                    mergedByCanonical[key] = ch
                } else if (existing.logoUrl.isNullOrBlank() && !ch.logoUrl.isNullOrBlank()) {
                    mergedByCanonical[key] = existing.copy(logoUrl = ch.logoUrl)
                }
            }

            val seenIds = mutableSetOf<String>()
            return mergedByCanonical.values.mapIndexed { idx, ch ->
                val uniqueId = if (seenIds.add(ch.id)) ch.id else "${ch.id}_$idx"
                if (uniqueId == ch.id) ch else ch.copy(id = uniqueId)
            }
        }
    }

    private suspend fun getDefaultAllTvChannels(forceRefresh: Boolean = false): List<ChannelItem> {
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            cachedAllTvChannels?.takeIf { now - cachedAllTvAtMs < TV_CACHE_TTL_MS }?.let { return it }
        }
        return tvCacheMutex.withLock {
            val lockedNow = System.currentTimeMillis()
            if (!forceRefresh) {
                cachedAllTvChannels?.takeIf { lockedNow - cachedAllTvAtMs < TV_CACHE_TTL_MS }?.let { return it }
            }
            val raw = HttpClientProvider.getString(ALL_TV_M3U_URL)
            val parsed = M3uParser.parse(raw, defaultGroup = "Live TV")
            cachedAllTvChannels = parsed
            cachedAllTvAtMs = System.currentTimeMillis()
            parsed
        }
    }

    suspend fun fetchSportsChannels(
        customUrl: String? = null,
        forceRefresh: Boolean = false
    ): List<ChannelItem> {
        val explicitUrl = customUrl?.trim()?.takeIf { it.startsWith("http", ignoreCase = true) }
        if (explicitUrl != null) {
            val raw = HttpClientProvider.getString(explicitUrl)
            return M3uParser.parse(raw, defaultGroup = "Sports")
        }

        return coroutineScope {
            val primaryDeferred = async {
                runCatching {
                    val raw = HttpClientProvider.getString(SPORTS_M3U_URL)
                    M3uParser.parse(raw, defaultGroup = "Sports")
                }.getOrNull()
            }
            val allTvDeferred = async {
                runCatching {
                    getDefaultAllTvChannels(forceRefresh = forceRefresh)
                }.getOrNull()
            }

            val primary = primaryDeferred.await()
            val allTv = allTvDeferred.await()

            if (primary == null && allTv == null) {
                throw IllegalStateException("Could not load sports channels")
            }

            mergeSportsChannels(
                primary = primary.orEmpty(),
                allTvChannels = allTv.orEmpty()
            )
        }
    }

    suspend fun fetchAllTvChannels(
        customUrl: String? = null,
        forceRefresh: Boolean = false
    ): List<ChannelItem> {
        val explicitUrl = customUrl?.trim()?.takeIf { it.startsWith("http", ignoreCase = true) }
        if (explicitUrl != null) {
            val raw = HttpClientProvider.getString(explicitUrl)
            return M3uParser.parse(raw, defaultGroup = "Live TV")
        }
        return getDefaultAllTvChannels(forceRefresh = forceRefresh)
    }
}
