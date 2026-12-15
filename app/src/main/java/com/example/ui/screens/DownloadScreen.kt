package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.example.data.download.OfflineDownloadManager
import com.example.data.model.DownloadMediaType
import com.example.data.model.DownloadStatus
import com.example.data.model.OfflineDownloadItem
import com.example.ui.theme.DeepPitchSurface
import com.example.ui.theme.ElevatedPitchSurface
import com.example.ui.theme.FreshLime
import com.example.ui.theme.HighPitchSurface
import com.example.ui.theme.LimeContainer
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.MintContainer
import com.example.ui.theme.MintGlow
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OnLimeDark
import com.example.ui.theme.OutlinePitch
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarmGold
import java.util.Locale

private enum class DownloadFilterTab {
    ALL,
    VIDEO,
    MUSIC
}

@Composable
fun DownloadScreen(
    downloads: List<OfflineDownloadItem>,
    hasMiniPlayer: Boolean = false,
    onOpenDrawer: () -> Unit,
    onOpenBrowser: () -> Unit,
    onBrowseMusic: () -> Unit,
    onBrowseYouTube: () -> Unit = {},
    onPauseDownload: (String) -> Unit,
    onResumeDownload: (String) -> Unit,
    onDeleteDownload: (String) -> Unit,
    onPlayOffline: (OfflineDownloadItem) -> Unit
) {
    var selectedTab by rememberSaveable { mutableStateOf(DownloadFilterTab.ALL) }

    val videoDownloads = remember(downloads) {
        downloads
            .filter { OfflineDownloadManager.isPlayableVideoFile(it) }
            .sortedWith(
                compareBy<OfflineDownloadItem>(
                    { it.status == DownloadStatus.COMPLETED },
                    { -(it.completedAtMillis ?: it.createdAtMillis) }
                )
            )
    }
    val musicDownloads = remember(downloads) {
        downloads
            .filter { OfflineDownloadManager.isPlayableAudioFile(it) }
            .sortedWith(
                compareBy<OfflineDownloadItem>(
                    { it.status == DownloadStatus.COMPLETED },
                    { -(it.completedAtMillis ?: it.createdAtMillis) }
                )
            )
    }
    val allPlayableDownloads = remember(videoDownloads, musicDownloads) {
        videoDownloads + musicDownloads
    }
    val activeDownloads = remember(allPlayableDownloads) {
        allPlayableDownloads.filter { it.status != DownloadStatus.COMPLETED }
    }
    val completedDownloads = remember(allPlayableDownloads) {
        allPlayableDownloads.filter { it.status == DownloadStatus.COMPLETED }
    }
    val primaryDownloading = remember(activeDownloads) {
        activeDownloads.firstOrNull { it.status == DownloadStatus.DOWNLOADING }
            ?: activeDownloads.firstOrNull { it.status == DownloadStatus.QUEUED }
    }
    val totalSavedBytes = remember(completedDownloads) {
        completedDownloads.sumOf { it.downloadedBytes.coerceAtLeast(0L) }
    }
    val hasRunning = remember(activeDownloads) {
        activeDownloads.any { it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack),
        horizontalAlignment = Alignment.CenterHorizontally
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
                    color = LimeContainer,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, FreshLime.copy(alpha = 0.6f))
                ) {
                    Text(
                        text = "Downloads",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = FreshLime,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onBrowseYouTube,
                    modifier = Modifier.testTag("download_browse_youtube_icon")
                ) {
                    Icon(
                        imageVector = Icons.Filled.SmartDisplay,
                        contentDescription = "Browse YouTube to Download",
                        tint = FreshLime
                    )
                }
                IconButton(
                    onClick = onBrowseMusic,
                    modifier = Modifier.testTag("download_browse_music_icon")
                ) {
                    Icon(
                        imageVector = Icons.Filled.MusicNote,
                        contentDescription = "Browse Music to Download",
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

        // Underline Filter Tabs (All / Video / Music) matching YouTube screen
        CricPlayUnderlineTabRow(
            items = DownloadFilterTab.entries,
            selectedItem = selectedTab,
            labelOf = { tab ->
                when (tab) {
                    DownloadFilterTab.ALL -> "All (${allPlayableDownloads.size})"
                    DownloadFilterTab.VIDEO -> "Videos (${videoDownloads.size})"
                    DownloadFilterTab.MUSIC -> "Music (${musicDownloads.size})"
                }
            },
            testTagOf = { "download_tab_${it.name.lowercase(Locale.US)}" },
            onSelect = { selectedTab = it },
            scrollable = false
        )

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            val isWideScreen = maxWidth >= 720.dp

            Column(
                modifier = Modifier
                    .widthIn(max = 1120.dp)
                    .fillMaxSize()
            ) {
                AnimatedVisibility(visible = primaryDownloading != null) {
                    primaryDownloading?.let { running ->
                        StickyLiveDownloadBanner(
                            item = running,
                            onPause = { onPauseDownload(running.id) }
                        )
                    }
                }

                val isCurrentTabEmpty = when (selectedTab) {
                    DownloadFilterTab.ALL -> videoDownloads.isEmpty() && musicDownloads.isEmpty()
                    DownloadFilterTab.VIDEO -> videoDownloads.isEmpty()
                    DownloadFilterTab.MUSIC -> musicDownloads.isEmpty()
                }

                if (isCurrentTabEmpty) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            when (selectedTab) {
                                DownloadFilterTab.VIDEO -> {
                                    EmptyStateView(
                                        icon = Icons.Filled.SmartDisplay,
                                        title = "No Downloaded Videos Yet",
                                        subtitle = "Tap the download icon on any YouTube video to save and play offline."
                                    )
                                    Button(
                                        onClick = onBrowseYouTube,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = FreshLime,
                                            contentColor = OnLimeDark
                                        ),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("download_empty_browse_youtube_btn")
                                    ) {
                                        Icon(Icons.Filled.SmartDisplay, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Browse YouTube", fontWeight = FontWeight.ExtraBold)
                                    }
                                }
                                DownloadFilterTab.MUSIC -> {
                                    EmptyStateView(
                                        icon = Icons.Filled.MusicNote,
                                        title = "No Downloaded Music Yet",
                                        subtitle = "Download songs from Music or MP3 audio from YouTube to listen offline."
                                    )
                                    Button(
                                        onClick = onBrowseMusic,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = FreshLime,
                                            contentColor = OnLimeDark
                                        ),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("download_empty_browse_music_btn")
                                    ) {
                                        Icon(Icons.Filled.MusicNote, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Browse Music", fontWeight = FontWeight.ExtraBold)
                                    }
                                }
                                DownloadFilterTab.ALL -> {
                                    EmptyStateView(
                                        icon = Icons.Filled.CloudOff,
                                        title = "No Downloads Yet",
                                        subtitle = "Downloaded videos and music appear here in separate sections for offline playback."
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Button(
                                            onClick = onBrowseYouTube,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = FreshLime,
                                                contentColor = OnLimeDark
                                            ),
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("download_empty_browse_youtube_btn")
                                        ) {
                                            Icon(Icons.Filled.SmartDisplay, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("YouTube", fontWeight = FontWeight.ExtraBold)
                                        }
                                        OutlinedButton(
                                            onClick = onBrowseMusic,
                                            border = BorderStroke(1.dp, FreshLime.copy(alpha = 0.7f)),
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("download_empty_browse_music_btn")
                                        ) {
                                            Icon(Icons.Filled.MusicNote, contentDescription = null, tint = FreshLime, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Music", color = FreshLime, fontWeight = FontWeight.ExtraBold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(if (isWideScreen) 2 else 1),
                        contentPadding = PaddingValues(
                            start = 12.dp,
                            end = 12.dp,
                            top = 10.dp,
                            bottom = if (hasMiniPlayer) 96.dp else 20.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("downloads_grid")
                    ) {
                        // Compact Storage & Queue Summary Bar
                        item(
                            span = { GridItemSpan(maxLineSpan) },
                            key = "offline_storage_summary"
                        ) {
                            Surface(
                                color = DeepPitchSurface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, OutlinePitch)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Storage,
                                            contentDescription = null,
                                            tint = FreshLime,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "${videoDownloads.size} Videos • ${musicDownloads.size} Music • ${OfflineDownloadManager.formatBytes(totalSavedBytes)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    if (hasRunning) {
                                        OutlinedButton(
                                            onClick = {
                                                activeDownloads
                                                    .filter { it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED }
                                                    .forEach { onPauseDownload(it.id) }
                                            },
                                            shape = RoundedCornerShape(50),
                                            border = BorderStroke(1.dp, WarmGold.copy(alpha = 0.65f)),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Text("Pause All", color = WarmGold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }

                        // Separate VIDEOS Section
                        if (selectedTab == DownloadFilterTab.ALL || selectedTab == DownloadFilterTab.VIDEO) {
                            item(
                                span = { GridItemSpan(maxLineSpan) },
                                key = "videos_section_header"
                            ) {
                                DownloadSectionHeader(
                                    title = "Videos",
                                    count = videoDownloads.size,
                                    icon = Icons.Filled.SmartDisplay,
                                    accentColor = FreshLime,
                                    modifier = Modifier.testTag("download_section_videos")
                                )
                            }
                            if (videoDownloads.isEmpty()) {
                                item(
                                    span = { GridItemSpan(maxLineSpan) },
                                    key = "videos_section_empty_hint"
                                ) {
                                    SectionEmptyHintCard(
                                        message = "No downloaded videos yet",
                                        actionLabel = "YouTube",
                                        onClick = onBrowseYouTube
                                    )
                                }
                            } else {
                                items(
                                    items = videoDownloads,
                                    key = { "vid_${it.id}" },
                                    contentType = { "dl_video_row" }
                                ) { item ->
                                    DownloadMediaRow(
                                        item = item,
                                        onPlayOffline = { onPlayOffline(item) },
                                        onPause = { onPauseDownload(item.id) },
                                        onResume = { onResumeDownload(item.id) },
                                        onDelete = { onDeleteDownload(item.id) }
                                    )
                                }
                            }
                        }

                        // Divider between sections in All view
                        if (selectedTab == DownloadFilterTab.ALL) {
                            item(
                                span = { GridItemSpan(maxLineSpan) },
                                key = "videos_music_divider"
                            ) {
                                HorizontalDivider(
                                    color = OutlinePitch.copy(alpha = 0.55f),
                                    modifier = Modifier.padding(vertical = 4.dp)
                                )
                            }
                        }

                        // Separate MUSIC Section
                        if (selectedTab == DownloadFilterTab.ALL || selectedTab == DownloadFilterTab.MUSIC) {
                            item(
                                span = { GridItemSpan(maxLineSpan) },
                                key = "music_section_header"
                            ) {
                                DownloadSectionHeader(
                                    title = "Music",
                                    count = musicDownloads.size,
                                    icon = Icons.Filled.MusicNote,
                                    accentColor = MintGlow,
                                    modifier = Modifier.testTag("download_section_music")
                                )
                            }
                            if (musicDownloads.isEmpty()) {
                                item(
                                    span = { GridItemSpan(maxLineSpan) },
                                    key = "music_section_empty_hint"
                                ) {
                                    SectionEmptyHintCard(
                                        message = "No downloaded music yet",
                                        actionLabel = "Music",
                                        onClick = onBrowseMusic
                                    )
                                }
                            } else {
                                items(
                                    items = musicDownloads,
                                    key = { "mus_${it.id}" },
                                    contentType = { "dl_music_row" }
                                ) { item ->
                                    DownloadMediaRow(
                                        item = item,
                                        onPlayOffline = { onPlayOffline(item) },
                                        onPause = { onPauseDownload(item.id) },
                                        onResume = { onResumeDownload(item.id) },
                                        onDelete = { onDeleteDownload(item.id) }
                                    )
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
private fun DownloadSectionHeader(
    title: String,
    count: Int,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(20.dp)
                    .clip(RoundedCornerShape(50))
                    .background(accentColor)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = TextPrimary,
                maxLines = 1
            )
        }
        Surface(
            color = ElevatedPitchSurface,
            shape = RoundedCornerShape(50),
            border = BorderStroke(1.dp, OutlinePitch)
        ) {
            Text(
                text = "$count",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = accentColor,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun SectionEmptyHintCard(
    message: String,
    actionLabel: String,
    onClick: () -> Unit
) {
    Surface(
        color = DeepPitchSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, OutlinePitch.copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            OutlinedButton(
                onClick = onClick,
                border = BorderStroke(1.dp, FreshLime.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(actionLabel, color = FreshLime, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun DownloadMediaRow(
    item: OfflineDownloadItem,
    onPlayOffline: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onDelete: () -> Unit
) {
    val isVideo = item.mediaType == DownloadMediaType.VIDEO
    val isCompleted = item.status == DownloadStatus.COMPLETED

    val subtitleLine = remember(item.subtitle, item.quality) {
        listOfNotNull(
            item.subtitle.substringBefore(" • ").takeIf { it.isNotBlank() },
            item.quality.takeIf { it.isNotBlank() }
        ).joinToString(" · ").ifBlank { if (isVideo) "Video" else "Music" }
    }

    val completedMetaLine = remember(item.downloadedBytes, item.quality, item.mimeExt) {
        listOfNotNull(
            OfflineDownloadManager.formatBytes(item.downloadedBytes).takeIf { item.downloadedBytes > 0L },
            item.quality.takeIf { it.isNotBlank() },
            item.mimeExt.uppercase(Locale.US).takeIf { it.isNotBlank() }
        ).joinToString(" · ")
    }

    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = isCompleted, onClick = onPlayOffline)
            .padding(vertical = 4.dp, horizontal = 2.dp)
            .testTag(
                if (isCompleted) "completed_offline_card_${item.id}"
                else "active_download_card_${item.id}"
            )
    ) {
        // Left Thumbnail: 16:9 for Video (matching YouTube row), 1:1 76dp for Music
        Box(
            modifier = Modifier
                .then(
                    if (isVideo) {
                        Modifier
                            .width(136.dp)
                            .aspectRatio(16f / 9f)
                    } else {
                        Modifier.size(76.dp)
                    }
                )
                .clip(RoundedCornerShape(8.dp))
                .background(ElevatedPitchSurface)
        ) {
            CricPlayAsyncImage(
                imageUrl = item.posterUrl,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                fallbackLogoPadding = 14.dp,
                modifier = Modifier.fillMaxSize()
            )
            if (!isCompleted) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.35f))
                )
                Surface(
                    color = Color.Black.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(4.dp)
                ) {
                    Text(
                        text = when (item.status) {
                            DownloadStatus.FAILED -> "FAILED"
                            DownloadStatus.PAUSED -> "PAUSED"
                            else -> "${item.progressPercent}%"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        fontWeight = FontWeight.ExtraBold,
                        color = when (item.status) {
                            DownloadStatus.FAILED -> LiveCrimson
                            DownloadStatus.PAUSED -> WarmGold
                            else -> FreshLime
                        },
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        // Right Column: Title (2 lines) + Subtitle + Bottom Meta/Progress + Play/Controls
        Column(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 76.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = item.title,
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
                    text = subtitleLine,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 12.sp,
                        lineHeight = 15.sp
                    ),
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isCompleted) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = completedMetaLine,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.5.sp,
                            lineHeight = 14.sp
                        ),
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onDelete)
                                .testTag("delete_offline_button_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "Delete ${item.title}",
                                tint = TextSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        // Play button in place of Download icon at bottom-right
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onPlayOffline)
                                .testTag("play_offline_button_${item.id}")
                        ) {
                            Surface(
                                color = LimeContainer,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, FreshLime.copy(alpha = 0.65f)),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.PlayArrow,
                                        contentDescription = "Play ${item.title}",
                                        tint = FreshLime,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // Active / Paused / Failed progress row
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val statusText = when (item.status) {
                            DownloadStatus.QUEUED -> item.statusNote ?: "Connecting…"
                            DownloadStatus.DOWNLOADING -> {
                                val note = item.statusNote
                                if (!note.isNullOrBlank() && item.downloadedBytes <= 0L) {
                                    note
                                } else {
                                    val sp = OfflineDownloadManager.formatSpeed(item.speedBytesPerSec)
                                    val eta = OfflineDownloadManager.formatEta(
                                        item.totalBytes,
                                        item.downloadedBytes,
                                        item.speedBytesPerSec
                                    )
                                    val sizePart = if (item.totalBytes > 0L) {
                                        "${item.progressPercent}% · ${OfflineDownloadManager.formatBytes(item.downloadedBytes)}/${OfflineDownloadManager.formatBytes(item.totalBytes)}"
                                    } else {
                                        OfflineDownloadManager.formatBytes(item.downloadedBytes)
                                    }
                                    listOfNotNull(sizePart, sp.takeIf { item.speedBytesPerSec > 0L }, eta.takeIf { it.isNotBlank() })
                                        .joinToString(" · ")
                                }
                            }
                            DownloadStatus.PAUSED -> "Paused · ${item.progressPercent}%"
                            DownloadStatus.FAILED -> item.errorMessage ?: "Download failed"
                            DownloadStatus.COMPLETED -> ""
                        }
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            color = when (item.status) {
                                DownloadStatus.FAILED -> LiveCrimson
                                DownloadStatus.PAUSED -> WarmGold
                                else -> FreshLime
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable(onClick = onDelete)
                                    .testTag("delete_offline_button_${item.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = "Delete Download",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            if (item.status == DownloadStatus.DOWNLOADING || item.status == DownloadStatus.QUEUED) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable(onClick = onPause)
                                        .testTag("pause_download_button_${item.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Pause,
                                        contentDescription = "Pause Download",
                                        tint = WarmGold,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            } else {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable(onClick = onResume)
                                        .testTag("resume_download_button_${item.id}")
                                ) {
                                    Icon(
                                        imageVector = if (item.status == DownloadStatus.FAILED) Icons.Filled.Refresh else Icons.Filled.PlayArrow,
                                        contentDescription = if (item.status == DownloadStatus.FAILED) "Retry Download" else "Resume Download",
                                        tint = FreshLime,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (item.totalBytes > 0L) {
                        LinearProgressIndicator(
                            progress = { item.progressFraction },
                            color = when (item.status) {
                                DownloadStatus.FAILED -> LiveCrimson
                                DownloadStatus.PAUSED -> WarmGold
                                else -> FreshLime
                            },
                            trackColor = HighPitchSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(50))
                        )
                    } else if (item.status == DownloadStatus.DOWNLOADING || item.status == DownloadStatus.QUEUED) {
                        LinearProgressIndicator(
                            color = FreshLime,
                            trackColor = HighPitchSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(50))
                        )
                    } else {
                        LinearProgressIndicator(
                            progress = { item.progressFraction },
                            color = if (item.status == DownloadStatus.FAILED) LiveCrimson else WarmGold,
                            trackColor = HighPitchSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(50))
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StickyLiveDownloadBanner(
    item: OfflineDownloadItem,
    onPause: () -> Unit
) {
    Surface(
        color = DeepPitchSurface,
        border = BorderStroke(1.dp, FreshLime.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("sticky_download_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Download,
                contentDescription = null,
                tint = FreshLime,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val note = item.statusNote
                val progressText = if (!note.isNullOrBlank() && item.downloadedBytes <= 0L) {
                    note
                } else {
                    val speed = OfflineDownloadManager.formatSpeed(item.speedBytesPerSec)
                    val eta = OfflineDownloadManager.formatEta(
                        totalBytes = item.totalBytes,
                        downloadedBytes = item.downloadedBytes,
                        speedBytesPerSec = item.speedBytesPerSec
                    )
                    if (item.totalBytes > 0L) {
                        "${item.progressPercent}% • $speed${if (eta.isNotBlank()) " • $eta" else ""}"
                    } else {
                        "${OfflineDownloadManager.formatBytes(item.downloadedBytes)} • $speed"
                    }
                }
                Text(
                    text = progressText,
                    style = MaterialTheme.typography.labelSmall,
                    color = FreshLime,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                if (item.totalBytes > 0L) {
                    LinearProgressIndicator(
                        progress = { item.progressFraction },
                        color = FreshLime,
                        trackColor = HighPitchSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(50))
                    )
                } else {
                    LinearProgressIndicator(
                        color = FreshLime,
                        trackColor = HighPitchSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(50))
                    )
                }
            }
            IconButton(
                onClick = onPause,
                modifier = Modifier.testTag("sticky_banner_pause")
            ) {
                Icon(
                    imageVector = Icons.Filled.Pause,
                    contentDescription = "Pause Download",
                    tint = WarmGold
                )
            }
        }
    }
}
