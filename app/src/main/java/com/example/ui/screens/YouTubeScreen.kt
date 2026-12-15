package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.model.FavoriteItem
import com.example.data.model.UiState
import com.example.data.youtube.YouTubeCategory
import com.example.data.youtube.YouTubeRepository
import com.example.data.youtube.YtVideoItem
import com.example.ui.theme.DeepPitchSurface
import com.example.ui.theme.ElevatedPitchSurface
import com.example.ui.theme.FreshLime
import com.example.ui.theme.LimeContainer
import com.example.ui.theme.LimeVibrant
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OnLimeDark
import com.example.ui.theme.OutlinePitch
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive

@Composable
fun YouTubeScreen(
    videosState: UiState<List<YtVideoItem>>,
    selectedCategory: YouTubeCategory,
    searchQuery: String,
    activeSearchQuery: String,
    suggestions: List<String>,
    hasMore: Boolean,
    isLoadingMore: Boolean,
    @Suppress("UNUSED_PARAMETER") favorites: List<FavoriteItem>,
    hasMiniPlayer: Boolean = false,
    onOpenDrawer: () -> Unit = {},
    onResetHome: () -> Unit = {},
    onSelectCategory: (YouTubeCategory) -> Unit = {},
    onSearchQueryChange: (String) -> Unit = {},
    onSearchSubmit: (String) -> Unit = {},
    onClearSearch: () -> Unit = {},
    onSuggestionClick: (String) -> Unit = {},
    onClearSuggestions: () -> Unit = {},
    onOpenVideo: (YtVideoItem) -> Unit = {},
    onDownloadVideo: ((YtVideoItem) -> Unit)? = null,
    onLoadMore: () -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onToggleFavorite: (YtVideoItem, Boolean) -> Unit = { _, _ -> },
    onRetry: () -> Unit = {},
    onAutoRefreshAll: () -> Unit = {},
    onOpenBrowser: () -> Unit = {}
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestAutoRefresh by rememberUpdatedState(onAutoRefreshAll)
    var hideSuggestionsManually by remember { mutableStateOf(false) }

    val isAllTrendingMode = selectedCategory == YouTubeCategory.ALL && activeSearchQuery.isBlank()

    DisposableEffect(lifecycleOwner, isAllTrendingMode) {
        if (!isAllTrendingMode) {
            return@DisposableEffect onDispose {}
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                latestAutoRefresh()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(isAllTrendingMode) {
        if (isAllTrendingMode) {
            latestAutoRefresh()
            while (isActive) {
                delay(150_000L)
                latestAutoRefresh()
            }
        }
    }

    val directVideoId = remember(searchQuery) {
        val trimmed = searchQuery.trim()
        if (trimmed.contains("youtu", ignoreCase = true) || trimmed.length == 11) {
            YouTubeRepository.extractVideoId(trimmed)
        } else {
            null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        // Compact Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            FreshLime.copy(alpha = 0.08f),
                            ObsidianBlack
                        )
                    )
                )
                .padding(horizontal = 8.dp, vertical = 4.dp),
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            hideSuggestionsManually = true
                            keyboardController?.hide()
                            focusManager.clearFocus()
                            onResetHome()
                        }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                        .testTag("youtube_logo_home")
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.cricplay_logo),
                        contentDescription = "CricPlay",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .width(86.dp)
                            .height(28.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        color = LiveCrimson.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, LiveCrimson.copy(alpha = 0.60f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = null,
                                tint = LiveCrimson,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "YouTube",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        hideSuggestionsManually = true
                        keyboardController?.hide()
                        focusManager.clearFocus()
                        onRetry()
                    },
                    modifier = Modifier.testTag("youtube_refresh_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Refresh YouTube Feed",
                        tint = FreshLime
                    )
                }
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

        // Compact Search Bar
        SearchInputBar(
            query = searchQuery,
            onQueryChange = {
                hideSuggestionsManually = false
                onSearchQueryChange(it)
            },
            onSearchSubmit = {
                hideSuggestionsManually = true
                keyboardController?.hide()
                focusManager.clearFocus()
                onSearchSubmit(searchQuery)
            },
            placeholder = "Search YouTube videos or paste link…",
            testTag = "youtube_search_input",
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
        )

        // Live Search Suggestions Dropdown
        AnimatedVisibility(
            visible = !hideSuggestionsManually &&
                searchQuery.isNotBlank() &&
                suggestions.isNotEmpty(),
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Surface(
                color = DeepPitchSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, OutlinePitch),
                tonalElevation = 6.dp,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp)
                    .testTag("youtube_suggestions_box")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    suggestions.take(6).forEachIndexed { idx, suggestion ->
                        if (idx > 0) {
                            HorizontalDivider(color = OutlinePitch.copy(alpha = 0.45f))
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    hideSuggestionsManually = true
                                    keyboardController?.hide()
                                    focusManager.clearFocus()
                                    onSuggestionClick(suggestion)
                                }
                                .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)
                                .testTag("youtube_suggestion_$idx")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = null,
                                tint = FreshLime,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = suggestion,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    hideSuggestionsManually = false
                                    onSearchQueryChange(suggestion)
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.NorthWest,
                                    contentDescription = "Fill search query",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ElevatedPitchSurface.copy(alpha = 0.5f))
                            .clickable {
                                hideSuggestionsManually = true
                                onClearSuggestions()
                            }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "Hide suggestions",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }

        // Direct Video ID / URL Quick Play & Download
        if (directVideoId != null) {
            Surface(
                color = LimeContainer,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, FreshLime.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        hideSuggestionsManually = true
                        keyboardController?.hide()
                        focusManager.clearFocus()
                        onOpenVideo(
                            YtVideoItem(
                                id = directVideoId,
                                title = "YouTube Video ($directVideoId)",
                                channel = "Direct Link",
                                thumb = YouTubeRepository.highResThumbUrl(directVideoId),
                                durationSec = 0,
                                views = 0L,
                                isLive = false
                            )
                        )
                    }
                    .testTag("youtube_direct_play_card")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = FreshLime
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Play YouTube link directly",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = "Video ID: $directVideoId",
                            style = MaterialTheme.typography.labelSmall,
                            color = FreshLime
                        )
                    }
                    if (onDownloadVideo != null) {
                        IconButton(
                            onClick = {
                                hideSuggestionsManually = true
                                keyboardController?.hide()
                                focusManager.clearFocus()
                                onDownloadVideo(
                                    YtVideoItem(
                                        id = directVideoId,
                                        title = "YouTube Video ($directVideoId)",
                                        channel = "Direct Link",
                                        thumb = YouTubeRepository.highResThumbUrl(directVideoId),
                                        durationSec = 0,
                                        views = 0L,
                                        isLive = false
                                    )
                                )
                            },
                            modifier = Modifier.testTag("youtube_direct_download_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Download,
                                contentDescription = "Download YouTube link",
                                tint = FreshLime
                            )
                        }
                    }
                }
            }
        }

        // Sleek Underline Category Tabs (matching Snaptube screenshot)
        CricPlayUnderlineTabRow(
            items = YouTubeCategory.entries,
            selectedItem = if (activeSearchQuery.isBlank()) selectedCategory else null,
            labelOf = { it.label },
            testTagOf = { "youtube_cat_${it.name.lowercase()}" },
            onSelect = { category ->
                hideSuggestionsManually = true
                keyboardController?.hide()
                focusManager.clearFocus()
                onSelectCategory(category)
            },
            scrollable = true
        )

        if (isAllTrendingMode) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 5.dp)
                    .testTag("youtube_bd_trending_strip")
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(FreshLime)
                )
                Text(
                    text = "Bangladesh Trending Today • Auto-updating",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                    fontWeight = FontWeight.Medium,
                    color = FreshLime,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Active Search Indicator
        if (activeSearchQuery.isNotBlank()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "Results for \"$activeSearchQuery\"",
                    style = MaterialTheme.typography.labelLarge,
                    color = FreshLime,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    color = DeepPitchSurface,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, OutlinePitch),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable {
                            hideSuggestionsManually = true
                            onClearSearch()
                        }
                        .testTag("youtube_clear_search_chip")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Clear search",
                            tint = TextSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Clear",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextPrimary
                        )
                    }
                }
            }
        }

        // Main Video Rows Feed
        when (videosState) {
            is UiState.Loading -> {
                YouTubeSkeletonGrid()
            }
            is UiState.Error -> {
                StateErrorView(
                    message = videosState.message,
                    onRetry = onRetry
                )
            }
            is UiState.Success -> {
                val videos = videosState.data
                if (videos.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.Filled.SmartDisplay,
                        title = "No videos found",
                        subtitle = if (activeSearchQuery.isNotBlank()) {
                            "Try another keyword or clear your search filter."
                        } else {
                            "Tap refresh to reload trending videos."
                        }
                    )
                } else {
                    val gridState = rememberLazyGridState()

                    LaunchedEffect(gridState, hasMore, isLoadingMore, videos.size) {
                        snapshotFlow {
                            val layoutInfo = gridState.layoutInfo
                            val totalItems = layoutInfo.totalItemsCount
                            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                            totalItems > 0 && lastVisible >= totalItems - 4
                        }
                            .distinctUntilChanged()
                            .collect { nearEnd ->
                                if (nearEnd && hasMore && !isLoadingMore) {
                                    onLoadMore()
                                }
                            }
                    }

                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val columns = if (maxWidth >= 720.dp) 2 else 1
                        val loadMoreShimmerBrush = if (isLoadingMore) rememberCricPlayShimmerBrush() else null

                        LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Fixed(columns),
                            contentPadding = PaddingValues(
                                start = 12.dp,
                                end = 12.dp,
                                top = 8.dp,
                                bottom = if (hasMiniPlayer) 96.dp else 20.dp
                            ),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("youtube_videos_grid")
                        ) {
                            items(
                                items = videos,
                                key = { it.id },
                                contentType = { "yt_video_row" }
                            ) { video ->
                                YouTubeVideoRow(
                                    video = video,
                                    onClick = {
                                        hideSuggestionsManually = true
                                        keyboardController?.hide()
                                        focusManager.clearFocus()
                                        onOpenVideo(video)
                                    },
                                    onDownloadClick = if (onDownloadVideo != null && !video.isLive) {
                                        {
                                            hideSuggestionsManually = true
                                            keyboardController?.hide()
                                            focusManager.clearFocus()
                                            onDownloadVideo(video)
                                        }
                                    } else null
                                )
                            }

                            if (loadMoreShimmerBrush != null) {
                                items(
                                    count = columns * 2,
                                    key = { idx -> "yt_loading_more_skel_$idx" },
                                    contentType = { "yt_skeleton_row" }
                                ) {
                                    YouTubeSkeletonRow(shimmerBrush = loadMoreShimmerBrush)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun YouTubeVideoRow(
    video: YtVideoItem,
    onClick: () -> Unit,
    onDownloadClick: (() -> Unit)? = null
) {
    val durationLabel = remember(video.durationSec) {
        YouTubeRepository.formatDuration(video.durationSec)
    }
    val viewsLabel = remember(video.views) {
        YouTubeRepository.formatViewCount(video.views)
    }
    val channelLabel = remember(video.channel) {
        video.channel.ifBlank { "YouTube" }
    }
    val bottomMetaLine = remember(durationLabel, viewsLabel, video.publishedText, video.isLive) {
        when {
            video.isLive -> listOfNotNull("LIVE", viewsLabel.takeIf { it.isNotBlank() } ?: "Watching now")
                .joinToString(" · ")
            else -> listOfNotNull(
                durationLabel.takeIf { it.isNotBlank() },
                viewsLabel.takeIf { it.isNotBlank() } ?: video.publishedText.takeIf { it.isNotBlank() }
            ).joinToString(" · ").ifBlank { "YouTube" }
        }
    }

    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 2.dp)
            .testTag("youtube_video_${video.id}")
    ) {
        // Left 16:9 Rounded Thumbnail
        Box(
            modifier = Modifier
                .width(136.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp))
                .background(ElevatedPitchSurface)
        ) {
            CricPlayAsyncImage(
                imageUrl = video.thumb,
                fallbackUrl = YouTubeRepository.fallbackThumbUrl(video.id),
                contentDescription = video.title,
                contentScale = ContentScale.Crop,
                fallbackLogoPadding = 16.dp,
                modifier = Modifier.fillMaxSize()
            )
            if (video.isLive) {
                Surface(
                    color = LiveCrimson,
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(5.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "LIVE",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 11.sp),
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        // Right Column: Title (2 lines) + Channel + Bottom Meta & Download Icon
        Column(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 76.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        lineHeight = 18.5.sp
                    ),
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = channelLabel,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 12.sp,
                        lineHeight = 15.sp
                    ),
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = bottomMetaLine,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.5.sp,
                        lineHeight = 14.sp
                    ),
                    color = if (video.isLive) LiveCrimson else TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                if (onDownloadClick != null) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onDownloadClick)
                            .testTag("youtube_download_${video.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Download,
                            contentDescription = "Download ${video.title}",
                            tint = TextPrimary.copy(alpha = 0.92f),
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun YouTubeSkeletonGrid() {
    val shimmerBrush = rememberCricPlayShimmerBrush()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val columns = if (maxWidth >= 720.dp) 2 else 1
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            userScrollEnabled = false,
            modifier = Modifier
                .fillMaxSize()
                .testTag("youtube_skeleton_grid")
        ) {
            items(columns * 7, contentType = { "yt_skeleton_row" }) {
                YouTubeSkeletonRow(shimmerBrush = shimmerBrush)
            }
        }
    }
}

@Composable
private fun YouTubeSkeletonRow(shimmerBrush: Brush) {
    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp, horizontal = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .width(136.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp))
                .background(shimmerBrush)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .height(76.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.95f)
                        .height(13.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(shimmerBrush)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.75f)
                        .height(13.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(shimmerBrush)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.45f)
                        .height(10.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(shimmerBrush)
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.50f)
                        .height(10.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(shimmerBrush)
                )
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(shimmerBrush)
                )
            }
        }
    }
}

@Composable
internal fun ChannelInitialAvatar(
    channelName: String,
    size: Dp = 28.dp,
    modifier: Modifier = Modifier
) {
    val initial = remember(channelName) {
        channelName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "C"
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(FreshLime, LimeVibrant)
                )
            )
    ) {
        Text(
            text = initial,
            style = if (size >= 36.dp) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.ExtraBold,
            color = OnLimeDark
        )
    }
}
