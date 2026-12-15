package com.example.ui.player

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import com.example.ui.theme.DeepPitchSurface
import com.example.ui.theme.FreshLime
import com.example.ui.theme.LimeContainer
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OnLimeDark
import com.example.ui.theme.OutlinePitch
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarmGold
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

internal data class AudioTrackOption(
    val id: String,
    val label: String,
    val groupIndex: Int,
    val trackIndex: Int
)

@OptIn(UnstableApi::class)
internal enum class VideoResizePreset(val mode: Int, val label: String) {
    FIT(AspectRatioFrameLayout.RESIZE_MODE_FIT, "Fit"),
    FILL(AspectRatioFrameLayout.RESIZE_MODE_FILL, "Stretch"),
    ZOOM(AspectRatioFrameLayout.RESIZE_MODE_ZOOM, "Crop")
}

private val VLC_SPEED_STEPS = listOf(1.0f, 1.25f, 1.5f, 2.0f, 0.75f)

@OptIn(UnstableApi::class)
@Composable
internal fun VlcPlayerControllerOverlay(
    exoPlayer: ExoPlayer,
    sourceUrl: String,
    isFullscreen: Boolean,
    resizePreset: VideoResizePreset,
    audioTracks: List<AudioTrackOption>,
    selectedAudioTrack: AudioTrackOption?,
    onToggleFullscreen: () -> Unit,
    onCycleResizePreset: () -> Unit,
    onSelectAudioTrack: (AudioTrackOption) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var controlsVisible by remember { mutableStateOf(true) }
    var isLocked by remember { mutableStateOf(false) }
    var isPlaying by remember(exoPlayer) { mutableStateOf(exoPlayer.playWhenReady) }
    var currentPosMs by remember(exoPlayer) { mutableLongStateOf(0L) }
    var durationMs by remember(exoPlayer) { mutableLongStateOf(0L) }
    var bufferedPosMs by remember(exoPlayer) { mutableLongStateOf(0L) }

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPreviewMs by remember { mutableLongStateOf(0L) }

    var swipeSeeking by remember { mutableStateOf(false) }
    var swipeStartPosMs by remember { mutableLongStateOf(0L) }
    var swipeDeltaMs by remember { mutableLongStateOf(0L) }
    var viewportWidthPx by remember { mutableIntStateOf(1080) }

    var doubleTapIndicator by remember { mutableStateOf<Pair<Boolean, Int>?>(null) } // forward?, nonce
    var speedIndex by remember(exoPlayer) { mutableIntStateOf(0) }
    var showAudioMenu by remember { mutableStateOf(false) }
    var userInteractionTick by remember { mutableIntStateOf(0) }

    // Poll ExoPlayer playback position smoothly for responsive scrubber
    LaunchedEffect(exoPlayer) {
        while (true) {
            isPlaying = exoPlayer.isPlaying || (exoPlayer.playWhenReady && exoPlayer.playbackState == Player.STATE_BUFFERING)
            val d = exoPlayer.duration.takeIf { it > 0L && it != androidx.media3.common.C.TIME_UNSET } ?: 0L
            if (d > 0L) durationMs = d
            if (!isScrubbing && !swipeSeeking) {
                currentPosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            }
            bufferedPosMs = exoPlayer.bufferedPosition.coerceAtLeast(0L)
            delay(250L)
        }
    }

    // Auto-hide controls after inactivity while playing
    LaunchedEffect(controlsVisible, isPlaying, isScrubbing, swipeSeeking, showAudioMenu, userInteractionTick) {
        if (controlsVisible && isPlaying && !isScrubbing && !swipeSeeking && !showAudioMenu) {
            delay(3_600L)
            controlsVisible = false
        }
    }

    // Clear double-tap ripple pill quickly
    LaunchedEffect(doubleTapIndicator) {
        if (doubleTapIndicator != null) {
            delay(650L)
            doubleTapIndicator = null
        }
    }

    fun seekByDelta(deltaMs: Long) {
        val dur = durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
        val target = (exoPlayer.currentPosition + deltaMs).coerceIn(0L, dur)
        exoPlayer.seekTo(target)
        currentPosMs = target
        userInteractionTick++
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { viewportWidthPx = it.width.coerceAtLeast(1) }
            .pointerInput(isLocked, durationMs) {
                detectTapGestures(
                    onTap = {
                        controlsVisible = !controlsVisible
                        if (!controlsVisible) showAudioMenu = false
                        userInteractionTick++
                    },
                    onDoubleTap = { offset ->
                        if (isLocked) return@detectTapGestures
                        val isRightSide = offset.x >= size.width / 2f
                        val delta = if (isRightSide) 10_000L else -10_000L
                        seekByDelta(delta)
                        doubleTapIndicator = isRightSide to ((doubleTapIndicator?.second ?: 0) + 1)
                    }
                )
            }
            .pointerInput(isLocked, durationMs, viewportWidthPx) {
                if (!isLocked) {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            if (durationMs > 0L) {
                                swipeSeeking = true
                                swipeStartPosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                                swipeDeltaMs = 0L
                                controlsVisible = true
                            }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            if (swipeSeeking && durationMs > 0L) {
                                change.consume()
                                // Full-width swipe covers 120 seconds (or full duration if shorter)
                                val spanMs = minOf(120_000L, maxOf(30_000L, durationMs / 4L))
                                val deltaStep = ((dragAmount / viewportWidthPx.toFloat()) * spanMs).roundToLong()
                                val rawNext = swipeStartPosMs + swipeDeltaMs + deltaStep
                                val clamped = rawNext.coerceIn(0L, durationMs)
                                swipeDeltaMs = clamped - swipeStartPosMs
                            }
                        },
                        onDragEnd = {
                            if (swipeSeeking && durationMs > 0L) {
                                val target = (swipeStartPosMs + swipeDeltaMs).coerceIn(0L, durationMs)
                                exoPlayer.seekTo(target)
                                currentPosMs = target
                            }
                            swipeSeeking = false
                            swipeDeltaMs = 0L
                            userInteractionTick++
                        },
                        onDragCancel = {
                            swipeSeeking = false
                            swipeDeltaMs = 0L
                        }
                    )
                }
            }
    ) {
        // Horizontal Swipe Seek Preview HUD (just like VLC)
        AnimatedVisibility(
            visible = swipeSeeking && durationMs > 0L,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            val previewTarget = (swipeStartPosMs + swipeDeltaMs).coerceIn(0L, durationMs)
            val sign = if (swipeDeltaMs >= 0L) "+" else "-"
            Surface(
                color = ObsidianBlack.copy(alpha = 0.86f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, FreshLime.copy(alpha = 0.7f))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
                ) {
                    Icon(
                        imageVector = if (swipeDeltaMs >= 0L) Icons.Filled.FastForward else Icons.Filled.FastRewind,
                        contentDescription = null,
                        tint = FreshLime,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = "$sign${formatMediaTimeMs(abs(swipeDeltaMs))}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = FreshLime
                        )
                        Text(
                            text = "${formatMediaTimeMs(previewTarget)} / ${formatMediaTimeMs(durationMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextPrimary
                        )
                    }
                }
            }
        }

        // Double-Tap -10s / +10s Visual Pill
        AnimatedVisibility(
            visible = doubleTapIndicator != null && !swipeSeeking,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(if (doubleTapIndicator?.first == true) Alignment.CenterEnd else Alignment.CenterStart)
                .padding(horizontal = 28.dp)
        ) {
            val isFwd = doubleTapIndicator?.first == true
            Surface(
                color = ObsidianBlack.copy(alpha = 0.78f),
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, FreshLime.copy(alpha = 0.6f))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = if (isFwd) Icons.Filled.Forward10 else Icons.Filled.Replay10,
                        contentDescription = null,
                        tint = FreshLime,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isFwd) "+10s" else "-10s",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = TextPrimary
                    )
                }
            }
        }

        // Locked Minimal Unlock Button
        AnimatedVisibility(
            visible = isLocked && controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 14.dp)
        ) {
            Surface(
                color = ObsidianBlack.copy(alpha = 0.8f),
                shape = CircleShape,
                border = BorderStroke(1.dp, FreshLime)
            ) {
                IconButton(
                    onClick = {
                        isLocked = false
                        userInteractionTick++
                    },
                    modifier = Modifier.testTag("vlc_unlock_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = "Unlock Player Controls",
                        tint = FreshLime
                    )
                }
            }
        }

        // Full VLC-Style Controller HUD
        AnimatedVisibility(
            visible = controlsVisible && !isLocked,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.55f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.78f)
                            )
                        )
                    )
            ) {
                // Top Floating Quick Bar (Lock, Resize Mode, Speed, Audio Track, External VLC)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    VlcTinyHudChip(
                        icon = Icons.Filled.LockOpen,
                        label = "Lock",
                        onClick = {
                            isLocked = true
                            showAudioMenu = false
                        },
                        testTag = "vlc_lock_button"
                    )
                    VlcTinyHudChip(
                        icon = Icons.Filled.Speed,
                        label = "${formatSpeedLabel(VLC_SPEED_STEPS[speedIndex])}x",
                        highlighted = speedIndex != 0,
                        onClick = {
                            speedIndex = (speedIndex + 1) % VLC_SPEED_STEPS.size
                            exoPlayer.setPlaybackSpeed(VLC_SPEED_STEPS[speedIndex])
                            userInteractionTick++
                        },
                        testTag = "vlc_speed_button"
                    )
                    VlcTinyHudChip(
                        icon = Icons.Filled.AspectRatio,
                        label = resizePreset.label,
                        highlighted = resizePreset != VideoResizePreset.FIT,
                        onClick = {
                            onCycleResizePreset()
                            userInteractionTick++
                        },
                        testTag = "vlc_aspect_button"
                    )
                    if (audioTracks.size > 1) {
                        VlcTinyHudChip(
                            icon = Icons.Filled.Audiotrack,
                            label = selectedAudioTrack?.label ?: "Audio",
                            highlighted = true,
                            onClick = {
                                showAudioMenu = !showAudioMenu
                                userInteractionTick++
                            },
                            testTag = "vlc_audio_track_button"
                        )
                    }
                    VlcTinyHudChip(
                        icon = Icons.AutoMirrored.Filled.OpenInNew,
                        label = "VLC",
                        onClick = {
                            launchExternalVideoPlayer(context, sourceUrl)
                        },
                        testTag = "vlc_external_player_button"
                    )
                }

                // Inline Audio Track Selector Popover (Dual Audio MKVs)
                if (showAudioMenu && audioTracks.isNotEmpty()) {
                    Surface(
                        color = DeepPitchSurface.copy(alpha = 0.96f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, FreshLime.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 12.dp, top = 52.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Audio Track",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = WarmGold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                            audioTracks.forEach { track ->
                                val selected = selectedAudioTrack?.id == track.id
                                Surface(
                                    color = if (selected) LimeContainer else Color.Transparent,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            onSelectAudioTrack(track)
                                            showAudioMenu = false
                                            userInteractionTick++
                                        }
                                ) {
                                    Text(
                                        text = track.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) FreshLime else TextPrimary,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Center Transport Buttons: -10s, Play/Pause, +10s
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    IconButton(
                        onClick = { seekByDelta(-10_000L) },
                        modifier = Modifier
                            .size(48.dp)
                            .background(ObsidianBlack.copy(alpha = 0.6f), CircleShape)
                            .testTag("vlc_rewind_10")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Replay10,
                            contentDescription = "Rewind 10 seconds",
                            tint = TextPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            if (exoPlayer.isPlaying || exoPlayer.playWhenReady) {
                                exoPlayer.playWhenReady = false
                                exoPlayer.pause()
                                isPlaying = false
                            } else {
                                if (exoPlayer.playbackState == Player.STATE_ENDED) {
                                    exoPlayer.seekTo(0L)
                                }
                                exoPlayer.playWhenReady = true
                                exoPlayer.play()
                                isPlaying = true
                            }
                            userInteractionTick++
                        },
                        modifier = Modifier
                            .size(58.dp)
                            .background(FreshLime, CircleShape)
                            .testTag("vlc_play_pause")
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = OnLimeDark,
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    IconButton(
                        onClick = { seekByDelta(10_000L) },
                        modifier = Modifier
                            .size(48.dp)
                            .background(ObsidianBlack.copy(alpha = 0.6f), CircleShape)
                            .testTag("vlc_forward_10")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Forward10,
                            contentDescription = "Forward 10 seconds",
                            tint = TextPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                // Bottom Scrubber Timeline + Time Labels + Fullscreen
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    val displayedPosMs = if (isScrubbing) scrubPreviewMs else currentPosMs
                    val maxDur = durationMs.coerceAtLeast(1L)
                    var sliderFraction by remember { mutableFloatStateOf(0f) }
                    val effectiveFraction = if (isScrubbing) {
                        sliderFraction
                    } else if (durationMs > 0L) {
                        (displayedPosMs.toFloat() / maxDur.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }

                    Slider(
                        value = effectiveFraction,
                        onValueChange = { fraction ->
                            if (durationMs > 0L) {
                                isScrubbing = true
                                sliderFraction = fraction.coerceIn(0f, 1f)
                                scrubPreviewMs = (sliderFraction * durationMs.toFloat()).roundToLong()
                                userInteractionTick++
                            }
                        },
                        onValueChangeFinished = {
                            if (durationMs > 0L && isScrubbing) {
                                val target = (sliderFraction * durationMs.toFloat()).roundToLong().coerceIn(0L, durationMs)
                                exoPlayer.seekTo(target)
                                currentPosMs = target
                            }
                            isScrubbing = false
                            userInteractionTick++
                        },
                        enabled = durationMs > 0L,
                        colors = SliderDefaults.colors(
                            thumbColor = FreshLime,
                            activeTrackColor = FreshLime,
                            inactiveTrackColor = OutlinePitch.copy(alpha = 0.85f),
                            disabledThumbColor = TextSecondary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(30.dp)
                            .testTag("vlc_seek_slider")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (durationMs > 0L) {
                                "${formatMediaTimeMs(displayedPosMs)} / ${formatMediaTimeMs(durationMs)}"
                            } else {
                                "${formatMediaTimeMs(displayedPosMs)} • LIVE"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        IconButton(
                            onClick = onToggleFullscreen,
                            modifier = Modifier
                                .size(38.dp)
                                .testTag("vlc_fullscreen_toggle")
                        ) {
                            Icon(
                                imageVector = if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                                contentDescription = if (isFullscreen) "Exit Fullscreen" else "Fullscreen",
                                tint = FreshLime
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VlcTinyHudChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    highlighted: Boolean = false,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        color = if (highlighted) LimeContainer.copy(alpha = 0.9f) else ObsidianBlack.copy(alpha = 0.72f),
        shape = RoundedCornerShape(50),
        border = BorderStroke(
            1.dp,
            if (highlighted) FreshLime else OutlinePitch.copy(alpha = 0.7f)
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (highlighted) FreshLime else TextPrimary,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                fontWeight = FontWeight.Bold,
                color = if (highlighted) FreshLime else TextPrimary
            )
        }
    }
}

internal fun formatMediaTimeMs(millis: Long): String {
    val totalSec = (millis / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%02d:%02d", m, s)
    }
}

private fun launchExternalVideoPlayer(context: Context, rawUrl: String) {
    val cleanUrl = rawUrl.substringBefore('|').trim()
    if (cleanUrl.isBlank()) return
    runCatching {
        val uri = if (cleanUrl.startsWith("file://", true) || cleanUrl.startsWith("/")) {
            val filePath = if (cleanUrl.startsWith("file://", true)) {
                Uri.parse(cleanUrl).path ?: return
            } else {
                cleanUrl
            }
            val file = File(filePath)
            if (!file.exists()) return
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } else {
            Uri.parse(cleanUrl)
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "video/*")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Play with VLC / External Player"))
    }
}
