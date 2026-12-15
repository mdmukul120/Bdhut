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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Theaters
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Whatshot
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.FavoriteItem
import com.example.data.model.FavoriteType
import com.example.data.model.MovieCategory
import com.example.data.model.MovieDetail
import com.example.data.model.MovieHomeSection
import com.example.data.model.MovieItem
import com.example.data.model.MovieStream
import com.example.data.model.UiState
import com.example.ui.theme.DeepPitchSurface
import com.example.ui.theme.ElevatedPitchSurface
import com.example.ui.theme.FreshLime
import com.example.ui.theme.LimeContainer
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OnLimeDark
import com.example.ui.theme.OutlinePitch
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarmGold
import kotlinx.coroutines.delay

@Composable
fun MoviesScreen(
    moviesState: UiState<List<MovieItem>>,
    homeSectionsState: UiState<List<MovieHomeSection>> = UiState.Loading,
    selectedDetailState: UiState<MovieDetail>?,
    favorites: List<FavoriteItem>,
    selectedCategory: MovieCategory = MovieCategory.ALL,
    hasMoreMovies: Boolean = false,
    isLoadingMore: Boolean = false,
    showDetailDialog: Boolean = true,
    onOpenDrawer: () -> Unit = {},
    onSelectCategory: (MovieCategory) -> Unit = {},
    onSearchMovies: (String) -> Unit,
    onOpenMovie: (MovieItem) -> Unit,
    onDismissDetail: () -> Unit,
    onPlayMovieStream: (MovieDetail, MovieStream) -> Unit,
    onToggleFavorite: (MovieItem, Boolean) -> Unit,
    onLoadMore: () -> Unit = {},
    onRetry: () -> Unit,
    onOpenBrowser: () -> Unit = {}
) {
    var searchQuery by remember { mutableStateOf("") }
    var submittedSearch by remember { mutableStateOf("") }
    val favoriteTitles = remember(favorites) {
        favorites
            .filter { it.itemType == FavoriteType.MOVIE.name }
            .map { it.title }
            .toSet()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // MovieBox Top Navigation Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            FreshLime.copy(alpha = 0.12f),
                            ObsidianBlack
                        )
                    )
                )
                .padding(horizontal = 10.dp, vertical = 8.dp),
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
                    contentDescription = androidx.compose.ui.res.stringResource(R.string.app_name),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .width(88.dp)
                        .height(30.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    color = LimeContainer,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, FreshLime.copy(alpha = 0.6f))
                ) {
                    Text(
                        text = "CINEMA",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            letterSpacing = 0.8.sp
                        ),
                        fontWeight = FontWeight.ExtraBold,
                        color = FreshLime,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        submittedSearch = ""
                        searchQuery = ""
                        onRetry()
                    },
                    modifier = Modifier.testTag("movies_refresh_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Refresh Movies",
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

        Column(
            modifier = Modifier
                .weight(1f)
                .widthIn(max = 1180.dp)
                .fillMaxWidth()
        ) {
            SearchInputBar(
                query = searchQuery,
                onQueryChange = {
                    searchQuery = it
                    if (it.isBlank() && submittedSearch.isNotBlank()) {
                        submittedSearch = ""
                        onSearchMovies("")
                    }
                },
                onSearchSubmit = {
                    val trimmed = searchQuery.trim()
                    submittedSearch = trimmed
                    onSearchMovies(trimmed)
                },
                placeholder = "Search movies, web series, anime, Bangla…",
                testTag = "movies_search_input",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )

            // Horizontal Category Filter Pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MovieCategory.entries.forEach { category ->
                    val isSelected = selectedCategory == category && submittedSearch.isBlank()
                    val categoryIcon = categoryIconFor(category)
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (isSelected) FreshLime else DeepPitchSurface,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isSelected) FreshLime else OutlinePitch
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable {
                                searchQuery = ""
                                submittedSearch = ""
                                onSelectCategory(category)
                            }
                            .testTag("movie_category_${category.name.lowercase()}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = categoryIcon,
                                contentDescription = null,
                                tint = if (isSelected) OnLimeDark else FreshLime,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = category.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                color = if (isSelected) OnLimeDark else TextPrimary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            val showMovieBoxHome = selectedCategory == MovieCategory.ALL && submittedSearch.isBlank()

            if (showMovieBoxHome) {
                MovieBoxHomeContent(
                    homeSectionsState = homeSectionsState,
                    fallbackMoviesState = moviesState,
                    favoriteTitles = favoriteTitles,
                    onOpenMovie = onOpenMovie,
                    onToggleFavorite = onToggleFavorite,
                    onSeeAllCategory = { cat ->
                        searchQuery = ""
                        submittedSearch = ""
                        onSelectCategory(cat)
                    },
                    onRetry = onRetry
                )
            } else {
                MovieCategoryGridContent(
                    moviesState = moviesState,
                    selectedCategory = selectedCategory,
                    favoriteTitles = favoriteTitles,
                    hasMoreMovies = hasMoreMovies,
                    isLoadingMore = isLoadingMore,
                    onOpenMovie = onOpenMovie,
                    onToggleFavorite = onToggleFavorite,
                    onLoadMore = onLoadMore,
                    onRetry = onRetry
                )
            }
        }
    }

    if (showDetailDialog && selectedDetailState != null) {
        MovieDetailDialog(
            state = selectedDetailState,
            onDismiss = onDismissDetail,
            onPlayStream = onPlayMovieStream,
            onOpenRelatedMovie = onOpenMovie
        )
    }
}

