package com.example.ui.player

import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.Color as AndroidColor
import android.media.MediaCrypto
import android.media.MediaDrm
import android.media.UnsupportedSchemeException
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.drm.DefaultDrmSessionManager
import androidx.media3.exoplayer.drm.DrmSessionManager
import androidx.media3.exoplayer.drm.FrameworkMediaDrm
import androidx.media3.exoplayer.drm.HttpMediaDrmCallback
import androidx.media3.exoplayer.drm.LocalMediaDrmCallback
import androidx.media3.exoplayer.hls.DefaultHlsExtractorFactory
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.SingleSampleMediaSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.ui.PlayerView
import com.example.data.download.OfflineDownloadManager
import com.example.data.model.ChannelItem
import com.example.data.model.MatchCategory
import com.example.data.model.MatchStream
import com.example.data.model.MovieDetail
import com.example.data.model.MovieEpisode
import com.example.data.model.MovieItem
import com.example.data.model.MovieStream
import com.example.data.model.MovieSubtitle
import com.example.data.model.SportMatch
import com.example.data.model.UiState
import com.example.data.network.HttpClientProvider
import com.example.data.network.M3uParser
import com.example.ui.screens.ChannelCard
import com.example.ui.screens.MatchCard
import com.example.ui.screens.MovieDetailDialog
import com.example.ui.screens.MovieGridCard
import com.example.ui.screens.MultipleLinksDialog
import com.example.ui.screens.SportsCircleChannelTile
import com.example.ui.theme.DeepPitchSurface
import com.example.ui.theme.ElevatedPitchSurface
import com.example.ui.theme.FreshLime
import com.example.ui.theme.LimeContainer
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OnLimeDark
import com.example.ui.theme.OutlinePitch
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.ActiveVideoPlayback
import com.example.ui.viewmodel.PlaybackContentType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private enum class ForcedStreamFormat {
    AUTO,
    HLS,
    DASH
}

private enum class PlayerControlPanel {
    EPISODES,
    RESOLUTION,
    SUBTITLES
}

internal data class VideoQualityOption(
    val id: String,
    val label: String,
    val maxWidth: Int = Int.MAX_VALUE,
    val maxHeight: Int = Int.MAX_VALUE,
    val groupIndex: Int? = null,
    val trackIndex: Int? = null
)

internal data class SubtitleTrackOption(
    val id: String,
    val label: String,
    val externalSubtitle: MovieSubtitle? = null,
    val groupIndex: Int? = null,
    val trackIndex: Int? = null
)

private val DEFAULT_QUALITY_PRESETS = listOf(
    VideoQualityOption(id = "auto", label = "Auto"),
    VideoQualityOption(id = "cap_1080", label = "1080p", maxHeight = 1080),
    VideoQualityOption(id = "cap_720", label = "720p", maxHeight = 720),
    VideoQualityOption(id = "cap_480", label = "480p", maxHeight = 480),
    VideoQualityOption(id = "cap_360", label = "360p", maxHeight = 360)
)

private val SUBTITLE_OFF_OPTION = SubtitleTrackOption(id = "off", label = "Off")

internal enum class ProbedStreamKind {
    HLS,
    DASH,
    WEB_HTML,
    PROGRESSIVE_OR_UNKNOWN
}

internal object StreamFormatDetector {
    fun classifyProbe(contentType: String?, bodyPrefix: String?): ProbedStreamKind {
        val ct = contentType?.lowercase().orEmpty()
        val body = bodyPrefix?.trimStart()?.lowercase().orEmpty()
        return when {
            body.startsWith("#extm3u") ||
                ct.contains("mpegurl") ||
                ct.contains("vnd.apple.mpegurl") -> ProbedStreamKind.HLS
            body.startsWith("<mpd") ||
                body.contains("<mpd ") ||
                ct.contains("dash+xml") -> ProbedStreamKind.DASH
            body.startsWith("<!doctype") ||
                body.startsWith("<html") ||
                body.startsWith("<head") ||
                body.startsWith("<script") ||
                ct.contains("text/html") ||
                ct.contains("application/xhtml") -> ProbedStreamKind.WEB_HTML
            else -> ProbedStreamKind.PROGRESSIVE_OR_UNKNOWN
        }
    }

