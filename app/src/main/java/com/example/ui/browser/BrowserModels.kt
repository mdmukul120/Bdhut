package com.example.ui.browser

import java.net.URI
import java.net.URLEncoder
import java.util.Locale

enum class SearchEngineOption(
    val id: String,
    val displayName: String,
    val shortBadge: String,
    val categoryLabel: String,
    val domain: String,
    val searchUrlTemplate: String,
    val homeUrl: String,
    val accentColorHex: Long
) {
    GOOGLE(
        id = "google",
        displayName = "Google",
        shortBadge = "G",
        categoryLabel = "Web",
        domain = "google.com",
        searchUrlTemplate = "https://www.google.com/search?q={query}",
        homeUrl = "https://www.google.com",
        accentColorHex = 0xFF4285F4
    ),
    DUCKDUCKGO(
        id = "duckduckgo",
        displayName = "DuckDuckGo",
        shortBadge = "D",
        categoryLabel = "Privacy",
        domain = "duckduckgo.com",
        searchUrlTemplate = "https://duckduckgo.com/?q={query}",
        homeUrl = "https://duckduckgo.com",
        accentColorHex = 0xFFDE5833
    ),
    BRAVE(
        id = "brave",
        displayName = "Brave Search",
        shortBadge = "B",
        categoryLabel = "Private AI",
        domain = "search.brave.com",
        searchUrlTemplate = "https://search.brave.com/search?q={query}",
        homeUrl = "https://search.brave.com",
        accentColorHex = 0xFFFB542B
    ),
    BING(
        id = "bing",
        displayName = "Bing",
        shortBadge = "Bi",
        categoryLabel = "Web",
        domain = "bing.com",
        searchUrlTemplate = "https://www.bing.com/search?q={query}",
        homeUrl = "https://www.bing.com",
        accentColorHex = 0xFF00897B
    ),
    YAHOO(
        id = "yahoo",
        displayName = "Yahoo",
        shortBadge = "Y!",
        categoryLabel = "Portal",
        domain = "search.yahoo.com",
        searchUrlTemplate = "https://search.yahoo.com/search?p={query}",
        homeUrl = "https://www.yahoo.com",
        accentColorHex = 0xFF7B2CBF
    ),
    YOUTUBE(
        id = "youtube",
        displayName = "YouTube",
        shortBadge = "YT",
        categoryLabel = "Video",
        domain = "youtube.com",
        searchUrlTemplate = "https://m.youtube.com/results?search_query={query}",
        homeUrl = "https://m.youtube.com",
        accentColorHex = 0xFFFF0033
    ),
    WIKIPEDIA(
        id = "wikipedia",
        displayName = "Wikipedia",
        shortBadge = "W",
        categoryLabel = "Encyclopedia",
        domain = "en.wikipedia.org",
        searchUrlTemplate = "https://en.m.wikipedia.org/w/index.php?search={query}",
        homeUrl = "https://en.m.wikipedia.org",
        accentColorHex = 0xFFCBD5E1
    ),
    GITHUB(
        id = "github",
        displayName = "GitHub",
        shortBadge = "GH",
        categoryLabel = "Code",
        domain = "github.com",
        searchUrlTemplate = "https://github.com/search?q={query}",
        homeUrl = "https://github.com",
        accentColorHex = 0xFFE2E8F0
    ),
    REDDIT(
        id = "reddit",
        displayName = "Reddit",
        shortBadge = "R",
        categoryLabel = "Community",
        domain = "reddit.com",
        searchUrlTemplate = "https://www.reddit.com/search/?q={query}",
        homeUrl = "https://www.reddit.com",
        accentColorHex = 0xFFFF4500
    ),
    SCHOLAR(
        id = "scholar",
        displayName = "Scholar",
        shortBadge = "Sc",
        categoryLabel = "Research",
        domain = "scholar.google.com",
        searchUrlTemplate = "https://scholar.google.com/scholar?q={query}",
        homeUrl = "https://scholar.google.com",
        accentColorHex = 0xFF60A5FA
    );

    companion object {
        fun fromId(id: String?): SearchEngineOption {
            return entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: GOOGLE
        }
    }
}

data class BrowserTab(
    val id: String,
    val title: String = "New Tab",
    val url: String = "",
    val engine: SearchEngineOption = SearchEngineOption.GOOGLE,
    val isIncognito: Boolean = false,
    val isDesktopMode: Boolean = false,
    val isDarkReader: Boolean = false,
    val adBlockEnabled: Boolean = true,
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val blockedAdsCount: Int = 0,
    val lastQuery: String = ""
)

