package com.example.ui.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.model.MusicTrack
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class MusicPlayerUiState(
    val queue: List<MusicTrack> = emptyList(),
    val currentTrack: MusicTrack? = null,
    val currentIndex: Int = 0,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_ALL,
    val errorMessage: String? = null
)

class MusicPlaybackController(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _uiState = MutableStateFlow(MusicPlayerUiState())
    val uiState: StateFlow<MusicPlayerUiState> = _uiState.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var progressJob: Job? = null
    private var pendingPlayRequest: PendingPlayRequest? = null

    private data class PendingPlayRequest(
        val queue: List<MusicTrack>,
        val startIndex: Int,
        val shuffle: Boolean
    )

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _uiState.update { state ->
                state.copy(
                    isPlaying = isPlaying,
                    errorMessage = if (isPlaying) null else state.errorMessage
                )
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val activeController = controller
            _uiState.update { state ->
                val resolvedDuration = activeController?.duration?.takeIf { it > 0L }
                    ?: state.currentTrack?.durationSeconds?.takeIf { it > 0 }?.let { it * 1000L }
                    ?: state.durationMs
                state.copy(
                    isBuffering = playbackState == Player.STATE_BUFFERING,
                    durationMs = resolvedDuration,
                    errorMessage = if (playbackState == Player.STATE_READY) null else state.errorMessage
                )
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            syncCurrentTrackFromController()
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            _uiState.update { it.copy(playbackSpeed = playbackParameters.speed) }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _uiState.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            _uiState.update { it.copy(repeatMode = repeatMode) }
        }

        override fun onPlayerError(error: PlaybackException) {
            val detail = error.cause?.localizedMessage?.takeIf { it.isNotBlank() }
            _uiState.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = detail ?: "Unable to play this track"
                )
            }
        }
    }

    private fun ensureConnected() {
        if (controller != null || controllerFuture != null) return

        val future = runCatching {
            val token = SessionToken(
                appContext,
                ComponentName(appContext, CricPlayMusicService::class.java)
            )
            MediaController.Builder(appContext, token).buildAsync()
        }.getOrElse {
            _uiState.update {
                it.copy(isBuffering = false, errorMessage = "Could not start background audio service")
            }
            return
        }
        controllerFuture = future
        future.addListener(
            {
                runCatching { future.get() }
                    .onSuccess { mediaController ->
                        controller = mediaController
                        mediaController.addListener(playerListener)
                        startProgressTicker()
                        val pending = pendingPlayRequest
                        pendingPlayRequest = null
                        if (pending != null) {
                            applyQueueToController(
                                mediaController,
                                pending.queue,
                                pending.startIndex,
                                pending.shuffle
                            )
                        } else {
                            syncCurrentTrackFromController()
                        }
                    }
                    .onFailure {
                        controllerFuture = null
                        _uiState.update {
                            it.copy(errorMessage = "Could not start background audio service")
                        }
                    }
            },
            ContextCompat.getMainExecutor(appContext)
        )
    }

    fun playTrack(track: MusicTrack, queue: List<MusicTrack>) {
        val effectiveQueue = if (queue.any { it.id == track.id }) {
            queue
        } else {
            listOf(track) + queue
        }
        val startIndex = effectiveQueue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        playQueue(effectiveQueue, startIndex = startIndex, shuffle = false)
    }

    fun playQueue(tracks: List<MusicTrack>, startIndex: Int = 0, shuffle: Boolean = false) {
        if (tracks.isEmpty()) return
        val safeIndex = startIndex.coerceIn(0, tracks.lastIndex)
        val selected = tracks[safeIndex]

        _uiState.update {
            it.copy(
                queue = tracks,
                currentTrack = selected,
                currentIndex = safeIndex,
                isPlaying = true,
                isBuffering = true,
                positionMs = 0L,
                durationMs = (selected.durationSeconds * 1000L).coerceAtLeast(0L),
                shuffleEnabled = shuffle,
                errorMessage = null
            )
        }

        val activeController = controller
        if (activeController != null) {
            applyQueueToController(activeController, tracks, safeIndex, shuffle)
        } else {
            pendingPlayRequest = PendingPlayRequest(tracks, safeIndex, shuffle)
            ensureConnected()
        }
    }

    private fun applyQueueToController(
        mediaController: MediaController,
        tracks: List<MusicTrack>,
        startIndex: Int,
        shuffle: Boolean
    ) {
        val mediaItems = tracks.map { track ->
            val metadata = MediaMetadata.Builder()
                .setTitle(track.title)
                .setArtist(track.artist)
                .setAlbumTitle(track.album.ifBlank { "CricPlay Music" })
                .setArtworkUri(track.imageUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse))
                .build()
            MediaItem.Builder()
                .setMediaId(track.id)
                .setUri(Uri.parse(track.audioUrl))
                .setMediaMetadata(metadata)
                .build()
        }
        mediaController.repeatMode = _uiState.value.repeatMode
        mediaController.shuffleModeEnabled = shuffle
        mediaController.setPlaybackSpeed(_uiState.value.playbackSpeed)
        mediaController.setMediaItems(mediaItems, startIndex, 0L)
        mediaController.prepare()
        mediaController.play()
        startProgressTicker()
    }

    fun togglePlayPause() {
        val activeController = controller ?: return
        if (_uiState.value.errorMessage != null) {
            _uiState.update { it.copy(errorMessage = null, isBuffering = true) }
            activeController.prepare()
            activeController.play()
        } else if (activeController.isPlaying) {
            activeController.pause()
        } else {
            activeController.play()
        }
    }

    fun pause() {
        controller?.pause()
    }

    fun seekTo(positionMs: Long) {
        val activeController = controller ?: return
        val clamped = positionMs.coerceAtLeast(0L)
        activeController.seekTo(clamped)
        _uiState.update { it.copy(positionMs = clamped) }
    }

    fun skipToNext() {
        val activeController = controller
        val state = _uiState.value
        if (activeController == null) {
            if (state.queue.size > 1) {
                val nextIdx = (state.currentIndex + 1) % state.queue.size
                playQueue(state.queue, nextIdx, state.shuffleEnabled)
            }
            return
        }
        if (activeController.hasNextMediaItem()) {
            activeController.seekToNextMediaItem()
            activeController.play()
        } else if (state.queue.isNotEmpty()) {
            activeController.seekToDefaultPosition(0)
            activeController.play()
        }
        syncCurrentTrackFromController()
    }

    fun skipToPrevious() {
        val activeController = controller
        val state = _uiState.value
        if (activeController == null) {
            if (state.queue.size > 1) {
                val prevIdx = if (state.currentIndex - 1 < 0) state.queue.lastIndex else state.currentIndex - 1
                playQueue(state.queue, prevIdx, state.shuffleEnabled)
            }
            return
        }
        if (activeController.currentPosition > 4_000L) {
            activeController.seekTo(0L)
        } else if (activeController.hasPreviousMediaItem()) {
            activeController.seekToPreviousMediaItem()
            activeController.play()
        } else if (state.queue.isNotEmpty()) {
            activeController.seekToDefaultPosition(state.queue.lastIndex)
            activeController.play()
        }
        syncCurrentTrackFromController()
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        controller?.setPlaybackSpeed(clamped)
        _uiState.update { it.copy(playbackSpeed = clamped) }
    }

    fun toggleShuffle() {
        val next = !_uiState.value.shuffleEnabled
        controller?.shuffleModeEnabled = next
        _uiState.update { it.copy(shuffleEnabled = next) }
    }

    fun cycleRepeatMode() {
        val next = when (_uiState.value.repeatMode) {
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_OFF
            else -> Player.REPEAT_MODE_ALL
        }
        controller?.repeatMode = next
        _uiState.update { it.copy(repeatMode = next) }
    }

    fun stopAndClear() {
        pendingPlayRequest = null
        progressJob?.cancel()
        progressJob = null
        controller?.let {
            it.pause()
            it.stop()
            it.clearMediaItems()
        }
        _uiState.value = MusicPlayerUiState()
    }

    fun release() {
        progressJob?.cancel()
        progressJob = null
        runCatching { controller?.removeListener(playerListener) }
        runCatching { controllerFuture?.let { MediaController.releaseFuture(it) } }
        controller = null
        controllerFuture = null
    }

    private fun syncCurrentTrackFromController() {
        val activeController = controller ?: return
        val queue = _uiState.value.queue
        if (queue.isEmpty()) return
        val mediaId = activeController.currentMediaItem?.mediaId
        val matchedIndex = queue.indexOfFirst { it.id == mediaId }
            .takeIf { it >= 0 }
            ?: activeController.currentMediaItemIndex.coerceIn(0, queue.lastIndex)
        val track = queue.getOrNull(matchedIndex) ?: return
        val duration = activeController.duration.takeIf { it > 0L }
            ?: (track.durationSeconds * 1000L).coerceAtLeast(0L)
        _uiState.update {
            it.copy(
                currentTrack = track,
                currentIndex = matchedIndex,
                positionMs = activeController.currentPosition.coerceAtLeast(0L),
                durationMs = duration,
                errorMessage = null
            )
        }
    }

    private fun startProgressTicker() {
        if (progressJob?.isActive == true) return
        progressJob = scope.launch {
            while (isActive) {
                val activeController = controller
                if (activeController != null && _uiState.value.currentTrack != null) {
                    val pos = activeController.currentPosition.coerceAtLeast(0L)
                    val dur = activeController.duration.takeIf { it > 0L }
                        ?: _uiState.value.currentTrack?.durationSeconds?.takeIf { it > 0 }?.let { it * 1000L }
                        ?: _uiState.value.durationMs
                    _uiState.update { state ->
                        if (state.positionMs == pos && state.durationMs == dur && state.isPlaying == activeController.isPlaying) {
                            state
                        } else {
                            state.copy(
                                positionMs = pos,
                                durationMs = dur,
                                isPlaying = activeController.isPlaying
                            )
                        }
                    }
                }
                delay(350L)
            }
        }
    }
}