    fun isClearlyProgressiveMediaUrl(url: String): Boolean {
        val clean = url.substringBefore('?').substringBefore('#').lowercase()
        return clean.endsWith(".mp4") ||
            clean.endsWith(".mkv") ||
            clean.endsWith(".webm") ||
            clean.endsWith(".mov") ||
            clean.endsWith(".avi") ||
            clean.endsWith(".flv") ||
            clean.endsWith(".ts") ||
            clean.endsWith(".mp3") ||
            clean.endsWith(".aac") ||
            clean.endsWith(".m4a") ||
            clean.endsWith(".ogg") ||
            clean.endsWith(".flac") ||
            clean.endsWith(".wav")
    }
}

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideoPlayerOverlay(
    playback: ActiveVideoPlayback,
    dataSaverEnabled: Boolean = false,
    relatedMatches: List<SportMatch> = emptyList(),
    relatedSportsChannels: List<ChannelItem> = emptyList(),
    relatedTvChannels: List<ChannelItem> = emptyList(),
    relatedMovies: List<MovieItem> = emptyList(),
    selectedMovieDetail: UiState<MovieDetail>? = null,
    onSelectStream: (MatchStream) -> Unit = {},
    onSelectEpisode: (MovieEpisode) -> Unit = {},
    onSelectRelatedMatch: (SportMatch, MatchStream) -> Unit = { _, _ -> },
    onSelectRelatedSportsChannel: (ChannelItem) -> Unit = {},
    onSelectRelatedTvChannel: (ChannelItem) -> Unit = {},
    onOpenRelatedMovie: (MovieItem) -> Unit = {},
    onDismissMovieDetail: () -> Unit = {},
    onPlayMovieStream: (MovieDetail, MovieStream) -> Unit = { _, _ -> },
    onRefreshMatches: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    var isFullscreen by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(true) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var retryNonce by remember { mutableStateOf(0) }
    var pickerMatch by remember { mutableStateOf<SportMatch?>(null) }
    var activeControlPanel by remember(playback.streamUrl) { mutableStateOf<PlayerControlPanel?>(null) }
    var discoveredQualities by remember(playback.streamUrl, retryNonce) {
        mutableStateOf<List<VideoQualityOption>>(emptyList())
    }
    var discoveredEmbeddedSubtitles by remember(playback.streamUrl, retryNonce) {
        mutableStateOf<List<SubtitleTrackOption>>(emptyList())
    }
    var discoveredAudioTracks by remember(playback.streamUrl, retryNonce) {
        mutableStateOf<List<AudioTrackOption>>(emptyList())
    }
    var selectedQuality by remember(playback.streamUrl) {
        mutableStateOf(DEFAULT_QUALITY_PRESETS.first())
    }
    var selectedSubtitle by remember(playback.streamUrl) {
        mutableStateOf(SUBTITLE_OFF_OPTION)
    }
    var selectedAudioTrack by remember(playback.streamUrl) {
        mutableStateOf<AudioTrackOption?>(null)
    }
    var resizePreset by remember { mutableStateOf(VideoResizePreset.FIT) }
    var forcedFormat by remember(playback.streamUrl, playback.proxyUrl, playback.streamType) {
        mutableStateOf(ForcedStreamFormat.AUTO)
    }
    var useHttp1Fallback by remember(playback.streamUrl, playback.proxyUrl, playback.streamType) {
        mutableStateOf(false)
    }
    var stripHeadersFallback by remember(playback.streamUrl, playback.proxyUrl, playback.streamType) {
        mutableStateOf(false)
    }
    var useProxyFallback by remember(playback.streamUrl, playback.proxyUrl, playback.streamType) {
        mutableStateOf(false)
    }
    var useWebEmbedFallback by remember(playback.streamUrl, playback.proxyUrl, playback.streamType) {
        mutableStateOf(false)
    }
    var probeDone by remember(playback.streamUrl, playback.proxyUrl, playback.streamType, useProxyFallback, retryNonce) {
        mutableStateOf(false)
    }
    var attemptedFallbackUrls by remember(playback.title) { mutableStateOf(emptySet<String>()) }

    val pipeParts = remember(playback.streamUrl) { M3uParser.splitPipeHeaders(playback.streamUrl) }
    val isLocalOfflineFile = remember(pipeParts.cleanUrl) {
        OfflineDownloadManager.isLocalOfflineUri(pipeParts.cleanUrl)
    }
    val resolvedUrl = remember(pipeParts.cleanUrl, isLocalOfflineFile) {
        if (isLocalOfflineFile) pipeParts.cleanUrl.trim() else pipeParts.cleanUrl.trim().replace(" ", "%20")
    }
    val cleanProxyUrl = remember(playback.proxyUrl) {
        playback.proxyUrl?.trim()?.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
            ?.replace(" ", "%20")
    }
    val effectiveUrl = if (useProxyFallback && !cleanProxyUrl.isNullOrBlank()) cleanProxyUrl else resolvedUrl
    val resolvedUa = pipeParts.userAgent
        ?: playback.userAgent
        ?: playback.headers.entries.firstOrNull { it.key.equals("user-agent", ignoreCase = true) }?.value
        ?: HttpClientProvider.DEFAULT_USER_AGENT
    val resolvedRef = pipeParts.referrer ?: playback.referrer
    val resolvedOrigin = pipeParts.origin ?: playback.origin
    val resolvedHeaders = remember(playback, pipeParts, stripHeadersFallback, useProxyFallback) {
        when {
            useProxyFallback -> mapOf("Referer" to "${com.example.security.EndpointVault.matches_origin()}/")
            stripHeadersFallback -> emptyMap()
            else -> linkedMapOf<String, String>().apply {
                playback.headers.forEach { (k, v) ->
                    val skip = k.equals("user-agent", ignoreCase = true) ||
                        k.equals("referer", ignoreCase = true) ||
                        k.equals("referrer", ignoreCase = true) ||
                        k.equals("origin", ignoreCase = true)
                    if (!skip && v.isNotBlank()) {
                        put(k, v)
                    }
                }
                pipeParts.extraHeaders.forEach { (k, v) ->
                    val skip = k.equals("user-agent", ignoreCase = true) ||
                        k.equals("referer", ignoreCase = true) ||
                        k.equals("referrer", ignoreCase = true) ||
                        k.equals("origin", ignoreCase = true)
                    if (!skip && v.isNotBlank()) {
                        put(k, v)
                    }
                }
                resolvedRef?.takeIf { it.isNotBlank() }?.let { put("Referer", it) }
                resolvedOrigin?.takeIf { it.isNotBlank() }?.let { put("Origin", it) }
            }
        }
    }

    val requiredDrmUuid = remember(playback.drmScheme, playback.drmLicenseUrl, playback.clearKey) {
        DrmDeviceCapabilities.requiredDrmUuid(
            drmScheme = playback.drmScheme,
            drmLicenseUrl = playback.drmLicenseUrl,
            clearKey = playback.clearKey
        )
    }
    val isDrmPlayableOnDevice = remember(requiredDrmUuid) {
        requiredDrmUuid == null || DrmDeviceCapabilities.isSupported(requiredDrmUuid)
    }

    LaunchedEffect(
        effectiveUrl,
        playback.streamUrl,
        playback.proxyUrl,
        playback.streamType,
        playback.isWebEmbed,
        useWebEmbedFallback,
        isDrmPlayableOnDevice,
        retryNonce
    ) {
        errorText = null
        if (!playback.isWebEmbed && !useWebEmbedFallback && !isDrmPlayableOnDevice) {
            val visited = attemptedFallbackUrls + resolvedUrl
            val nextAlternative = playback.alternativeStreams.firstOrNull { alt ->
                val cleanAlt = M3uParser.splitPipeHeaders(alt.url).cleanUrl.trim()
                cleanAlt !in visited &&
                    !alt.isWebEmbed &&
                    alt.clearKey.isNullOrBlank() &&
                    alt.drmLicenseUrl.isNullOrBlank()
            } ?: playback.alternativeStreams.firstOrNull { alt ->
                val cleanAlt = M3uParser.splitPipeHeaders(alt.url).cleanUrl.trim()
                cleanAlt !in visited && alt.isWebEmbed
            }
            if (nextAlternative != null) {
                attemptedFallbackUrls = visited
                isBuffering = true
                onSelectStream(nextAlternative)
            } else {
                isBuffering = false
                errorText = "DRM / Crypto decoder unavailable on this device for this link. Try another server or channel."
            }
        } else if (playback.isWebEmbed || useWebEmbedFallback) {
            probeDone = true
            isBuffering = true
        } else {
            val knownFormat = isLocalOfflineFile ||
                forcedFormat != ForcedStreamFormat.AUTO ||
                playback.streamType.equals("hls", true) ||
                playback.streamType.equals("dash", true) ||
                playback.streamType.equals("mp4", true) ||
                isLikelyHlsUrl(effectiveUrl) ||
                isLikelyMpdUrl(effectiveUrl) ||
                StreamFormatDetector.isClearlyProgressiveMediaUrl(effectiveUrl)
            if (knownFormat) {
                probeDone = true
                isBuffering = true
            } else {
                probeDone = false
                isBuffering = true
                val kind = withContext(Dispatchers.IO) {
                    runCatching {
                        val reqBuilder = Request.Builder()
                            .url(effectiveUrl)
                            .header("User-Agent", resolvedUa)
                            .header("Range", "bytes=0-511")
                        resolvedHeaders.forEach { (k, v) ->
                            if (v.isNotBlank()) reqBuilder.header(k, v)
                        }
                        val probeClient = HttpClientProvider.client.newBuilder()
                            .callTimeout(3500, TimeUnit.MILLISECONDS)
                            .build()
                        probeClient.newCall(reqBuilder.build()).execute().use { resp ->
                            val ct = resp.header("Content-Type")
                            val source = resp.body?.source()
                            val prefix = if (source != null) {
                                source.request(512L)
                                val count = minOf(512L, source.buffer.size)
                                source.buffer.clone().readString(count, Charsets.UTF_8)
                            } else {
                                ""
                            }
                            StreamFormatDetector.classifyProbe(ct, prefix)
                        }
                    }.getOrDefault(ProbedStreamKind.PROGRESSIVE_OR_UNKNOWN)
                }
                when (kind) {
                    ProbedStreamKind.HLS -> {
                        forcedFormat = ForcedStreamFormat.HLS
                        probeDone = true
                    }
                    ProbedStreamKind.DASH -> {
                        forcedFormat = ForcedStreamFormat.DASH
                        probeDone = true
                    }
                    ProbedStreamKind.WEB_HTML -> {
                        val visited = attemptedFallbackUrls + resolvedUrl
                        val nextAlt = playback.alternativeStreams.firstOrNull { alt ->
                            val cleanAlt = M3uParser.splitPipeHeaders(alt.url).cleanUrl.trim()
                            cleanAlt !in visited && !alt.isWebEmbed
                        }
                        if (nextAlt != null) {
                            attemptedFallbackUrls = visited
                            onSelectStream(nextAlt)
                        } else if (playback.contentType == PlaybackContentType.MOVIE) {
                            probeDone = true
                            isBuffering = false
                            errorText = "Direct playable video link not found on this server. Try another server."
                        } else {
                            useWebEmbedFallback = true
                            probeDone = true
                        }
                    }
                    ProbedStreamKind.PROGRESSIVE_OR_UNKNOWN -> {
                        probeDone = true
                    }
                }
            }
        }
    }

    BackHandler {
        if (isFullscreen) {
            isFullscreen = false
        } else {
            onDismiss()
        }
    }

    DisposableEffect(isFullscreen) {
        if (isFullscreen) {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = ObsidianBlack
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBlack)
                .then(if (isFullscreen) Modifier else Modifier.statusBarsPadding().navigationBarsPadding())
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = if (isFullscreen) Arrangement.Center else Arrangement.Top
            ) {
                if (!isFullscreen) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("player_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = TextPrimary
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = playback.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = playback.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FreshLime,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { isFullscreen = true },
                                modifier = Modifier.testTag("player_fullscreen_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Fullscreen,
                                    contentDescription = "Fullscreen",
                                    tint = TextPrimary
                                )
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("player_close_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Close Player",
                                    tint = TextPrimary
                                )
                            }
                        }
                    }
                }

                Box(
                    modifier = if (isFullscreen) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                    }
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    if (playback.isWebEmbed || useWebEmbedFallback) {
                        EmbeddedVideoWebPlayer(
                            url = effectiveUrl,
                            userAgent = resolvedUa,
                            headers = resolvedHeaders,
                            retryNonce = retryNonce,
                            onLoadingChanged = { loading -> isBuffering = loading },
                            onReady = {
                                errorText = null
                                isBuffering = false
                            }
                        )
                    } else if (isDrmPlayableOnDevice && probeDone) {
                        NativeExoVideoPlayer(
                            url = effectiveUrl,
                            userAgent = resolvedUa,
                            headers = resolvedHeaders,
                            drmScheme = playback.drmScheme,
                            drmLicenseUrl = playback.drmLicenseUrl,
                            clearKey = playback.clearKey,
                            streamType = playback.streamType,
                            forcedFormat = forcedFormat,
                            useHttp1Fallback = useHttp1Fallback,
                            dataSaverEnabled = dataSaverEnabled,
                            isFullscreen = isFullscreen,
                            resizePreset = resizePreset,
                            selectedQuality = selectedQuality,
                            selectedSubtitle = selectedSubtitle,
                            selectedAudioTrack = selectedAudioTrack,
                            retryNonce = retryNonce,
                            onTracksDiscovered = { qualities, embeddedSubs, audioTracks ->
                                discoveredQualities = qualities
                                discoveredEmbeddedSubtitles = embeddedSubs
                                discoveredAudioTracks = audioTracks
                                if (selectedAudioTrack == null && audioTracks.isNotEmpty()) {
                                    selectedAudioTrack = audioTracks.first()
                                }
                            },
                            onToggleFullscreen = { isFullscreen = !isFullscreen },
                            onCycleResizePreset = {
                                val all = VideoResizePreset.entries
                                resizePreset = all[(resizePreset.ordinal + 1) % all.size]
                            },
                            onSelectAudioTrack = { selectedAudioTrack = it },
                            onBufferingChanged = { buffering -> isBuffering = buffering },
                            onReady = { errorText = null },
                            onPlaybackError = { error ->
                                val isHlsUrl = forcedFormat == ForcedStreamFormat.HLS ||
                                    playback.streamType.equals("hls", ignoreCase = true) ||
                                    isLikelyHlsUrl(effectiveUrl)
                                val isMpdUrl = forcedFormat == ForcedStreamFormat.DASH ||
                                    playback.streamType.equals("dash", ignoreCase = true) ||
                                    isLikelyMpdUrl(effectiveUrl)
                                val isParseIssue =
                                    error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
                                        error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED ||
                                        error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED
                                val isHttpOrNetworkIssue =
                                    error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                                        error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
                                        error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ||
                                        error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED ||
                                        error.cause is HttpDataSource.HttpDataSourceException
                                val isForbiddenOrRejected =
                                    (error.cause as? HttpDataSource.InvalidResponseCodeException)?.responseCode in listOf(400, 401, 403)
                                val causeMsg = (error.cause?.message ?: error.message).orEmpty()
                                val isDrmOrCryptoIssue =
                                    error.errorCode in 6000..6999 ||
                                        error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                                        error.cause is MediaDrm.MediaDrmStateException ||
                                        error.cause is UnsupportedSchemeException ||
                                        causeMsg.contains("drm", ignoreCase = true) ||
                                        causeMsg.contains("crypto", ignoreCase = true)

                                when {
                                    isParseIssue && !isDrmOrCryptoIssue && !isHlsUrl && !isMpdUrl && forcedFormat == ForcedStreamFormat.AUTO -> {
                                        forcedFormat = if (effectiveUrl.contains("dash", true)) {
                                            ForcedStreamFormat.DASH
                                        } else {
                                            ForcedStreamFormat.HLS
                                        }
                                        isBuffering = true
                                    }
                                    !useHttp1Fallback && !useProxyFallback && !isDrmOrCryptoIssue && isHttpOrNetworkIssue && !isForbiddenOrRejected -> {
                                        useHttp1Fallback = true
                                        isBuffering = true
                                    }
                                    !useProxyFallback && !cleanProxyUrl.isNullOrBlank() && cleanProxyUrl != effectiveUrl && !isDrmOrCryptoIssue -> {
                                        useProxyFallback = true
                                        stripHeadersFallback = false
                                        isBuffering = true
                                    }
                                    !stripHeadersFallback && resolvedHeaders.isNotEmpty() && isForbiddenOrRejected -> {
                                        stripHeadersFallback = true
                                        isBuffering = true
                                    }
                                    isParseIssue && !isDrmOrCryptoIssue && forcedFormat == ForcedStreamFormat.HLS -> {
                                        forcedFormat = ForcedStreamFormat.DASH
                                        isBuffering = true
                                    }
                                    else -> {
                                        val visited = attemptedFallbackUrls + resolvedUrl
                                        val nextAlternative = if (isDrmOrCryptoIssue) {
                                            playback.alternativeStreams.firstOrNull { alt ->
                                                val cleanAlt = M3uParser.splitPipeHeaders(alt.url).cleanUrl.trim()
                                                cleanAlt !in visited &&
                                                    !alt.isWebEmbed &&
                                                    alt.clearKey.isNullOrBlank() &&
                                                    alt.drmLicenseUrl.isNullOrBlank()
                                            } ?: playback.alternativeStreams.firstOrNull { alt ->
                                                val cleanAlt = M3uParser.splitPipeHeaders(alt.url).cleanUrl.trim()
                                                cleanAlt !in visited && alt.isWebEmbed
                                            }
                                        } else {
                                            playback.alternativeStreams.firstOrNull { alt ->
                                                val cleanAlt = M3uParser.splitPipeHeaders(alt.url).cleanUrl.trim()
                                                cleanAlt !in visited && !alt.isWebEmbed
                                            } ?: playback.alternativeStreams.firstOrNull { alt ->
                                                val cleanAlt = M3uParser.splitPipeHeaders(alt.url).cleanUrl.trim()
                                                cleanAlt !in visited && alt.isWebEmbed
                                            }
                                        }

                                        if (nextAlternative != null) {
                                            attemptedFallbackUrls = visited
                                            errorText = null
                                            isBuffering = true
                                            onSelectStream(nextAlternative)
                                        } else if (isDrmOrCryptoIssue) {
                                            isBuffering = false
                                            errorText = "DRM / Crypto decoder unavailable on this device for this link. Try another server or channel."
                                        } else {
                                            isBuffering = false
                                            errorText = error.localizedMessage ?: "Stream unavailable right now"
                                        }
                                    }
                                }
                            }
                        )
                    }

                    if (isBuffering && errorText == null) {
                        CircularProgressIndicator(
                            color = FreshLime,
                            modifier = Modifier.size(44.dp)
                        )
                    }

                    if (errorText != null) {
                        Surface(
                            color = ObsidianBlack.copy(alpha = 0.92f),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, OutlinePitch),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = errorText.orEmpty(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Button(
                                    onClick = {
                                        errorText = null
                                        isBuffering = true
                                        retryNonce++
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = FreshLime,
                                        contentColor = OnLimeDark
                                    )
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Retry")
                                }
                            }
                        }
                    }

                    if (isFullscreen && (playback.isWebEmbed || useWebEmbedFallback || errorText != null)) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconButton(
                                onClick = { isFullscreen = false },
                                modifier = Modifier
                                    .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.FullscreenExit,
                                    contentDescription = "Exit Fullscreen",
                                    tint = TextPrimary
                                )
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Close Player",
                                    tint = TextPrimary
                                )
                            }
                        }
                    }
                }

                if (!isFullscreen) {
                    val distinctAltStreams = remember(playback.alternativeStreams) {
                        playback.alternativeStreams.distinctBy {
                            M3uParser.splitPipeHeaders(it.url).cleanUrl
                                .trim()
                                .substringBefore('#')
                                .removePrefix("https://")
                                .removePrefix("http://")
                                .trimEnd('/')
                                .lowercase()
                        }
                    }
                    val moreMatches = remember(relatedMatches, playback.title) {
                        relatedMatches.filter {
                            !it.title.equals(playback.title, ignoreCase = true) &&
                                it.category != MatchCategory.ENDED
                        }
                    }
                    val moreSportsChannels = remember(relatedSportsChannels, playback.title, playback.streamUrl) {
                        relatedSportsChannels.filter {
                            !it.streamUrl.equals(playback.streamUrl, ignoreCase = true) &&
                                !it.name.equals(playback.title, ignoreCase = true)
                        }
                    }
                    val moreTvChannels = remember(relatedTvChannels, playback.title, playback.subtitle, playback.streamUrl) {
                        relatedTvChannels
                            .filter {
                                !it.streamUrl.equals(playback.streamUrl, ignoreCase = true) &&
                                    !it.name.equals(playback.title, ignoreCase = true)
                            }
                            .sortedByDescending { it.group.equals(playback.subtitle, ignoreCase = true) }
                    }
                    val moreMovies = remember(relatedMovies, playback.title) {
                        relatedMovies.filter {
                            !it.title.equals(playback.title, ignoreCase = true)
                        }
                    }

                    val qualityOptions = remember(discoveredQualities) {
                        if (discoveredQualities.isNotEmpty()) {
                            listOf(DEFAULT_QUALITY_PRESETS.first()) + discoveredQualities
                        } else {
                            DEFAULT_QUALITY_PRESETS
                        }
                    }
                    val subtitleOptions = remember(discoveredEmbeddedSubtitles, playback.subtitles) {
                        val externalOpts = playback.subtitles.mapIndexed { idx, sub ->
                            SubtitleTrackOption(
                                id = "ext_${idx}_${sub.url}",
                                label = sub.label,
                                externalSubtitle = sub
                            )
                        }
                        listOf(SUBTITLE_OFF_OPTION) + discoveredEmbeddedSubtitles + externalOpts
                    }

                    // Action Buttons directly below the video player: Episode, Resolution & Subtitle
                    val showEpisodeButton = playback.contentType == PlaybackContentType.MOVIE || playback.episodes.isNotEmpty()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ObsidianBlack)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (showEpisodeButton) {
                                val epBadge = if (playback.episodes.isNotEmpty()) {
                                    "Ep ${playback.selectedEpisodeNumber ?: playback.episodes.first().number}/${playback.episodes.size}"
                                } else {
                                    "Movie"
                                }
                                PlayerControlActionButton(
                                    icon = Icons.AutoMirrored.Filled.PlaylistPlay,
                                    label = "Episode",
                                    badge = epBadge,
                                    selected = activeControlPanel == PlayerControlPanel.EPISODES,
                                    onClick = {
                                        activeControlPanel = if (activeControlPanel == PlayerControlPanel.EPISODES) {
                                            null
                                        } else {
                                            PlayerControlPanel.EPISODES
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("player_episodes_button")
                                )
                            }

                            PlayerControlActionButton(
                                icon = Icons.Filled.HighQuality,
                                label = "Resolution",
                                badge = selectedQuality.label,
                                selected = activeControlPanel == PlayerControlPanel.RESOLUTION,
                                onClick = {
                                    activeControlPanel = if (activeControlPanel == PlayerControlPanel.RESOLUTION) {
                                        null
                                    } else {
                                        PlayerControlPanel.RESOLUTION
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("player_resolution_button")
                            )

                            val subCount = subtitleOptions.size - 1
                            val subBadge = when {
                                selectedSubtitle.id != "off" -> selectedSubtitle.label
                                subCount > 0 -> "$subCount Ready"
                                else -> "Off"
                            }
                            PlayerControlActionButton(
                                icon = Icons.Filled.ClosedCaption,
                                label = "Subtitle",
                                badge = subBadge,
                                selected = activeControlPanel == PlayerControlPanel.SUBTITLES,
                                onClick = {
                                    activeControlPanel = if (activeControlPanel == PlayerControlPanel.SUBTITLES) {
                                        null
                                    } else {
                                        PlayerControlPanel.SUBTITLES
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("player_subtitles_button")
                            )
                        }

                        AnimatedVisibility(
                            visible = activeControlPanel != null,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Surface(
                                color = DeepPitchSurface,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, FreshLime.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 14.dp, bottom = 10.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = when (activeControlPanel) {
                                                PlayerControlPanel.EPISODES -> if (playback.episodes.isNotEmpty()) {
                                                    "Episodes (${playback.episodes.size})"
                                                } else {
                                                    "Episodes"
                                                }
                                                PlayerControlPanel.RESOLUTION -> "Video Resolution"
                                                PlayerControlPanel.SUBTITLES -> "Subtitles & Captions"
                                                null -> ""
                                            },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = TextPrimary
                                        )
                                        IconButton(
                                            onClick = { activeControlPanel = null },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Close,
                                                contentDescription = "Close Panel",
                                                tint = TextSecondary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }

                                    when (activeControlPanel) {
                                        PlayerControlPanel.EPISODES -> {
                                            if (playback.episodes.isNotEmpty()) {
                                                LazyRow(
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    modifier = Modifier.testTag("player_episodes_list")
                                                ) {
                                                    items(
                                                        items = playback.episodes,
                                                        key = { "${it.season ?: 1}_${it.number}_${it.title}" }
                                                    ) { ep ->
                                                        val isCurrent = playback.selectedEpisodeNumber == ep.number ||
                                                            ep.streams.any { M3uParser.splitPipeHeaders(it.url).cleanUrl == resolvedUrl }
                                                        FilterChip(
                                                            selected = isCurrent,
                                                            onClick = {
                                                                if (!isCurrent) {
                                                                    errorText = null
                                                                    isBuffering = true
                                                                    onSelectEpisode(ep)
                                                                }
                                                                activeControlPanel = null
                                                            },
                                                            leadingIcon = if (isCurrent) {
                                                                {
                                                                    Icon(
                                                                        imageVector = Icons.Filled.CheckCircle,
                                                                        contentDescription = null,
                                                                        modifier = Modifier.size(16.dp)
                                                                    )
                                                                }
                                                            } else null,
                                                            label = {
                                                                Text(
                                                                    text = ep.title,
                                                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                                                    maxLines = 1
                                                                )
                                                            },
                                                            shape = RoundedCornerShape(12.dp),
                                                            border = FilterChipDefaults.filterChipBorder(
                                                                enabled = true,
                                                                selected = isCurrent,
                                                                borderColor = OutlinePitch,
                                                                selectedBorderColor = FreshLime
                                                            ),
                                                            colors = FilterChipDefaults.filterChipColors(
                                                                selectedContainerColor = LimeContainer,
                                                                selectedLabelColor = FreshLime,
                                                                selectedLeadingIconColor = FreshLime,
                                                                containerColor = ElevatedPitchSurface,
                                                                labelColor = TextPrimary
                                                            )
                                                        )
                                                    }
                                                }
                                            } else {
                                                Text(
                                                    text = "This is a full-length movie. Multiple episodes are available when playing a series.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = TextSecondary
                                                )
                                            }
                                        }

                                        PlayerControlPanel.RESOLUTION -> {
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.testTag("player_resolution_options")
                                            ) {
                                                qualityOptions.forEach { option ->
                                                    val isSelected = selectedQuality.id == option.id
                                                    FilterChip(
                                                        selected = isSelected,
                                                        onClick = {
                                                            selectedQuality = option
                                                            activeControlPanel = null
                                                        },
                                                        leadingIcon = if (isSelected) {
                                                            {
                                                                Icon(
                                                                    imageVector = Icons.Filled.CheckCircle,
                                                                    contentDescription = null,
                                                                    modifier = Modifier.size(16.dp)
                                                                )
                                                            }
                                                        } else null,
                                                        label = {
                                                            Text(
                                                                text = option.label,
                                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                                            )
                                                        },
                                                        shape = RoundedCornerShape(50),
                                                        border = FilterChipDefaults.filterChipBorder(
                                                            enabled = true,
                                                            selected = isSelected,
                                                            borderColor = OutlinePitch,
                                                            selectedBorderColor = FreshLime
                                                        ),
                                                        colors = FilterChipDefaults.filterChipColors(
                                                            selectedContainerColor = LimeContainer,
                                                            selectedLabelColor = FreshLime,
                                                            selectedLeadingIconColor = FreshLime,
                                                            containerColor = ElevatedPitchSurface,
                                                            labelColor = TextPrimary
                                                        )
                                                    )
                                                }
                                            }
                                        }

                                        PlayerControlPanel.SUBTITLES -> {
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.testTag("player_subtitle_options")
                                            ) {
                                                subtitleOptions.forEach { subOption ->
                                                    val isSelected = selectedSubtitle.id == subOption.id
                                                    FilterChip(
                                                        selected = isSelected,
                                                        onClick = {
                                                            selectedSubtitle = subOption
                                                            activeControlPanel = null
                                                        },
                                                        leadingIcon = if (isSelected) {
                                                            {
                                                                Icon(
                                                                    imageVector = Icons.Filled.CheckCircle,
                                                                    contentDescription = null,
                                                                    modifier = Modifier.size(16.dp)
                                                                )
                                                            }
                                                        } else null,
                                                        label = {
                                                            Text(
                                                                text = subOption.label,
                                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                                            )
                                                        },
                                                        shape = RoundedCornerShape(50),
                                                        border = FilterChipDefaults.filterChipBorder(
                                                            enabled = true,
                                                            selected = isSelected,
                                                            borderColor = OutlinePitch,
                                                            selectedBorderColor = FreshLime
                                                        ),
                                                        colors = FilterChipDefaults.filterChipColors(
                                                            selectedContainerColor = LimeContainer,
                                                            selectedLabelColor = FreshLime,
                                                            selectedLeadingIconColor = FreshLime,
                                                            containerColor = ElevatedPitchSurface,
                                                            labelColor = TextPrimary
                                                        )
                                                    )
                                                }
                                            }
                                            if (subtitleOptions.size == 1) {
                                                Text(
                                                    text = "No external or embedded subtitle tracks detected for this stream yet.",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = TextSecondary
                                                )
                                            }
                                        }

                                        null -> Unit
                                    }
                                }
                            }
                        }
                    }

                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        val sportsColumns = ((maxWidth.value - 28f) / 96f).toInt().coerceIn(3, 6)
                        val tvColumns = ((maxWidth.value - 28f) / 168f).toInt().coerceIn(2, 4)
                        val movieColumns = ((maxWidth.value - 28f) / 156f).toInt().coerceIn(2, 4)

                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (distinctAltStreams.size > 1) {
                                item(key = "alt_streams_row") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState())
                                            .padding(horizontal = 16.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        distinctAltStreams.forEach { stream ->
                                            val cleanAlt = M3uParser.splitPipeHeaders(stream.url).cleanUrl
                                            val isSelected = cleanAlt == resolvedUrl
                                            val pillLabel = buildString {
                                                append(stream.label)
                                                if (!stream.qualityTag.isNullOrBlank() &&
                                                    !stream.label.contains(stream.qualityTag, ignoreCase = true)
                                                ) {
                                                    append(" - ")
                                                    append(stream.qualityTag)
                                                }
                                            }
                                            FilterChip(
                                                selected = isSelected,
                                                onClick = {
                                                    if (!isSelected) {
                                                        errorText = null
                                                        isBuffering = true
                                                        onSelectStream(stream)
                                                    }
                                                },
                                                leadingIcon = if (isSelected) {
                                                    {
                                                        Icon(
                                                            imageVector = Icons.Filled.CheckCircle,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    }
                                                } else null,
                                                label = {
                                                    Text(
                                                        text = pillLabel.uppercase(),
                                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                                    )
                                                },
                                                shape = RoundedCornerShape(50),
                                                border = FilterChipDefaults.filterChipBorder(
                                                    enabled = true,
                                                    selected = isSelected,
                                                    borderColor = FreshLime.copy(alpha = 0.45f),
                                                    selectedBorderColor = FreshLime
                                                ),
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = FreshLime.copy(alpha = 0.16f),
                                                    selectedLabelColor = FreshLime,
                                                    selectedLeadingIconColor = FreshLime,
                                                    containerColor = DeepPitchSurface,
                                                    labelColor = TextPrimary
                                                )
                                            )
                                        }
                                    }
                                }
                            }

                            item(key = "playback_info_card") {
                                Surface(
                                    color = DeepPitchSurface,
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, OutlinePitch),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 4.dp)
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        val formatLabel = when {
                                            isLikelyMpdUrl(effectiveUrl) || playback.streamType.equals("dash", true) || forcedFormat == ForcedStreamFormat.DASH -> "DASH MPD PLAYER"
                                            isLikelyHlsUrl(effectiveUrl) || playback.streamType.equals("hls", true) || forcedFormat == ForcedStreamFormat.HLS ->
                                                if (useProxyFallback) "HLS PROXY PLAYER" else "HLS M3U8 PLAYER"
                                            useProxyFallback -> "PROXY NATIVE PLAYER"
                                            else -> "HD NATIVE PLAYER"
                                        }
                                        Text(
                                            text = formatLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = FreshLime
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = playback.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = TextPrimary
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = playback.subtitle,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TextSecondary
                                        )
                                    }
                                }
                            }

                            when (playback.contentType) {
                                PlaybackContentType.SPORTS_CHANNEL -> {
                                    if (moreSportsChannels.isNotEmpty()) {
                                        item(key = "more_sports_header") {
                                            PlayerRelatedSectionHeader(
                                                title = "MORE SPORTS CHANNELS",
                                                countLabel = "${moreSportsChannels.size} Channels"
                                            )
                                        }
                                        val sportsRows = moreSportsChannels.chunked(sportsColumns)
                                        itemsIndexed(
                                            items = sportsRows,
                                            key = { idx, row -> "sports_row_${idx}_${row.first().id}" }
                                        ) { _, row ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 14.dp),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                row.forEach { channel ->
                                                    SportsCircleChannelTile(
                                                        channel = channel,
                                                        isFavorite = false,
                                                        showFavoriteButton = false,
                                                        modifier = Modifier.weight(1f),
                                                        onPlay = { onSelectRelatedSportsChannel(channel) }
                                                    )
                                                }
                                                repeat(sportsColumns - row.size) {
                                                    Spacer(modifier = Modifier.weight(1f))
                                                }
                                            }
                                        }
                                    }
                                }

                                PlaybackContentType.TV_CHANNEL -> {
                                    if (moreTvChannels.isNotEmpty()) {
                                        item(key = "more_tv_header") {
                                            PlayerRelatedSectionHeader(
                                                title = "MORE LIVE TV CHANNELS",
                                                countLabel = "${moreTvChannels.size} Channels"
                                            )
                                        }
                                        val tvRows = moreTvChannels.chunked(tvColumns)
                                        itemsIndexed(
                                            items = tvRows,
                                            key = { idx, row -> "tv_row_${idx}_${row.first().id}" }
                                        ) { _, row ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 14.dp),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                row.forEach { channel ->
                                                    ChannelCard(
                                                        channel = channel,
                                                        isFavorite = false,
                                                        showFavoriteButton = false,
                                                        modifier = Modifier.weight(1f),
                                                        onPlay = { onSelectRelatedTvChannel(channel) }
                                                    )
                                                }
                                                repeat(tvColumns - row.size) {
                                                    Spacer(modifier = Modifier.weight(1f))
                                                }
                                            }
                                        }
                                    }
                                }

                                PlaybackContentType.MOVIE -> {
                                    if (moreMovies.isNotEmpty()) {
                                        item(key = "more_movies_header") {
                                            PlayerRelatedSectionHeader(
                                                title = "MORE MOVIES",
                                                countLabel = "${moreMovies.size} Movies"
                                            )
                                        }
                                        val movieRows = moreMovies.chunked(movieColumns)
                                        itemsIndexed(
                                            items = movieRows,
                                            key = { idx, row -> "movie_row_${idx}_${row.first().id}" }
                                        ) { _, row ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 14.dp),
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                row.forEach { movie ->
                                                    MovieGridCard(
                                                        movie = movie,
                                                        isFavorite = false,
                                                        showFavoriteButton = false,
                                                        modifier = Modifier.weight(1f),
                                                        onClick = { onOpenRelatedMovie(movie) }
                                                    )
                                                }
                                                repeat(movieColumns - row.size) {
                                                    Spacer(modifier = Modifier.weight(1f))
                                                }
                                            }
                                        }
                                    }
                                }

                                PlaybackContentType.MATCH -> {
                                    if (moreMatches.isNotEmpty()) {
                                        item(key = "more_matches_header") {
                                            PlayerRelatedSectionHeader(
                                                title = "MORE LIVE & UPCOMING MATCHES",
                                                countLabel = "${moreMatches.size} Matches"
                                            )
                                        }

                                        items(moreMatches, key = { it.id }) { match ->
                                            Box(modifier = Modifier.padding(horizontal = 14.dp)) {
                                                MatchCard(
                                                    match = match,
                                                    isFavorite = false,
                                                    showFavoriteButton = false,
                                                    onCardClick = {
                                                        if (match.streams.size == 1) {
                                                            onSelectRelatedMatch(match, match.streams.first())
                                                        } else {
                                                            pickerMatch = match
                                                        }
                                                    },
                                                    onToggleFavorite = {}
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
        }
    }

    val targetPickerMatch = pickerMatch
    if (targetPickerMatch != null) {
        MultipleLinksDialog(
            match = targetPickerMatch,
            streams = targetPickerMatch.streams,
            onSelectStream = { stream ->
                pickerMatch = null
                onSelectRelatedMatch(targetPickerMatch, stream)
            },
            onRefreshSources = onRefreshMatches,
            onDismiss = { pickerMatch = null }
        )
    }

    if (selectedMovieDetail != null) {
        MovieDetailDialog(
            state = selectedMovieDetail,
            onDismiss = onDismissMovieDetail,
            onPlayStream = onPlayMovieStream,
            onOpenRelatedMovie = onOpenRelatedMovie
        )
    }
}

@Composable
private fun PlayerRelatedSectionHeader(
    title: String,
    countLabel: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = TextPrimary
        )
        Surface(
            color = LimeContainer,
            shape = RoundedCornerShape(50),
            border = BorderStroke(1.dp, FreshLime.copy(alpha = 0.55f))
        ) {
            Text(
                text = countLabel,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = FreshLime,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
            )
        }
    }
}

