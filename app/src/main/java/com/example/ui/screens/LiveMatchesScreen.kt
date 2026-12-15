package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.SportsBasketball
import androidx.compose.material.icons.filled.SportsCricket
import androidx.compose.material.icons.filled.SportsMma
import androidx.compose.material.icons.filled.SportsMotorsports
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.SportsTennis
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.Upcoming
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.data.model.ChannelItem
import com.example.data.model.FavoriteItem
import com.example.data.model.FavoriteType
import com.example.data.model.MatchCategory
import com.example.data.model.MatchCategoryCounts
import com.example.data.model.MatchStream
import com.example.data.model.SportMatch
import com.example.data.model.UiState
import com.example.ui.theme.DeepPitchSurface
import com.example.ui.theme.ElevatedPitchSurface
import com.example.ui.theme.FreshLime
import com.example.ui.theme.LimeContainer
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.LiveCrimsonContainer
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OnLimeDark
import com.example.ui.theme.OutlinePitch
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Calendar

@Composable
fun LiveMatchesScreen(
    matchesState: UiState<List<SportMatch>>,
    matchCounts: MatchCategoryCounts? = null,
    selectedCategory: MatchCategory?,
    selectedSportFilter: String? = null,
    favorites: List<FavoriteItem>,
    onSelectSportFilter: (String?) -> Unit = {},
    onOpenDrawer: () -> Unit = {},
    onSelectCategory: (MatchCategory?) -> Unit,
    onRefresh: () -> Unit,
    onOpenBrowser: () -> Unit = {},
    onWatchStream: (SportMatch, MatchStream) -> Unit,
    onToggleFavorite: (SportMatch, Boolean) -> Unit
) {
    var searchVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var linkPickerMatch by remember { mutableStateOf<SportMatch?>(null) }
    val nowMillis = remember(matchesState) { System.currentTimeMillis() }

    val favoriteTitles = remember(favorites) {
        favorites
            .filter { it.itemType == FavoriteType.MATCH.name }
            .map { it.title }
            .toSet()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        // Top Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            FreshLime.copy(alpha = 0.10f),
                            ObsidianBlack
                        )
                    )
                )
                .padding(horizontal = 16.dp, vertical = 10.dp),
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
                        text = "LIVE EVENTS",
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
                    modifier = Modifier.testTag("toggle_matches_search")
                ) {
                    Icon(
                        imageVector = if (searchVisible) Icons.Filled.Close else Icons.Filled.Search,
                        contentDescription = "Search Matches",
                        tint = TextPrimary
                    )
                }
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.testTag("refresh_matches_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Refresh Matches",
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
                placeholder = "Search teams or tournaments…",
                testTag = "matches_search_input",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        when (matchesState) {
            is UiState.Loading -> LiveMatchesSkeletonView()
            is UiState.Error -> StateErrorView(
                message = matchesState.message,
                onRetry = onRefresh
            )
            is UiState.Success -> {
                val allMatches = matchesState.data

                // Sport Icon Filter Tiles (like reference screenshot 1)
                val sportGroups = remember(allMatches) {
                    allMatches.groupBy { it.sportType }.mapValues { it.value.size }
                }
                val orderedSports = remember(sportGroups) {
                    val base = listOf("Cricket", "Football", "Racing", "Combat", "Tennis", "Basketball")
                    val dynamic = sportGroups.keys.filter { it !in base }
                    (base + dynamic).filter { sportGroups.containsKey(it) || it == "Cricket" }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SportIconTile(
                        label = "ALL",
                        count = allMatches.size,
                        icon = Icons.Filled.EmojiEvents,
                        selected = selectedSportFilter == null,
                        onClick = { onSelectSportFilter(null) },
                        testTag = "sport_tile_all"
                    )
                    orderedSports.forEach { sport ->
                        SportIconTile(
                            label = sport,
                            count = sportGroups[sport] ?: 0,
                            icon = sportIconFor(sport),
                            selected = selectedSportFilter == sport,
                            onClick = {
                                onSelectSportFilter(if (selectedSportFilter == sport) null else sport)
                            },
                            testTag = "sport_tile_${sport.lowercase()}"
                        )
                    }
                }

                // Category Counts based on selected sport
                val sportFiltered = remember(allMatches, selectedSportFilter, searchQuery) {
                    allMatches.filter { match ->
                        val matchesSport = selectedSportFilter == null || match.sportType == selectedSportFilter
                        val matchesSearch = searchQuery.isBlank() ||
                            match.title.contains(searchQuery, ignoreCase = true) ||
                            match.tournament.contains(searchQuery, ignoreCase = true) ||
                            match.team1.contains(searchQuery, ignoreCase = true) ||
                            match.team2.contains(searchQuery, ignoreCase = true)
                        matchesSport && matchesSearch
                    }
                }

                // Horizontal Status Filter Pills Row (All (N), Live (N), Today (N), Tomorrow (N), Upcoming (N), Ended (N))
                val useApiCounts = selectedSportFilter == null && searchQuery.isBlank() && matchCounts != null
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val allCount = if (useApiCounts) {
                        matchCounts?.returned?.takeIf { it > 0 } ?: sportFiltered.size
                    } else {
                        sportFiltered.size
                    }
                    StatusPillChip(
                        label = "All ($allCount)",
                        icon = Icons.Filled.Sensors,
                        selected = selectedCategory == null,
                        onClick = { onSelectCategory(null) },
                        testTag = "filter_chip_all"
                    )
                    MatchCategory.entries.forEach { cat ->
                        val catCount = if (useApiCounts && matchCounts != null) {
                            when (cat) {
                                MatchCategory.LIVE -> matchCounts.live
                                MatchCategory.TODAY -> matchCounts.today
                                MatchCategory.TOMORROW -> matchCounts.tomorrow
                                MatchCategory.UPCOMING -> matchCounts.upcoming
                                MatchCategory.ENDED -> matchCounts.finished
                            }
                        } else {
                            sportFiltered.count { matchesCategory(it, cat, nowMillis) }
                        }
                        StatusPillChip(
                            label = "${cat.label} ($catCount)",
                            icon = categoryIconFor(cat),
                            selected = selectedCategory == cat,
                            isLiveChip = cat == MatchCategory.LIVE,
                            onClick = { onSelectCategory(cat) },
                            testTag = "filter_chip_${cat.name.lowercase()}"
                        )
                    }
                }

                val finalMatches = remember(sportFiltered, selectedCategory, nowMillis) {
                    val base = if (selectedCategory == null) {
                        sportFiltered
                    } else {
                        sportFiltered.filter { matchesCategory(it, selectedCategory, nowMillis) }
                    }
                    base.sortedWith(
                        compareBy<SportMatch>(
                            {
                                when (it.category) {
                                    MatchCategory.LIVE -> 0
                                    MatchCategory.TODAY -> 1
                                    MatchCategory.TOMORROW -> 2
                                    MatchCategory.UPCOMING -> 3
                                    MatchCategory.ENDED -> 4
                                }
                            },
                            { it.startTimeMillis ?: Long.MAX_VALUE }
                        )
                    )
                }

                if (finalMatches.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.Filled.SportsCricket,
                        title = "No matches in ${selectedCategory?.label ?: "this feed"}",
                        subtitle = "Switch filters or tap refresh to load upcoming fixtures."
                    )
                } else {
                    BoxWithConstraints(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        val columns = when {
                            maxWidth >= 1020.dp -> 3
                            maxWidth >= 640.dp -> 2
                            else -> 1
                        }
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(columns),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .widthIn(max = 1180.dp)
                                .fillMaxSize()
                        ) {
                            gridItems(
                                items = finalMatches,
                                key = { it.id },
                                contentType = { "match_card" }
                            ) { match ->
                                val isFav = favoriteTitles.contains(match.title)
                                MatchCard(
                                    match = match,
                                    isFavorite = isFav,
                                    onCardClick = {
                                        when {
                                            match.streams.size == 1 -> {
                                                onWatchStream(match, match.streams.first())
                                            }
                                            else -> linkPickerMatch = match
                                        }
                                    },
                                    onToggleFavorite = { onToggleFavorite(match, isFav) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val pickerTarget = linkPickerMatch
    if (pickerTarget != null) {
        MultipleLinksDialog(
            match = pickerTarget,
            streams = pickerTarget.streams,
            onSelectStream = { stream ->
                linkPickerMatch = null
                onWatchStream(pickerTarget, stream)
            },
            onRefreshSources = onRefresh,
            onDismiss = { linkPickerMatch = null }
        )
    }
}

@Composable
private fun LiveMatchesSkeletonView() {
    val shimmer = rememberCricPlayShimmerBrush()
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            repeat(5) {
                SkeletonBox(
                    brush = shimmer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.size(width = 62.dp, height = 56.dp)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(72.dp, 68.dp, 82.dp, 92.dp).forEach { chipWidth ->
                SkeletonBox(
                    brush = shimmer,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.size(width = chipWidth, height = 32.dp)
                )
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            userScrollEnabled = false,
            modifier = Modifier
                .fillMaxSize()
                .testTag("live_matches_skeleton_list")
        ) {
            items(5, contentType = { "match_skeleton_card" }) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = DeepPitchSurface),
                        border = BorderStroke(1.dp, OutlinePitch.copy(alpha = 0.7f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 22.dp)
                        ) {
                            Box(modifier = Modifier.fillMaxWidth()) {
                                SkeletonBox(
                                    brush = shimmer,
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .width(156.dp)
                                        .height(14.dp)
                                )
                                SkeletonBox(
                                    brush = shimmer,
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .size(22.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SkeletonBox(
                                        brush = shimmer,
                                        shape = CircleShape,
                                        modifier = Modifier.size(44.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        SkeletonBox(
                                            brush = shimmer,
                                            modifier = Modifier
                                                .fillMaxWidth(0.78f)
                                                .height(13.dp)
                                        )
                                        SkeletonBox(
                                            brush = shimmer,
                                            modifier = Modifier
                                                .fillMaxWidth(0.50f)
                                                .height(10.dp)
                                        )
                                    }
                                }

                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                ) {
                                    SkeletonBox(
                                        brush = shimmer,
                                        shape = RoundedCornerShape(50),
                                        modifier = Modifier
                                            .width(56.dp)
                                            .height(18.dp)
                                    )
                                    SkeletonBox(
                                        brush = shimmer,
                                        modifier = Modifier
                                            .width(44.dp)
                                            .height(10.dp)
                                    )
                                }

                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.End,
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        SkeletonBox(
                                            brush = shimmer,
                                            modifier = Modifier
                                                .fillMaxWidth(0.78f)
                                                .height(13.dp)
                                        )
                                        SkeletonBox(
                                            brush = shimmer,
                                            modifier = Modifier
                                                .fillMaxWidth(0.50f)
                                                .height(10.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    SkeletonBox(
                                        brush = shimmer,
                                        shape = CircleShape,
                                        modifier = Modifier.size(44.dp)
                                    )
                                }
                            }
                        }
                    }

                    SkeletonBox(
                        brush = shimmer,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .width(126.dp)
                            .height(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SportIconTile(
    label: String,
    count: Int,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Box(
        modifier = Modifier
            .size(width = 64.dp, height = 60.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Surface(
            color = if (selected) FreshLime.copy(alpha = 0.14f) else DeepPitchSurface,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) FreshLime else OutlinePitch
            ),
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 4.dp, end = 4.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (selected) FreshLime else TextPrimary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = if (selected) FreshLime else TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Surface(
            color = if (selected) FreshLime else LiveCrimson,
            shape = RoundedCornerShape(50),
            modifier = Modifier.align(Alignment.TopEnd)
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = if (selected) OnLimeDark else Color.White,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
            )
        }
    }
}

@Composable
private fun StatusPillChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    isLiveChip: Boolean = false,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        color = if (selected) FreshLime.copy(alpha = 0.16f) else DeepPitchSurface,
        shape = RoundedCornerShape(50),
        border = BorderStroke(
            width = 1.dp,
            color = when {
                selected -> FreshLime
                isLiveChip -> FreshLime.copy(alpha = 0.45f)
                else -> OutlinePitch
            }
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) FreshLime else if (isLiveChip) LiveCrimson else FreshLime.copy(alpha = 0.8f),
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) FreshLime else TextPrimary,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

@Composable
internal fun MatchCard(
    match: SportMatch,
    isFavorite: Boolean,
    showFavoriteButton: Boolean = true,
    onCardClick: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val isLive = match.category == MatchCategory.LIVE
    val infiniteTransition = rememberInfiniteTransition(label = "live_dot")
    val dotAlpha by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "dot_alpha"
    )

    Box(modifier = Modifier.fillMaxWidth()) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp)
                .clickable(onClick = onCardClick)
                .testTag("match_card_${match.id}"),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = DeepPitchSurface),
            border = BorderStroke(
                width = if (isLive) 1.3.dp else 1.dp,
                color = if (isLive) FreshLime.copy(alpha = 0.78f) else FreshLime.copy(alpha = 0.35f)
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 18.dp)
            ) {
                // Top Header: Centered Sport | Tournament + Favorite button on right
                Box(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 36.dp)
                    ) {
                        Icon(
                            imageVector = sportIconFor(match.sportType),
                            contentDescription = null,
                            tint = FreshLime,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${match.sportType.uppercase()} | ${match.tournament.uppercase()}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (showFavoriteButton) {
                        IconButton(
                            onClick = onToggleFavorite,
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .size(36.dp)
                                .testTag("favorite_match_${match.id}")
                        ) {
                            Icon(
                                imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = if (isFavorite) "Remove favorite" else "Save match",
                                tint = if (isFavorite) FreshLime else TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Middle Row: [Logo + Team1] --- [Time/Live Center] --- [Team2 + Logo]
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left Team
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TeamBadgeCircle(name = match.team1, logoUrl = match.team1Logo)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = match.team1,
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!match.team1Score.isNullOrBlank()) {
                                Text(
                                    text = match.team1Score,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FreshLime,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // Center Time / Live Indicator
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    ) {
                        if (isLive) {
                            Surface(
                                color = LiveCrimsonContainer,
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, LiveCrimson.copy(alpha = 0.6f))
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .alpha(dotAlpha)
                                            .clip(CircleShape)
                                            .background(LiveCrimson)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = match.statusLabel?.takeIf { it.isNotBlank() } ?: "LIVE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LiveCrimson,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            val liveTimeParts = match.timeLabel.split(", ", limit = 2)
                            val livePrimaryTime = if (liveTimeParts.size == 2) liveTimeParts[1] else match.timeLabel
                            val liveDate = if (liveTimeParts.size == 2) liveTimeParts[0] else null
                            Text(
                                text = livePrimaryTime,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                maxLines = 1
                            )
                            val liveSubDate = listOfNotNull(
                                liveDate?.takeIf { it.isNotBlank() },
                                match.dayLabel?.takeIf { it.isNotBlank() }
                            ).joinToString(" • ")
                            if (liveSubDate.isNotBlank()) {
                                Text(
                                    text = liveSubDate,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = TextSecondary,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1
                                )
                            }
                        } else {
                            val timeParts = match.timeLabel.split(", ", limit = 2)
                            val primaryTime = if (timeParts.size == 2) timeParts[1] else match.timeLabel
                            val secondaryDate = if (timeParts.size == 2) timeParts[0] else null

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Schedule,
                                    contentDescription = null,
                                    tint = FreshLime,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = primaryTime,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = FreshLime,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2
                                )
                            }
                            if (!secondaryDate.isNullOrBlank()) {
                                Text(
                                    text = secondaryDate,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1
                                )
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = match.dayLabel?.takeIf { it.isNotBlank() } ?: match.category.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                textAlign = TextAlign.Center,
                                maxLines = 1
                            )
                        }
                    }

                    // Right Team
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.End
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(
                                text = match.team2,
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                                textAlign = TextAlign.End,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!match.team2Score.isNullOrBlank()) {
                                Text(
                                    text = match.team2Score,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FreshLime,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.End
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        TeamBadgeCircle(name = match.team2, logoUrl = match.team2Logo)
                    }
                }
            }
        }

        // Bottom Centered Overlapping Status / Watch Pill
        val hasLinks = match.streams.isNotEmpty()
        val hasRichLiveStatus = !match.statusText.equals("Live", ignoreCase = true) &&
            !match.statusText.equals("Live Now", ignoreCase = true) &&
            !match.statusText.equals("LIVE চলছে", ignoreCase = true)
        val pillText = when {
            hasLinks && isLive && hasRichLiveStatus ->
                "${match.statusText} • ${match.streams.size} Link${if (match.streams.size > 1) "s" else ""}"
            hasLinks && isLive ->
                "Watch Live • ${match.streams.size} Link${if (match.streams.size > 1) "s" else ""}"
            hasLinks ->
                "${match.statusText} • ${match.streams.size} Link${if (match.streams.size > 1) "s" else ""}"
            else -> match.statusText
        }
        Surface(
            color = if (hasLinks && isLive) FreshLime else ElevatedPitchSurface,
            shape = RoundedCornerShape(50),
            border = BorderStroke(
                width = 1.dp,
                color = if (hasLinks) FreshLime.copy(alpha = 0.65f) else OutlinePitch
            ),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .clickable(onClick = onCardClick)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
            ) {
                if (hasLinks) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = if (isLive) OnLimeDark else FreshLime,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Text(
                    text = pillText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (hasLinks && isLive) OnLimeDark else TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun TeamBadgeCircle(
    name: String,
    logoUrl: String?
) {
    val initials = remember(name) {
        name.split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .mapNotNull { it.firstOrNull()?.uppercaseChar() }
            .joinToString("")
            .ifBlank { "CP" }
    }
    Surface(
        color = if (!logoUrl.isNullOrBlank()) Color(0xFFF3F7F2) else ElevatedPitchSurface,
        shape = CircleShape,
        border = BorderStroke(1.dp, OutlinePitch),
        modifier = Modifier.size(44.dp)
    ) {
        CricPlayAsyncImage(
            imageUrl = logoUrl,
            contentDescription = name,
            contentScale = ContentScale.Fit,
            fallbackInitials = initials,
            fallbackContainerColor = ElevatedPitchSurface,
            modifier = Modifier
                .fillMaxSize()
                .padding(if (!logoUrl.isNullOrBlank()) 5.dp else 0.dp)
        )
    }
}

@Composable
internal fun MultipleLinksDialog(
    match: SportMatch,
    streams: List<MatchStream>,
    onSelectStream: (MatchStream) -> Unit,
    onRefreshSources: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = DeepPitchSurface,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.5.dp, FreshLime.copy(alpha = 0.75f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    color = ElevatedPitchSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.5.dp, FreshLime),
                    modifier = Modifier.size(62.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = sportIconFor(match.sportType),
                            contentDescription = null,
                            tint = FreshLime,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = if (streams.isNotEmpty()) "Multiple Links Available" else match.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (streams.isNotEmpty()) {
                        "Choose your preferred stream"
                    } else {
                        "No live stream link published for this match yet."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )
                if (match.timeLabel.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        color = LimeContainer,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, FreshLime.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = "Start Time: ${match.timeLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = FreshLime,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .width(64.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(50))
                        .background(FreshLime)
                )
                Spacer(modifier = Modifier.height(14.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (streams.isNotEmpty()) {
                        streams.forEach { stream ->
                            StreamLinkOptionRow(
                                label = stream.label.uppercase(),
                                badge = stream.qualityTag ?: "HD",
                                logoUrl = null,
                                icon = sportIconFor(match.sportType),
                                onClick = { onSelectStream(stream) }
                            )
                        }
                    } else {
                        Button(
                            onClick = {
                                onRefreshSources()
                                onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = FreshLime,
                                contentColor = OnLimeDark
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Refresh Matches", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, OutlinePitch),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = null,
                        tint = TextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Cancel", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun StreamLinkOptionRow(
    label: String,
    badge: String?,
    logoUrl: String?,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Surface(
        color = ElevatedPitchSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, OutlinePitch),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = DeepPitchSurface,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, FreshLime.copy(alpha = 0.65f)),
                modifier = Modifier.size(40.dp)
            ) {
                if (logoUrl != null) {
                    CricPlayAsyncImage(
                        imageUrl = logoUrl,
                        contentDescription = label,
                        contentScale = ContentScale.Fit,
                        fallbackLogoPadding = 4.dp,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(4.dp)
                    )
                } else {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = FreshLime,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            if (!badge.isNullOrBlank()) {
                Surface(
                    color = FreshLime.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, FreshLime.copy(alpha = 0.65f))
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = FreshLime,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = TextSecondary
            )
        }
    }
}

private fun sportIconFor(sportType: String): ImageVector {
    return when (sportType.lowercase()) {
        "cricket" -> Icons.Filled.SportsCricket
        "football" -> Icons.Filled.SportsSoccer
        "racing" -> Icons.Filled.SportsMotorsports
        "combat" -> Icons.Filled.SportsMma
        "tennis" -> Icons.Filled.SportsTennis
        "basketball" -> Icons.Filled.SportsBasketball
        else -> Icons.Filled.EmojiEvents
    }
}

private fun categoryIconFor(category: MatchCategory): ImageVector {
    return when (category) {
        MatchCategory.LIVE -> Icons.Filled.Sensors
        MatchCategory.TODAY -> Icons.Filled.Today
        MatchCategory.TOMORROW -> Icons.Filled.Schedule
        MatchCategory.UPCOMING -> Icons.Filled.Upcoming
        MatchCategory.ENDED -> Icons.Filled.Flag
    }
}

internal fun matchesCategory(
    match: SportMatch,
    category: MatchCategory,
    nowMillis: Long
): Boolean {
    val bucket = match.dayBucket?.lowercase()
    if (bucket != null) {
        return when (category) {
            MatchCategory.LIVE -> match.category == MatchCategory.LIVE
            MatchCategory.TODAY -> bucket == "today"
            MatchCategory.TOMORROW -> bucket == "tomorrow"
            MatchCategory.UPCOMING ->
                match.category != MatchCategory.LIVE &&
                    match.category != MatchCategory.ENDED &&
                    bucket != "finished" &&
                    bucket != "ended"
            MatchCategory.ENDED ->
                match.category == MatchCategory.ENDED || bucket == "finished" || bucket == "ended"
        }
    }
    return when (category) {
        MatchCategory.LIVE -> match.category == MatchCategory.LIVE
        MatchCategory.TODAY ->
            match.category == MatchCategory.TODAY || isSameLocalDay(match.startTimeMillis, nowMillis)
        MatchCategory.TOMORROW ->
            match.category == MatchCategory.TOMORROW || isTomorrowLocalDay(match.startTimeMillis, nowMillis)
        MatchCategory.UPCOMING ->
            match.category != MatchCategory.ENDED &&
                match.category != MatchCategory.LIVE &&
                (match.startTimeMillis == null || match.startTimeMillis >= nowMillis - 4 * 3_600_000L) &&
                (match.category == MatchCategory.UPCOMING ||
                    match.startTimeMillis == null ||
                    match.startTimeMillis > nowMillis)
        MatchCategory.ENDED ->
            match.category == MatchCategory.ENDED ||
                (match.category != MatchCategory.LIVE &&
                    match.startTimeMillis != null &&
                    match.startTimeMillis < nowMillis - 4 * 3_600_000L)
    }
}

private fun isSameLocalDay(targetMillis: Long?, nowMillis: Long): Boolean {
    if (targetMillis == null) return false
    val targetCal = Calendar.getInstance().apply { timeInMillis = targetMillis }
    val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
    return targetCal.get(Calendar.YEAR) == nowCal.get(Calendar.YEAR) &&
        targetCal.get(Calendar.DAY_OF_YEAR) == nowCal.get(Calendar.DAY_OF_YEAR)
}

private fun isTomorrowLocalDay(targetMillis: Long?, nowMillis: Long): Boolean {
    if (targetMillis == null) return false
    val targetCal = Calendar.getInstance().apply { timeInMillis = targetMillis }
    val tomorrowCal = Calendar.getInstance().apply {
        timeInMillis = nowMillis
        add(Calendar.DAY_OF_YEAR, 1)
    }
    return targetCal.get(Calendar.YEAR) == tomorrowCal.get(Calendar.YEAR) &&
        targetCal.get(Calendar.DAY_OF_YEAR) == tomorrowCal.get(Calendar.DAY_OF_YEAR)
}