@Composable
private fun MovieBoxHomeContent(
    homeSectionsState: UiState<List<MovieHomeSection>>,
    fallbackMoviesState: UiState<List<MovieItem>>,
    favoriteTitles: Set<String>,
    onOpenMovie: (MovieItem) -> Unit,
    onToggleFavorite: (MovieItem, Boolean) -> Unit,
    onSeeAllCategory: (MovieCategory) -> Unit,
    onRetry: () -> Unit
) {
    when (homeSectionsState) {
        is UiState.Loading -> MoviesHomeSkeleton()
        is UiState.Error -> {
            // If home shelves failed but flat movies succeeded, build quick shelves from flat movies
            val flat = (fallbackMoviesState as? UiState.Success)?.data.orEmpty()
            if (flat.isNotEmpty()) {
                val quickShelves = remember(flat) {
                    listOf(
                        MovieHomeSection(
                            key = "quick_latest",
                            title = "Latest Releases",
                            subtitle = "Newest arrivals first",
                            category = MovieCategory.NEW_RELEASES,
                            items = flat.take(20)
                        )
                    )
                }
                MovieBoxShelvesList(
                    sections = quickShelves,
                    favoriteTitles = favoriteTitles,
                    onOpenMovie = onOpenMovie,
                    onToggleFavorite = onToggleFavorite,
                    onSeeAllCategory = onSeeAllCategory
                )
            } else {
                StateErrorView(message = homeSectionsState.message, onRetry = onRetry)
            }
        }
        is UiState.Success -> {
            if (homeSectionsState.data.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Filled.Movie,
                    title = "No movies available",
                    subtitle = "Tap Refresh to reload the MovieBox catalog."
                )
            } else {
                MovieBoxShelvesList(
                    sections = homeSectionsState.data,
                    favoriteTitles = favoriteTitles,
                    onOpenMovie = onOpenMovie,
                    onToggleFavorite = onToggleFavorite,
                    onSeeAllCategory = onSeeAllCategory
                )
            }
        }
    }
}