@Composable
private fun PlayerControlActionButton(
    icon: ImageVector,
    label: String,
    badge: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (selected) LimeContainer else DeepPitchSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) FreshLime else OutlinePitch
        ),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = FreshLime,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Column(horizontalAlignment = Alignment.Start) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) FreshLime else TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = if (selected) FreshLime.copy(alpha = 0.9f) else TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun NativeExoVideoPlayer(
    url: String,
    userAgent: String,
    headers: Map<String, String>,
    drmScheme: String?,
    drmLicenseUrl: String?,
    clearKey: String?,
    streamType: String?,
    forcedFormat: ForcedStreamFormat,
    useHttp1Fallback: Boolean,
    dataSaverEnabled: Boolean,
    isFullscreen: Boolean,
    resizePreset: VideoResizePreset,
    selectedQuality: VideoQualityOption,
    selectedSubtitle: SubtitleTrackOption,
    selectedAudioTrack: AudioTrackOption?,
    retryNonce: Int,
    onTracksDiscovered: (List<VideoQualityOption>, List<SubtitleTrackOption>, List<AudioTrackOption>) -> Unit,
    onToggleFullscreen: () -> Unit,
    onCycleResizePreset: () -> Unit,
    onSelectAudioTrack: (AudioTrackOption) -> Unit,
    onBufferingChanged: (Boolean) -> Unit,
    onReady: () -> Unit,
    onPlaybackError: (PlaybackException) -> Unit
) {
    val context = LocalContext.current

    val okHttpFactory = remember(url, userAgent, headers, useHttp1Fallback) {
        val httpClient = if (useHttp1Fallback) HttpClientProvider.http1Client else HttpClientProvider.client
        OkHttpDataSource.Factory(httpClient)
            .setUserAgent(userAgent)
            .apply {
                if (headers.isNotEmpty()) {
                    setDefaultRequestProperties(headers)
                }
            }
    }
    val mediaDataSourceFactory = remember(context, okHttpFactory) {
        DefaultDataSource.Factory(context, okHttpFactory)
    }
    val extractorsFactory = remember(url) {
        CricPlayExtractorsFactory(url)
    }

    val effectiveDrmProviderManager = remember(okHttpFactory, drmScheme, drmLicenseUrl, clearKey, headers, userAgent) {
        buildDrmSessionManager(
            drmScheme = drmScheme,
            drmLicenseUrl = drmLicenseUrl,
            clearKey = clearKey,
            headers = headers,
            userAgent = userAgent,
            okHttpFactory = okHttpFactory
        ) ?: DrmSessionManager.DRM_UNSUPPORTED
    }

    fun buildCombinedMediaSource(externalSubtitle: MovieSubtitle?): MediaSource {
        val loadErrorPolicy = DefaultLoadErrorHandlingPolicy(6)
        val isMpd = forcedFormat == ForcedStreamFormat.DASH ||
            (forcedFormat != ForcedStreamFormat.HLS && (streamType.equals("dash", true) || isLikelyMpdUrl(url)))
        val isHls = !isMpd && (
            forcedFormat == ForcedStreamFormat.HLS ||
                streamType.equals("hls", true) ||
                isLikelyHlsUrl(url)
            )
        val mediaItemBuilder = MediaItem.Builder().setUri(url)
        val primarySource: MediaSource = when {
            isMpd -> {
                mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_MPD)
                DashMediaSource.Factory(mediaDataSourceFactory)
                    .setLoadErrorHandlingPolicy(loadErrorPolicy)
                    .setDrmSessionManagerProvider { effectiveDrmProviderManager }
                    .createMediaSource(mediaItemBuilder.build())
            }
            isHls -> {
                mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
                val hlsExtractorFactory = DefaultHlsExtractorFactory(
                    DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES,
                    true
                )
                HlsMediaSource.Factory(mediaDataSourceFactory)
                    .setExtractorFactory(hlsExtractorFactory)
                    .setAllowChunklessPreparation(true)
                    .setLoadErrorHandlingPolicy(loadErrorPolicy)
                    .setDrmSessionManagerProvider { effectiveDrmProviderManager }
                    .createMediaSource(mediaItemBuilder.build())
            }
            else -> {
                DefaultMediaSourceFactory(mediaDataSourceFactory, extractorsFactory)
                    .setLoadErrorHandlingPolicy(loadErrorPolicy)
                    .setDrmSessionManagerProvider { effectiveDrmProviderManager }
                    .createMediaSource(mediaItemBuilder.build())
            }
        }

        if (externalSubtitle == null) return primarySource

        val mime = when {
            externalSubtitle.mimeType != null -> externalSubtitle.mimeType
            externalSubtitle.url.contains(".srt", true) -> MimeTypes.APPLICATION_SUBRIP
            else -> MimeTypes.TEXT_VTT
        }
        val subConfig = MediaItem.SubtitleConfiguration.Builder(Uri.parse(externalSubtitle.url))
            .setMimeType(mime)
            .setLanguage(externalSubtitle.language)
            .setLabel(externalSubtitle.label)
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
            .build()
        val subSource = SingleSampleMediaSource.Factory(mediaDataSourceFactory)
            .setTreatLoadErrorsAsEndOfStream(true)
            .createMediaSource(subConfig, C.TIME_UNSET)
        return MergingMediaSource(primarySource, subSource)
    }

    val exoPlayer = remember(
        url, userAgent, headers, drmScheme, drmLicenseUrl, clearKey, streamType, forcedFormat, useHttp1Fallback, dataSaverEnabled, retryNonce
    ) {
        val loadErrorPolicy = DefaultLoadErrorHandlingPolicy(6)
        val defaultFactory = DefaultMediaSourceFactory(mediaDataSourceFactory, extractorsFactory)
            .setLoadErrorHandlingPolicy(loadErrorPolicy)
            .setDrmSessionManagerProvider { effectiveDrmProviderManager }

        val renderersFactory = DefaultRenderersFactory(context)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
            .setEnableDecoderFallback(true)

        ExoPlayer.Builder(context, renderersFactory)
            .setMediaSourceFactory(defaultFactory)
            .build()
            .apply {
                // VLC-style instant keyframe seeking for MKV & progressive videos
                setSeekParameters(SeekParameters.CLOSEST_SYNC)
                if (dataSaverEnabled) {
                    trackSelectionParameters = trackSelectionParameters
                        .buildUpon()
                        .setMaxVideoSizeSd()
                        .setMaxVideoBitrate(850_000)
                        .build()
                }
                setMediaSource(buildCombinedMediaSource(selectedSubtitle.externalSubtitle))
                prepare()
                playWhenReady = true
            }
    }

    var appliedExternalSubUrl by remember(exoPlayer) {
        mutableStateOf(selectedSubtitle.externalSubtitle?.url)
    }

    LaunchedEffect(exoPlayer, selectedSubtitle.externalSubtitle?.url) {
        val nextUrl = selectedSubtitle.externalSubtitle?.url
        if (nextUrl != appliedExternalSubUrl) {
            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
            val wasPlaying = exoPlayer.playWhenReady
            appliedExternalSubUrl = nextUrl
            exoPlayer.setMediaSource(buildCombinedMediaSource(selectedSubtitle.externalSubtitle), pos)
            exoPlayer.prepare()
            exoPlayer.playWhenReady = wasPlaying
        }
    }

    LaunchedEffect(exoPlayer, selectedQuality, selectedSubtitle, selectedAudioTrack, dataSaverEnabled) {
        val builder = exoPlayer.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)

        if (selectedQuality.id == "auto") {
            if (dataSaverEnabled) {
                builder.setMaxVideoSizeSd().setMaxVideoBitrate(850_000)
            } else {
                builder.clearVideoSizeConstraints().setMaxVideoBitrate(Int.MAX_VALUE)
            }
        } else {
            builder.setMaxVideoBitrate(Int.MAX_VALUE)
            val targetGroup = selectedQuality.groupIndex?.let { gIdx ->
                exoPlayer.currentTracks.groups.getOrNull(gIdx)
            }
            if (targetGroup != null && selectedQuality.trackIndex != null && targetGroup.type == C.TRACK_TYPE_VIDEO) {
                builder.setOverrideForType(
                    TrackSelectionOverride(targetGroup.mediaTrackGroup, selectedQuality.trackIndex)
                )
            } else {
                builder.setMaxVideoSize(Int.MAX_VALUE, selectedQuality.maxHeight)
            }
        }

        if (selectedAudioTrack != null) {
            val audioGroup = exoPlayer.currentTracks.groups.getOrNull(selectedAudioTrack.groupIndex)
            if (audioGroup != null && audioGroup.type == C.TRACK_TYPE_AUDIO) {
                builder.setOverrideForType(
                    TrackSelectionOverride(audioGroup.mediaTrackGroup, selectedAudioTrack.trackIndex)
                )
            }
        }

        if (selectedSubtitle.id == "off") {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        } else {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            val textGroup = selectedSubtitle.groupIndex?.let { gIdx ->
                exoPlayer.currentTracks.groups.getOrNull(gIdx)
            }
            if (textGroup != null && selectedSubtitle.trackIndex != null && textGroup.type == C.TRACK_TYPE_TEXT) {
                builder.setOverrideForType(
                    TrackSelectionOverride(textGroup.mediaTrackGroup, selectedSubtitle.trackIndex)
                )
            } else if (selectedSubtitle.externalSubtitle != null) {
                builder.setPreferredTextLanguage(selectedSubtitle.externalSubtitle.language)
            }
        }
        exoPlayer.trackSelectionParameters = builder.build()
    }

    var latestAudioTracks by remember(exoPlayer) { mutableStateOf<List<AudioTrackOption>>(emptyList()) }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                onBufferingChanged(playbackState == Player.STATE_BUFFERING)
                if (playbackState == Player.STATE_READY) {
                    onReady()
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                val videoMap = linkedMapOf<Int, VideoQualityOption>()
                val textList = mutableListOf<SubtitleTrackOption>()
                val audioList = mutableListOf<AudioTrackOption>()
                tracks.groups.forEachIndexed { gIdx, group ->
                    when (group.type) {
                        C.TRACK_TYPE_VIDEO -> {
                            for (tIdx in 0 until group.length) {
                                if (!group.isTrackSupported(tIdx)) continue
                                val fmt = group.getTrackFormat(tIdx)
                                if (fmt.height > 0 && !videoMap.containsKey(fmt.height)) {
                                    videoMap[fmt.height] = VideoQualityOption(
                                        id = "track_${gIdx}_${tIdx}_${fmt.height}",
                                        label = "${fmt.height}p",
                                        maxWidth = fmt.width.takeIf { it > 0 } ?: Int.MAX_VALUE,
                                        maxHeight = fmt.height,
                                        groupIndex = gIdx,
                                        trackIndex = tIdx
                                    )
                                }
                            }
                        }
                        C.TRACK_TYPE_TEXT -> {
                            for (tIdx in 0 until group.length) {
                                if (!group.isTrackSupported(tIdx)) continue
                                val fmt = group.getTrackFormat(tIdx)
                                val label = fmt.label?.takeIf { it.isNotBlank() }
                                    ?: fmt.language?.uppercase()?.takeIf { it.isNotBlank() }
                                    ?: "Track ${textList.size + 1}"
                                textList.add(
                                    SubtitleTrackOption(
                                        id = "embedded_${gIdx}_${tIdx}",
                                        label = label,
                                        groupIndex = gIdx,
                                        trackIndex = tIdx
                                    )
                                )
                            }
                        }
                        C.TRACK_TYPE_AUDIO -> {
                            for (tIdx in 0 until group.length) {
                                if (!group.isTrackSupported(tIdx)) continue
                                val fmt = group.getTrackFormat(tIdx)
                                val langPart = fmt.language?.uppercase()?.takeIf { it.isNotBlank() }
                                val titlePart = fmt.label?.takeIf { it.isNotBlank() }
                                val label = listOfNotNull(titlePart, langPart)
                                    .distinct()
                                    .joinToString(" • ")
                                    .ifBlank { "Audio ${audioList.size + 1}" }
                                audioList.add(
                                    AudioTrackOption(
                                        id = "audio_${gIdx}_${tIdx}",
                                        label = label,
                                        groupIndex = gIdx,
                                        trackIndex = tIdx
                                    )
                                )
                            }
                        }
                    }
                }
                latestAudioTracks = audioList
                val sortedQualities = videoMap.values.sortedByDescending { it.maxHeight }
                onTracksDiscovered(sortedQualities, textList.distinctBy { it.label }, audioList)
            }

            override fun onPlayerError(error: PlaybackException) {
                onPlaybackError(error)
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    resizeMode = resizePreset.mode
                    keepScreenOn = true
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { view ->
                if (view.player != exoPlayer) {
                    view.player = exoPlayer
                }
                if (view.resizeMode != resizePreset.mode) {
                    view.resizeMode = resizePreset.mode
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        VlcPlayerControllerOverlay(
            exoPlayer = exoPlayer,
            sourceUrl = url,
            isFullscreen = isFullscreen,
            resizePreset = resizePreset,
            audioTracks = latestAudioTracks,
            selectedAudioTrack = selectedAudioTrack,
            onToggleFullscreen = onToggleFullscreen,
            onCycleResizePreset = onCycleResizePreset,
            onSelectAudioTrack = onSelectAudioTrack,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun EmbeddedVideoWebPlayer(
    url: String,
    userAgent: String,
    headers: Map<String, String>,
    retryNonce: Int,
    onLoadingChanged: (Boolean) -> Unit,
    onReady: () -> Unit
) {
    val context = LocalContext.current
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    var webViewFailed by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            PlaybackEnvironment.safeDestroyWebView(webViewRef)
            webViewRef = null
        }
    }

    if (webViewFailed) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Web player unavailable on this device. Switch to another server link.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                modifier = Modifier.padding(16.dp)
            )
        }
        return
    }

    AndroidView(
        factory = { ctx ->
            runCatching {
                WebView(ctx).apply {
                    setBackgroundColor(AndroidColor.BLACK)
                    keepScreenOn = true
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    PlaybackEnvironment.configureSafeWebView(
                        webView = this,
                        userAgent = userAgent,
                        mediaPlaybackRequiresUserGesture = false,
                        forceSoftwareLayerOnEmulator = false
                    )
                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            if (newProgress >= 80) {
                                onReady()
                            }
                        }

                        override fun onPermissionRequest(request: PermissionRequest?) {
                            runCatching { request?.deny() }
                        }
                    }
                    webViewClient = object : WebViewClient() {
                        override fun onPageStarted(
                            view: WebView?,
                            url: String?,
                            favicon: android.graphics.Bitmap?
                        ) {
                            super.onPageStarted(view, url, favicon)
                            if (PlaybackEnvironment.isLikelyEmulator()) {
                                runCatching {
                                    view?.evaluateJavascript(PlaybackEnvironment.EME_GUARD_JS, null)
                                }
                            }
                        }

                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): Boolean {
                            val reqUrl = request?.url?.toString().orEmpty()
                            // Keep player inside the embedded frame host rather than popping external ad tabs
                            return reqUrl.startsWith("intent://") || reqUrl.startsWith("market://")
                        }

                        override fun onPageFinished(view: WebView?, loadedUrl: String?) {
                            onLoadingChanged(false)
                            onReady()
                        }

                        override fun onRenderProcessGone(
                            view: WebView?,
                            detail: RenderProcessGoneDetail?
                        ): Boolean {
                            PlaybackEnvironment.safeDestroyWebView(view)
                            webViewRef = null
                            onLoadingChanged(false)
                            webViewFailed = true
                            return true
                        }
                    }
                    webViewRef = this
                }
            }.getOrElse {
                webViewFailed = true
                onLoadingChanged(false)
                FrameLayout(ctx).apply {
                    setBackgroundColor(AndroidColor.BLACK)
                }
            }
        },
        update = { view ->
            val webView = view as? WebView ?: return@AndroidView
            val tagKey = "$url#$retryNonce"
            if (webView.tag != tagKey) {
                webView.tag = tagKey
                onLoadingChanged(true)
                runCatching {
                    if (headers.isNotEmpty()) {
                        webView.loadUrl(url, headers)
                    } else {
                        webView.loadUrl(url)
                    }
                }.onFailure {
                    onLoadingChanged(false)
                    webViewFailed = true
                }
            }
        },
        onRelease = { view ->
            (view as? WebView)?.let { wv ->
                PlaybackEnvironment.safeDestroyWebView(wv)
                if (webViewRef === wv) {
                    webViewRef = null
                }
            }
        },
        modifier = Modifier.fillMaxSize()
    )
}

