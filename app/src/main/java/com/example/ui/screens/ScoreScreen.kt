package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SportsBasketball
import androidx.compose.material.icons.filled.SportsCricket
import androidx.compose.material.icons.filled.SportsHockey
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.SportsTennis
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.ScoreMatchItem
import com.example.data.model.ScoreSportType
import com.example.data.model.ScoreStageChip
import com.example.data.model.ScoreStatus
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
import com.example.ui.theme.WarmGold
import kotlinx.coroutines.delay

@Composable
fun ScoreScreen(
    selectedSport: ScoreSportType,
    scoreStates: Map<ScoreSportType, UiState<List<ScoreMatchItem>>>,
    refreshingSports: Set<ScoreSportType> = emptySet(),
    soccerStages: List<ScoreStageChip> = emptyList(),
    onBack: () -> Unit,
    onOpenDrawer: () -> Unit,
    onSelectSport: (ScoreSportType) -> Unit,
    onRefresh: (ScoreSportType, Boolean) -> Unit,
    onSearchStages: (String) -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onWatchMatch: (String) -> Unit = {},
    onOpenBrowser: () -> Unit = {}
) {
    BackHandler { onBack() }

    var selectedStatus by remember(selectedSport) { mutableStateOf<ScoreStatus?>(null) }
    var selectedLeagueFilter by remember(selectedSport) { mutableStateOf<String?>(null) }
    var searchVisible by remember { mutableStateOf(false) }
    var searchQuery by remember(selectedSport) { mutableStateOf("") }

    // Live auto-refresh every 35s while viewing active sport
    LaunchedEffect(selectedSport) {
        while (true) {
            delay(35_000L)
            onRefresh(selectedSport, true)
        }
    }

    // Trigger remote stage search for Football when typing in search bar
    LaunchedEffect(selectedSport, searchQuery) {
        if (selectedSport == ScoreSportType.FOOTBALL && searchVisible) {
            delay(260L)
            onSearchStages(searchQuery.trim())
        }
    }

    val activeState = scoreStates[selectedSport] ?: UiState.Loading
    val isRefreshing = selectedSport in refreshingSports
    val sportIcon = sportIconFor(selectedSport)

    val allMatches = (activeState as? UiState.Success)?.data.orEmpty()
    val liveCount = allMatches.count { it.status == ScoreStatus.LIVE }
    val upcomingCount = allMatches.count { it.status == ScoreStatus.UPCOMING }
    val finishedCount = allMatches.count { it.status == ScoreStatus.FINISHED }

    val leagueChips = remember(selectedSport, allMatches, soccerStages) {
        buildLeagueChips(
            sport = selectedSport,
            matches = allMatches,
            soccerStages = soccerStages
        )
    }

    val filteredMatches = remember(allMatches, selectedStatus, selectedLeagueFilter, searchQuery) {
        val q = searchQuery.trim()
        allMatches.filter { item ->
            val statusOk = selectedStatus == null || item.status == selectedStatus
            val leagueOk = selectedLeagueFilter == null ||
                item.tournament.contains(selectedLeagueFilter!!, ignoreCase = true) ||
                item.countryName?.contains(selectedLeagueFilter!!, ignoreCase = true) == true
            val searchOk = q.isBlank() ||
                item.team1.contains(q, ignoreCase = true) ||
                item.team2.contains(q, ignoreCase = true) ||
                item.tournament.contains(q, ignoreCase = true) ||
                item.countryName?.contains(q, ignoreCase = true) == true
            statusOk && leagueOk && searchOk
        }
    }

    val groupedSections = remember(filteredMatches) {
        filteredMatches.groupBy { it.tournament }.entries.toList()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            FreshLime.copy(alpha = 0.14f),
                            ObsidianBlack
                        )
                    )
                )
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("score_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = TextPrimary
                    )
                }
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
                        .width(78.dp)
                        .height(26.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    color = if (liveCount > 0) LiveCrimsonContainer else LimeContainer,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(
                        1.dp,
                        if (liveCount > 0) LiveCrimson.copy(alpha = 0.65f) else FreshLime.copy(alpha = 0.55f)
                    )
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        if (liveCount > 0) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(LiveCrimson)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                        }
                        Text(
                            text = "LIVE SCORE",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            fontWeight = FontWeight.ExtraBold,
                            color = if (liveCount > 0) Color.White else FreshLime,
                            maxLines = 1
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        searchVisible = !searchVisible
                        if (!searchVisible && searchQuery.isNotBlank()) {
                            searchQuery = ""
                            if (selectedSport == ScoreSportType.FOOTBALL) {
                                onSearchStages("")
                            }
                        }
                    },
                    modifier = Modifier.testTag("toggle_score_search")
                ) {
                    Icon(
                        imageVector = if (searchVisible) Icons.Filled.Close else Icons.Filled.Search,
                        contentDescription = if (searchVisible) "Close Search" else "Search Scores",
                        tint = if (searchVisible) FreshLime else TextPrimary
                    )
                }
                IconButton(
                    onClick = { if (!isRefreshing) onRefresh(selectedSport, true) },
                    modifier = Modifier.testTag("score_refresh_button")
                ) {
                    if (isRefreshing) {
                        CircularProgressIndicator(
                            color = FreshLime,
                            strokeWidth = 2.2.dp,
                            modifier = Modifier.size(19.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Refresh Scores",
                            tint = FreshLime
                        )
                    }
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

        Column(
            modifier = Modifier
                .weight(1f)
                .widthIn(max = 760.dp)
                .fillMaxWidth()
        ) {
            AnimatedVisibility(
                visible = searchVisible,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                SearchInputBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    onSearchSubmit = {
                        if (selectedSport == ScoreSportType.FOOTBALL) {
                            onSearchStages(searchQuery.trim())
                        }
                    },
                    placeholder = "Search teams, leagues, tournaments…",
                    testTag = "score_search_input",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            // 5-Sport Horizontal Pill Switcher (Cricket, Football, Tennis, Basketball, Hockey)
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("score_sport_switcher"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(ScoreSportType.entries, key = { it.slug }) { sport ->
                    val selected = sport == selectedSport
                    val sportLiveCount = ((scoreStates[sport] as? UiState.Success)?.data.orEmpty())
                        .count { it.status == ScoreStatus.LIVE }
                    SportSwitcherPill(
                        sport = sport,
                        icon = sportIconFor(sport),
                        selected = selected,
                        liveCount = sportLiveCount,
                        onClick = { onSelectSport(sport) }
                    )
                }
            }

            if (isRefreshing && activeState is UiState.Success) {
                LinearProgressIndicator(
                    color = FreshLime,
                    trackColor = OutlinePitch,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 2.dp)
                        .height(2.dp)
                        .clip(RoundedCornerShape(50))
                )
            }

            // Status Filter Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ScoreFilterChip(
                    label = "All",
                    count = allMatches.size,
                    selected = selectedStatus == null,
                    isLive = false,
                    onClick = { selectedStatus = null },
                    testTag = "score_filter_all"
                )
                ScoreFilterChip(
                    label = "Live",
                    count = liveCount,
                    selected = selectedStatus == ScoreStatus.LIVE,
                    isLive = true,
                    onClick = { selectedStatus = ScoreStatus.LIVE },
                    testTag = "score_filter_live"
                )
                ScoreFilterChip(
                    label = "Upcoming",
                    count = upcomingCount,
                    selected = selectedStatus == ScoreStatus.UPCOMING,
                    isLive = false,
                    onClick = { selectedStatus = ScoreStatus.UPCOMING },
                    testTag = "score_filter_upcoming"
                )
                ScoreFilterChip(
                    label = "Finished",
                    count = finishedCount,
                    selected = selectedStatus == ScoreStatus.FINISHED,
                    isLive = false,
                    onClick = { selectedStatus = ScoreStatus.FINISHED },
                    testTag = "score_filter_finished"
                )
            }

            // Featured Stage / League Filter Bar
            if (leagueChips.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("score_league_chips"),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item(key = "league_all") {
                        StageFilterChip(
                            label = "All Leagues",
                            logoUrl = null,
                            selected = selectedLeagueFilter == null,
                            onClick = { selectedLeagueFilter = null },
                            testTag = "score_league_all"
                        )
                    }
                    items(leagueChips, key = { it.id }) { stage ->
                        val isSelected = selectedLeagueFilter.equals(stage.name, ignoreCase = true)
                        StageFilterChip(
                            label = stage.name,
                            logoUrl = stage.logoUrl,
                            selected = isSelected,
                            onClick = {
                                selectedLeagueFilter = if (isSelected) null else stage.name
                            },
                            testTag = "score_league_${stage.id}"
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            when (activeState) {
                is UiState.Loading -> ScoreSkeletonList(sport = selectedSport)
                is UiState.Error -> StateErrorView(
                    message = activeState.message,
                    onRetry = { onRefresh(selectedSport, true) }
                )
                is UiState.Success -> {
                    if (filteredMatches.isEmpty()) {
                        val hasFilters = selectedStatus != null || selectedLeagueFilter != null || searchQuery.isNotBlank()
                        ScoreEmptyView(
                            icon = sportIcon,
                            title = if (hasFilters) {
                                "No matching ${selectedSport.label.lowercase()} fixtures"
                            } else {
                                "No ${selectedSport.label.lowercase()} scores available"
                            },
                            subtitle = if (hasFilters && allMatches.isNotEmpty()) {
                                "Clear filters to view all ${allMatches.size} ${selectedSport.label.lowercase()} matches or Refresh."
                            } else {
                                "Tap Refresh to check for updated ${selectedSport.label.lowercase()} scores."
                            },
                            showResetButton = hasFilters && allMatches.isNotEmpty(),
                            onResetFilters = {
                                selectedStatus = null
                                selectedLeagueFilter = null
                                searchQuery = ""
                            },
                            onRefresh = { onRefresh(selectedSport, true) }
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("score_matches_list"),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            groupedSections.forEach { (tournament, sectionMatches) ->
                                item(
                                    key = "header_${selectedSport.slug}_$tournament",
                                    contentType = "score_section_header"
                                ) {
                                    TournamentSectionHeader(
                                        tournament = tournament,
                                        countryName = sectionMatches.firstOrNull()?.countryName,
                                        count = sectionMatches.size
                                    )
                                }
                                items(
                                    items = sectionMatches,
                                    key = { it.id },
                                    contentType = { "score_card_${it.sport.slug}" }
                                ) { match ->
                                    SportScoreCard(match = match)
                                }
                            }
                            item(key = "score_bottom_spacer") {
                                Spacer(modifier = Modifier.height(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun sportIconFor(sport: ScoreSportType): ImageVector = when (sport) {
    ScoreSportType.CRICKET -> Icons.Filled.SportsCricket
    ScoreSportType.FOOTBALL -> Icons.Filled.SportsSoccer
    ScoreSportType.TENNIS -> Icons.Filled.SportsTennis
    ScoreSportType.BASKETBALL -> Icons.Filled.SportsBasketball
    ScoreSportType.HOCKEY -> Icons.Filled.SportsHockey
}

private fun buildLeagueChips(
    sport: ScoreSportType,
    matches: List<ScoreMatchItem>,
    soccerStages: List<ScoreStageChip>
): List<ScoreStageChip> {
    val chips = mutableListOf<ScoreStageChip>()
    val seen = mutableSetOf<String>()

    if (sport == ScoreSportType.FOOTBALL) {
        soccerStages.forEach { stage ->
            val key = stage.name.trim().lowercase()
            if (key.isNotBlank() && seen.add(key)) {
                chips.add(stage)
            }
        }
    }

    matches.forEach { match ->
        val cleanName = match.tournament.substringAfter("•").trim().ifBlank { match.tournament }
        val key = cleanName.lowercase()
        if (cleanName.isNotBlank() && seen.add(key)) {
            chips.add(
                ScoreStageChip(
                    id = key.replace(Regex("[^a-z0-9]+"), "_"),
                    name = cleanName,
                    country = match.countryName.orEmpty(),
                    logoUrl = null
                )
            )
        }
    }
    return chips.take(12)
}

@Composable
private fun SportSwitcherPill(
    sport: ScoreSportType,
    icon: ImageVector,
    selected: Boolean,
    liveCount: Int,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) FreshLime else DeepPitchSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            1.dp,
            if (selected) FreshLime else OutlinePitch
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("score_sport_${sport.slug}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = sport.label,
                tint = if (selected) OnLimeDark else FreshLime,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = sport.label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                color = if (selected) OnLimeDark else TextPrimary,
                maxLines = 1
            )
            if (liveCount > 0) {
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                    color = if (selected) OnLimeDark.copy(alpha = 0.16f) else LiveCrimsonContainer,
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = liveCount.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontWeight = FontWeight.Bold,
                        color = if (selected) OnLimeDark else LiveCrimson,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StageFilterChip(
    label: String,
    logoUrl: String?,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        color = if (selected) LimeContainer else ElevatedPitchSurface,
        shape = RoundedCornerShape(50),
        border = BorderStroke(
            1.dp,
            if (selected) FreshLime else OutlinePitch
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
        ) {
            if (!logoUrl.isNullOrBlank()) {
                CricPlayAsyncImage(
                    imageUrl = logoUrl,
                    contentDescription = label,
                    contentScale = ContentScale.Fit,
                    fallbackInitials = label.take(2).uppercase(),
                    fallbackContainerColor = DeepPitchSurface,
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) FreshLime else TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TournamentSectionHeader(
    tournament: String,
    countryName: String?,
    count: Int
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = Icons.Filled.EmojiEvents,
                contentDescription = null,
                tint = WarmGold,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(7.dp))
            Text(
                text = tournament,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Surface(
            color = ElevatedPitchSurface,
            shape = RoundedCornerShape(50),
            border = BorderStroke(1.dp, OutlinePitch)
        ) {
            Text(
                text = if (!countryName.isNullOrBlank() && !tournament.contains(countryName, true)) {
                    "$countryName • $count"
                } else {
                    "$count"
                },
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = TextSecondary,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun ScoreFilterChip(
    label: String,
    count: Int,
    selected: Boolean,
    isLive: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val containerColor = when {
        selected && isLive -> LiveCrimson
        selected -> FreshLime
        else -> DeepPitchSurface
    }
    val textColor = when {
        selected && isLive -> Color.White
        selected -> OnLimeDark
        else -> TextPrimary
    }
    val borderColor = when {
        selected && isLive -> LiveCrimson
        selected -> FreshLime
        isLive && count > 0 -> LiveCrimson.copy(alpha = 0.55f)
        else -> OutlinePitch
    }

    Surface(
        shape = RoundedCornerShape(50),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
        ) {
            if (isLive && count > 0 && !selected) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(LiveCrimson)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = if (count > 0) "$label ($count)" else label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = textColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ScoreSkeletonList(sport: ScoreSportType) {
    val isCenterDuel = sport == ScoreSportType.FOOTBALL
    val shimmer = rememberCricPlayShimmerBrush()
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("score_skeleton_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        userScrollEnabled = false
    ) {
        items(5, contentType = { "score_skeleton_card" }) {
            Surface(
                color = DeepPitchSurface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, OutlinePitch.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SkeletonBox(
                            brush = shimmer,
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier
                                .width(156.dp)
                                .height(12.dp)
                        )
                        SkeletonBox(
                            brush = shimmer,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .width(60.dp)
                                .height(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    if (!isCenterDuel) {
                        repeat(2) { rowIdx ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    SkeletonBox(
                                        brush = shimmer,
                                        shape = CircleShape,
                                        modifier = Modifier.size(34.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    SkeletonBox(
                                        brush = shimmer,
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier
                                            .width(120.dp)
                                            .height(14.dp)
                                    )
                                }
                                SkeletonBox(
                                    brush = shimmer,
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier
                                        .width(78.dp)
                                        .height(16.dp)
                                )
                            }
                            if (rowIdx == 0) Spacer(modifier = Modifier.height(10.dp))
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.weight(1f)
                            ) {
                                SkeletonBox(
                                    brush = shimmer,
                                    shape = CircleShape,
                                    modifier = Modifier.size(42.dp)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                SkeletonBox(
                                    brush = shimmer,
                                    modifier = Modifier
                                        .width(74.dp)
                                        .height(12.dp)
                                )
                            }
                            SkeletonBox(
                                brush = shimmer,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .padding(horizontal = 10.dp)
                                    .size(width = 78.dp, height = 38.dp)
                            )
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.weight(1f)
                            ) {
                                SkeletonBox(
                                    brush = shimmer,
                                    shape = CircleShape,
                                    modifier = Modifier.size(42.dp)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                SkeletonBox(
                                    brush = shimmer,
                                    modifier = Modifier
                                        .width(74.dp)
                                        .height(12.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    SkeletonBox(
                        brush = shimmer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ScoreEmptyView(
    icon: ImageVector,
    title: String,
    subtitle: String,
    showResetButton: Boolean,
    onResetFilters: () -> Unit,
    onRefresh: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = DeepPitchSurface,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, OutlinePitch)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    color = FreshLime.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.size(56.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = FreshLime,
                        modifier = Modifier.padding(14.dp)
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (showResetButton) {
                        OutlinedButton(
                            onClick = onResetFilters,
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, FreshLime.copy(alpha = 0.7f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = FreshLime),
                            modifier = Modifier.testTag("score_empty_show_all")
                        ) {
                            Text("Show All")
                        }
                    }
                    Button(
                        onClick = onRefresh,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FreshLime,
                            contentColor = OnLimeDark
                        ),
                        modifier = Modifier.testTag("score_empty_refresh")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Refresh")
                    }
                }
            }
        }
    }
}
