package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.DownloadStatus
import com.example.data.model.FavoriteItem
import com.example.data.model.FavoriteType
import com.example.data.model.MusicPlaylist
import com.example.data.model.MusicTrack
import com.example.data.model.OfflineDownloadItem
import com.example.data.model.UiState
import com.example.data.repository.MusicRepository
import com.example.ui.theme.DeepPitchSurface
import com.example.ui.theme.ElevatedPitchSurface
import com.example.ui.theme.FreshLime
import com.example.ui.theme.LimeContainer
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OnLimeDark
import com.example.ui.theme.OutlinePitch
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay

private data class MusicMoodFilter(
    val label: String,
    val query: String?
)

@Composable
fun MusicScreen(
    playlistsState: UiState<List<MusicPlaylist>>,
    tracksState: UiState<List<MusicTrack>>,
    activeTrack: MusicTrack?,
    isPlaying: Boolean = false,
    favorites: List<FavoriteItem>,
    downloads: List<OfflineDownloadItem> = emptyList(),
    searchQuery: String,
    onOpenDrawer: () -> Unit = {},
    onSearchQueryChange: (String) -> Unit,
    onSelectPlaylist: (MusicPlaylist) -> Unit,
    onSearchSongs: (String) -> Unit,
    onPlayTrack: (MusicTrack, List<MusicTrack>) -> Unit,
    onPlayQueue: (List<MusicTrack>, Boolean) -> Unit,
    onToggleFavorite: (MusicTrack, Boolean) -> Unit,
    onDownloadTrack: (MusicTrack) -> Unit = {},
    onOpenOfflineMusic: () -> Unit = {},
    onRetry: () -> Unit,
    onOpenBrowser: () -> Unit = {}
) {
    var skipNextDebounce by remember { mutableStateOf(true) }
    var selectedMood by remember { mutableStateOf("Top Hits") }
    val moods = remember {
        listOf(
            MusicMoodFilter("Top Hits", null),
            MusicMoodFilter("Bangla", "Bangla hits"),
            MusicMoodFilter("Bollywood", "Arijit Singh"),
            MusicMoodFilter("Lo-Fi", "Hindi lofi"),
            MusicMoodFilter("Party", "Bollywood party"),
            MusicMoodFilter("Romantic", "Romantic Hindi")
        )
    }

    val favoriteUrls = remember(favorites) {
        favorites
            .filter { it.itemType == FavoriteType.TRACK.name }
            .mapNotNull { it.streamUrl }
            .toSet()
    }

    val downloadsByUrl = remember(downloads) {
        downloads.associateBy { it.remoteUrl.trim() }
    }
    val completedOfflineMusicCount = remember(downloads) {
        downloads.count {
            it.status == DownloadStatus.COMPLETED &&
                (it.mediaType == com.example.data.model.DownloadMediaType.MUSIC ||
                    it.mimeExt.lowercase() in setOf("mp3", "m4a", "aac", "ogg", "wav", "flac"))
        }
    }

    LaunchedEffect(searchQuery) {
        if (skipNextDebounce) {
            skipNextDebounce = false
            return@LaunchedEffect
        }
        val trimmed = searchQuery.trim()
        if (trimmed.length >= 2) {
            delay(450L)
            onSearchSongs(trimmed)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            contentPadding = PaddingValues(bottom = if (activeTrack != null) 96.dp else 20.dp),
            modifier = Modifier
                .widthIn(max = 1040.dp)
                .fillMaxSize()
        ) {
        // Spotify-inspired atmospheric gradient top header + Search + Mood Chips
        item(key = "music_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF1F3810),
                                Color(0xFF11190D),
                                ObsidianBlack
                            )
                        )
                    )
                    .padding(bottom = 8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(
                            onClick = onOpenDrawer,
                            modifier = Modifier.testTag("open_drawer_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Menu,
                                contentDescription = "Open Menu",
                                tint = TextPrimary
                            )
                        }
                        Image(
                            painter = painterResource(id = R.drawable.cricplay_logo),
                            contentDescription = "CricPlay",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .width(92.dp)
                                .height(32.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            color = LimeContainer,
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, FreshLime.copy(alpha = 0.55f))
                        ) {
                            Text(
                                text = "MUSIC",
                                style = MaterialTheme.typography.labelSmall,
                                color = FreshLime,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            color = Color.White.copy(alpha = 0.08f),
                            shape = CircleShape,
                            modifier = Modifier.size(48.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    selectedMood = "Top Hits"
                                    onRetry()
                                },
                                modifier = Modifier.testTag("music_refresh_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = "Refresh Music",
                                    tint = FreshLime
                                )
                            }
                        }
                        Surface(
                            color = Color.White.copy(alpha = 0.08f),
                            shape = CircleShape,
                            modifier = Modifier.size(48.dp)
                        ) {
                            IconButton(
                                onClick = onOpenBrowser,
                                modifier = Modifier.testTag("header_browser_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Public,
                                    contentDescription = "Open Browser",
                                    tint = FreshLime
                                )
                            }
                        }
                    }
                }

                SearchInputBar(
                    query = searchQuery,
                    onQueryChange = {
                        skipNextDebounce = false
                        onSearchQueryChange(it)
                    },
                    onSearchSubmit = {
                        skipNextDebounce = true
                        onSearchSongs(searchQuery)
                    },
                    placeholder = "What do you want to listen to?",
                    testTag = "music_search_input",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    moods.forEach { mood ->
                        val isSelected = selectedMood == mood.label && searchQuery.isBlank()
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (isSelected) FreshLime else Color(0xFF232820),
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) FreshLime else OutlinePitch
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable {
                                    selectedMood = mood.label
                                    skipNextDebounce = true
                                    if (mood.query == null) {
                                        onRetry()
                                    } else {
                                        onSearchQueryChange("")
                                        onSearchSongs(mood.query)
                                    }
                                }
                                .testTag("music_mood_${mood.label.lowercase().replace(" ", "_")}")
                        ) {
                            Text(
                                text = mood.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) OnLimeDark else TextPrimary,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }
        }

        // Featured Playlists Carousel (Spotify square album grid look)
        when (playlistsState) {
            is UiState.Loading -> {
                item(key = "playlists_skeleton_section") {
                    val playlistShimmer = rememberCricPlayShimmerBrush()
                    Column(modifier = Modifier.padding(top = 6.dp, bottom = 12.dp)) {
                        SkeletonBox(
                            brush = playlistShimmer,
                            modifier = Modifier
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                                .width(124.dp)
                                .height(16.dp)
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            userScrollEnabled = false
                        ) {
                            items(4, contentType = { "music_playlist_skeleton" }) {
                                SpotifyPlaylistSkeletonCard(shimmer = playlistShimmer)
                            }
                        }
                    }
                }
            }
            is UiState.Success -> {
                if (playlistsState.data.isNotEmpty()) {
                    item(key = "playlists_section") {
                        Column(modifier = Modifier.padding(top = 6.dp, bottom = 12.dp)) {
                            Text(
                                text = "Made For You",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(
                                    items = playlistsState.data,
                                    key = { it.id },
                                    contentType = { "music_playlist_card" }
                                ) { playlist ->
                                    SpotifyPlaylistCard(
                                        playlist = playlist,
                                        onClick = {
                                            skipNextDebounce = true
                                            onSelectPlaylist(playlist)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
            is UiState.Error -> Unit
        }

        // Tracks Section Header + Play All & Shuffle Buttons
        item(key = "tracks_header") {
            val loadedTracks = (tracksState as? UiState.Success)?.data.orEmpty()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            searchQuery.isNotBlank() -> "Search Results"
                            selectedMood != "Top Hits" -> "$selectedMood Mix"
                            else -> "Popular Tracks"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    if (loadedTracks.isNotEmpty()) {
                        Text(
                            text = "${loadedTracks.size} tracks ready",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }

                if (loadedTracks.isNotEmpty() || completedOfflineMusicCount > 0) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (completedOfflineMusicCount > 0) {
                            Surface(
                                color = LimeContainer,
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, FreshLime.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable(onClick = onOpenOfflineMusic)
                                    .testTag("music_open_offline_button")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DownloadDone,
                                        contentDescription = "Offline Music",
                                        tint = FreshLime,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Offline ($completedOfflineMusicCount)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = FreshLime,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        if (loadedTracks.isNotEmpty()) {
                            Surface(
                                color = ElevatedPitchSurface,
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, OutlinePitch),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable { onPlayQueue(loadedTracks, true) }
                                    .testTag("music_shuffle_all_button")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Shuffle,
                                        contentDescription = "Shuffle",
                                        tint = FreshLime,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Shuffle",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            Surface(
                                color = FreshLime,
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable { onPlayQueue(loadedTracks, false) }
                                    .testTag("music_play_all_button")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PlayArrow,
                                        contentDescription = "Play All",
                                        tint = OnLimeDark,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = "Play All",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = OnLimeDark,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        when (tracksState) {
            is UiState.Loading -> {
                items(
                    count = 8,
                    key = { idx -> "music_track_skeleton_$idx" },
                    contentType = { "music_track_skeleton" }
                ) {
                    SpotifyTrackSkeletonRow(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                    )
                }
            }
            is UiState.Error -> {
                item(key = "tracks_error") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp)
                    ) {
                        StateErrorView(
                            message = tracksState.message,
                            onRetry = {
                                if (searchQuery.isNotBlank()) onSearchSongs(searchQuery) else onRetry()
                            }
                        )
                    }
                }
            }
            is UiState.Success -> {
                val trackList = tracksState.data
                if (trackList.isEmpty()) {
                    item(key = "tracks_empty") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(260.dp)
                        ) {
                            EmptyStateView(
                                icon = Icons.Filled.MusicNote,
                                title = "No songs found",
                                subtitle = "Try searching another song or artist name."
                            )
                        }
                    }
                } else {
                    itemsIndexed(
                        items = trackList,
                        key = { idx, item -> "${item.id}_$idx" },
                        contentType = { _, _ -> "music_track_row" }
                    ) { index, track ->
                        val isPlayingThis = activeTrack?.id == track.id
                        val isFav = favoriteUrls.contains(track.audioUrl)
                        val dlItem = downloadsByUrl[track.audioUrl.trim()]
                        SpotifyTrackRow(
                            index = index + 1,
                            track = track,
                            isActive = isPlayingThis,
                            isPlaying = isPlayingThis && isPlaying,
                            isFavorite = isFav,
                            downloadItem = dlItem,
                            onPlay = { onPlayTrack(track, trackList) },
                            onToggleFavorite = { onToggleFavorite(track, isFav) },
                            onDownloadClick = {
                                if (dlItem?.status == DownloadStatus.COMPLETED) {
                                    onOpenOfflineMusic()
                                } else {
                                    onDownloadTrack(track)
                                }
                            },
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun SpotifyPlaylistCard(
    playlist: MusicPlaylist,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .width(146.dp)
            .clickable(onClick = onClick)
            .testTag("playlist_card_${playlist.id}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = DeepPitchSurface),
        border = BorderStroke(1.dp, OutlinePitch)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(ElevatedPitchSurface)
            ) {
                CricPlayAsyncImage(
                    imageUrl = MusicRepository.upgradeImageUrl(playlist.imageUrl),
                    contentDescription = playlist.name,
                    contentScale = ContentScale.Crop,
                    fallbackLogoPadding = 18.dp,
                    modifier = Modifier.fillMaxSize()
                )

                // Spotify-style green corner play badge
                Surface(
                    color = FreshLime,
                    shape = CircleShape,
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .size(30.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = OnLimeDark,
                        modifier = Modifier.padding(5.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = playlist.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = playlist.subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SpotifyTrackRow(
    index: Int,
    track: MusicTrack,
    isActive: Boolean,
    isPlaying: Boolean,
    isFavorite: Boolean,
    downloadItem: OfflineDownloadItem? = null,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDownloadClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay)
            .testTag("track_row_${track.id}"),
        shape = RoundedCornerShape(14.dp),
        color = if (isActive) LimeContainer.copy(alpha = 0.55f) else DeepPitchSurface,
        border = BorderStroke(1.dp, if (isActive) FreshLime.copy(alpha = 0.7f) else OutlinePitch)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = index.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = if (isActive) FreshLime else TextSecondary,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                modifier = Modifier.width(22.dp)
            )

            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(ElevatedPitchSurface)
            ) {
                CricPlayAsyncImage(
                    imageUrl = MusicRepository.upgradeImageUrl(track.imageUrl),
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    fallbackLogoPadding = 8.dp,
                    modifier = Modifier.fillMaxSize()
                )

                if (isActive) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .background(ObsidianBlack.copy(alpha = 0.55f))
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Filled.GraphicEq else Icons.Filled.PlayArrow,
                            contentDescription = null,
                            tint = FreshLime,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (isActive) FreshLime else TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                val durationLabel = formatTrackDuration(track.durationSeconds)
                val subtitle = if (durationLabel.isNotBlank()) {
                    "${track.artist} • $durationLabel"
                } else {
                    track.artist
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = onDownloadClick,
                modifier = Modifier
                    .size(44.dp)
                    .testTag("music_download_${track.id}")
            ) {
                when (downloadItem?.status) {
                    DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> {
                        CircularProgressIndicator(
                            color = FreshLime,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    DownloadStatus.COMPLETED -> {
                        Icon(
                            imageVector = Icons.Filled.DownloadDone,
                            contentDescription = "Downloaded Offline",
                            tint = FreshLime,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    else -> {
                        Icon(
                            imageVector = Icons.Filled.Download,
                            contentDescription = "Download ${track.title}",
                            tint = TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier.size(44.dp)
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = "Favorite Song",
                    tint = if (isFavorite) FreshLime else TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Surface(
                color = if (isActive) FreshLime else ElevatedPitchSurface,
                shape = CircleShape,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = if (isActive && isPlaying) Icons.Filled.GraphicEq else Icons.Filled.PlayArrow,
                    contentDescription = "Play ${track.title}",
                    tint = if (isActive) OnLimeDark else FreshLime,
                    modifier = Modifier.padding(6.dp)
                )
            }
        }
    }
}

private fun formatTrackDuration(seconds: Int): String {
    if (seconds <= 0) return ""
    val mins = seconds / 60
    val secs = seconds % 60
    return String.format("%d:%02d", mins, secs)
}

@Composable
private fun SpotifyPlaylistSkeletonCard(
    shimmer: Brush
) {
    Card(
        modifier = Modifier.width(146.dp),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = DeepPitchSurface),
        border = BorderStroke(1.dp, OutlinePitch.copy(alpha = 0.7f))
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            SkeletonBox(
                brush = shimmer,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
            )
            Spacer(modifier = Modifier.height(8.dp))
            SkeletonBox(
                brush = shimmer,
                modifier = Modifier
                    .fillMaxWidth(0.84f)
                    .height(13.dp)
            )
            Spacer(modifier = Modifier.height(5.dp))
            SkeletonBox(
                brush = shimmer,
                modifier = Modifier
                    .fillMaxWidth(0.55f)
                    .height(10.dp)
            )
        }
    }
}

@Composable
private fun SpotifyTrackSkeletonRow(
    modifier: Modifier = Modifier
) {
    val shimmer = rememberCricPlayShimmerBrush()
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("music_track_skeleton_row"),
        shape = RoundedCornerShape(14.dp),
        color = DeepPitchSurface,
        border = BorderStroke(1.dp, OutlinePitch.copy(alpha = 0.7f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SkeletonBox(
                brush = shimmer,
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier.size(width = 16.dp, height = 12.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            SkeletonBox(
                brush = shimmer,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.size(52.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SkeletonBox(
                    brush = shimmer,
                    modifier = Modifier
                        .fillMaxWidth(0.76f)
                        .height(14.dp)
                )
                SkeletonBox(
                    brush = shimmer,
                    modifier = Modifier
                        .fillMaxWidth(0.50f)
                        .height(11.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            SkeletonBox(
                brush = shimmer,
                shape = CircleShape,
                modifier = Modifier.size(34.dp)
            )
        }
    }
}