@OptIn(UnstableApi::class)
internal object DrmDeviceCapabilities {
    private val supportCache = java.util.concurrent.ConcurrentHashMap<java.util.UUID, Boolean>()

    fun requiredDrmUuid(
        drmScheme: String?,
        drmLicenseUrl: String?,
        clearKey: String?
    ): java.util.UUID? {
        val trimmedKey = clearKey?.trim().orEmpty()
        val trimmedLicenseUrl = drmLicenseUrl?.trim().orEmpty()
        if (trimmedKey.isEmpty() && trimmedLicenseUrl.isEmpty()) {
            return null
        }
        return if (trimmedKey.isNotEmpty() || drmScheme.equals("clearkey", ignoreCase = true)) {
            C.CLEARKEY_UUID
        } else {
            C.WIDEVINE_UUID
        }
    }

    fun isSupported(uuid: java.util.UUID): Boolean {
        return supportCache.getOrPut(uuid) {
            if (PlaybackEnvironment.isLikelyEmulator()) {
                return@getOrPut false
            }
            runCatching {
                if (!MediaDrm.isCryptoSchemeSupported(uuid)) {
                    return@runCatching false
                }
                if (!MediaCrypto.isCryptoSchemeSupported(uuid)) {
                    return@runCatching false
                }
                var drm: MediaDrm? = null
                try {
                    drm = MediaDrm(uuid)
                    val sessionId = drm.openSession()
                    drm.closeSession(sessionId)
                    true
                } finally {
                    runCatching { drm?.release() }
                }
            }.getOrDefault(false)
        }
    }
}

