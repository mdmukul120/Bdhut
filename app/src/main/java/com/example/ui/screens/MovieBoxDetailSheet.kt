package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.MovieDetail
import com.example.data.model.MovieItem
import com.example.data.model.MovieStream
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
import com.example.ui.theme.WarmGold

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MovieDetailDialog(
    state: UiState<MovieDetail>,
    onDismiss: () -> Unit,
    onPlayStream: (MovieDetail, MovieStream) -> Unit,
    onOpenRelatedMovie: (MovieItem) -> Unit = {}
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBlack),
            contentAlignment = Alignment.TopCenter
        ) {
            Surface(
                color = ObsidianBlack,
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize()
            ) {
                when (state) {
                    is UiState.Loading -> MovieBoxDetailSkeleton(onDismiss = onDismiss)
                    is UiState.Error -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                color = DeepPitchSurface,
                                shape = RoundedCornerShape(22.dp),
                                border = BorderStroke(1.dp, OutlinePitch)
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = state.message,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = TextPrimary,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Button(
                                        onClick = onDismiss,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = FreshLime,
                                            contentColor = OnLimeDark
                                        )
                                    ) {
                                        Text("Close", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                    is UiState.Success -> {
                        val movie = state.data
                        val heroArt = movie.backdropUrl
                            ?: movie.screenshots.firstOrNull()
                            ?: movie.posterUrl
                        var showExtraDetails by remember(movie.id) { mutableStateOf(false) }

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .navigationBarsPadding()
                        ) {
                            // Full-bleed MovieBox Hero Backdrop
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(250.dp)
                                    .background(DeepPitchSurface)
                            ) {
                                CricPlayAsyncImage(
                                    imageUrl = heroArt,
                                    fallbackUrl = movie.posterUrl,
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
                                                    ObsidianBlack.copy(alpha = 0.55f),
                                                    ObsidianBlack.copy(alpha = 0.25f),
                                                    ObsidianBlack.copy(alpha = 0.88f),
                                                    ObsidianBlack
                                                )
                                            )
                                        )
                                )

                                // Floating Top Navigation Controls
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .statusBarsPadding()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        color = ObsidianBlack.copy(alpha = 0.68f),
                                        shape = CircleShape,
                                        border = BorderStroke(1.dp, OutlinePitch)
                                    ) {
                                        IconButton(
                                            onClick = onDismiss,
                                            modifier = Modifier.testTag("movie_detail_back")
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                                contentDescription = "Back",
                                                tint = TextPrimary
                                            )
                                        }
                                    }
                                    if (!movie.quality.isNullOrBlank()) {
                                        Surface(
                                            color = LimeContainer,
                                            shape = RoundedCornerShape(50),
                                            border = BorderStroke(1.dp, FreshLime.copy(alpha = 0.65f)),
                                            modifier = Modifier.widthIn(max = 160.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.HighQuality,
                                                    contentDescription = null,
                                                    tint = FreshLime,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = movie.quality,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = FreshLime,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Poster + Metadata Row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.5.dp, OutlinePitch),
                                    shadowElevation = 8.dp,
                                    color = DeepPitchSurface,
                                    modifier = Modifier
                                        .width(114.dp)
                                        .aspectRatio(0.67f)
                                ) {
                                    CricPlayAsyncImage(
                                        imageUrl = movie.posterUrl,
                                        contentDescription = movie.title,
                                        contentScale = ContentScale.Crop,
                                        fallbackLogoPadding = 16.dp,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = movie.title,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = TextPrimary,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )

                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (movie.rating > 0.0) {
                                            Surface(
                                                color = LimeContainer,
                                                shape = RoundedCornerShape(8.dp),
                                                border = BorderStroke(1.dp, FreshLime.copy(alpha = 0.5f))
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
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = String.format(java.util.Locale.US, "%.1f", movie.rating),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = FreshLime
                                                    )
                                                }
                                            }
                                        }
                                        if (movie.year.isNotBlank()) {
                                            DetailBadgePill(text = movie.year, highlight = false)
                                        }
                                        if (!movie.quality.isNullOrBlank()) {
                                            DetailBadgePill(text = movie.quality, highlight = true)
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            // Primary MovieBox Play CTA
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val primaryStream = movie.streams.firstOrNull()
                                if (primaryStream != null) {
                                    Button(
                                        onClick = {
                                            onDismiss()
                                            onPlayStream(movie, primaryStream)
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = FreshLime,
                                            contentColor = OnLimeDark
                                        ),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(50.dp)
                                            .testTag("movie_detail_watch_primary")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.PlayArrow,
                                            contentDescription = null,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = if (movie.episodes.isNotEmpty()) {
                                                "Watch ${movie.episodes.first().title}"
                                            } else {
                                                "Watch Now • ${primaryStream.label}"
                                            },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    val extraStreams = movie.streams.drop(1)
                                    if (extraStreams.isNotEmpty()) {
                                        Text(
                                            text = "Available Servers",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = TextSecondary,
                                            modifier = Modifier.padding(top = 4.dp)
                                        )
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            items(extraStreams, key = { it.url }) { stream ->
                                                OutlinedButton(
                                                    onClick = {
                                                        onDismiss()
                                                        onPlayStream(movie, stream)
                                                    },
                                                    shape = RoundedCornerShape(12.dp),
                                                    border = BorderStroke(1.dp, OutlinePitch),
                                                    colors = ButtonDefaults.outlinedButtonColors(
                                                        containerColor = DeepPitchSurface,
                                                        contentColor = TextPrimary
                                                    )
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.PlayArrow,
                                                        contentDescription = null,
                                                        tint = FreshLime,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(5.dp))
                                                    Text(
                                                        text = stream.label,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    Surface(
                                        color = DeepPitchSurface,
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, OutlinePitch),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "No direct video stream attached to this catalog entry yet.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TextSecondary,
                                            modifier = Modifier.padding(14.dp)
                                        )
                                    }
                                }
                            }

                            // Episodes Shelf for Web Series / Anime
                            if (movie.episodes.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(18.dp))
                                DetailSectionHeader(
                                    title = "Episodes (${movie.episodes.size})",
                                    subtitle = "Tap any episode to stream instantly"
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    items(movie.episodes, key = { "${it.season ?: 1}_${it.number}" }) { ep ->
                                        val epStream = ep.streams.firstOrNull()
                                        Surface(
                                            color = DeepPitchSurface,
                                            shape = RoundedCornerShape(14.dp),
                                            border = BorderStroke(1.dp, OutlinePitch),
                                                modifier = Modifier
                                                    .widthIn(min = 136.dp, max = 188.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .clickable(enabled = epStream != null) {
                                                        if (epStream != null) {
                                                            onDismiss()
                                                            onPlayStream(
                                                                movie.copy(
                                                                    title = "${movie.title} • ${ep.title}",
                                                                    streams = ep.streams
                                                                ),
                                                                epStream
                                                            )
                                                        }
                                                    }
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                            ) {
                                                Surface(
                                                    color = LimeContainer,
                                                    shape = CircleShape,
                                                    modifier = Modifier.size(30.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.PlayArrow,
                                                        contentDescription = ep.title,
                                                        tint = FreshLime,
                                                        modifier = Modifier.padding(6.dp)
                                                    )
                                                }
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Column {
                                                    Text(
                                                        text = ep.title,
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = FontWeight.Bold,
                                                        color = TextPrimary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = if (ep.season != null) "Season ${ep.season}" else "Watch HD",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = FreshLime,
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Collapsible Extra Details Button & Hidden Section
                            val hasExtraInfo = movie.overview.isNotBlank() ||
                                movie.runtime.isNotBlank() ||
                                !movie.languages.isNullOrBlank() ||
                                movie.genres.isNotEmpty() ||
                                movie.screenshots.isNotEmpty() ||
                                movie.cast.isNotEmpty()

                            if (hasExtraInfo) {
                                Spacer(modifier = Modifier.height(16.dp))
                                Surface(
                                    color = DeepPitchSurface,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (showExtraDetails) FreshLime.copy(alpha = 0.6f) else OutlinePitch
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { showExtraDetails = !showExtraDetails }
                                        .testTag("movie_detail_collapse_toggle")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Info,
                                                contentDescription = null,
                                                tint = FreshLime,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column {
                                                Text(
                                                    text = if (showExtraDetails) "Hide Details" else "More Details",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = TextPrimary
                                                )
                                                if (!showExtraDetails) {
                                                    Text(
                                                        text = "Storyline • Language • Cast • Scenes",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = TextSecondary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                        Icon(
                                            imageVector = if (showExtraDetails) {
                                                Icons.Filled.ExpandLess
                                            } else {
                                                Icons.Filled.ExpandMore
                                            },
                                            contentDescription = if (showExtraDetails) "Collapse details" else "Expand details",
                                            tint = FreshLime
                                        )
                                    }
                                }

                                AnimatedVisibility(
                                    visible = showExtraDetails,
                                    enter = expandVertically() + fadeIn(),
                                    exit = shrinkVertically() + fadeOut()
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        if (movie.runtime.isNotBlank() || !movie.languages.isNullOrBlank() || movie.genres.isNotEmpty()) {
                                            Spacer(modifier = Modifier.height(14.dp))
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                FlowRow(
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    if (movie.runtime.isNotBlank()) {
                                                        DetailBadgePill(text = movie.runtime, highlight = false)
                                                    }
                                                    movie.genres.forEach { genre ->
                                                        DetailBadgePill(text = genre, highlight = false)
                                                    }
                                                }
                                                if (!movie.languages.isNullOrBlank()) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Icon(
                                                            imageVector = Icons.Filled.Language,
                                                            contentDescription = null,
                                                            tint = FreshLime,
                                                            modifier = Modifier.size(15.dp)
                                                        )
                                                        Spacer(modifier = Modifier.width(6.dp))
                                                        Text(
                                                            text = "Audio: ${movie.languages}",
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = FreshLime
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        // Storyline
                                        if (movie.overview.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(16.dp))
                                            DetailSectionHeader(title = "Storyline")
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = movie.overview,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = TextSecondary,
                                                lineHeight = 21.sp,
                                                modifier = Modifier.padding(horizontal = 16.dp)
                                            )
                                        }

                                        // Screenshots Gallery
                                        if (movie.screenshots.isNotEmpty()) {
                                            Spacer(modifier = Modifier.height(18.dp))
                                            DetailSectionHeader(title = "Scenes & Previews")
                                            Spacer(modifier = Modifier.height(8.dp))
                                            LazyRow(
                                                contentPadding = PaddingValues(horizontal = 16.dp),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                items(movie.screenshots, key = { it }) { shot ->
                                                    Surface(
                                                        shape = RoundedCornerShape(14.dp),
                                                        border = BorderStroke(1.dp, OutlinePitch),
                                                        color = DeepPitchSurface,
                                                        modifier = Modifier
                                                            .width(210.dp)
                                                            .aspectRatio(16f / 9f)
                                                    ) {
                                                        CricPlayAsyncImage(
                                                            imageUrl = shot,
                                                            contentDescription = "${movie.title} preview",
                                                            contentScale = ContentScale.Crop,
                                                            modifier = Modifier.fillMaxSize()
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        // Cast Strip
                                        if (movie.cast.isNotEmpty()) {
                                            Spacer(modifier = Modifier.height(18.dp))
                                            DetailSectionHeader(title = "Top Cast")
                                            Spacer(modifier = Modifier.height(8.dp))
                                            LazyRow(
                                                contentPadding = PaddingValues(horizontal = 16.dp),
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                items(movie.cast.take(15), key = { "${it.name}_${it.character}" }) { member ->
                                                    val initials = member.name.split(" ")
                                                        .filter { it.isNotBlank() }
                                                        .take(2)
                                                        .mapNotNull { it.firstOrNull()?.uppercaseChar() }
                                                        .joinToString("")
                                                        .ifBlank { "AC" }
                                                    Column(
                                                        horizontalAlignment = Alignment.CenterHorizontally,
                                                        modifier = Modifier.width(74.dp)
                                                    ) {
                                                        Surface(
                                                            color = DeepPitchSurface,
                                                            shape = CircleShape,
                                                            border = BorderStroke(1.dp, OutlinePitch),
                                                            modifier = Modifier.size(62.dp)
                                                        ) {
                                                            CricPlayAsyncImage(
                                                                imageUrl = member.photoUrl,
                                                                contentDescription = member.name,
                                                                contentScale = ContentScale.Crop,
                                                                fallbackInitials = initials,
                                                                fallbackContainerColor = ElevatedPitchSurface,
                                                                modifier = Modifier
                                                                    .fillMaxSize()
                                                                    .clip(CircleShape)
                                                            )
                                                        }
                                                        Spacer(modifier = Modifier.height(6.dp))
                                                        Text(
                                                            text = member.name,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = TextPrimary,
                                                            textAlign = TextAlign.Center,
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        if (!member.character.isNullOrBlank()) {
                                                            Text(
                                                                text = member.character,
                                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                                color = TextSecondary,
                                                                textAlign = TextAlign.Center,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Related Titles Shelf ("More Like This")
                            if (movie.related.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(20.dp))
                                DetailSectionHeader(
                                    title = "More Like This",
                                    subtitle = "Recommended for you"
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    items(movie.related, key = { it.id }) { rel ->
                                        MovieShelfCard(
                                            movie = rel,
                                            isFavorite = false,
                                            showFavoriteButton = false,
                                            onClick = { onOpenRelatedMovie(rel) }
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(26.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailSectionHeader(
    title: String,
    subtitle: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(16.dp)
                .clip(RoundedCornerShape(50))
                .background(FreshLime)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }
    }
}

@Composable
private fun DetailBadgePill(
    text: String,
    highlight: Boolean
) {
    Surface(
        color = if (highlight) LimeContainer else ElevatedPitchSurface,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, if (highlight) FreshLime.copy(alpha = 0.5f) else OutlinePitch),
        modifier = Modifier.widthIn(max = 170.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (highlight) FreshLime else TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun MovieBoxDetailSkeleton(onDismiss: () -> Unit) {
    val shimmer = rememberCricPlayShimmerBrush()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(230.dp)
        ) {
            SkeletonBox(
                brush = shimmer,
                shape = RoundedCornerShape(0.dp),
                modifier = Modifier.fillMaxSize()
            )
            Surface(
                color = ObsidianBlack.copy(alpha = 0.65f),
                shape = CircleShape,
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(10.dp)
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Close",
                        tint = TextPrimary
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SkeletonBox(
                brush = shimmer,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .width(114.dp)
                    .aspectRatio(0.67f)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SkeletonBox(
                    brush = shimmer,
                    modifier = Modifier
                        .fillMaxWidth(0.85f)
                        .height(22.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SkeletonBox(
                        brush = shimmer,
                        modifier = Modifier.size(width = 56.dp, height = 24.dp)
                    )
                    SkeletonBox(
                        brush = shimmer,
                        modifier = Modifier.size(width = 64.dp, height = 24.dp)
                    )
                }
                SkeletonBox(
                    brush = shimmer,
                    modifier = Modifier
                        .fillMaxWidth(0.75f)
                        .height(14.dp)
                )
            }
        }
        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SkeletonBox(
                brush = shimmer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            )
            repeat(3) { idx ->
                SkeletonBox(
                    brush = shimmer,
                    modifier = Modifier
                        .fillMaxWidth(if (idx == 2) 0.62f else 0.96f)
                        .height(12.dp)
                )
            }
        }
    }
}
