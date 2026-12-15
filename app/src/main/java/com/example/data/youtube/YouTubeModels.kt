package com.example.data.youtube

data class YtVideoItem(
    val id: String,
    val title: String,
    val channel: String,
    val thumb: String,
    val durationSec: Int,
    val views: Long,
    val isLive: Boolean,
    val publishedText: String = "",
    val description: String = ""
)

data class YtAdaptiveStream(
    val label: String,
    val videoUrl: String,
    val audioUrl: String
)

data class YtStreamResult(
    val videoId: String,
    val title: String,
    val author: String,
    val hlsManifestUrl: String?,
    val mp4Streams: List<Pair<String, String>>,
    val playabilityStatus: String,
    val userAgent: String? = null,
    val adaptiveStreams: List<YtAdaptiveStream> = emptyList()
)

enum class YouTubeCategory(
    val label: String,
    val query: String?,
    val liveOnly: Boolean = false
) {
    ALL("All", null, false),
    LIVE("Live", "live stream লাইভ", true),
    MUSIC("Music", "বাংলা গান new bangla song", false),
    SPORTS("Sports", "sports highlights recent match", false),
    CRICKET("Cricket", "cricket highlights recent match", false),
    FOOTBALL("Football", "football highlights recent match goal", false),
    MOVIES("Movies", "বাংলা মুভি movie trailer full movie", false),
    NATOK("Natok", "বাংলা নাটক natok", false),
    NEWS("News", "বাংলা খবর news today", false),
    COMEDY("Comedy", "funny comedy bangla", false),
    GAMING("Gaming", "gaming gameplay", false),
    TECH("Tech", "tech review bangla smartphone", false),
    FOOD("Food", "রান্নার রেসিপি recipe", false),
    ISLAMIC("Islamic", "ইসলামিক ওয়াজ waz", false),
    EDUCATION("Education", "শিক্ষা education bangla", false),
    TRAVEL("Travel", "travel vlog bangladesh", false)
}
