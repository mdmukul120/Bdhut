package com.example.ui.player

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.drm.DrmSessionManager
import androidx.media3.exoplayer.hls.DefaultHlsExtractorFactory
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.data.network.HttpClientProvider
import com.example.data.youtube.YouTubeRepository
import com.example.data.youtube.YtStreamResult
import com.example.data.youtube.YtVideoItem
import com.example.ui.screens.ChannelInitialAvatar
import com.example.ui.screens.CricPlayAsyncImage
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.Locale

private const val PLAYER_HOST = "https://cricplay.app/"
private const val PLAYER_ENTRY_EMBED = "https://cricplay.app/yt-player.html"
private const val PLAYER_ENTRY_NOCOOKIE = "https://cricplay.app/yt-nocookie.html"

private enum class YtPlayerEngine(val chipLabel: String) {
    EMBED("CricPlay Player"),
    EMBED_NOCOOKIE("No-Cookie"),
    EXOPLAYER("Native HD")
}

private data class YtStreamOption(
    val label: String,
    val url: String,
    val isHls: Boolean,
    val audioUrl: String? = null
)

private object YouTubePlaybackStateHolder {
    private val _isPlaying = MutableStateFlow(true)
    val isPlaying = _isPlaying.asStateFlow()

    fun setPlaying(playing: Boolean) {
        _isPlaying.value = playing
    }
}

private class CustomYtEmbedBridge(
    private val onReady: (Double) -> Unit,
    private val onState: (Int, Double, Double, Float) -> Unit,
    private val onProgress: (Double, Double) -> Unit,
    private val onError: (Int) -> Unit
) {
    @JavascriptInterface
    fun notifyReady(durationSec: Double) {
        onReady(durationSec)
    }

    @JavascriptInterface
    fun notifyState(stateCode: Int, currentSec: Double, durationSec: Double, rate: Float) {
        onState(stateCode, currentSec, durationSec, rate)
    }

    @JavascriptInterface
    fun notifyProgress(currentSec: Double, durationSec: Double) {
        onProgress(currentSec, durationSec)
    }

    @JavascriptInterface
    fun notifyError(errorCode: Int) {
        onError(errorCode)
    }
}

private fun buildChromelessYouTubeHtml(
    videoId: String,
    noCookie: Boolean,
    disableEme: Boolean = PlaybackEnvironment.isLikelyEmulator()
): String {
    val host = if (noCookie) "https://www.youtube-nocookie.com" else "https://www.youtube.com"
    val safeId = JSONObject.quote(videoId)
    val safeHost = JSONObject.quote(host)
    val emeShim = if (disableEme) "<script>${PlaybackEnvironment.EME_GUARD_JS}</script>" else ""
    return """
        <!DOCTYPE html>
        <html lang="en">
        <head>
          <meta charset="utf-8" />
          <meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no" />
          $emeShim
          <style>
            * { box-sizing: border-box; margin: 0; padding: 0; }
            html, body {
              width: 100%;
              height: 100%;
              background: #000000;
              overflow: hidden;
            }
            #player-wrap {
              position: fixed;
              inset: 0;
              width: 100%;
              height: 100%;
              background: #000000;
            }
            #yt-player, #yt-player iframe {
              width: 100%;
              height: 100%;
              border: 0;
              display: block;
            }
          </style>
        </head>
        <body>
          <div id="player-wrap"><div id="yt-player"></div></div>
          <script>
            var cpPlayer = null;
            var cpReady = false;
            var cpPollId = null;
            var cpReportedFail = false;

            function cpSafe(fn, fallback) {
              try { return fn(); } catch (e) { return fallback; }
            }

            function cpEmitProgress() {
              if (!cpPlayer || !cpReady || !window.CricPlayYtBridge) return;
              var cur = cpSafe(function() { return cpPlayer.getCurrentTime(); }, 0) || 0;
              var dur = cpSafe(function() { return cpPlayer.getDuration(); }, 0) || 0;
              window.CricPlayYtBridge.notifyProgress(cur, dur);
            }

            function cpPlay() { cpSafe(function() { cpPlayer && cpPlayer.playVideo(); }); }
            function cpPause() { cpSafe(function() { cpPlayer && cpPlayer.pauseVideo(); }); }
            function cpToggle() {
              if (!cpPlayer || !cpReady) return;
              var st = cpSafe(function() { return cpPlayer.getPlayerState(); }, -1);
              if (st === 1 || st === 3) {
                cpPlayer.pauseVideo();
              } else {
                cpPlayer.playVideo();
              }
            }
            function cpSeekTo(sec) {
              cpSafe(function() {
                if (!cpPlayer) return;
                cpPlayer.seekTo(Math.max(0, sec), true);
                cpEmitProgress();
              });
            }
            function cpSeekBy(deltaSec) {
              cpSafe(function() {
                if (!cpPlayer) return;
                var cur = cpPlayer.getCurrentTime() || 0;
                var dur = cpPlayer.getDuration() || 0;
                var target = Math.max(0, cur + deltaSec);
                if (dur > 0) target = Math.min(dur, target);
                cpPlayer.seekTo(target, true);
                cpEmitProgress();
              });
            }
            function cpSetRate(rate) {
              cpSafe(function() { cpPlayer && cpPlayer.setPlaybackRate(rate); });
            }

            var cpBootTimeout = setTimeout(function() {
              if (!cpReady && !cpReportedFail) {
                cpReportedFail = true;
                if (window.CricPlayYtBridge) window.CricPlayYtBridge.notifyError(999);
              }
            }, 8500);

            function onYouTubeIframeAPIReady() {
              cpPlayer = new YT.Player('yt-player', {
                videoId: $safeId,
                host: $safeHost,
                width: '100%',
                height: '100%',
                playerVars: {
                  autoplay: 1,
                  playsinline: 1,
                  controls: 0,
                  disablekb: 1,
                  fs: 0,
                  iv_load_policy: 3,
                  modestbranding: 1,
                  rel: 0,
                  enablejsapi: 1,
                  origin: 'https://cricplay.app',
                  widget_referrer: 'https://cricplay.app/yt-player.html'
                },
                events: {
                  onReady: function(e) {
                    cpReady = true;
                    clearTimeout(cpBootTimeout);
                    var dur = cpSafe(function() { return e.target.getDuration(); }, 0) || 0;
                    if (window.CricPlayYtBridge) window.CricPlayYtBridge.notifyReady(dur);
                    cpSafe(function() { e.target.playVideo(); });
                    if (cpPollId) clearInterval(cpPollId);
                    cpPollId = setInterval(cpEmitProgress, 350);
                  },
                  onStateChange: function(e) {
                    var cur = cpSafe(function() { return e.target.getCurrentTime(); }, 0) || 0;
                    var dur = cpSafe(function() { return e.target.getDuration(); }, 0) || 0;
                    var rate = cpSafe(function() { return e.target.getPlaybackRate(); }, 1) || 1;
                    if (window.CricPlayYtBridge) {
                      window.CricPlayYtBridge.notifyState(e.data, cur, dur, rate);
                    }
                  },
                  onError: function(e) {
                    clearTimeout(cpBootTimeout);
                    cpReportedFail = true;
                    var code = (e && typeof e.data === 'number') ? e.data : 150;
                    if (window.CricPlayYtBridge) window.CricPlayYtBridge.notifyError(code);
                  }
                }
              });
            }
          </script>
          <script src="https://www.youtube.com/iframe_api" onerror="window.CricPlayYtBridge && window.CricPlayYtBridge.notifyError(998);"></script>
        </body>
        </html>
    """.trimIndent()
}

