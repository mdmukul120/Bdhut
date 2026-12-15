package com.example.ui.screens

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.webkit.WebView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.download.OfflineDownloadManager
import com.example.data.model.DownloadStatus
import com.example.data.model.OfflineDownloadItem
import com.example.data.youtube.SsFormatOption
import com.example.data.youtube.SsYouTubeDownloadRepository
import com.example.data.youtube.SsYouTubeFetchResult
import com.example.data.youtube.YouTubeRepository
import com.example.data.youtube.YtVideoItem
import com.example.ui.player.PlaybackEnvironment
import com.example.ui.theme.DeepPitchSurface
import com.example.ui.theme.ElevatedPitchSurface
import com.example.ui.theme.FreshLime
import com.example.ui.theme.HighPitchSurface
import com.example.ui.theme.LimeContainer
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.MintGlow
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OnLimeDark
import com.example.ui.theme.OutlinePitch
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarmGold
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YouTubeDownloadSheet(
    video: YtVideoItem,
    onDismiss: () -> Unit,
    onStatusMessage: (String) -> Unit = {},
    onOpenDownloads: () -> Unit = {},
    onPlayOfflineItem: ((OfflineDownloadItem) -> Unit)? = null
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val offlineManager = remember(appContext) { OfflineDownloadManager.getInstance(appContext) }
    val allDownloads by offlineManager.downloads.collectAsStateWithLifecycle()

    var fetchNonce by remember(video.id) { mutableIntStateOf(0) }
    var isFetching by remember(video.id) { mutableStateOf(true) }
    var fetchResult by remember(video.id) { mutableStateOf<SsYouTubeFetchResult?>(null) }

    var captchaInput by remember(video.id) { mutableStateOf("") }
    var captchaBusy by remember(video.id) { mutableStateOf(false) }
    var captchaError by remember(video.id) { mutableStateOf<String?>(null) }

    var trackedDownloadId by remember(video.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(video.id, fetchNonce) {
        isFetching = true
        captchaError = null
        val res = SsYouTubeDownloadRepository.fetchFormats(
            context = appContext,
            videoId = video.id,
            fallbackTitle = video.title,
            fallbackThumb = video.thumb
        )
        fetchResult = res
        isFetching = false
    }

    val successState = fetchResult as? SsYouTubeFetchResult.Success
    val displayTitle = successState?.title ?: video.title
    val displayThumb = successState?.thumbUrl ?: video.thumb
    val displayDuration = successState?.durationText?.takeIf { it.isNotBlank() }
        ?: YouTubeRepository.formatDuration(video.durationSec)

    val trackedItem = remember(allDownloads, trackedDownloadId, displayTitle) {
        val byId = trackedDownloadId?.let { id -> allDownloads.firstOrNull { it.id == id } }
        byId ?: allDownloads.firstOrNull {
            it.providerId.startsWith("youtube", ignoreCase = true) &&
                it.title.equals(displayTitle.trim(), ignoreCase = true)
        }
    }

    fun startFormatDownload(option: SsFormatOption) {
        val enqueued = offlineManager.enqueueYouTubeDownload(
            video = video,
            resolvedTitle = displayTitle,
            thumbUrl = displayThumb,
            format = option
        )
        trackedDownloadId = enqueued.id
        onStatusMessage("Downloading ${option.label}: $displayTitle")
    }

    fun submitCaptcha(challenge: SsYouTubeFetchResult.CaptchaRequired) {
        val code = captchaInput.trim()
        if (code.isEmpty()) {
            captchaError = "Please enter the characters shown above."
            return
        }
        captchaBusy = true
        captchaError = null
        scope.launch {
            SsYouTubeDownloadRepository.verifyCaptcha(
                context = appContext,
                userInput = code,
                hash = challenge.hash
            ).onSuccess { ok ->
                captchaBusy = false
                if (ok) {
                    captchaInput = ""
                    fetchNonce++
                } else {
                    captchaError = "Incorrect captcha. Please try again."
                }
            }.onFailure { err ->
                captchaBusy = false
                captchaError = err.message ?: "Verification failed."
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = DeepPitchSurface,
        contentColor = TextPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp)
                .testTag("youtube_download_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Sheet Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = LimeContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Download,
                                contentDescription = null,
                                tint = FreshLime
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Download Video or Audio",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = TextPrimary
                        )
                        Text(
                            text = "Saves offline in Downloads & Downloads/CricPlay",
                            style = MaterialTheme.typography.labelSmall,
                            color = MintGlow
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("yt_download_sheet_close")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Close",
                        tint = TextSecondary
                    )
                }
            }

            // Video Preview Card
            Surface(
                color = ElevatedPitchSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, OutlinePitch)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(108.dp)
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(ObsidianBlack)
                    ) {
                        CricPlayAsyncImage(
                            imageUrl = displayThumb,
                            fallbackUrl = YouTubeRepository.fallbackThumbUrl(video.id),
                            contentDescription = displayTitle,
                            contentScale = ContentScale.Crop,
                            fallbackLogoPadding = 12.dp,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = displayTitle,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = listOfNotNull(
                                video.channel.takeIf { it.isNotBlank() },
                                displayDuration.takeIf { it.isNotBlank() }
                            ).joinToString(" • ").ifBlank { "YouTube" },
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Active / Tracked Download Progress Card
            trackedItem?.let { item ->
                ManagedDownloadStatusCard(
                    item = item,
                    onPause = { offlineManager.pauseDownload(item.id) },
                    onResume = { offlineManager.resumeDownload(item.id) },
                    onPlay = {
                        if (onPlayOfflineItem != null) {
                            onDismiss()
                            onPlayOfflineItem(item)
                        } else {
                            openFileExternally(appContext, item, onStatusMessage)
                        }
                    },
                    onOpenDownloads = {
                        onDismiss()
                        onOpenDownloads()
                    },
                    onShare = {
                        shareOfflineFile(appContext, item, onStatusMessage)
                    }
                )
            }

            // Body Content
            when {
                isFetching -> {
                    Surface(
                        color = ElevatedPitchSurface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, OutlinePitch),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 26.dp, horizontal = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                color = FreshLime,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = "Fetching download qualities…",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = TextPrimary
                            )
                            Text(
                                text = "Contacting ssyoutube converter",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }
                }

                fetchResult is SsYouTubeFetchResult.CaptchaRequired -> {
                    val challenge = fetchResult as SsYouTubeFetchResult.CaptchaRequired
                    CaptchaChallengeCard(
                        challenge = challenge,
                        input = captchaInput,
                        isBusy = captchaBusy,
                        errorText = captchaError,
                        onInputChange = {
                            captchaInput = it
                            captchaError = null
                        },
                        onRefresh = {
                            captchaBusy = true
                            captchaError = null
                            scope.launch {
                                val next = SsYouTubeDownloadRepository.refreshCaptcha()
                                captchaBusy = false
                                fetchResult = next
                                captchaInput = ""
                            }
                        },
                        onSubmit = { submitCaptcha(challenge) }
                    )
                }

                fetchResult is SsYouTubeFetchResult.Error -> {
                    val err = fetchResult as SsYouTubeFetchResult.Error
                    Surface(
                        color = ElevatedPitchSurface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, LiveCrimson.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ErrorOutline,
                                contentDescription = null,
                                tint = LiveCrimson,
                                modifier = Modifier.size(30.dp)
                            )
                            Text(
                                text = err.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary
                            )
                            Button(
                                onClick = { fetchNonce++ },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = FreshLime,
                                    contentColor = OnLimeDark
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("yt_download_retry_fetch")
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Try Again", fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                }

                successState != null -> {
                    Text(
                        text = "Select Video or Music Format",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = FreshLime
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .testTag("yt_download_formats_list"),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 6.dp)
                    ) {
                        items(successState.formats, key = { it.id }) { option ->
                            val matchingExisting = allDownloads.firstOrNull {
                                it.providerId.startsWith("youtube", ignoreCase = true) &&
                                    it.title.equals(displayTitle.trim(), ignoreCase = true) &&
                                    it.quality.equals(option.label, ignoreCase = true)
                            }
                            val isActive = matchingExisting?.status == DownloadStatus.DOWNLOADING ||
                                matchingExisting?.status == DownloadStatus.QUEUED
                            val isDone = matchingExisting?.status == DownloadStatus.COMPLETED &&
                                File(matchingExisting.localFilePath).exists()

                            FormatOptionRow(
                                option = option,
                                isActive = isActive,
                                isDone = isDone,
                                onClick = {
                                    if (isDone && matchingExisting != null) {
                                        if (onPlayOfflineItem != null) {
                                            onDismiss()
                                            onPlayOfflineItem(matchingExisting)
                                        } else {
                                            trackedDownloadId = matchingExisting.id
                                        }
                                    } else {
                                        startFormatDownload(option)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun buildOfflineContentUri(context: android.content.Context, item: OfflineDownloadItem): Uri {
    val file = File(item.localFilePath)
    return runCatching {
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }.getOrElse { Uri.fromFile(file) }
}

private fun mimeTypeForExt(ext: String, isVideo: Boolean): String {
    return when (ext.trim().lowercase()) {
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        "aac" -> "audio/aac"
        "ogg" -> "audio/ogg"
        "webm" -> "video/webm"
        "mkv" -> "video/x-matroska"
        else -> if (isVideo) "video/mp4" else "audio/mp4"
    }
}

private fun openFileExternally(
    context: android.content.Context,
    item: OfflineDownloadItem,
    onStatusMessage: (String) -> Unit
) {
    runCatching {
        val uri = buildOfflineContentUri(context, item)
        val isVideo = OfflineDownloadManager.isPlayableVideoFile(item)
        val mime = mimeTypeForExt(item.mimeExt, isVideo)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.onFailure {
        onStatusMessage("Saved in Downloads/CricPlay")
    }
}

private fun shareOfflineFile(
    context: android.content.Context,
    item: OfflineDownloadItem,
    onStatusMessage: (String) -> Unit
) {
    runCatching {
        val uri = buildOfflineContentUri(context, item)
        val isVideo = OfflineDownloadManager.isPlayableVideoFile(item)
        val mime = mimeTypeForExt(item.mimeExt, isVideo)
        val share = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(share, "Share Downloaded Media").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }.onFailure {
        onStatusMessage("Unable to share file")
    }
}

@Composable
private fun FormatOptionRow(
    option: SsFormatOption,
    isActive: Boolean,
    isDone: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = when {
            isActive -> LimeContainer
            isDone -> ElevatedPitchSurface
            else -> ElevatedPitchSurface
        },
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            1.dp,
            when {
                isActive -> FreshLime
                isDone -> MintGlow.copy(alpha = 0.7f)
                else -> OutlinePitch.copy(alpha = 0.85f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = !isActive, onClick = onClick)
            .testTag("yt_format_${option.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = if (option.isAudio) WarmGold.copy(alpha = 0.16f) else FreshLime.copy(alpha = 0.16f),
                shape = CircleShape,
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (option.isAudio) Icons.Filled.AudioFile else Icons.Filled.Movie,
                        contentDescription = null,
                        tint = if (option.isAudio) WarmGold else FreshLime,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = option.label,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = TextPrimary
                    )
                    if (option.qualityNumber >= 720) {
                        Surface(
                            color = FreshLime,
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                text = "HD",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                fontWeight = FontWeight.ExtraBold,
                                color = OnLimeDark,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                    if (!option.hasAudio && !option.isAudio) {
                        Surface(
                            color = HighPitchSurface,
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                text = "NO AUDIO",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                fontWeight = FontWeight.Bold,
                                color = WarmGold,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                val metaText = buildList {
                    if (option.fileSizeBytes > 0L) {
                        add(OfflineDownloadManager.formatBytes(option.fileSizeBytes))
                    }
                    add(if (option.isAudio) "Music" else "Video")
                    add(if (option.isConverterUI) "Cloud Convert" else "Direct")
                }.joinToString(" • ")
                Text(
                    text = metaText,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
            Surface(
                color = if (isDone) MintGlow else FreshLime,
                shape = RoundedCornerShape(50)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Icon(
                        imageVector = when {
                            isDone -> Icons.Filled.PlayArrow
                            else -> Icons.Filled.Download
                        },
                        contentDescription = if (isDone) "Play ${option.label}" else "Download ${option.label}",
                        tint = OnLimeDark,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = when {
                            isDone -> "Play"
                            isActive -> "Active"
                            else -> "Save"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = OnLimeDark
                    )
                }
            }
        }
    }
}

@Composable
private fun ManagedDownloadStatusCard(
    item: OfflineDownloadItem,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onPlay: () -> Unit,
    onOpenDownloads: () -> Unit,
    onShare: () -> Unit
) {
    val borderColor = when (item.status) {
        DownloadStatus.COMPLETED -> MintGlow
        DownloadStatus.FAILED -> LiveCrimson
        DownloadStatus.PAUSED -> WarmGold
        else -> FreshLime
    }
    Surface(
        color = ElevatedPitchSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, borderColor.copy(alpha = 0.7f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("yt_download_progress_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (item.status) {
                DownloadStatus.QUEUED,
                DownloadStatus.DOWNLOADING -> {
                    val note = item.statusNote
                    val statusHeadline = when {
                        !note.isNullOrBlank() && item.downloadedBytes <= 0L -> "${item.quality} • $note"
                        else -> "Downloading ${item.quality}…"
                    }
                    val detailLine = when {
                        !note.isNullOrBlank() && item.downloadedBytes <= 0L ->
                            "Runs in background — you can close this sheet"
                        item.totalBytes > 0L ->
                            "${item.progressPercent}% • ${OfflineDownloadManager.formatBytes(item.downloadedBytes)} / ${OfflineDownloadManager.formatBytes(item.totalBytes)} • ${OfflineDownloadManager.formatSpeed(item.speedBytesPerSec)}"
                        else ->
                            "${OfflineDownloadManager.formatBytes(item.downloadedBytes)} • ${OfflineDownloadManager.formatSpeed(item.speedBytesPerSec)}"
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = statusHeadline,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = FreshLime,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = detailLine,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = onPause) {
                            Icon(Icons.Filled.Pause, contentDescription = "Pause", tint = WarmGold)
                        }
                    }
                    if (item.totalBytes > 0L) {
                        LinearProgressIndicator(
                            progress = { item.progressFraction },
                            color = FreshLime,
                            trackColor = HighPitchSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50))
                        )
                    } else {
                        LinearProgressIndicator(
                            color = FreshLime,
                            trackColor = HighPitchSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50))
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenDownloads,
                        border = BorderStroke(1.dp, OutlinePitch),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("yt_view_in_downloads_btn")
                    ) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = null, tint = FreshLime, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("View in Downloads", color = TextPrimary, fontWeight = FontWeight.Bold)
                    }
                }

                DownloadStatus.COMPLETED -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = MintGlow,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Download Complete",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = MintGlow
                            )
                            Text(
                                text = "${item.quality} • ${OfflineDownloadManager.formatBytes(item.downloadedBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onPlay,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = FreshLime,
                                contentColor = OnLimeDark
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("yt_download_open_file")
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Play", fontWeight = FontWeight.ExtraBold)
                        }
                        OutlinedButton(
                            onClick = onOpenDownloads,
                            border = BorderStroke(1.dp, OutlinePitch),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("yt_view_in_downloads_btn")
                        ) {
                            Icon(Icons.Filled.FolderOpen, contentDescription = "Downloads", tint = TextPrimary, modifier = Modifier.size(16.dp))
                        }
                        OutlinedButton(
                            onClick = onShare,
                            border = BorderStroke(1.dp, OutlinePitch),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("yt_download_share_file")
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = "Share", tint = TextPrimary, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                DownloadStatus.PAUSED -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Paused • ${item.quality}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = WarmGold
                            )
                            Text(
                                text = "${item.progressPercent}% saved",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                        Button(
                            onClick = onResume,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = FreshLime,
                                contentColor = OnLimeDark
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Resume", fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }

                DownloadStatus.FAILED -> {
                    Text(
                        text = item.errorMessage ?: "Download failed",
                        style = MaterialTheme.typography.bodySmall,
                        color = LiveCrimson
                    )
                    Button(
                        onClick = onResume,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FreshLime,
                            contentColor = OnLimeDark
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("yt_download_retry_action")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Retry", fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun CaptchaChallengeCard(
    challenge: SsYouTubeFetchResult.CaptchaRequired,
    input: String,
    isBusy: Boolean,
    errorText: String?,
    onInputChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onSubmit: () -> Unit
) {
    var captchaWebView by remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            PlaybackEnvironment.safeDestroyWebView(captchaWebView)
            captchaWebView = null
        }
    }

    Surface(
        color = ElevatedPitchSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, WarmGold.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("yt_captcha_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.VerifiedUser,
                    contentDescription = null,
                    tint = WarmGold,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Verification Required",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Text(
                        text = "Enter the characters shown below to unlock download links",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
                IconButton(
                    onClick = onRefresh,
                    enabled = !isBusy,
                    modifier = Modifier.testTag("yt_captcha_refresh")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Reload Captcha", tint = FreshLime)
                }
            }

            Surface(
                color = Color.White,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, OutlinePitch),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(74.dp)
            ) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            captchaWebView = this
                            setBackgroundColor(AndroidColor.WHITE)
                            isVerticalScrollBarEnabled = false
                            isHorizontalScrollBarEnabled = false
                            settings.javaScriptEnabled = false
                        }
                    },
                    update = { wv ->
                        val html = """
                            <!doctype html><html><body style="margin:0;padding:0;display:flex;align-items:center;justify-content:center;height:100vh;background:#fff;">
                            <img src="${challenge.imageUrl}" style="max-width:100%;max-height:100%;object-fit:contain;" />
                            </body></html>
                        """.trimIndent()
                        val baseOrigin = "${com.example.security.EndpointVault.ssyt_convert().substringBefore("/api/")}/"
                        wv.loadDataWithBaseURL(baseOrigin, html, "text/html", "UTF-8", null)
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            OutlinedTextField(
                value = input,
                onValueChange = onInputChange,
                singleLine = true,
                enabled = !isBusy,
                label = { Text("Enter captcha text") },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = FreshLime,
                    unfocusedBorderColor = OutlinePitch,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    focusedLabelColor = FreshLime,
                    unfocusedLabelColor = TextSecondary
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onSubmit() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("yt_captcha_input")
            )

            if (!errorText.isNullOrBlank()) {
                Text(
                    text = errorText,
                    style = MaterialTheme.typography.labelSmall,
                    color = LiveCrimson
                )
            }

            Button(
                onClick = onSubmit,
                enabled = !isBusy && input.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FreshLime,
                    contentColor = OnLimeDark
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("yt_captcha_submit")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        color = OnLimeDark,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = if (isBusy) "Verifying…" else "Verify & Load Formats",
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}