data class BrowserBookmark(
    val id: String,
    val title: String,
    val url: String,
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class BrowserHistoryEntry(
    val id: String,
    val title: String,
    val url: String,
    val visitedAtMillis: Long = System.currentTimeMillis()
)

data class SpeedDialItem(
    val title: String,
    val subtitle: String,
    val url: String,
    val badge: String,
    val accentHex: Long
)

object BrowserEngineHelper {
    const val MOBILE_USER_AGENT: String =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.6478.134 Mobile Safari/537.36"

    const val DESKTOP_USER_AGENT: String =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.6478.134 Safari/537.36"

    val defaultSpeedDials: List<SpeedDialItem> = listOf(
        SpeedDialItem("Google", "Search", "https://www.google.com", "G", 0xFF4285F4),
        SpeedDialItem("YouTube", "Video", "https://m.youtube.com", "YT", 0xFFFF0033),
        SpeedDialItem("Wikipedia", "Wiki", "https://en.m.wikipedia.org", "W", 0xFFCBD5E1),
        SpeedDialItem("Cricbuzz", "Cricket", "https://m.cricbuzz.com", "CB", 0xFF009270),
        SpeedDialItem("LiveScore", "Scores", "https://www.livescore.com", "LS", 0xFFFF6B00),
        SpeedDialItem("GitHub", "Code", "https://github.com", "GH", 0xFFE2E8F0),
        SpeedDialItem("BBC Sport", "News", "https://www.bbc.com/sport", "BB", 0xFFFACC15),
        SpeedDialItem("Brave", "Private", "https://search.brave.com", "B", 0xFFFB542B)
    )

    private val blockedAdDomains: Set<String> = setOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "ads.pubmatic.com",
        "taboola.com",
        "outbrain.com",
        "criteo.com",
        "rubiconproject.com",
        "openx.net",
        "adnxs.com",
        "popads.net",
        "propellerads.com",
        "scorecardresearch.com",
        "quantserve.com",
        "amazon-adsystem.com",
        "moatads.com",
        "adroll.com",
        "adsrvr.org",
        "mgid.com",
        "revcontent.com",
        "zedo.com",
        "exoclick.com"
    )

    private val hostRegex = Regex(
        "^(localhost|(\\d{1,3}\\.){3}\\d{1,3}|([a-zA-Z0-9-]+\\.)+[a-zA-Z]{2,24})(:\\d{1,5})?([/?#].*)?$"
    )

    fun resolveOmniboxInput(input: String, engine: SearchEngineOption): String {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return ""

        val lower = trimmed.lowercase(Locale.US)
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            return trimmed
        }
        if (!trimmed.contains(' ') && hostRegex.matches(trimmed)) {
            return "https://$trimmed"
        }
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        return engine.searchUrlTemplate.replace("{query}", encoded)
    }

    fun buildSearchUrl(query: String, engine: SearchEngineOption): String {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return engine.homeUrl
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        return engine.searchUrlTemplate.replace("{query}", encoded)
    }

    fun extractDomain(url: String): String {
        if (url.isBlank()) return ""
        return runCatching {
            val normalized = if (url.startsWith("http://", true) || url.startsWith("https://", true)) {
                url
            } else {
                "https://$url"
            }
            val host = URI(normalized).host.orEmpty().lowercase(Locale.US)
            host.removePrefix("www.").removePrefix("m.")
        }.getOrDefault("")
    }

    fun isHttpsUrl(url: String): Boolean = url.trim().lowercase(Locale.US).startsWith("https://")

    fun isValidNavigableWebUrl(url: String): Boolean {
        val lower = url.trim().lowercase(Locale.US)
        return lower.startsWith("http://") || lower.startsWith("https://")
    }

    fun isBlockedAdHost(url: String): Boolean {
        val lower = url.trim().lowercase(Locale.US)
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
        val host = runCatching { URI(lower).host.orEmpty().lowercase(Locale.US) }.getOrDefault("")
        if (host.isEmpty()) return false
        return blockedAdDomains.any { domain ->
            host == domain || host.endsWith(".$domain")
        }
    }

    fun buildGoogleTranslateUrl(targetUrl: String, targetLangCode: String): String {
        val cleanTarget = targetUrl.trim()
        if (!isValidNavigableWebUrl(cleanTarget)) return ""
        val encoded = URLEncoder.encode(cleanTarget, "UTF-8")
        val safeLang = targetLangCode.trim().ifBlank { "en" }
        return "https://translate.google.com/translate?sl=auto&tl=$safeLang&u=$encoded"
    }

    fun extractQueryFromUrlOrEmpty(url: String): String {
        if (!isValidNavigableWebUrl(url)) return ""
        return runCatching {
            val uri = URI(url)
            val query = uri.rawQuery ?: return@runCatching ""
            val params = query.split('&')
            for (pair in params) {
                val idx = pair.indexOf('=')
                if (idx <= 0) continue
                val key = pair.substring(0, idx).lowercase(Locale.US)
                if (key == "q" || key == "p" || key == "search" || key == "search_query") {
                    return@runCatching java.net.URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                }
            }
            ""
        }.getOrDefault("")
    }

    const val DARK_READER_INJECT_JS: String = """
        (function() {
          try {
            var id = '__cricplay_dark_reader_style__';
            if (document.getElementById(id)) return;
            var style = document.createElement('style');
            style.id = id;
            style.textContent = 'html { filter: invert(0.92) hue-rotate(180deg) !important; background: #090C0A !important; } img, video, picture, canvas, svg, [style*="background-image"] { filter: invert(1) hue-rotate(180deg) !important; }';
            (document.head || document.documentElement).appendChild(style);
          } catch (e) {}
        })();
    """

    const val DARK_READER_REMOVE_JS: String = """
        (function() {
          try {
            var el = document.getElementById('__cricplay_dark_reader_style__');
            if (el && el.parentNode) el.parentNode.removeChild(el);
          } catch (e) {}
        })();
    """
}