private fun formatPlayerTime(totalSeconds: Long): String {
    val safe = totalSeconds.coerceAtLeast(0L)
    val hrs = safe / 3600L
    val mins = (safe % 3600L) / 60L
    val secs = safe % 60L
    return if (hrs > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
    } else {
        String.format(Locale.US, "%02d:%02d", mins, secs)
    }
}

@OptIn(UnstableApi::class)
@Composable
fun YouTubePlayerOverlay(
    video: YtVideoItem,
    relatedVideos: List<YtVideoItem>,
    isMinimized: Boolean = false,
    isFavorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    onDownloadVideo: (() -> Unit)? = null,
    onMinimize: () -> Unit = {},
    onSelectVideo: (YtVideoItem) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val appContext = context.applicationContext
    var descExpanded by remember(video.id) { mutableStateOf(false) }

    val isEmulatorHost = remember { PlaybackEnvironment.isLikelyEmulator() }
    var isFullscreen by remember { mutableStateOf(false) }
    var engineMode by remember(video.id) {
        mutableStateOf(if (isEmulatorHost) YtPlayerEngine.EXOPLAYER else YtPlayerEngine.EMBED)
    }
    var embedNonce by remember(video.id) { mutableIntStateOf(0) }
    var embedFallbackAttempted by remember(video.id) { mutableStateOf(false) }

    // Shared custom HUD player state
    var isPlaying by remember(video.id) { mutableStateOf(true) }
    var isBuffering by remember(video.id) { mutableStateOf(true) }
    var currentPosSec by remember(video.id) { mutableFloatStateOf(0f) }
    var durationSec by remember(video.id) {
        mutableFloatStateOf(video.durationSec.takeIf { it > 0 }?.toFloat() ?: 0f)
    }
    var playbackRate by remember(video.id) { mutableFloatStateOf(1f) }
    var isUserSeeking by remember(video.id) { mutableStateOf(false) }
    var seekPreviewSec by remember(video.id) { mutableFloatStateOf(0f) }
    var controlsVisible by remember(video.id) { mutableStateOf(true) }
    var seekBurstLabel by remember(video.id) { mutableStateOf<String?>(null) }

    // Embed WebView state
    var embedWebViewRef by remember(video.id) { mutableStateOf<WebView?>(null) }
    var embedErrorMsg by remember(video.id) { mutableStateOf<String?>(null) }

    // Native ExoPlayer state (only extracts when engineMode == EXOPLAYER)
    var extractNonce by remember(video.id) { mutableIntStateOf(0) }
    var extractWithRelayOnly by remember(video.id) { mutableStateOf(false) }
    var relayFallbackAttempted by remember(video.id) { mutableStateOf(false) }
    var useHttp1Fallback by remember(video.id) { mutableStateOf(false) }
    var streamResult by remember(video.id) { mutableStateOf<YtStreamResult?>(null) }
    var extractError by remember(video.id) { mutableStateOf<String?>(null) }
    var isExtracting by remember(video.id) { mutableStateOf(false) }
    var showVerifyDialog by remember(video.id) { mutableStateOf(false) }
    var selectedOption by remember(video.id) { mutableStateOf<YtStreamOption?>(null) }
    var failedUrls by remember(video.id) { mutableStateOf(emptySet<String>()) }
    var exoError by remember(video.id) { mutableStateOf<String?>(null) }
    var playerNonce by remember(video.id) { mutableIntStateOf(0) }

    val speedOptions = remember { listOf(0.75f, 1f, 1.25f, 1.5f, 2f) }

    val buildOrderedOptions: (YtStreamResult) -> List<YtStreamOption> = { result ->
        val hlsOption = result.hlsManifestUrl?.let { hls ->
            YtStreamOption(label = "Auto (HLS)", url = hls, isHls = true)
        }
        val mp4Options = result.mp4Streams.map { (label, url) ->
            val isHlsUrl = url.contains(".m3u8", ignoreCase = true) ||
                url.contains("manifest/hls", ignoreCase = true)
            YtStreamOption(label = label, url = url, isHls = isHlsUrl)
        }
        val adaptiveOptions = result.adaptiveStreams.map { adaptive ->
            YtStreamOption(
                label = adaptive.label,
                url = adaptive.videoUrl,
                isHls = false,
                audioUrl = adaptive.audioUrl
            )
        }
        buildList {
            if (video.isLive) {
                hlsOption?.let { add(it) }
                addAll(mp4Options)
                addAll(adaptiveOptions)
            } else {
                addAll(mp4Options)
                hlsOption?.let { add(it) }
                addAll(adaptiveOptions)
            }
        }.distinctBy { it.url }
    }

    val streamOptions = remember(streamResult, video.isLive) {
        val result = streamResult ?: return@remember emptyList()
        buildOrderedOptions(result)
    }

    LaunchedEffect(video.id, engineMode, extractNonce) {
        if (engineMode != YtPlayerEngine.EXOPLAYER) return@LaunchedEffect
        isExtracting = true
        isBuffering = true
        extractError = null
        exoError = null
        failedUrls = emptySet()
        streamResult = null
        selectedOption = null
        try {
            val result = YouTubeRepository.fetchDirectStreams(
                videoId = video.id,
                forceRelay = extractWithRelayOnly
            )
            streamResult = result
            val preferred = buildOrderedOptions(result).firstOrNull()
            selectedOption = preferred
            isExtracting = false
            if (preferred == null) {
                if (isEmulatorHost && !embedFallbackAttempted) {
                    embedFallbackAttempted = true
                    embedErrorMsg = null
                    isBuffering = true
                    engineMode = YtPlayerEngine.EMBED
                    embedNonce++
                } else {
                    extractError = "No playable native stream available"
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            isExtracting = false
            if (isEmulatorHost && !embedFallbackAttempted) {
                embedFallbackAttempted = true
                embedErrorMsg = null
                extractError = null
                isBuffering = true
                engineMode = YtPlayerEngine.EMBED
                embedNonce++
            } else {
                isBuffering = false
                extractError = t.localizedMessage ?: "Failed to load YouTube stream"
            }
        }
    }

    val activeOption = selectedOption
    val activeUserAgent = streamResult?.userAgent ?: HttpClientProvider.DEFAULT_USER_AGENT

    val exoPlayer = remember(video.id, engineMode, activeOption?.url, playerNonce, useHttp1Fallback) {
        if (engineMode != YtPlayerEngine.EXOPLAYER) return@remember null
        val option = activeOption ?: return@remember null
        val cookieHeader = if (option.url.contains("youtube.com", ignoreCase = true)) {
            YouTubeRepository.getYouTubeCookieString()
        } else {
            null
        }
        val okHttpClient = if (useHttp1Fallback) HttpClientProvider.http1Client else HttpClientProvider.client
        val okHttpFactory = OkHttpDataSource.Factory(okHttpClient)
            .setUserAgent(activeUserAgent)
            .apply {
                if (!cookieHeader.isNullOrBlank()) {
                    setDefaultRequestProperties(mapOf("Cookie" to cookieHeader))
                }
            }

        val loadErrorPolicy = DefaultLoadErrorHandlingPolicy(3)
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        val renderersFactory = DefaultRenderersFactory(appContext)
            .setEnableDecoderFallback(true)

        runCatching {
            ExoPlayer.Builder(appContext, renderersFactory)
                .setMediaSourceFactory(
                    DefaultMediaSourceFactory(okHttpFactory)
                        .setLoadErrorHandlingPolicy(loadErrorPolicy)
                        .setDrmSessionManagerProvider { DrmSessionManager.DRM_UNSUPPORTED }
                )
                .build()
                .apply {
                    setAudioAttributes(audioAttributes, true)
                    setHandleAudioBecomingNoisy(true)
                    setWakeMode(C.WAKE_MODE_NETWORK)
                    setPlaybackSpeed(playbackRate)

                    val mediaItemBuilder = MediaItem.Builder().setUri(option.url)
                    val treatAsHls = option.isHls ||
                        option.url.contains(".m3u8", ignoreCase = true) ||
                        option.url.contains("hls_playlist", ignoreCase = true)
                    when {
                        treatAsHls -> {
                            mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
                            val hlsExtractorFactory = DefaultHlsExtractorFactory(
                                DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES,
                                true
                            )
                            val hlsSource = HlsMediaSource.Factory(okHttpFactory)
                                .setExtractorFactory(hlsExtractorFactory)
                                .setAllowChunklessPreparation(true)
                                .setLoadErrorHandlingPolicy(loadErrorPolicy)
                                .setDrmSessionManagerProvider { DrmSessionManager.DRM_UNSUPPORTED }
                                .createMediaSource(mediaItemBuilder.build())
                            setMediaSource(hlsSource)
                        }
                        option.audioUrl != null -> {
                            val progressiveFactory = DefaultMediaSourceFactory(okHttpFactory)
                                .setLoadErrorHandlingPolicy(loadErrorPolicy)
                                .setDrmSessionManagerProvider { DrmSessionManager.DRM_UNSUPPORTED }
                            val videoSource = progressiveFactory.createMediaSource(mediaItemBuilder.build())
                            val audioSource = progressiveFactory.createMediaSource(MediaItem.fromUri(option.audioUrl))
                            setMediaSource(MergingMediaSource(videoSource, audioSource))
                        }
                        else -> setMediaItem(mediaItemBuilder.build())
                    }
                    prepare()
                    playWhenReady = true
                }
        }.onFailure { err ->
            isBuffering = false
            exoError = err.localizedMessage ?: "Native video decoder unavailable on this device"
        }.getOrNull()
    }

    // Poll ExoPlayer progress for custom HUD scrubber
    LaunchedEffect(exoPlayer, engineMode) {
        val player = exoPlayer ?: return@LaunchedEffect
        while (engineMode == YtPlayerEngine.EXOPLAYER) {
            if (!isUserSeeking) {
                val posMs = player.currentPosition.coerceAtLeast(0L)
                val durMs = player.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: 0L
                currentPosSec = posMs / 1000f
                if (durMs > 0L) durationSec = durMs / 1000f
            }
            delay(350L)
        }
    }

    DisposableEffect(exoPlayer) {
        val player = exoPlayer ?: return@DisposableEffect onDispose {}
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    exoError = null
                    val d = player.duration
                    if (d > 0L && d != C.TIME_UNSET) {
                        durationSec = d / 1000f
                    }
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                YouTubePlaybackStateHolder.setPlaying(playing)
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                isPlaying = playWhenReady
                YouTubePlaybackStateHolder.setPlaying(playWhenReady)
            }

            override fun onPlayerError(error: PlaybackException) {
                val current = activeOption
                val updatedFailed = if (current != null) failedUrls + current.url else failedUrls
                failedUrls = updatedFailed
                val fallback = streamOptions.firstOrNull { it.url !in updatedFailed }
                if (fallback != null) {
                    exoError = null
                    isBuffering = true
                    selectedOption = fallback
                } else if (!useHttp1Fallback && streamOptions.isNotEmpty()) {
                    exoError = null
                    isBuffering = true
                    failedUrls = emptySet()
                    useHttp1Fallback = true
                    selectedOption = streamOptions.firstOrNull()
                    playerNonce++
                } else if (!relayFallbackAttempted) {
                    relayFallbackAttempted = true
                    extractWithRelayOnly = true
                    exoError = null
                    isExtracting = true
                    isBuffering = true
                    extractNonce++
                } else if (isEmulatorHost && !embedFallbackAttempted) {
                    embedFallbackAttempted = true
                    exoError = null
                    isBuffering = true
                    engineMode = YtPlayerEngine.EMBED
                    embedNonce++
                } else {
                    isBuffering = false
                    exoError = error.cause?.localizedMessage ?: error.localizedMessage ?: "Video playback failed"
                }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    // Unified controls dispatched to whichever engine is active
    val togglePlayPause: () -> Unit = {
        if (engineMode == YtPlayerEngine.EXOPLAYER) {
            exoPlayer?.let { p ->
                val next = !p.playWhenReady
                p.playWhenReady = next
                isPlaying = next
                YouTubePlaybackStateHolder.setPlaying(next)
            }
        } else {
            embedWebViewRef?.let { wv ->
                wv.post { wv.evaluateJavascript("window.cpToggle && window.cpToggle();", null) }
            }
        }
    }

    val seekToSec: (Float) -> Unit = { sec ->
        val clamped = sec.coerceAtLeast(0f).let {
            if (durationSec > 0f) it.coerceAtMost(durationSec) else it
        }
        currentPosSec = clamped
        if (engineMode == YtPlayerEngine.EXOPLAYER) {
            exoPlayer?.seekTo((clamped * 1000f).toLong())
        } else {
            embedWebViewRef?.let { wv ->
                wv.post { wv.evaluateJavascript("window.cpSeekTo && window.cpSeekTo($clamped);", null) }
            }
        }
    }

    val seekBySec: (Int) -> Unit = { delta ->
        val label = if (delta < 0) "${delta}s" else "+${delta}s"
        seekBurstLabel = label
        if (engineMode == YtPlayerEngine.EXOPLAYER) {
            exoPlayer?.let { p ->
                val targetMs = (p.currentPosition + delta * 1000L).coerceAtLeast(0L)
                val durMs = p.duration
                val finalMs = if (durMs > 0L && durMs != C.TIME_UNSET) targetMs.coerceAtMost(durMs) else targetMs
                p.seekTo(finalMs)
                currentPosSec = finalMs / 1000f
            }
        } else {
            val target = (currentPosSec + delta).coerceAtLeast(0f).let {
                if (durationSec > 0f) it.coerceAtMost(durationSec) else it
            }
            currentPosSec = target
            embedWebViewRef?.let { wv ->
                wv.post { wv.evaluateJavascript("window.cpSeekBy && window.cpSeekBy($delta);", null) }
            }
        }
    }

    val cycleSpeed: () -> Unit = {
        val nextIdx = (speedOptions.indexOfFirst { kotlin.math.abs(it - playbackRate) < 0.05f } + 1) % speedOptions.size
        val nextRate = speedOptions[nextIdx]
        playbackRate = nextRate
        if (engineMode == YtPlayerEngine.EXOPLAYER) {
            exoPlayer?.setPlaybackSpeed(nextRate)
        } else {
            embedWebViewRef?.let { wv ->
                wv.post { wv.evaluateJavascript("window.cpSetRate && window.cpSetRate($nextRate);", null) }
            }
        }
    }

    LaunchedEffect(seekBurstLabel) {
        if (seekBurstLabel != null) {
            delay(700L)
            seekBurstLabel = null
        }
    }

    // Auto-hide custom HUD after 3.5s while playing
    LaunchedEffect(controlsVisible, isPlaying, isUserSeeking, engineMode) {
        if (controlsVisible && isPlaying && !isUserSeeking) {
            delay(3500L)
            controlsVisible = false
        }
    }

    val resolvedTitle = streamResult?.title?.takeIf { it.isNotBlank() && !video.title.startsWith("YouTube Video (") }
        ?: streamResult?.title?.takeIf { video.title.startsWith("YouTube Video (") && it.isNotBlank() }
        ?: video.title
    val resolvedChannel = streamResult?.author?.takeIf { it.isNotBlank() }
        ?: video.channel.ifBlank { "YouTube" }

    // Wire background bridge for MiniPlayer & Notification actions
    LaunchedEffect(video.id, engineMode, exoPlayer, embedWebViewRef) {
        YouTubeBackgroundBridge.onStopRequested = { onDismiss() }
        YouTubeBackgroundBridge.onTogglePlayPauseRequested = { togglePlayPause() }
    }

    LaunchedEffect(video.id, resolvedTitle, resolvedChannel, isPlaying) {
        YouTubeBackgroundService.startOrUpdate(
            context = appContext,
            title = resolvedTitle,
            channel = resolvedChannel,
            isPlaying = isPlaying
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            YouTubeBackgroundBridge.onStopRequested = null
            YouTubeBackgroundBridge.onTogglePlayPauseRequested = null
            YouTubePlaybackStateHolder.setPlaying(false)
            YouTubeBackgroundService.stop(appContext)
            PlaybackEnvironment.safeDestroyWebView(embedWebViewRef, "CricPlayYtBridge")
            embedWebViewRef = null
        }
    }

    BackHandler(enabled = !isMinimized) {
        if (isFullscreen) {
            isFullscreen = false
        } else {
            onMinimize()
        }
    }

    DisposableEffect(isFullscreen, isMinimized) {
        val window = activity?.window
        runCatching {
            if (isFullscreen && !isMinimized) {
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                if (window != null) {
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                        hide(WindowInsetsCompat.Type.systemBars())
                    }
                }
            } else {
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                if (window != null) {
                    WindowCompat.getInsetsController(window, window.decorView)
                        .show(WindowInsetsCompat.Type.systemBars())
                }
            }
        }
        onDispose {
            runCatching {
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                if (window != null) {
                    WindowCompat.getInsetsController(window, window.decorView)
                        .show(WindowInsetsCompat.Type.systemBars())
                }
            }
        }
    }

    if (showVerifyDialog) {
        YouTubeVerifyDialog(
            onVerified = {
                showVerifyDialog = false
                extractError = null
                exoError = null
                extractWithRelayOnly = false
                relayFallbackAttempted = false
                useHttp1Fallback = false
                extractNonce++
            },
            onDismiss = { showVerifyDialog = false }
        )
    }

    val useEmbedEngine = engineMode != YtPlayerEngine.EXOPLAYER
    val useNoCookie = engineMode == YtPlayerEngine.EMBED_NOCOOKIE
    val htmlBytes = remember(video.id, useNoCookie) {
        buildChromelessYouTubeHtml(video.id, noCookie = useNoCookie).toByteArray(Charsets.UTF_8)
    }

    // Shared Embed WebView Composable rendered inside one persistent surface node across minimize/expand
    @Composable
    fun ChromelessEmbedWebView(modifier: Modifier) {
        androidx.compose.runtime.key(video.id, useNoCookie, embedNonce) {
            AndroidView(
                factory = { ctx ->
                    runCatching {
                        YouTubeRepository.markWebViewSessionActive()
                        WebView(ctx).apply {
                            embedWebViewRef = this
                            setBackgroundColor(AndroidColor.BLACK)
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            val resolvedUa = runCatching {
                                WebSettings.getDefaultUserAgent(ctx)
                                    .replace("; wv)", ")")
                                    .replace("Version/4.0 ", "")
                            }.getOrDefault(HttpClientProvider.DEFAULT_USER_AGENT)
                            PlaybackEnvironment.configureSafeWebView(
                                webView = this,
                                userAgent = resolvedUa,
                                mediaPlaybackRequiresUserGesture = false,
                                forceSoftwareLayerOnEmulator = false
                            )

                            val bridge = CustomYtEmbedBridge(
                                onReady = { dur ->
                                    post {
                                        isBuffering = false
                                        embedErrorMsg = null
                                        if (dur > 0.0) durationSec = dur.toFloat()
                                    }
                                },
                                onState = { code, cur, dur, rate ->
                                    post {
                                        when (code) {
                                            1 -> { // PLAYING
                                                isPlaying = true
                                                isBuffering = false
                                                embedErrorMsg = null
                                                YouTubePlaybackStateHolder.setPlaying(true)
                                            }
                                            2, 5 -> { // PAUSED / CUED
                                                isPlaying = false
                                                isBuffering = false
                                                YouTubePlaybackStateHolder.setPlaying(false)
                                            }
                                            3 -> { // BUFFERING
                                                isBuffering = true
                                            }
                                            0 -> { // ENDED
                                                isPlaying = false
                                                isBuffering = false
                                                controlsVisible = true
                                                YouTubePlaybackStateHolder.setPlaying(false)
                                            }
                                        }
                                        if (!isUserSeeking && cur >= 0.0) currentPosSec = cur.toFloat()
                                        if (dur > 0.0) durationSec = dur.toFloat()
                                        if (rate > 0f) playbackRate = rate
                                    }
                                },
                                onProgress = { cur, dur ->
                                    post {
                                        if (!isUserSeeking && cur >= 0.0) currentPosSec = cur.toFloat()
                                        if (dur > 0.0) durationSec = dur.toFloat()
                                    }
                                },
                                onError = { errCode ->
                                    post {
                                        if (engineMode == YtPlayerEngine.EMBED) {
                                            // Automatically retry with privacy-enhanced embed first
                                            isBuffering = true
                                            embedErrorMsg = null
                                            engineMode = YtPlayerEngine.EMBED_NOCOOKIE
                                            embedNonce++
                                        } else if (engineMode == YtPlayerEngine.EMBED_NOCOOKIE) {
                                            // Automatically fall back to Native ExoPlayer if embed is blocked
                                            isBuffering = true
                                            embedErrorMsg = null
                                            engineMode = YtPlayerEngine.EXOPLAYER
                                        } else {
                                            isBuffering = false
                                            embedErrorMsg = "Embed playback unavailable (code $errCode)"
                                        }
                                    }
                                }
                            )
                            addJavascriptInterface(bridge, "CricPlayYtBridge")

                            webChromeClient = object : WebChromeClient() {
                                override fun onPermissionRequest(request: PermissionRequest?) {
                                    runCatching { request?.deny() }
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun shouldInterceptRequest(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): WebResourceResponse? {
                                    val urlStr = request?.url?.toString() ?: return null
                                    val targetEntry = if (useNoCookie) PLAYER_ENTRY_NOCOOKIE else PLAYER_ENTRY_EMBED
                                    if (urlStr == targetEntry || urlStr.startsWith("$targetEntry?")) {
                                        return WebResourceResponse(
                                            "text/html",
                                            "UTF-8",
                                            200,
                                            "OK",
                                            mapOf(
                                                "Content-Type" to "text/html; charset=utf-8",
                                                "Cache-Control" to "no-store",
                                                "Referrer-Policy" to "strict-origin-when-cross-origin"
                                            ),
                                            ByteArrayInputStream(htmlBytes)
                                        )
                                    }
                                    if (urlStr.startsWith(PLAYER_HOST)) {
                                        return WebResourceResponse(
                                            "text/plain",
                                            "UTF-8",
                                            204,
                                            "No Content",
                                            emptyMap(),
                                            ByteArrayInputStream(ByteArray(0))
                                        )
                                    }
                                    return null
                                }

                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    val uri = request?.url ?: return false
                                    val urlStr = uri.toString()
                                    val allowed = urlStr.startsWith(PLAYER_HOST) ||
                                        urlStr.contains("youtube.com", ignoreCase = true) ||
                                        urlStr.contains("youtube-nocookie.com", ignoreCase = true) ||
                                        urlStr.contains("googlevideo.com", ignoreCase = true)
                                    if (!allowed && request.isForMainFrame) {
                                        runCatching {
                                            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                            appContext.startActivity(intent)
                                        }
                                        return true
                                    }
                                    return false
                                }

                                override fun onRenderProcessGone(
                                    view: WebView?,
                                    detail: RenderProcessGoneDetail?
                                ): Boolean {
                                    PlaybackEnvironment.safeDestroyWebView(view, "CricPlayYtBridge")
                                    embedWebViewRef = null
                                    // Switch cleanly to Native HD ExoPlayer instead of respawning a crashing Chromium renderer
                                    embedErrorMsg = null
                                    isBuffering = true
                                    engineMode = YtPlayerEngine.EXOPLAYER
                                    return true
                                }
                            }

                            loadUrl(if (useNoCookie) PLAYER_ENTRY_NOCOOKIE else PLAYER_ENTRY_EMBED)
                        }
                    }.getOrElse {
                        // Fall back cleanly to Native ExoPlayer if WebView is disabled/updating on device
                        engineMode = YtPlayerEngine.EXOPLAYER
                        FrameLayout(ctx).apply {
                            setBackgroundColor(AndroidColor.BLACK)
                        }
                    }
                },
                onRelease = { view ->
                    (view as? WebView)?.let { wv ->
                        PlaybackEnvironment.safeDestroyWebView(wv, "CricPlayYtBridge")
                        if (embedWebViewRef === wv) {
                            embedWebViewRef = null
                        }
                    }
                },
                modifier = modifier
            )
        }
    }

    val activeError = if (useEmbedEngine) embedErrorMsg else (extractError ?: exoError)

    Box(
        modifier = if (isMinimized) {
            Modifier
                .size(16.dp)
                .alpha(0f)
        } else {
            Modifier
                .fillMaxSize()
                .background(ObsidianBlack)
                .then(if (isFullscreen) Modifier else Modifier.statusBarsPadding().navigationBarsPadding())
        }
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = if (isFullscreen && !isMinimized) Arrangement.Center else Arrangement.Top
        ) {
            if (!isMinimized && !isFullscreen) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(
                            onClick = onMinimize,
                            modifier = Modifier.testTag("yt_player_minimize_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.KeyboardArrowDown,
                                contentDescription = "Minimize to Background",
                                tint = TextPrimary
                            )
                        }
                        Image(
                            painter = painterResource(id = R.drawable.cricplay_logo),
                            contentDescription = "CricPlay",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .width(74.dp)
                                .height(26.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = resolvedTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = resolvedChannel,
                                style = MaterialTheme.typography.labelSmall,
                                color = FreshLime,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                isBuffering = true
                                if (useEmbedEngine) {
                                    embedErrorMsg = null
                                    embedNonce++
                                } else if (extractError != null || streamResult == null) {
                                    extractWithRelayOnly = false
                                    relayFallbackAttempted = false
                                    useHttp1Fallback = false
                                    extractNonce++
                                } else {
                                    exoError = null
                                    playerNonce++
                                }
                            },
                            modifier = Modifier.testTag("yt_player_reload")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Reload Video",
                                tint = TextPrimary
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("yt_player_close")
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

            // Custom CricPlay Player Surface (Kept continuously mounted across minimize/restore)
            Box(
                modifier = if (isMinimized) {
                    Modifier.size(16.dp)
                } else if (isFullscreen) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                }
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                if (useEmbedEngine) {
                    ChromelessEmbedWebView(modifier = Modifier.fillMaxSize())
                } else if (exoPlayer != null) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                player = exoPlayer
                                useController = false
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
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                if (!isMinimized) {

                    // Gesture surface intercepting taps & double-taps so user gets CricPlay custom controls instead of YouTube's web chrome
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(video.id, engineMode) {
                                detectTapGestures(
                                    onTap = { controlsVisible = !controlsVisible },
                                    onDoubleTap = { offset ->
                                        val isLeft = offset.x < size.width / 2f
                                        seekBySec(if (isLeft) -10 else 10)
                                    }
                                )
                            }
                    ) {
                        // Double-tap seek feedback pill
                        androidx.compose.animation.AnimatedVisibility(
                            visible = seekBurstLabel != null,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier.align(Alignment.Center)
                        ) {
                            Surface(
                                color = ObsidianBlack.copy(alpha = 0.85f),
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, FreshLime)
                            ) {
                                Text(
                                    text = seekBurstLabel.orEmpty(),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = FreshLime,
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                                )
                            }
                        }

                        // Custom CricPlay Player HUD
                        androidx.compose.animation.AnimatedVisibility(
                            visible = (controlsVisible || !isPlaying || isBuffering) && activeError == null,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                Color.Black.copy(alpha = 0.65f),
                                                Color.Black.copy(alpha = 0.25f),
                                                Color.Black.copy(alpha = 0.82f)
                                            )
                                        )
                                    )
                            ) {
                                // Fullscreen Top Header inside HUD
                                if (isFullscreen) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .align(Alignment.TopCenter)
                                            .padding(horizontal = 14.dp, vertical = 10.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Image(
                                                painter = painterResource(id = R.drawable.cricplay_logo),
                                                contentDescription = "CricPlay",
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier
                                                    .width(72.dp)
                                                    .height(24.dp)
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Text(
                                                text = resolvedTitle,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            IconButton(onClick = { isFullscreen = false }) {
                                                Icon(
                                                    imageVector = Icons.Filled.FullscreenExit,
                                                    contentDescription = "Exit Fullscreen",
                                                    tint = TextPrimary
                                                )
                                            }
                                            IconButton(onClick = onDismiss) {
                                                Icon(
                                                    imageVector = Icons.Filled.Close,
                                                    contentDescription = "Close Player",
                                                    tint = TextPrimary
                                                )
                                            }
                                        }
                                    }
                                }

                                // Center Transport Controls: -10s | Play/Pause | +10s
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                                    modifier = Modifier.align(Alignment.Center)
                                ) {
                                    IconButton(
                                        onClick = {
                                            controlsVisible = true
                                            seekBySec(-10)
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.5f))
                                            .testTag("yt_hud_replay10")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Replay10,
                                            contentDescription = "Rewind 10 seconds",
                                            tint = Color.White,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }

                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(58.dp)
                                            .clip(CircleShape)
                                            .background(FreshLime)
                                            .clickable {
                                                controlsVisible = true
                                                togglePlayPause()
                                            }
                                            .testTag("yt_hud_play_pause")
                                    ) {
                                        if (isBuffering || isExtracting) {
                                            CircularProgressIndicator(
                                                color = OnLimeDark,
                                                strokeWidth = 3.dp,
                                                modifier = Modifier.size(28.dp)
                                            )
                                        } else {
                                            Icon(
                                                imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                                contentDescription = if (isPlaying) "Pause" else "Play",
                                                tint = OnLimeDark,
                                                modifier = Modifier.size(32.dp)
                                            )
                                        }
                                    }

                                    IconButton(
                                        onClick = {
                                            controlsVisible = true
                                            seekBySec(10)
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.5f))
                                            .testTag("yt_hud_forward10")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Forward10,
                                            contentDescription = "Forward 10 seconds",
                                            tint = Color.White,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                }

                                // Bottom Scrubber & Speed / Fullscreen Controls
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .align(Alignment.BottomCenter)
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    if (!video.isLive && durationSec > 0f) {
                                        val displayedPos = if (isUserSeeking) seekPreviewSec else currentPosSec
                                        Slider(
                                            value = displayedPos.coerceIn(0f, durationSec),
                                            onValueChange = { newVal ->
                                                isUserSeeking = true
                                                seekPreviewSec = newVal
                                            },
                                            onValueChangeFinished = {
                                                isUserSeeking = false
                                                seekToSec(seekPreviewSec)
                                            },
                                            valueRange = 0f..durationSec,
                                            colors = SliderDefaults.colors(
                                                thumbColor = FreshLime,
                                                activeTrackColor = FreshLime,
                                                inactiveTrackColor = Color.White.copy(alpha = 0.30f)
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(26.dp)
                                                .testTag("yt_hud_seekbar")
                                        )
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        if (video.isLive) {
                                            Surface(
                                                color = LiveCrimson,
                                                shape = RoundedCornerShape(4.dp)
                                            ) {
                                                Text(
                                                    text = "LIVE",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = Color.White,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                )
                                            }
                                        } else {
                                            val displayedPos = if (isUserSeeking) seekPreviewSec else currentPosSec
                                            val timeText = "${formatPlayerTime(displayedPos.toLong())} / ${formatPlayerTime(durationSec.toLong())}"
                                            Text(
                                                text = timeText,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color.White
                                            )
                                        }

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Surface(
                                                color = Color.Black.copy(alpha = 0.55f),
                                                shape = RoundedCornerShape(50),
                                                border = BorderStroke(1.dp, FreshLime.copy(alpha = 0.5f)),
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(50))
                                                    .clickable {
                                                        controlsVisible = true
                                                        cycleSpeed()
                                                    }
                                                    .testTag("yt_hud_speed")
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Speed,
                                                        contentDescription = "Playback Speed",
                                                        tint = FreshLime,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    val speedLabel = if (playbackRate == 1f) "1x" else "${playbackRate}x"
                                                    Text(
                                                        text = speedLabel,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color.White
                                                    )
                                                }
                                            }

                                            IconButton(
                                                onClick = { isFullscreen = !isFullscreen },
                                                modifier = Modifier.testTag("yt_hud_fullscreen")
                                            ) {
                                                Icon(
                                                    imageVector = if (isFullscreen) {
                                                        Icons.Filled.FullscreenExit
                                                    } else {
                                                        Icons.Filled.Fullscreen
                                                    },
                                                    contentDescription = if (isFullscreen) "Exit Fullscreen" else "Fullscreen",
                                                    tint = Color.White
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Error Overlay
                    if (activeError != null) {
                        val isBotError = !useEmbedEngine && (
                            YouTubeRepository.isBotVerificationError(activeError) ||
                                activeError.contains("unavailable", ignoreCase = true) ||
                                activeError.contains("403", ignoreCase = true)
                            )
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
                                    text = if (isBotError) {
                                        "YouTube requested browser verification ($activeError). Verify once or switch engine."
                                    } else {
                                        activeError
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary,
                                    textAlign = TextAlign.Center,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.horizontalScroll(rememberScrollState())
                                ) {
                                    Button(
                                        onClick = {
                                            isBuffering = true
                                            if (useEmbedEngine) {
                                                embedErrorMsg = null
                                                embedNonce++
                                            } else {
                                                extractError = null
                                                exoError = null
                                                extractWithRelayOnly = false
                                                relayFallbackAttempted = false
                                                useHttp1Fallback = false
                                                extractNonce++
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = FreshLime,
                                            contentColor = OnLimeDark
                                        ),
                                        modifier = Modifier.testTag("yt_retry_stream_button")
                                    ) {
                                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Retry")
                                    }
                                    if (isBotError) {
                                        OutlinedButton(
                                            onClick = { showVerifyDialog = true },
                                            border = BorderStroke(1.dp, FreshLime),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = FreshLime),
                                            modifier = Modifier.testTag("yt_verify_button")
                                        ) {
                                            Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Verify")
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            runCatching {
                                                val intent = Intent(
                                                    Intent.ACTION_VIEW,
                                                    Uri.parse("https://www.youtube.com/watch?v=${video.id}")
                                                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                                                appContext.startActivity(intent)
                                            }
                                        },
                                        border = BorderStroke(1.dp, OutlinePitch),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
                                        modifier = Modifier.testTag("yt_error_open_external")
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text("YouTube")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Engine Switcher & Native Quality Selector Strip
            if (!isMinimized && !isFullscreen) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        YtPlayerEngine.entries.forEach { mode ->
                            val selected = engineMode == mode
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    if (engineMode != mode) {
                                        isBuffering = true
                                        embedErrorMsg = null
                                        extractError = null
                                        exoError = null
                                        engineMode = mode
                                        if (mode != YtPlayerEngine.EXOPLAYER) {
                                            embedNonce++
                                        }
                                    }
                                },
                                leadingIcon = if (selected) {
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
                                        text = mode.chipLabel,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                shape = RoundedCornerShape(50),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = OutlinePitch,
                                    selectedBorderColor = FreshLime
                                ),
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = DeepPitchSurface,
                                    labelColor = TextSecondary,
                                    selectedContainerColor = LimeContainer,
                                    selectedLabelColor = FreshLime,
                                    selectedLeadingIconColor = FreshLime
                                ),
                                modifier = Modifier.testTag("yt_engine_${mode.name.lowercase()}")
                            )
                        }

                        if (engineMode == YtPlayerEngine.EXOPLAYER && streamOptions.size > 1) {
                            streamOptions.forEach { option ->
                                val isSelected = option.url == activeOption?.url
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        if (!isSelected) {
                                            exoError = null
                                            isBuffering = true
                                            selectedOption = option
                                        }
                                    },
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
                                        borderColor = FreshLime.copy(alpha = 0.45f),
                                        selectedBorderColor = FreshLime
                                    ),
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = DeepPitchSurface,
                                        labelColor = TextPrimary,
                                        selectedContainerColor = LimeContainer,
                                        selectedLabelColor = FreshLime
                                    ),
                                    modifier = Modifier.testTag("yt_quality_${option.label}")
                                )
                            }
                        }
                    }

                    val upNext = remember(relatedVideos, video.id) {
                        relatedVideos.filter { it.id != video.id }.distinctBy { it.id }
                    }

                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        val relatedColumns = if (maxWidth >= 840.dp) 2 else 1
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(relatedColumns),
                            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 24.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            item(span = { GridItemSpan(relatedColumns) }, key = "yt_info_card") {
                                val ytWatchUrl = "https://www.youtube.com/watch?v=${video.id}"
                                val viewsText = YouTubeRepository.formatViewCount(video.views)
                                val statLine = listOf(viewsText, video.publishedText)
                                    .filter { it.isNotBlank() }
                                    .joinToString(" · ")

                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Surface(
                                            color = LimeContainer,
                                            shape = RoundedCornerShape(50),
                                            border = BorderStroke(1.dp, FreshLime.copy(alpha = 0.5f))
                                        ) {
                                            Text(
                                                text = when (engineMode) {
                                                    YtPlayerEngine.EMBED -> "CRICPLAY CUSTOM PLAYER • EMBED"
                                                    YtPlayerEngine.EMBED_NOCOOKIE -> "CRICPLAY CUSTOM PLAYER • NO-COOKIE"
                                                    YtPlayerEngine.EXOPLAYER -> {
                                                        if (activeOption != null) {
                                                            "CRICPLAY NATIVE • ${activeOption.label.uppercase()}"
                                                        } else {
                                                            "CRICPLAY NATIVE HD"
                                                        }
                                                    }
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = FreshLime,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                        if (video.isLive) {
                                            Surface(
                                                color = LiveCrimson,
                                                shape = RoundedCornerShape(4.dp)
                                            ) {
                                                Text(
                                                    text = "LIVE",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }

                                    Text(
                                        text = resolvedTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimary
                                    )

                                    if (statLine.isNotEmpty()) {
                                        Text(
                                            text = statLine,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary
                                        )
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.padding(top = 2.dp)
                                    ) {
                                        ChannelInitialAvatar(
                                            channelName = resolvedChannel,
                                            size = 38.dp
                                        )
                                        Text(
                                            text = resolvedChannel,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Surface(
                                            color = FreshLime,
                                            shape = RoundedCornerShape(50),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .clickable { onMinimize() }
                                                .testTag("yt_action_float")
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.PictureInPictureAlt,
                                                    contentDescription = null,
                                                    tint = OnLimeDark,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = "Float Play",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = OnLimeDark
                                                )
                                            }
                                        }

                                        if (onToggleFavorite != null) {
                                            Surface(
                                                color = if (isFavorite) LimeContainer else DeepPitchSurface,
                                                shape = RoundedCornerShape(50),
                                                border = BorderStroke(
                                                    1.dp,
                                                    if (isFavorite) FreshLime else OutlinePitch
                                                ),
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(50))
                                                    .clickable(onClick = onToggleFavorite)
                                                    .testTag("yt_action_favorite")
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                                        contentDescription = null,
                                                        tint = if (isFavorite) FreshLime else TextPrimary,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = if (isFavorite) "Saved" else "Save",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = if (isFavorite) FreshLime else TextPrimary
                                                    )
                                                }
                                            }
                                        }

                                        if (onDownloadVideo != null && !video.isLive) {
                                            Surface(
                                                color = DeepPitchSurface,
                                                shape = RoundedCornerShape(50),
                                                border = BorderStroke(1.dp, FreshLime.copy(alpha = 0.65f)),
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(50))
                                                    .clickable(onClick = onDownloadVideo)
                                                    .testTag("yt_action_download")
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Download,
                                                        contentDescription = null,
                                                        tint = FreshLime,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = "Download",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = FreshLime
                                                    )
                                                }
                                            }
                                        }

                                        Surface(
                                            color = DeepPitchSurface,
                                            shape = RoundedCornerShape(50),
                                            border = BorderStroke(1.dp, OutlinePitch),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .clickable {
                                                    runCatching {
                                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                            type = "text/plain"
                                                            putExtra(Intent.EXTRA_SUBJECT, resolvedTitle)
                                                            putExtra(Intent.EXTRA_TEXT, "$resolvedTitle\n$ytWatchUrl")
                                                        }
                                                        val chooser = Intent.createChooser(shareIntent, "Share Video").apply {
                                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                        }
                                                        appContext.startActivity(chooser)
                                                    }
                                                }
                                                .testTag("yt_action_share")
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Share,
                                                    contentDescription = null,
                                                    tint = TextPrimary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = "Share",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = TextPrimary
                                                )
                                            }
                                        }

                                        Surface(
                                            color = DeepPitchSurface,
                                            shape = RoundedCornerShape(50),
                                            border = BorderStroke(1.dp, OutlinePitch),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .clickable {
                                                    runCatching {
                                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(ytWatchUrl)).apply {
                                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                        }
                                                        appContext.startActivity(intent)
                                                    }
                                                }
                                                .testTag("yt_action_open_youtube")
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                                    contentDescription = null,
                                                    tint = TextPrimary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = "Open in YouTube",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = TextPrimary
                                                )
                                            }
                                        }
                                    }

                                    if (video.description.isNotBlank()) {
                                        Surface(
                                            color = DeepPitchSurface,
                                            shape = RoundedCornerShape(14.dp),
                                            border = BorderStroke(1.dp, OutlinePitch),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .clickable { descExpanded = !descExpanded }
                                                .testTag("yt_description_card")
                                        ) {
                                            Column(modifier = Modifier.padding(12.dp)) {
                                                Text(
                                                    text = video.description,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = TextSecondary,
                                                    maxLines = if (descExpanded) Int.MAX_VALUE else 3,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Spacer(modifier = Modifier.height(6.dp))
                                                Text(
                                                    text = if (descExpanded) "Show less" else "Show more",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = FreshLime
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (upNext.isNotEmpty()) {
                                item(span = { GridItemSpan(relatedColumns) }, key = "yt_up_next_header") {
                                    Text(
                                        text = "Up Next",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimary,
                                        modifier = Modifier.padding(top = 6.dp)
                                    )
                                }
                                items(upNext, key = { it.id }) { item ->
                                    YouTubeRelatedRowCard(
                                        video = item,
                                        onClick = { onSelectVideo(item) }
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
private fun YouTubeRelatedRowCard(
    video: YtVideoItem,
    onClick: () -> Unit
) {
    val durationLabel = remember(video.durationSec) {
        YouTubeRepository.formatDuration(video.durationSec)
    }
    val viewsLabel = remember(video.views) {
        YouTubeRepository.formatViewCount(video.views)
    }
    val statLine = remember(viewsLabel, video.publishedText) {
        listOf(viewsLabel, video.publishedText)
            .filter { it.isNotBlank() }
            .joinToString(" · ")
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp)
            .testTag("youtube_related_${video.id}"),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .width(152.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(10.dp))
                .background(ElevatedPitchSurface)
        ) {
            CricPlayAsyncImage(
                imageUrl = video.thumb,
                fallbackUrl = YouTubeRepository.fallbackThumbUrl(video.id),
                contentDescription = video.title,
                contentScale = ContentScale.Crop,
                fallbackLogoPadding = 14.dp,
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
                    Text(
                        text = "LIVE",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            } else if (durationLabel.isNotEmpty()) {
                Surface(
                    color = Color.Black.copy(alpha = 0.84f),
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(5.dp)
                ) {
                    Text(
                        text = durationLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(top = 2.dp)
        ) {
            Text(
                text = video.title,
                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 16.sp),
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = video.channel.ifBlank { "YouTube" },
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (statLine.isNotEmpty()) {
                Text(
                    text = statLine,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = TextSecondary.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun YouTubeMiniPlayer(
    video: YtVideoItem,
    onExpand: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isPlaying by YouTubePlaybackStateHolder.isPlaying.collectAsStateWithLifecycle()

    Surface(
        color = DeepPitchSurface,
        tonalElevation = 6.dp,
        border = BorderStroke(1.dp, FreshLime.copy(alpha = 0.4f)),
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onExpand)
            .testTag("youtube_mini_player")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(72.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(ElevatedPitchSurface)
            ) {
                CricPlayAsyncImage(
                    imageUrl = video.thumb,
                    fallbackUrl = YouTubeRepository.fallbackThumbUrl(video.id),
                    contentDescription = video.title,
                    contentScale = ContentScale.Crop,
                    fallbackLogoPadding = 8.dp,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${video.channel.ifBlank { "YouTube" }} • ${if (isPlaying) "Background Play" else "Paused"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = FreshLime,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = { YouTubeBackgroundBridge.onTogglePlayPauseRequested?.invoke() },
                modifier = Modifier.testTag("youtube_mini_play_pause")
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (isPlaying) "Pause YouTube" else "Play YouTube",
                    tint = FreshLime
                )
            }
            IconButton(
                onClick = onExpand,
                modifier = Modifier.testTag("youtube_mini_expand")
            ) {
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowUp,
                    contentDescription = "Expand YouTube Player",
                    tint = TextPrimary
                )
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("youtube_mini_close")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Close YouTube Player",
                    tint = TextSecondary
                )
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun YouTubeVerifyDialog(
    onVerified: () -> Unit,
    onDismiss: () -> Unit
) {
    var verifyCompleted by remember { mutableStateOf(false) }
    var rendererCrashed by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            PlaybackEnvironment.safeDestroyWebView(webViewRef)
            webViewRef = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = DeepPitchSurface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, OutlinePitch),
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 24.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Verify YouTube Session",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Sign in once with Google to bypass bot check",
                            style = MaterialTheme.typography.labelSmall,
                            color = FreshLime
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = {
                                runCatching { CookieManager.getInstance().flush() }
                                onVerified()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = FreshLime,
                                contentColor = OnLimeDark
                            )
                        ) {
                            Text("Done")
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Close Verification",
                                tint = TextPrimary
                            )
                        }
                    }
                }

                if (rendererCrashed) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "Browser verification renderer unavailable on this device. Tap Retry Stream to play via mirror servers.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Button(
                                onClick = onVerified,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = FreshLime,
                                    contentColor = OnLimeDark
                                )
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Retry Stream")
                            }
                        }
                    }
                } else {
                    AndroidView(
                        factory = { ctx ->
                            runCatching {
                                YouTubeRepository.markWebViewSessionActive()
                                WebView(ctx).apply {
                                    webViewRef = this
                                    PlaybackEnvironment.configureSafeWebView(
                                        webView = this,
                                        userAgent = HttpClientProvider.DEFAULT_USER_AGENT,
                                        mediaPlaybackRequiresUserGesture = true,
                                        forceSoftwareLayerOnEmulator = true
                                    )
                                    webChromeClient = object : WebChromeClient() {
                                        override fun onPermissionRequest(request: PermissionRequest?) {
                                            runCatching { request?.deny() }
                                        }
                                    }
                                    webViewClient = object : WebViewClient() {
                                        override fun onPageFinished(view: WebView?, url: String?) {
                                            super.onPageFinished(view, url)
                                            val currentUrl = url.orEmpty()
                                            if (!verifyCompleted &&
                                                (currentUrl.startsWith("https://m.youtube.com") ||
                                                    currentUrl.startsWith("https://www.youtube.com")) &&
                                                YouTubeRepository.hasYouTubeSessionCookie()
                                            ) {
                                                verifyCompleted = true
                                                runCatching { CookieManager.getInstance().flush() }
                                                onVerified()
                                            }
                                        }

                                        override fun onRenderProcessGone(
                                            view: WebView?,
                                            detail: RenderProcessGoneDetail?
                                        ): Boolean {
                                            PlaybackEnvironment.safeDestroyWebView(view)
                                            webViewRef = null
                                            rendererCrashed = true
                                            return true
                                        }
                                    }
                                    loadUrl(
                                        "https://accounts.google.com/ServiceLogin?service=youtube&continue=https%3A%2F%2Fm.youtube.com%2F"
                                    )
                                }
                            }.getOrElse {
                                rendererCrashed = true
                                FrameLayout(ctx).apply { setBackgroundColor(AndroidColor.BLACK) }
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                }
            }
        }
    }
}
