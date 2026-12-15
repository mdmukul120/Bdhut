package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class MatchCategory(val label: String) {
    LIVE("Live"),
    TODAY("Today"),
    TOMORROW("Tomorrow"),
    UPCOMING("Upcoming"),
    ENDED("Ended")
}

data class MatchCategoryCounts(
    val live: Int = 0,
    val upcoming: Int = 0,
    val today: Int = 0,
    val tomorrow: Int = 0,
    val finished: Int = 0,
    val returned: Int = 0
)

data class MatchesFeedResult(
    val matches: List<SportMatch>,
    val counts: MatchCategoryCounts? = null
)

data class MatchStream(
    val label: String,
    val url: String,
    val qualityTag: String? = null,
    val userAgent: String? = null,
    val referrer: String? = null,
    val origin: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val drmScheme: String? = null,
    val drmLicenseUrl: String? = null,
    val clearKey: String? = null,
    val isWebEmbed: Boolean = false,
    val proxyUrl: String? = null,
    val streamType: String? = null
)

data class SportMatch(
    val id: String,
    val title: String,
    val tournament: String,
    val sportType: String = "Cricket",
    val team1: String,
    val team2: String,
    val team1Logo: String?,
    val team2Logo: String?,
    val team1Score: String?,
    val team2Score: String?,
    val statusText: String,
    val timeLabel: String,
    val startTimeMillis: Long? = null,
    val category: MatchCategory,
    val streams: List<MatchStream>,
    val dayBucket: String? = null,
    val dayLabel: String? = null,
    val statusLabel: String? = null
)

data class ChannelItem(
    val id: String,
    val name: String,
    val group: String,
    val logoUrl: String?,
    val streamUrl: String,
    val userAgent: String? = null,
    val referrer: String? = null,
    val origin: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val drmScheme: String? = null,
    val drmLicenseUrl: String? = null,
    val clearKey: String? = null
)

data class MusicPlaylist(
    val id: String,
    val name: String,
    val subtitle: String,
    val imageUrl: String?,
    val songCount: Int
)

data class MusicTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationSeconds: Int,
    val imageUrl: String?,
    val audioUrl: String
)

enum class MovieCategory(val label: String) {
    ALL("All"),
    NEW_RELEASES("24h New"),
    TOP_10("Top 10"),
    BOLLYWOOD("Bollywood"),
    HOLLYWOOD("Hollywood"),
    SOUTH_INDIAN("South Indian"),
    BANGLA("Bangla"),
    K_DRAMA("K/J/C Drama"),
    ANIME("Anime Zone"),
    SERIALS("Web Series"),
    BOLLYWOOD_SERIES("Bollywood Series"),
    HOLLYWOOD_SERIES("Hollywood Series"),
    CARTOONS("Cartoons")
}

data class MovieItem(
    val id: String,
    val title: String,
    val originalTitle: String?,
    val year: String,
    val posterUrl: String?,
    val releaseDate: String,
    val rating: Double,
    val onlineRating: Double,
    val language: String? = null,
    val category: String? = null,
    val genres: List<String> = emptyList(),
    val type: String? = null,
    val duration: String? = null,
    val description: String? = null,
    val countries: List<String> = emptyList(),
    val streams: List<MovieStream> = emptyList(),
    val quality: String? = null,
    val badgeNote: String? = null,
    val path: String? = null,
    val timestamp: Long = 0L,
    val isNew: Boolean = false
)

data class MovieHomeSection(
    val key: String,
    val title: String,
    val subtitle: String? = null,
    val category: MovieCategory? = null,
    val items: List<MovieItem>
)

data class MovieCastMember(
    val name: String,
    val character: String? = null,
    val photoUrl: String? = null
)

data class MovieEpisode(
    val number: Int,
    val title: String,
    val season: Int? = null,
    val streams: List<MovieStream> = emptyList()
)

data class MovieSubtitle(
    val label: String,
    val url: String,
    val language: String = "en",
    val mimeType: String? = null
)

data class MovieStream(
    val label: String,
    val url: String,
    val userAgent: String? = null,
    val referrer: String? = null,
    val origin: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val isWebEmbed: Boolean = false,
    val streamType: String? = null
)

data class MovieDetail(
    val id: String,
    val title: String,
    val overview: String,
    val year: String,
    val runtime: String,
    val genres: List<String>,
    val posterUrl: String?,
    val backdropUrl: String?,
    val rating: Double,
    val streams: List<MovieStream>,
    val quality: String? = null,
    val languages: String? = null,
    val releaseInfo: String? = null,
    val screenshots: List<String> = emptyList(),
    val cast: List<MovieCastMember> = emptyList(),
    val episodes: List<MovieEpisode> = emptyList(),
    val subtitles: List<MovieSubtitle> = emptyList(),
    val related: List<MovieItem> = emptyList()
)

enum class ScoreSportType(val label: String, val slug: String) {
    CRICKET("Cricket", "cricket"),
    FOOTBALL("Football", "soccer"),
    TENNIS("Tennis", "tennis"),
    BASKETBALL("Basketball", "basketball"),
    HOCKEY("Hockey", "hockey")
}

enum class ScoreStatus(val label: String) {
    LIVE("Live"),
    UPCOMING("Upcoming"),
    FINISHED("Finished")
}

data class ScoreMatchItem(
    val id: String,
    val sport: ScoreSportType,
    val tournament: String,
    val team1: String,
    val team2: String,
    val team1Logo: String? = null,
    val team2Logo: String? = null,
    val team1Score: String? = null,
    val team2Score: String? = null,
    val team1Active: Boolean = false,
    val team2Active: Boolean = false,
    val status: ScoreStatus,
    val statusText: String,
    val timeLabel: String = "",
    val venue: String? = null,
    val matchNote: String? = null,
    val periodScores: String? = null,
    val countryName: String? = null,
    val sourceLabel: String = "CricPlay Live",
    val watchMatchId: String? = null
)

data class ScoreStageChip(
    val id: String,
    val name: String,
    val country: String = "",
    val logoUrl: String? = null
)

enum class FavoriteType {
    CHANNEL,
    MOVIE,
    TRACK,
    MATCH,
    VIDEO;

    companion object {
        fun fromRaw(raw: String): FavoriteType {
            return entries.firstOrNull { it.name == raw } ?: CHANNEL
        }
    }
}

enum class StreamingQuality(val label: String) {
    AUTO("Auto (Adaptive)"),
    HIGH("High (1080p)"),
    DATA_SAVER("Data Saver (480p)");

    companion object {
        fun fromRaw(raw: String): StreamingQuality {
            return entries.firstOrNull { it.name == raw } ?: AUTO
        }
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val photoUrl: String? = null,
    val favoriteTeam: String? = null,
    val preferredQuality: String = StreamingQuality.AUTO.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FavoriteItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val itemType: String = FavoriteType.CHANNEL.name,
    val title: String = "",
    val subtitle: String? = null,
    val imageUrl: String? = null,
    val streamUrl: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