@OptIn(UnstableApi::class)
private fun buildDrmSessionManager(
    drmScheme: String?,
    drmLicenseUrl: String?,
    clearKey: String?,
    headers: Map<String, String>,
    userAgent: String,
    okHttpFactory: OkHttpDataSource.Factory
): DrmSessionManager? {
    return runCatching {
        val trimmedKey = clearKey?.trim().orEmpty()
        val trimmedLicenseUrl = drmLicenseUrl?.trim().orEmpty()

        // 1. ClearKey (raw JWK JSON, kid:key pair(s), or ClearKey license URL)
        val effectiveLicenseUrl = if (trimmedKey.startsWith("http://", true) || trimmedKey.startsWith("https://", true)) {
            trimmedKey
        } else {
            trimmedLicenseUrl
        }

        if (trimmedKey.isNotEmpty() &&
            !trimmedKey.startsWith("http://", true) &&
            !trimmedKey.startsWith("https://", true)
        ) {
            if (!DrmDeviceCapabilities.isSupported(C.CLEARKEY_UUID)) {
                return@runCatching DrmSessionManager.DRM_UNSUPPORTED
            }
            val bodyBytes: ByteArray? = when {
                trimmedKey.startsWith("{") -> trimmedKey.toByteArray(Charsets.UTF_8)
                trimmedKey.contains(":") -> {
                    val keysArray = JSONArray()
                    trimmedKey.split(",", ";").forEach { pair ->
                        if (pair.contains(":")) {
                            val kidRaw = pair.substringBefore(":").trim()
                            val keyRaw = pair.substringAfter(":").trim()
                            if (kidRaw.isNotEmpty() && keyRaw.isNotEmpty()) {
                                keysArray.put(
                                    JSONObject().apply {
                                        put("kty", "oct")
                                        put("kid", hexOrBase64ToBase64Url(kidRaw))
                                        put("k", hexOrBase64ToBase64Url(keyRaw))
                                    }
                                )
                            }
                        }
                    }
                    if (keysArray.length() > 0) {
                        JSONObject().apply {
                            put("keys", keysArray)
                            put("type", "temporary")
                        }.toString().toByteArray(Charsets.UTF_8)
                    } else null
                }
                else -> null
            }

            if (bodyBytes != null) {
                return@runCatching DefaultDrmSessionManager.Builder()
                    .setUuidAndExoMediaDrmProvider(C.CLEARKEY_UUID, FrameworkMediaDrm.DEFAULT_PROVIDER)
                    .setMultiSession(true)
                    .build(LocalMediaDrmCallback(bodyBytes))
            }
        }

        // 2. HTTP License URL (Widevine or ClearKey)
        if (effectiveLicenseUrl.isNotEmpty()) {
            val uuid = if (drmScheme.equals("clearkey", ignoreCase = true)) {
                C.CLEARKEY_UUID
            } else {
                C.WIDEVINE_UUID
            }
            if (!DrmDeviceCapabilities.isSupported(uuid)) {
                return@runCatching DrmSessionManager.DRM_UNSUPPORTED
            }
            val callback = HttpMediaDrmCallback(effectiveLicenseUrl, okHttpFactory).apply {
                setKeyRequestProperty("User-Agent", userAgent)
                headers.forEach { (k, v) ->
                    if (v.isNotBlank()) setKeyRequestProperty(k, v)
                }
            }
            return@runCatching DefaultDrmSessionManager.Builder()
                .setUuidAndExoMediaDrmProvider(uuid, FrameworkMediaDrm.DEFAULT_PROVIDER)
                .setMultiSession(true)
                .build(callback)
        }

        // 3. No explicit DRM requested: return null so standard AES-128 HLS and unencrypted streams play without interference
        null
    }.getOrNull()
}

