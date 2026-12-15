package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.ChannelItem
import com.example.data.model.FavoriteItem
import com.example.data.model.FavoriteType
import com.example.data.model.UiState
import com.example.ui.theme.DeepPitchSurface
import com.example.ui.theme.ElevatedPitchSurface
import com.example.ui.theme.FreshLime
import com.example.ui.theme.LimeContainer
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OnLimeDark
import com.example.ui.theme.OutlinePitch
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun ChannelsScreen(
    screenTitle: String,
    screenSubtitle: String,
    channelsState: UiState<List<ChannelItem>>,
    favorites: List<FavoriteItem>,
    isSportsGrid: Boolean = false,
    onOpenDrawer: () -> Unit = {},
    onRefresh: () -> Unit,
    onOpenBrowser: () -> Unit = {},
    onPlayChannel: (ChannelItem) -> Unit,
    onToggleFavorite: (ChannelItem, Boolean) -> Unit
) {
    var searchVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedGroup by remember { mutableStateOf<String?>(null) }
    var showAllChannelsInTv by remember { mutableStateOf(false) }

    if (!isSportsGrid && (selectedGroup != null || showAllChannelsInTv)) {
        BackHandler {
            selectedGroup = null
            showAllChannelsInTv = false
        }
    }

    val favoriteUrls = remember(favorites) {
        favorites
            .filter { it.itemType == FavoriteType.CHANNEL.name }
            .mapNotNull { it.streamUrl }
            .toSet()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        // Top Header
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
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                if (!isSportsGrid && (selectedGroup != null || showAllChannelsInTv)) {
                    IconButton(
                        onClick = {
                            selectedGroup = null
                            showAllChannelsInTv = false
                        }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to Categories",
                            tint = FreshLime
                        )
                    }
                } else {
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
                val sectionLabel = when {
                    !isSportsGrid && selectedGroup != null -> selectedGroup.orEmpty().uppercase()
                    !isSportsGrid && showAllChannelsInTv -> "ALL CHANNELS"
                    !isSportsGrid -> "LIVE TV"
                    else -> screenTitle.uppercase()
                }
                Surface(
                    color = LimeContainer,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, FreshLime.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = sectionLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = FreshLime,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        searchVisible = !searchVisible
                        if (!searchVisible) searchQuery = ""
                    },
                    modifier = Modifier.testTag("toggle_channels_search")
                ) {
                    Icon(
                        imageVector = if (searchVisible) Icons.Filled.Close else Icons.Filled.Search,
                        contentDescription = "Search Channels",
                        tint = TextPrimary
                    )
                }
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.testTag("refresh_channels_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Refresh Channels",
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

        AnimatedVisibility(visible = searchVisible) {
            SearchInputBar(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                onSearchSubmit = {},
                placeholder = "Search channels…",
                testTag = "channels_search_input",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        when (channelsState) {
            is UiState.Loading -> {
                if (isSportsGrid) {
                    SportsChannelsSkeletonGrid()
                } else {
                    TvCategoriesSkeletonGrid()
                }
            }
            is UiState.Error -> StateErrorView(
                message = channelsState.message,
                onRetry = onRefresh
            )
            is UiState.Success -> {
                val allChannels = channelsState.data
                val groupsWithCount = remember(allChannels) {
                    allChannels.groupBy { it.group }
                        .entries
                        .sortedByDescending { it.value.size }
                }

                if (!isSportsGrid && selectedGroup == null && !showAllChannelsInTv && searchQuery.isBlank() && groupsWithCount.size > 1) {
                    BoxWithConstraints(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        val catCols = when {
                            maxWidth >= 900.dp -> 4
                            maxWidth >= 600.dp -> 3
                            else -> 2
                        }
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(catCols),
                            contentPadding = PaddingValues(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .widthIn(max = 1140.dp)
                                .fillMaxSize()
                        ) {
                            item(key = "all_channels_cat", contentType = "channel_category_card") {
                                CategoryPillCard(
                                    title = "All Channels",
                                    count = allChannels.size,
                                    logoUrl = allChannels.firstOrNull { it.logoUrl != null }?.logoUrl,
                                    onClick = { showAllChannelsInTv = true }
                                )
                            }
                            items(
                                items = groupsWithCount,
                                key = { it.key },
                                contentType = { "channel_category_card" }
                            ) { (groupName, groupChannels) ->
                                val firstLogo = groupChannels.firstOrNull { !it.logoUrl.isNullOrBlank() }?.logoUrl
                                CategoryPillCard(
                                    title = groupName,
                                    count = groupChannels.size,
                                    logoUrl = firstLogo,
                                    onClick = { selectedGroup = groupName }
                                )
                            }
                        }
                    }
                } else {
                    if (groupsWithCount.size > 1 && isSportsGrid) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 14.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = selectedGroup == null,
                                onClick = { selectedGroup = null },
                                label = { Text("All (${allChannels.size})") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = FreshLime,
                                    selectedLabelColor = OnLimeDark,
                                    containerColor = DeepPitchSurface,
                                    labelColor = TextSecondary
                                )
                            )
                            groupsWithCount.take(14).forEach { (grp, list) ->
                                FilterChip(
                                    selected = selectedGroup == grp,
                                    onClick = { selectedGroup = grp },
                                    label = { Text("$grp (${list.size})") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = FreshLime,
                                        selectedLabelColor = OnLimeDark,
                                        containerColor = DeepPitchSurface,
                                        labelColor = TextSecondary
                                    )
                                )
                            }
                        }
                    }

                    val filtered = remember(allChannels, searchQuery, selectedGroup) {
                        allChannels.filter { ch ->
                            val matchesGroup = selectedGroup == null || ch.group == selectedGroup
                            val matchesQuery = searchQuery.isBlank() ||
                                ch.name.contains(searchQuery, ignoreCase = true) ||
                                ch.group.contains(searchQuery, ignoreCase = true)
                            matchesGroup && matchesQuery
                        }
                    }

                    if (filtered.isEmpty()) {
                        EmptyStateView(
                            icon = Icons.Filled.LiveTv,
                            title = "No channels found",
                            subtitle = "Try another channel name or clear filters."
                        )
                    } else if (isSportsGrid) {
                        // Sports 4-column circular badge grid (matching Screenshot 4!)
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 86.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(
                                items = filtered,
                                key = { "${it.id}_${it.streamUrl}" },
                                contentType = { "sports_channel_tile" }
                            ) { channel ->
                                val isFav = favoriteUrls.contains(channel.streamUrl)
                                SportsCircleChannelTile(
                                    channel = channel,
                                    isFavorite = isFav,
                                    onPlay = { onPlayChannel(channel) },
                                    onToggleFavorite = { onToggleFavorite(channel, isFav) }
                                )
                            }
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 160.dp),
                            contentPadding = PaddingValues(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(
                                items = filtered,
                                key = { "${it.id}_${it.streamUrl}" },
                                contentType = { "tv_channel_card" }
                            ) { channel ->
                                val isFav = favoriteUrls.contains(channel.streamUrl)
                                ChannelCard(
                                    channel = channel,
                                    isFavorite = isFav,
                                    onPlay = { onPlayChannel(channel) },
                                    onToggleFavorite = { onToggleFavorite(channel, isFav) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SportsCircleChannelTile(
    channel: ChannelItem,
    isFavorite: Boolean,
    modifier: Modifier = Modifier,
    showFavoriteButton: Boolean = true,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit = {}
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onPlay)
            .padding(vertical = 2.dp)
            .testTag("channel_card_${channel.name}")
    ) {
        Box(modifier = Modifier.size(78.dp)) {
            Surface(
                color = if (!channel.logoUrl.isNullOrBlank()) Color(0xFFF6F9F5) else ElevatedPitchSurface,
                shape = CircleShape,
                border = BorderStroke(2.dp, FreshLime.copy(alpha = 0.85f)),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(2.dp)
            ) {
                CricPlayAsyncImage(
                    imageUrl = channel.logoUrl,
                    contentDescription = channel.name,
                    contentScale = ContentScale.Fit,
                    fallbackContainerColor = ElevatedPitchSurface,
                    fallbackLogoPadding = 10.dp,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(if (!channel.logoUrl.isNullOrBlank()) 8.dp else 0.dp)
                )
            }

            if (showFavoriteButton) {
                Surface(
                    color = ObsidianBlack.copy(alpha = 0.82f),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, if (isFavorite) FreshLime else OutlinePitch),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(24.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onToggleFavorite)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = "Favorite ${channel.name}",
                            tint = if (isFavorite) FreshLime else TextSecondary,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = channel.name,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = TextPrimary,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CategoryPillCard(
    title: String,
    count: Int,
    logoUrl: String?,
    onClick: () -> Unit
) {
    Surface(
        color = DeepPitchSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, FreshLime.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .height(68.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = if (!logoUrl.isNullOrBlank()) Color(0xFFF6F9F5) else ElevatedPitchSurface,
                shape = CircleShape,
                border = BorderStroke(1.dp, FreshLime.copy(alpha = 0.65f)),
                modifier = Modifier.size(42.dp)
            ) {
                CricPlayAsyncImage(
                    imageUrl = logoUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Fit,
                    fallbackContainerColor = ElevatedPitchSurface,
                    fallbackLogoPadding = 6.dp,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(if (!logoUrl.isNullOrBlank()) 5.dp else 0.dp)
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$count channels",
                    style = MaterialTheme.typography.labelSmall,
                    color = FreshLime
                )
            }
        }
    }
}

@Composable
internal fun ChannelCard(
    channel: ChannelItem,
    isFavorite: Boolean,
    modifier: Modifier = Modifier,
    showFavoriteButton: Boolean = true,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit = {}
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay)
            .testTag("channel_card_${channel.name}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = DeepPitchSurface),
        border = BorderStroke(1.dp, FreshLime.copy(alpha = 0.4f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Surface(
                    color = if (!channel.logoUrl.isNullOrBlank()) Color(0xFFF6F9F5) else ElevatedPitchSurface,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, OutlinePitch),
                    modifier = Modifier.size(52.dp)
                ) {
                    CricPlayAsyncImage(
                        imageUrl = channel.logoUrl,
                        contentDescription = channel.name,
                        contentScale = ContentScale.Fit,
                        fallbackContainerColor = ElevatedPitchSurface,
                        fallbackLogoPadding = 8.dp,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(if (!channel.logoUrl.isNullOrBlank()) 6.dp else 0.dp)
                    )
                }

                if (showFavoriteButton) {
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.size(42.dp)
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = "Favorite Channel",
                            tint = if (isFavorite) FreshLime else TextSecondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = channel.name,
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = channel.group,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Surface(
                    color = FreshLime,
                    shape = CircleShape,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "Watch ${channel.name}",
                        tint = OnLimeDark,
                        modifier = Modifier.padding(5.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SportsChannelsSkeletonGrid() {
    val shimmer = rememberCricPlayShimmerBrush()
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(64.dp, 78.dp, 72.dp, 86.dp).forEach { chipWidth ->
                SkeletonBox(
                    brush = shimmer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.size(width = chipWidth, height = 32.dp)
                )
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 86.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            userScrollEnabled = false,
            modifier = Modifier
                .fillMaxSize()
                .testTag("sports_channels_skeleton_grid")
        ) {
            items(16, contentType = { "sports_channel_skeleton" }) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    SkeletonBox(
                        brush = shimmer,
                        shape = CircleShape,
                        modifier = Modifier.size(76.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    SkeletonBox(
                        brush = shimmer,
                        modifier = Modifier
                            .fillMaxWidth(0.75f)
                            .height(11.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TvCategoriesSkeletonGrid() {
    val shimmer = rememberCricPlayShimmerBrush()
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        userScrollEnabled = false,
        modifier = Modifier
            .fillMaxSize()
            .testTag("tv_categories_skeleton_grid")
    ) {
        items(12, contentType = { "tv_category_skeleton" }) {
            Surface(
                color = DeepPitchSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, OutlinePitch.copy(alpha = 0.7f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SkeletonBox(
                        brush = shimmer,
                        shape = CircleShape,
                        modifier = Modifier.size(42.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SkeletonBox(
                            brush = shimmer,
                            modifier = Modifier
                                .fillMaxWidth(0.82f)
                                .height(13.dp)
                        )
                        SkeletonBox(
                            brush = shimmer,
                            modifier = Modifier
                                .fillMaxWidth(0.55f)
                                .height(10.dp)
                        )
                    }
                }
            }
        }
    }
}