@Composable
private fun MovieBoxShelvesList(
    sections: List<MovieHomeSection>,
    favoriteTitles: Set<String>,
    onOpenMovie: (MovieItem) -> Unit,
    onToggleFavorite: (MovieItem, Boolean) -> Unit,
    onSeeAllCategory: (MovieCategory) -> Unit
) {
    val prefs = androidx.compose.ui.platform.LocalContext.current
        .getSharedPreferences("cinema_recent", android.content.Context.MODE_PRIVATE)
    var recent by remember { mutableStateOf(prefs.getString("ids", "").orEmpty().lines().filter { it.isNotBlank() }) }
    val openTitle: (MovieItem) -> Unit = { movie ->
        recent = (listOf(movie.id) + recent).distinct().take(12)
        prefs.edit().putString("ids", recent.joinToString("\n")).apply()
        onOpenMovie(movie)
    }
    val shelves = remember(sections, favoriteTitles, recent) {
        val catalog = sections.flatMap { it.items }.associateBy { it.id }
        val viewed = recent.mapNotNull { catalog[it] }
        val saved = sections.flatMap { it.items }.filter { it.title in favoriteTitles }.distinctBy { it.id }
        buildList<MovieHomeSection> {
            if (viewed.isNotEmpty()) add(MovieHomeSection("cp_recent", "Recently opened", items = viewed))
            if (saved.isNotEmpty()) add(MovieHomeSection("cricplay_saved", "My Watchlist", items = saved))
            addAll(sections)
        }
    }
    val featuredMovies = remember(sections) {
        sections
            .flatMap { it.items }
            .filter { !it.posterUrl.isNullOrBlank() }
            .distinctBy { it.id }
            .take(6)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("moviebox_home_list"),
        contentPadding = PaddingValues(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        if (featuredMovies.isNotEmpty()) {
            item(key = "moviebox_featured_hero", contentType = "moviebox_hero") {
                MovieBoxHeroCarousel(
                    items = featuredMovies,
                    favoriteTitles = favoriteTitles,
                    onToggleFavorite = onToggleFavorite,
                    onOpenMovie = openTitle
                )
            }
        }

        items(
            items = shelves,
            key = { it.key },
            contentType = { "moviebox_shelf" }
        ) { section ->
            val isRanked = section.category == MovieCategory.TOP_10 ||
                section.title.contains("top 10", ignoreCase = true)
            Column(modifier = Modifier.fillMaxWidth()) {
                MovieBoxShelfHeader(
                    title = section.title,
                    subtitle = section.subtitle,
                    showSeeAll = section.category != null,
                    onSeeAll = { section.category?.let(onSeeAllCategory) }
                )
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.testTag("movie_shelf_${section.key}")
                ) {
                    itemsIndexed(
                        items = section.items,
                        key = { _, item -> "${section.key}_${item.id}" },
                        contentType = { _, _ -> "movie_shelf_card" }
                    ) { index, movie ->
                        val isFav = favoriteTitles.contains(movie.title)
                        MovieShelfCard(
                            movie = movie,
                            isFavorite = isFav,
                            rankNumber = if (isRanked && index < 10) index + 1 else null,
                            onClick = { openTitle(movie) },
                            onToggleFavorite = { onToggleFavorite(movie, isFav) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MovieBoxHeroCarousel(
    favoriteTitles: Set<String>,
    onToggleFavorite: (MovieItem, Boolean) -> Unit,
    items: List<MovieItem>,
    onOpenMovie: (MovieItem) -> Unit
) {
    val pagerState = rememberPagerState(pageCount = { items.size })

    LaunchedEffect(items.size) {
        if (items.size > 1) {
            while (true) {
                delay(5_500L)
                val next = (pagerState.currentPage + 1) % items.size
                pagerState.animateScrollToPage(next)
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val heroHeight = if (maxWidth >= 720.dp) 360.dp else 328.dp
        val wide = maxWidth >= 720.dp
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalPager(
                state = pagerState,
                contentPadding = PaddingValues(horizontal = 16.dp),
                pageSpacing = 12.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("moviebox_hero_pager")
            ) { page ->
                val movie = items[page]
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = DeepPitchSurface),
                    border = BorderStroke(1.dp, OutlinePitch),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(heroHeight)
                        .clickable { onOpenMovie(movie) }
                        .testTag("moviebox_hero_card_${movie.id}")
                ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    CricPlayAsyncImage(
                        imageUrl = movie.posterUrl,
                        contentDescription = movie.title,
                        contentScale = ContentScale.Crop,
                        fallbackLogoPadding = 28.dp,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        ObsidianBlack.copy(alpha = 0.20f),
                                        ObsidianBlack.copy(alpha = 0.94f)
                                    )
                                )
                            )
                    )

                    if (wide) {
                        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(
                            listOf(ObsidianBlack, Color.Transparent, Color.Transparent)
                        )))
                    }
                    // Top tags
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                color = LiveCrimson,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "SPOTLIGHT  ${page + 1} / ${items.size}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                            if (!movie.quality.isNullOrBlank()) {
                                Surface(
                                    color = ObsidianBlack.copy(alpha = 0.82f),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, FreshLime.copy(alpha = 0.6f)),
                                    modifier = Modifier.widthIn(max = 120.dp)
                                ) {
                                    Text(
                                        text = movie.quality,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        fontWeight = FontWeight.Bold,
                                        color = FreshLime,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        val score = if (movie.onlineRating > 0) movie.onlineRating else movie.rating
                        if (score > 0.0) {
                            Surface(
                                color = ObsidianBlack.copy(alpha = 0.84f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, WarmGold.copy(alpha = 0.55f))
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Star,
                                        contentDescription = null,
                                        tint = WarmGold,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = String.format(java.util.Locale.US, "%.1f", score),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimary
                                    )
                                }
                            }
                        }
                    }

                    // Bottom Title + CTA
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            val saved = movie.title in favoriteTitles
                            Surface(
                                color = if (saved) LimeContainer else ObsidianBlack.copy(alpha = 0.78f),
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, FreshLime.copy(alpha = 0.6f)),
                                modifier = Modifier.clip(RoundedCornerShape(50)).clickable {
                                    onToggleFavorite(movie, saved)
                                }
                            ) {
                                Text(if (saved) "✓ Saved" else "+ Watchlist", color = FreshLime,
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp))
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = movie.title,
                                style = if (wide) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = TextPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            val sub = listOfNotNull(
                                movie.year.takeIf { it.isNotBlank() },
                                movie.language?.split(",")?.firstOrNull()?.trim(),
                                movie.genres.firstOrNull() ?: movie.badgeNote
                            ).joinToString(" • ")
                            if (sub.isNotBlank()) {
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FreshLime,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Button(
                            onClick = { onOpenMovie(movie) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = FreshLime,
                                contentColor = OnLimeDark
                            ),
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Details",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }
        }

        if (items.size > 1) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(items.size) { idx ->
                    val active = pagerState.currentPage == idx
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .width(if (active) 18.dp else 6.dp)
                            .height(6.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (active) FreshLime else OutlinePitch)
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun MovieBoxShelfHeader(
    title: String,
    subtitle: String?,
    showSeeAll: Boolean,
    onSeeAll: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(22.dp)
                    .clip(RoundedCornerShape(50))
                    .background(FreshLime)
            )
            Spacer(modifier = Modifier.width(9.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        if (showSeeAll) {
            Surface(
                color = ElevatedPitchSurface,
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, OutlinePitch),
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onSeeAll)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "See All",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = FreshLime
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = FreshLime,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MovieCategoryGridContent(
    moviesState: UiState<List<MovieItem>>,
    selectedCategory: MovieCategory,
    favoriteTitles: Set<String>,
    hasMoreMovies: Boolean,
    isLoadingMore: Boolean,
    onOpenMovie: (MovieItem) -> Unit,
    onToggleFavorite: (MovieItem, Boolean) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit
) {
    when (moviesState) {
        is UiState.Loading -> MoviesSkeletonGrid()
        is UiState.Error -> StateErrorView(message = moviesState.message, onRetry = onRetry)
        is UiState.Success -> {
            if (moviesState.data.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Filled.Movie,
                    title = "No movies found",
                    subtitle = if (selectedCategory != MovieCategory.ALL) {
                        "No ${selectedCategory.label} titles matched yet. Try All or search."
                    } else {
                        "Try another movie, series, or anime title."
                    }
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 104.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(
                        items = moviesState.data,
                        key = { it.id },
                        contentType = { "movie_grid_card" }
                    ) { movie ->
                        val isFav = favoriteTitles.contains(movie.title)
                        MovieGridCard(
                            movie = movie,
                            isFavorite = isFav,
                            compact = true,
                            onClick = { onOpenMovie(movie) },
                            onToggleFavorite = { onToggleFavorite(movie, isFav) }
                        )
                    }

                    if (hasMoreMovies) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "movies_load_more") {
                            if (isLoadingMore) {
                                val loadMoreShimmer = rememberCricPlayShimmerBrush()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    repeat(3) {
                                        MovieSkeletonCard(
                                            shimmer = loadMoreShimmer,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    OutlinedButton(
                                        onClick = onLoadMore,
                                        border = BorderStroke(1.dp, FreshLime.copy(alpha = 0.6f)),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = FreshLime),
                                        modifier = Modifier.testTag("movies_load_more_button")
                                    ) {
                                        Text("Load More Titles")
                                    }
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
internal fun MovieShelfCard(
    movie: MovieItem,
    isFavorite: Boolean,
    rankNumber: Int? = null,
    showFavoriteButton: Boolean = true,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit = {}
) {
    MovieGridCard(
        movie = movie,
        isFavorite = isFavorite,
        compact = true,
        rankNumber = rankNumber,
        showFavoriteButton = showFavoriteButton,
        modifier = Modifier.width(if (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 720) 178.dp else 142.dp),
        onClick = onClick,
        onToggleFavorite = onToggleFavorite
    )
}

@Composable
internal fun MovieGridCard(
    movie: MovieItem,
    isFavorite: Boolean,
    modifier: Modifier = Modifier,
    showFavoriteButton: Boolean = true,
    compact: Boolean = false,
    rankNumber: Int? = null,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit = {}
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("movie_card_${movie.id}"),
        shape = RoundedCornerShape(if (compact) 13.dp else 18.dp),
        colors = CardDefaults.cardColors(containerColor = DeepPitchSurface),
        border = BorderStroke(1.dp, OutlinePitch)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(if (compact) 0.67f else 0.72f)
                    .background(ElevatedPitchSurface)
            ) {
                CricPlayAsyncImage(
                    imageUrl = movie.posterUrl,
                    contentDescription = movie.title,
                    contentScale = ContentScale.Crop,
                    fallbackLogoPadding = if (compact) 14.dp else 20.dp,
                    modifier = Modifier.fillMaxSize()
                )

                // Top-left Rank or Rating badge
                val score = if (movie.onlineRating > 0) movie.onlineRating else movie.rating
                if (rankNumber != null) {
                    Surface(
                        color = FreshLime,
                        shape = RoundedCornerShape(7.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(5.dp)
                    ) {
                        Text(
                            text = "#$rankNumber",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                lineHeight = 12.sp
                            ),
                            fontWeight = FontWeight.ExtraBold,
                            color = OnLimeDark,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                } else if (score > 0.0) {
                    Surface(
                        color = ObsidianBlack.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(if (compact) 6.dp else 10.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(if (compact) 5.dp else 8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(
                                horizontal = if (compact) 5.dp else 7.dp,
                                vertical = if (compact) 2.dp else 4.dp
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = null,
                                tint = WarmGold,
                                modifier = Modifier.size(if (compact) 10.dp else 13.dp)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = String.format(java.util.Locale.US, "%.1f", score),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = if (compact) 9.sp else 11.sp,
                                    lineHeight = 11.sp
                                ),
                                color = TextPrimary
                            )
                        }
                    }
                }

                // Bottom-left Quality / Series / Episode Note badge
                val bottomTag = when {
                    !movie.badgeNote.isNullOrBlank() -> movie.badgeNote
                    movie.type.equals("serial", ignoreCase = true) -> "SERIES"
                    !movie.quality.isNullOrBlank() -> movie.quality
                    else -> null
                }
                if (bottomTag != null) {
                    val isAccent = movie.type.equals("serial", ignoreCase = true) || !movie.badgeNote.isNullOrBlank()
                    Surface(
                        color = if (isAccent) FreshLime else ObsidianBlack.copy(alpha = 0.86f),
                        shape = RoundedCornerShape(5.dp),
                        border = if (isAccent) null else BorderStroke(0.8.dp, FreshLime.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(if (compact) 5.dp else 8.dp)
                    ) {
                        Text(
                            text = bottomTag,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = if (compact) 8.sp else 10.sp,
                                lineHeight = 10.sp
                            ),
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isAccent) OnLimeDark else FreshLime,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }

                if (showFavoriteButton) {
                    if (compact) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(5.dp)
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(ObsidianBlack.copy(alpha = 0.74f))
                                .clickable(onClick = onToggleFavorite)
                        ) {
                            Icon(
                                imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = "Favorite Movie",
                                tint = if (isFavorite) FreshLime else Color.White,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    } else {
                        IconButton(
                            onClick = onToggleFavorite,
                            modifier = Modifier.align(Alignment.TopEnd)
                        ) {
                            Icon(
                                imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = "Favorite Movie",
                                tint = if (isFavorite) FreshLime else Color.White
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.padding(
                    horizontal = if (compact) 7.dp else 12.dp,
                    vertical = if (compact) 7.dp else 12.dp
                )
            ) {
                Text(
                    text = movie.title,
                    style = if (compact) {
                        MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    } else {
                        MaterialTheme.typography.titleSmall
                    },
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val metaLine = buildString {
                    if (movie.year.isNotBlank()) append(movie.year)
                    val lang = movie.language?.split(",", "·")?.firstOrNull()?.trim()
                    if (!lang.isNullOrBlank()) {
                        if (isNotEmpty()) append(" • ")
                        append(lang)
                    }
                }
                if (metaLine.isNotBlank()) {
                    Spacer(modifier = Modifier.height(if (compact) 2.dp else 4.dp))
                    Text(
                        text = metaLine,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = if (compact) 9.sp else 11.sp,
                            lineHeight = 11.sp
                        ),
                        color = FreshLime,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun categoryIconFor(category: MovieCategory): ImageVector = when (category) {
    MovieCategory.ALL -> Icons.Filled.AutoAwesome
    MovieCategory.NEW_RELEASES -> Icons.Filled.LocalFireDepartment
    MovieCategory.TOP_10 -> Icons.Filled.Whatshot
    MovieCategory.BOLLYWOOD -> Icons.Filled.Movie
    MovieCategory.HOLLYWOOD -> Icons.Filled.Theaters
    MovieCategory.SOUTH_INDIAN -> Icons.Filled.Public
    MovieCategory.BANGLA -> Icons.Filled.Language
    MovieCategory.K_DRAMA -> Icons.Filled.VideoLibrary
    MovieCategory.ANIME -> Icons.Filled.Animation
    MovieCategory.SERIALS -> Icons.Filled.LiveTv
    MovieCategory.BOLLYWOOD_SERIES -> Icons.Filled.LiveTv
    MovieCategory.HOLLYWOOD_SERIES -> Icons.Filled.LiveTv
    MovieCategory.CARTOONS -> Icons.Filled.Animation
}

@Composable
private fun MoviesHomeSkeleton() {
    val shimmer = rememberCricPlayShimmerBrush()
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("movies_home_skeleton"),
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        userScrollEnabled = false
    ) {
        item(key = "hero_skel") {
            SkeletonBox(
                brush = shimmer,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(220.dp)
            )
        }
        items(3, contentType = { "shelf_skel" }) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SkeletonBox(
                        brush = shimmer,
                        modifier = Modifier.size(width = 160.dp, height = 18.dp)
                    )
                    SkeletonBox(
                        brush = shimmer,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.size(width = 64.dp, height = 22.dp)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    repeat(3) {
                        MovieSkeletonCard(
                            shimmer = shimmer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MoviesSkeletonGrid() {
    val shimmer = rememberCricPlayShimmerBrush()
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 104.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        userScrollEnabled = false,
        modifier = Modifier
            .fillMaxSize()
            .testTag("movies_skeleton_grid")
    ) {
        items(12, contentType = { "movie_skeleton_card" }) {
            MovieSkeletonCard(shimmer = shimmer)
        }
    }
}

@Composable
private fun MovieSkeletonCard(
    shimmer: Brush,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(13.dp),
        colors = CardDefaults.cardColors(containerColor = DeepPitchSurface),
        border = BorderStroke(1.dp, OutlinePitch.copy(alpha = 0.7f))
    ) {
        Column {
            SkeletonBox(
                brush = shimmer,
                shape = RoundedCornerShape(topStart = 13.dp, topEnd = 13.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.67f)
            )
            Column(
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                SkeletonBox(
                    brush = shimmer,
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .height(11.dp)
                )
                SkeletonBox(
                    brush = shimmer,
                    modifier = Modifier
                        .fillMaxWidth(0.55f)
                        .height(9.dp)
                )
            }
        }
    }
}