private fun hexOrBase64ToBase64Url(input: String): String {
    val clean = input.replace("-", "").trim()
    val isHex = clean.length % 2 == 0 && clean.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
    return if (isHex && clean.length >= 16) {
        val bytes = ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    } else {
        input.replace('+', '-').replace('/', '_').replace("=", "").trim()
    }
}

private fun isLikelyMpdUrl(url: String): Boolean {
    val low = url.lowercase()
    val decoded = runCatching { Uri.decode(low) }.getOrDefault(low)
    return decoded.contains(".mpd") || decoded.contains("format=mpd") || decoded.contains("/dash/")
}

internal fun isLikelyHlsUrl(url: String): Boolean {
    val low = url.lowercase()
    val decoded = runCatching { Uri.decode(low) }.getOrDefault(low)
    return decoded.contains(".m3u8") ||
        decoded.contains("m3u8") ||
        decoded.contains("getm3u8") ||
        decoded.contains("/hls/") ||
        decoded.contains("://hls.") ||
        decoded.contains("-hls.") ||
        decoded.contains(".hls.") ||
        decoded.contains("newcdn.") ||
        decoded.contains("load-playlist") ||
        decoded.contains("format=hls") ||
        decoded.contains("type=hls") ||
        decoded.contains("stream=hls")
}
