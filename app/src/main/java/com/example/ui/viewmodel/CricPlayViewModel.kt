package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.UserRepository
import com.example.data.model.ChannelItem
import com.example.data.model.FavoriteItem
import com.example.data.model.FavoriteType
import com.example.data.model.MatchCategory
import com.example.data.model.MatchCategoryCounts
import com.example.data.model.MovieCategory
import com.example.data.model.MovieDetail
import com.example.data.model.MovieEpisode
import com.example.data.model.MovieHomeSection
import com.example.data.model.MovieItem
import com.example.data.model.MovieSubtitle
import com.example.data.model.MusicPlaylist
import com.example.data.model.MusicTrack
import com.example.data.model.ScoreMatchItem
import com.example.data.model.ScoreSportType
import com.example.data.model.SportMatch
import com.example.data.model.UiState
import com.example.data.repository.ChannelsRepository
import com.example.data.repository.MatchesRepository
import com.example.data.repository.MoviesRepository
import com.example.data.repository.MusicRepository
import com.example.data.repository.ScoresRepository
import com.example.data.youtube.YouTubeCategory
import com.example.data.youtube.YouTubeRepository
import com.example.data.youtube.YtVideoItem
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class PlaybackContentType {
    MATCH,
    SPORTS_CHANNEL,
    TV_CHANNEL,
    MOVIE
}

data class ActiveVideoPlayback(
    val title: String,
    val subtitle: String,
    val streamUrl: String,
    val contentType: PlaybackContentType = PlaybackContentType.MATCH,
    val userAgent: String? = null,
    val referrer: String? = null,
    val origin: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val drmScheme: String? = null,
    val drmLicenseUrl: String? = null,
    val clearKey: String? = null,
    val isWebEmbed: Boolean = false,
    val proxyUrl: String? = null,
    val streamType: String? = null,
    val alternativeStreams: List<com.example.data.model.MatchStream> = emptyList(),
    val episodes: List<MovieEpisode> = emptyList(),
    val selectedEpisodeNumber: Int? = null,
    val subtitles: List<MovieSubtitle> = emptyList(),
    val baseTitle: String? = null
)

class CricPlayViewModel(
    private val userRepository: UserRepository?,
    private val currentUserId: String?,
    private val matchesRepository: MatchesRepository = MatchesRepository(),
    private val channelsRepository: ChannelsRepository = ChannelsRepository(),
    private val musicRepository: MusicRepository = MusicRepository(),
    private val moviesRepository: MoviesRepository = MoviesRepository(),
    private val scoresRepository: ScoresRepository = ScoresRepository(matchesRepository)
) : ViewModel() {

    val favoritesState: StateFlow<UiState<List<FavoriteItem>>> =
        if (userRepository != null && currentUserId != null) {
            userRepository.observeFavorites(currentUserId)
                .map<List<FavoriteItem>, UiState<List<FavoriteItem>>> { UiState.Success(it) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    Log.w(TAG, "Error observing favorites", rootError)
                    emit(UiState.Error(rootError.message ?: "Failed to load favorites"))
                }
        } else {
            flowOf(UiState.Success(emptyList()))
        }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    private val _matchesState = MutableStateFlow<UiState<List<SportMatch>>>(UiState.Loading)
    val matchesState: StateFlow<UiState<List<SportMatch>>> = _matchesState.asStateFlow()

    private val _matchCountsState = MutableStateFlow<MatchCategoryCounts?>(null)
    val matchCountsState: StateFlow<MatchCategoryCounts?> = _matchCountsState.asStateFlow()

    private val _selectedMatchCategory = MutableStateFlow<MatchCategory?>(null)
    val selectedMatchCategory: StateFlow<MatchCategory?> = _selectedMatchCategory.asStateFlow()

    private val _sportsChannelsState = MutableStateFlow<UiState<List<ChannelItem>>>(UiState.Loading)
    val sportsChannelsState: StateFlow<UiState<List<ChannelItem>>> = _sportsChannelsState.asStateFlow()

    private val _tvChannelsState = MutableStateFlow<UiState<List<ChannelItem>>>(UiState.Loading)
    val tvChannelsState: StateFlow<UiState<List<ChannelItem>>> = _tvChannelsState.asStateFlow()

    private val _playlistsState = MutableStateFlow<UiState<List<MusicPlaylist>>>(UiState.Loading)
    val playlistsState: StateFlow<UiState<List<MusicPlaylist>>> = _playlistsState.asStateFlow()

    private val _tracksState = MutableStateFlow<UiState<List<MusicTrack>>>(UiState.Loading)
    val tracksState: StateFlow<UiState<List<MusicTrack>>> = _tracksState.asStateFlow()

    private val _moviesState = MutableStateFlow<UiState<List<MovieItem>>>(UiState.Loading)
    val moviesState: StateFlow<UiState<List<MovieItem>>> = _moviesState.asStateFlow()

    private val _movieHomeSectionsState = MutableStateFlow<UiState<List<MovieHomeSection>>>(UiState.Loading)
    val movieHomeSectionsState: StateFlow<UiState<List<MovieHomeSection>>> = _movieHomeSectionsState.asStateFlow()

    private val _selectedMovieCategory = MutableStateFlow(MovieCategory.ALL)
    val selectedMovieCategory: StateFlow<MovieCategory> = _selectedMovieCategory.asStateFlow()

    private val _movieHasMore = MutableStateFlow(true)
    val movieHasMore: StateFlow<Boolean> = _movieHasMore.asStateFlow()

    private val _movieIsLoadingMore = MutableStateFlow(false)
    val movieIsLoadingMore: StateFlow<Boolean> = _movieIsLoadingMore.asStateFlow()

    private var currentMoviePage: Int = 1
    private var currentMovieSearchQuery: String = ""
    private var cachedLatestMovies: List<MovieItem> = emptyList()

    private val _selectedMovieDetail = MutableStateFlow<UiState<MovieDetail>?>(null)
    val selectedMovieDetail: StateFlow<UiState<MovieDetail>?> = _selectedMovieDetail.asStateFlow()

    private val _activeVideo = MutableStateFlow<ActiveVideoPlayback?>(null)
    val activeVideo: StateFlow<ActiveVideoPlayback?> = _activeVideo.asStateFlow()

    private val _activeTrack = MutableStateFlow<MusicTrack?>(null)
    val activeTrack: StateFlow<MusicTrack?> = _activeTrack.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _musicSearchQuery = MutableStateFlow("")
    val musicSearchQuery: StateFlow<String> = _musicSearchQuery.asStateFlow()

    private val _youtubeVideosState = MutableStateFlow<UiState<List<YtVideoItem>>>(UiState.Loading)
    val youtubeVideosState: StateFlow<UiState<List<YtVideoItem>>> = _youtubeVideosState.asStateFlow()

    private val _youtubeSelectedCategory = MutableStateFlow(YouTubeCategory.ALL)
    val youtubeSelectedCategory: StateFlow<YouTubeCategory> = _youtubeSelectedCategory.asStateFlow()

    private val _youtubeSearchQuery = MutableStateFlow("")
    val youtubeSearchQuery: StateFlow<String> = _youtubeSearchQuery.asStateFlow()

    private val _youtubeActiveSearchQuery = MutableStateFlow("")
    val youtubeActiveSearchQuery: StateFlow<String> = _youtubeActiveSearchQuery.asStateFlow()

    private val _youtubeSuggestions = MutableStateFlow<List<String>>(emptyList())
    val youtubeSuggestions: StateFlow<List<String>> = _youtubeSuggestions.asStateFlow()

    private val _youtubeNextPageToken = MutableStateFlow<String?>(null)
    val youtubeNextPageToken: StateFlow<String?> = _youtubeNextPageToken.asStateFlow()

    private val _youtubeIsLoadingMore = MutableStateFlow(false)
    val youtubeIsLoadingMore: StateFlow<Boolean> = _youtubeIsLoadingMore.asStateFlow()

    private val _activeYouTubeVideo = MutableStateFlow<YtVideoItem?>(null)
    val activeYouTubeVideo: StateFlow<YtVideoItem?> = _activeYouTubeVideo.asStateFlow()

    private val _youtubeRelatedVideos = MutableStateFlow<List<YtVideoItem>>(emptyList())
    val youtubeRelatedVideos: StateFlow<List<YtVideoItem>> = _youtubeRelatedVideos.asStateFlow()

    private val _isYouTubeMinimized = MutableStateFlow(false)
    val isYouTubeMinimized: StateFlow<Boolean> = _isYouTubeMinimized.asStateFlow()

    private val recentYouTubeSearches = ArrayDeque<String>()

    private val _selectedScoreSport = MutableStateFlow(ScoreSportType.CRICKET)
    val selectedScoreSport: StateFlow<ScoreSportType> = _selectedScoreSport.asStateFlow()

    private val _scoreStates = MutableStateFlow<Map<ScoreSportType, UiState<List<ScoreMatchItem>>>>(
        ScoreSportType.entries.associateWith { UiState.Loading }
    )
    val scoreStates: StateFlow<Map<ScoreSportType, UiState<List<ScoreMatchItem>>>> = _scoreStates.asStateFlow()

    private val _refreshingScoreSports = MutableStateFlow<Set<ScoreSportType>>(emptySet())
    val refreshingScoreSports: StateFlow<Set<ScoreSportType>> = _refreshingScoreSports.asStateFlow()

    private val _soccerStageChips = MutableStateFlow<List<com.example.data.model.ScoreStageChip>>(emptyList())
    val soccerStageChips: StateFlow<List<com.example.data.model.ScoreStageChip>> = _soccerStageChips.asStateFlow()

    private var musicSearchJob: Job? = null
    private var movieSearchJob: Job? = null
    private var youtubeJob: Job? = null
    private var youtubeSuggestJob: Job? = null
    private var youtubeRelatedJob: Job? = null
    @Volatile
    private var lastYouTubeAllSyncMs: Long = 0L
    @Volatile
    private var lastYouTubeAllSyncDayKey: String = ""
    private var soccerStagesJob: Job? = null
    private val scoreJobs = mutableMapOf<ScoreSportType, Job>()
    private val scoreRequestIds = mutableMapOf<ScoreSportType, Long>()

    private val coroutineExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e(TAG, "Unhandled ViewModel coroutine error", throwable)
    }

    private fun safeLaunch(block: suspend CoroutineScope.() -> Unit): Job {
        return viewModelScope.launch(coroutineExceptionHandler, block = block)
    }

    init {
        loadMatches()
        safeLaunch {
            delay(120L)
            loadSportsChannels(forceRefresh = false)
            delay(80L)
            loadTvChannels(forceRefresh = false)
            delay(180L)
            loadMovieHomeSections(forceRefresh = false)
            loadMovies()
            delay(180L)
            loadMusicInitial()
            delay(200L)
            loadYouTubeInitial()
        }
        safeLaunch {
            delay(250L)
            loadSportScores(ScoreSportType.CRICKET, forceRefresh = false)
            delay(120L)
            loadSportScores(ScoreSportType.FOOTBALL, forceRefresh = false)
            delay(120L)
            loadSoccerStages()
        }
    }

    fun ensureProfileExists(displayName: String, email: String?, photoUrl: String?) {
        val repo = userRepository ?: return
        safeLaunch {
            runCatching { repo.ensureUserProfile(displayName, email, photoUrl) }
        }
    }

    fun selectMatchCategory(category: MatchCategory?) {
        _selectedMatchCategory.value = category
    }

    fun loadMatches() {
        safeLaunch {
            _matchesState.value = UiState.Loading
            try {
                val feed = matchesRepository.fetchMatchesFeed()
                _matchCountsState.value = feed.counts
                _matchesState.value = UiState.Success(feed.matches.distinctBy { it.id })
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.w(TAG, "Matches load error", t)
                _matchesState.value = UiState.Error(t.localizedMessage ?: "Could not load matches")
            }
        }
    }

    fun selectScoreSport(sport: ScoreSportType) {
        _selectedScoreSport.value = sport
        loadSportScores(sport, forceRefresh = false)
        if (sport == ScoreSportType.FOOTBALL && _soccerStageChips.value.isEmpty()) {
            loadSoccerStages()
        }
    }

    fun loadSoccerStages(query: String = "", forceRefresh: Boolean = false) {
        soccerStagesJob?.cancel()
        soccerStagesJob = safeLaunch {
            val stages = runCatching {
                scoresRepository.fetchSoccerStageChips(query = query, forceRefresh = forceRefresh)
            }.getOrDefault(emptyList())
            if (stages.isNotEmpty() || query.isNotBlank()) {
                _soccerStageChips.value = stages
            }
        }
    }

    fun loadSportScores(
        sport: ScoreSportType = _selectedScoreSport.value,
        forceRefresh: Boolean = false
    ) {
        val currentState = _scoreStates.value[sport]
        if (!forceRefresh && (currentState as? UiState.Success)?.data?.isNotEmpty() == true) {
            return
        }
        if (!forceRefresh && scoreJobs[sport]?.isActive == true) {
            return
        }
        val reqId = (scoreRequestIds[sport] ?: 0L) + 1L
        scoreRequestIds[sport] = reqId
        scoreJobs[sport]?.cancel()
        scoreJobs[sport] = safeLaunch {
            val hasExisting = currentState is UiState.Success
            if (!hasExisting) {
                _scoreStates.value = _scoreStates.value + (sport to UiState.Loading)
            }
            _refreshingScoreSports.value = _refreshingScoreSports.value + sport
            try {
                val cachedMatches = (_matchesState.value as? UiState.Success)?.data.orEmpty()
                val scores = scoresRepository.fetchScores(
                    sport = sport,
                    cachedMatches = cachedMatches,
                    forceRefresh = forceRefresh
                ).distinctBy { it.id }
                _scoreStates.value = _scoreStates.value + (sport to UiState.Success(scores))
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.w(TAG, "${sport.label} scores error", t)
                val latestState = _scoreStates.value[sport]
                if (latestState !is UiState.Success) {
                    _scoreStates.value = _scoreStates.value + (
                        sport to UiState.Error(t.localizedMessage ?: "Could not load ${sport.label.lowercase()} scores")
                    )
                } else if (forceRefresh) {
                    _statusMessage.value = "Could not refresh ${sport.label.lowercase()} scores"
                }
            } finally {
                if (scoreRequestIds[sport] == reqId) {
                    _refreshingScoreSports.value = _refreshingScoreSports.value - sport
                }
            }
        }
    }

    fun watchMatchById(matchId: String) {
        val loaded = (_matchesState.value as? UiState.Success)?.data.orEmpty()
        val match = loaded.firstOrNull { it.id == matchId }
        val stream = match?.streams?.firstOrNull { candidate ->
            val uuid = com.example.ui.player.DrmDeviceCapabilities.requiredDrmUuid(
                drmScheme = candidate.drmScheme,
                drmLicenseUrl = candidate.drmLicenseUrl,
                clearKey = candidate.clearKey
            )
            uuid == null || com.example.ui.player.DrmDeviceCapabilities.isSupported(uuid)
        } ?: match?.streams?.firstOrNull()
        if (match != null && stream != null) {
            playVideo(
                title = match.title,
                subtitle = "${match.tournament} • ${stream.label}",
                streamUrl = stream.url,
                contentType = PlaybackContentType.MATCH,
                userAgent = stream.userAgent,
                referrer = stream.referrer,
                origin = stream.origin,
                headers = stream.headers,
                drmScheme = stream.drmScheme,
                drmLicenseUrl = stream.drmLicenseUrl,
                clearKey = stream.clearKey,
                isWebEmbed = stream.isWebEmbed,
                proxyUrl = stream.proxyUrl,
                streamType = stream.streamType,
                alternativeStreams = match.streams
            )
        } else {
            _statusMessage.value = "Live stream unavailable for this fixture right now."
        }
    }

    fun loadSportsChannels(forceRefresh: Boolean = true) {
        safeLaunch {
            _sportsChannelsState.value = UiState.Loading
            try {
                val list = channelsRepository.fetchSportsChannels(forceRefresh = forceRefresh)
                _sportsChannelsState.value = UiState.Success(list)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.w(TAG, "Sports channels error", t)
                _sportsChannelsState.value = UiState.Error(t.localizedMessage ?: "Could not load sports channels")
            }
        }
    }

    fun loadTvChannels(forceRefresh: Boolean = true) {
        safeLaunch {
            _tvChannelsState.value = UiState.Loading
            try {
                val list = channelsRepository.fetchAllTvChannels(forceRefresh = forceRefresh)
                _tvChannelsState.value = UiState.Success(list)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.w(TAG, "TV channels error", t)
                _tvChannelsState.value = UiState.Error(t.localizedMessage ?: "Could not load TV channels")
            }
        }
    }

    fun loadMusicInitial() {
        musicSearchJob?.cancel()
        _musicSearchQuery.value = ""
        safeLaunch {
            _playlistsState.value = UiState.Loading
            _tracksState.value = UiState.Loading
            try {
                val playlists = musicRepository.searchPlaylists("Hindi top hits", 20)
                _playlistsState.value = UiState.Success(playlists.distinctBy { it.id })
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _playlistsState.value = UiState.Error(t.localizedMessage ?: "Could not load playlists")
            }

            try {
                val tracks = musicRepository.fetchPlaylistTracks("1167751266", page = 1, limit = 20)
                _tracksState.value = UiState.Success(tracks.distinctBy { it.id })
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _tracksState.value = UiState.Error(t.localizedMessage ?: "Could not load tracks")
            }
        }
    }

    fun loadPlaylistTracks(playlistId: String) {
        musicSearchJob?.cancel()
        _musicSearchQuery.value = ""
        safeLaunch {
            _tracksState.value = UiState.Loading
            try {
                val tracks = musicRepository.fetchPlaylistTracks(playlistId, page = 1, limit = 20)
                _tracksState.value = UiState.Success(tracks.distinctBy { it.id })
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _tracksState.value = UiState.Error(t.localizedMessage ?: "Could not load playlist tracks")
            }
        }
    }

    fun onMusicSearchQueryChanged(query: String) {
        _musicSearchQuery.value = query
        if (query.isBlank()) {
            loadDefaultPlaylistTracks()
        }
    }

    private fun loadDefaultPlaylistTracks() {
        musicSearchJob?.cancel()
        musicSearchJob = safeLaunch {
            _tracksState.value = UiState.Loading
            try {
                val tracks = musicRepository.fetchPlaylistTracks("1167751266", page = 1, limit = 20)
                _tracksState.value = UiState.Success(tracks.distinctBy { it.id })
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _tracksState.value = UiState.Error(t.localizedMessage ?: "Could not load tracks")
            }
        }
    }

    fun searchMusic(query: String) {
        _musicSearchQuery.value = query
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            loadDefaultPlaylistTracks()
            return
        }
        musicSearchJob?.cancel()
        musicSearchJob = safeLaunch {
            _tracksState.value = UiState.Loading
            try {
                val tracks = musicRepository.searchSongs(trimmed)
                _tracksState.value = UiState.Success(tracks.distinctBy { it.id })
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _tracksState.value = UiState.Error(t.localizedMessage ?: "Music search failed")
            }
        }
    }

    fun loadMovieHomeSections(forceRefresh: Boolean = false) {
        if (!forceRefresh && (_movieHomeSectionsState.value as? UiState.Success)?.data?.isNotEmpty() == true) {
            return
        }
        safeLaunch {
            if (_movieHomeSectionsState.value !is UiState.Success) {
                _movieHomeSectionsState.value = UiState.Loading
            }
            try {
                val shelves = moviesRepository.fetchMovieHomeShelves(forceRefresh = forceRefresh)
                _movieHomeSectionsState.value = UiState.Success(shelves)
                val flattened = shelves.flatMap { it.items }.distinctBy { it.id }
                if (flattened.isNotEmpty() && cachedLatestMovies.isEmpty()) {
                    cachedLatestMovies = flattened
                    if (_moviesState.value !is UiState.Success) {
                        _moviesState.value = UiState.Success(flattened)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                if (_movieHomeSectionsState.value !is UiState.Success) {
                    _movieHomeSectionsState.value = UiState.Error(t.localizedMessage ?: "Could not load MovieBox home")
                }
            }
        }
    }

    fun refreshMovies() {
        loadMovieHomeSections(forceRefresh = true)
        loadMovies(_selectedMovieCategory.value)
    }

    fun selectMovieCategory(category: MovieCategory) {
        if (_selectedMovieCategory.value == category && currentMovieSearchQuery.isBlank() && _moviesState.value is UiState.Success) {
            return
        }
        _selectedMovieCategory.value = category
        currentMovieSearchQuery = ""
        if (category == MovieCategory.ALL && cachedLatestMovies.isNotEmpty()) {
            movieSearchJob?.cancel()
            currentMoviePage = 1
            _movieHasMore.value = true
            _movieIsLoadingMore.value = false
            _moviesState.value = UiState.Success(cachedLatestMovies)
            return
        }
        loadMovies(category)
    }

    fun loadMovies(category: MovieCategory = _selectedMovieCategory.value) {
        movieSearchJob?.cancel()
        currentMovieSearchQuery = ""
        currentMoviePage = 1
        _movieHasMore.value = true
        _movieIsLoadingMore.value = false
        movieSearchJob = safeLaunch {
            _moviesState.value = UiState.Loading
            try {
                if (category == MovieCategory.ALL) {
                    val list = moviesRepository.fetchLatestMovies(page = 1).distinctBy { it.id }
                    cachedLatestMovies = list
                    _moviesState.value = UiState.Success(list)
                    _movieHasMore.value = list.isNotEmpty()
                } else {
                    if (cachedLatestMovies.isEmpty()) {
                        cachedLatestMovies = runCatching { moviesRepository.fetchLatestMovies(page = 1) }
                            .getOrDefault(emptyList())
                            .distinctBy { it.id }
                    }
                    val list = moviesRepository.fetchMoviesByCategory(category, cachedLatestMovies, page = 1)
                        .distinctBy { it.id }
                    _moviesState.value = UiState.Success(list)
                    _movieHasMore.value = list.isNotEmpty()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _moviesState.value = UiState.Error(t.localizedMessage ?: "Could not load movies")
            }
        }
    }

    fun searchMovies(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            loadMovies(_selectedMovieCategory.value)
            return
        }
        movieSearchJob?.cancel()
        currentMovieSearchQuery = trimmed
        currentMoviePage = 1
        _movieHasMore.value = true
        _movieIsLoadingMore.value = false
        movieSearchJob = safeLaunch {
            _moviesState.value = UiState.Loading
            try {
                val list = moviesRepository.searchMovies(trimmed, page = 1).distinctBy { it.id }
                _moviesState.value = UiState.Success(list)
                _movieHasMore.value = list.isNotEmpty()
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _moviesState.value = UiState.Error(t.localizedMessage ?: "Movie search failed")
            }
        }
    }

    fun loadMoreMovies() {
        if (_movieIsLoadingMore.value || !_movieHasMore.value) return
        val existing = (_moviesState.value as? UiState.Success)?.data ?: return
        val nextPage = currentMoviePage + 1
        val searchQuery = currentMovieSearchQuery
        val category = _selectedMovieCategory.value

        movieSearchJob = safeLaunch {
            _movieIsLoadingMore.value = true
            try {
                val nextItems = when {
                    searchQuery.isNotBlank() -> moviesRepository.searchMovies(searchQuery, page = nextPage)
                    category == MovieCategory.ALL -> moviesRepository.fetchLatestMovies(page = nextPage)
                    else -> moviesRepository.fetchMoviesByCategory(category, emptyList(), page = nextPage)
                }
                val merged = (existing + nextItems).distinctBy { it.id }
                if (merged.size > existing.size) {
                    currentMoviePage = nextPage
                    if (searchQuery.isBlank() && category == MovieCategory.ALL) {
                        cachedLatestMovies = merged
                    }
                    _moviesState.value = UiState.Success(merged)
                } else {
                    _movieHasMore.value = false
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _statusMessage.value = t.localizedMessage ?: "Could not load more movies"
            } finally {
                _movieIsLoadingMore.value = false
            }
        }
    }

    fun openMovieDetail(movieId: String) {
        safeLaunch {
            _selectedMovieDetail.value = UiState.Loading
            try {
                val detail = moviesRepository.fetchMovieDetail(movieId)
                _selectedMovieDetail.value = UiState.Success(detail)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _selectedMovieDetail.value = UiState.Error(t.localizedMessage ?: "Could not load movie details")
            }
        }
    }

    fun dismissMovieDetail() {
        _selectedMovieDetail.value = null
    }

    fun playVideo(
        title: String,
        subtitle: String,
        streamUrl: String,
        contentType: PlaybackContentType = PlaybackContentType.MATCH,
        userAgent: String? = null,
        referrer: String? = null,
        origin: String? = null,
        headers: Map<String, String> = emptyMap(),
        drmScheme: String? = null,
        drmLicenseUrl: String? = null,
        clearKey: String? = null,
        isWebEmbed: Boolean = false,
        proxyUrl: String? = null,
        streamType: String? = null,
        alternativeStreams: List<com.example.data.model.MatchStream> = emptyList(),
        episodes: List<MovieEpisode> = emptyList(),
        selectedEpisodeNumber: Int? = null,
        subtitles: List<MovieSubtitle> = emptyList(),
        baseTitle: String? = null
    ) {
        _activeYouTubeVideo.value = null
        _isYouTubeMinimized.value = false
        _activeVideo.value = ActiveVideoPlayback(
            title = title,
            subtitle = subtitle,
            streamUrl = streamUrl,
            contentType = contentType,
            userAgent = userAgent,
            referrer = referrer,
            origin = origin,
            headers = headers,
            drmScheme = drmScheme,
            drmLicenseUrl = drmLicenseUrl,
            clearKey = clearKey,
            isWebEmbed = isWebEmbed,
            proxyUrl = proxyUrl,
            streamType = streamType,
            alternativeStreams = alternativeStreams,
            episodes = episodes,
            selectedEpisodeNumber = selectedEpisodeNumber,
            subtitles = subtitles,
            baseTitle = baseTitle
        )
    }

    fun switchMovieEpisode(episode: MovieEpisode) {
        val current = _activeVideo.value ?: return
        val firstStream = episode.streams.firstOrNull { !it.isWebEmbed } ?: episode.streams.firstOrNull() ?: return
        val cleanBase = (current.baseTitle ?: current.title.substringBefore(" • ").trim()).ifBlank { current.title }
        _activeVideo.value = current.copy(
            title = "$cleanBase • ${episode.title}",
            subtitle = firstStream.label,
            streamUrl = firstStream.url,
            userAgent = firstStream.userAgent ?: current.userAgent,
            referrer = firstStream.referrer ?: current.referrer,
            origin = firstStream.origin ?: current.origin,
            headers = firstStream.headers.ifEmpty { current.headers },
            isWebEmbed = firstStream.isWebEmbed,
            streamType = firstStream.streamType,
            selectedEpisodeNumber = episode.number,
            baseTitle = cleanBase,
            alternativeStreams = episode.streams.map { ms ->
                com.example.data.model.MatchStream(
                    label = ms.label,
                    url = ms.url,
                    userAgent = ms.userAgent,
                    referrer = ms.referrer,
                    origin = ms.origin,
                    headers = ms.headers,
                    isWebEmbed = ms.isWebEmbed,
                    streamType = ms.streamType
                )
            }
        )
    }

    fun switchActiveStream(stream: com.example.data.model.MatchStream) {
        val current = _activeVideo.value ?: return
        _activeVideo.value = current.copy(
            streamUrl = stream.url,
            userAgent = stream.userAgent ?: current.userAgent,
            referrer = stream.referrer ?: current.referrer,
            origin = stream.origin ?: current.origin,
            headers = stream.headers.ifEmpty { current.headers },
            drmScheme = stream.drmScheme,
            drmLicenseUrl = stream.drmLicenseUrl,
            clearKey = stream.clearKey,
            isWebEmbed = stream.isWebEmbed,
            proxyUrl = stream.proxyUrl,
            streamType = stream.streamType
        )
    }

    fun closeVideo() {
        _activeVideo.value = null
    }

    fun playTrack(track: MusicTrack) {
        _activeTrack.value = track
    }

    fun stopTrack() {
        _activeTrack.value = null
    }

    fun loadYouTubeInitial() {
        val trimmed = _youtubeActiveSearchQuery.value.trim()
        val cat = _youtubeSelectedCategory.value
        val activeQuery = trimmed.ifBlank { cat.query.orEmpty() }
        fetchYouTubeFeed(
            query = activeQuery,
            liveOnly = trimmed.isEmpty() && cat.liveOnly,
            append = false,
            pageToken = null,
            silentRefresh = false
        )
    }

    fun syncYouTubeAllIfNeeded(force: Boolean = false) {
        if (_youtubeSelectedCategory.value != YouTubeCategory.ALL || _youtubeActiveSearchQuery.value.isNotBlank()) {
            return
        }
        val currentState = _youtubeVideosState.value
        val hasLoadedVideos = (currentState as? UiState.Success)?.data?.isNotEmpty() == true
        if (!force && youtubeJob?.isActive == true) return

        val now = System.currentTimeMillis()
        val todayKey = currentLocalDayKey()
        val isStale = (now - lastYouTubeAllSyncMs) >= YOUTUBE_ALL_AUTO_REFRESH_MS ||
            todayKey != lastYouTubeAllSyncDayKey

        if (force || !hasLoadedVideos || isStale) {
            fetchYouTubeFeed(
                query = "",
                liveOnly = false,
                append = false,
                pageToken = null,
                silentRefresh = hasLoadedVideos
            )
        }
    }

    fun resetYouTubeToHome() {
        youtubeSuggestJob?.cancel()
        _youtubeSuggestions.value = emptyList()
        _youtubeSearchQuery.value = ""
        _youtubeActiveSearchQuery.value = ""
        _youtubeSelectedCategory.value = YouTubeCategory.ALL
        fetchYouTubeFeed(
            query = "",
            liveOnly = false,
            append = false,
            pageToken = null,
            silentRefresh = false
        )
    }

    fun clearYouTubeSearch() {
        youtubeSuggestJob?.cancel()
        _youtubeSuggestions.value = emptyList()
        _youtubeSearchQuery.value = ""
        val hadActiveSearch = _youtubeActiveSearchQuery.value.isNotBlank()
        _youtubeActiveSearchQuery.value = ""
        if (hadActiveSearch) {
            val cat = _youtubeSelectedCategory.value
            fetchYouTubeFeed(
                query = cat.query.orEmpty(),
                liveOnly = cat.liveOnly,
                append = false,
                pageToken = null
            )
        }
    }

    fun selectYouTubeCategory(category: YouTubeCategory) {
        youtubeSuggestJob?.cancel()
        _youtubeSuggestions.value = emptyList()
        _youtubeSelectedCategory.value = category
        _youtubeSearchQuery.value = ""
        _youtubeActiveSearchQuery.value = ""
        fetchYouTubeFeed(
            query = category.query.orEmpty(),
            liveOnly = category.liveOnly,
            append = false,
            pageToken = null
        )
    }

    fun clearYouTubeSuggestions() {
        youtubeSuggestJob?.cancel()
        _youtubeSuggestions.value = emptyList()
    }

    private fun buildLocalFallbackSuggestions(prefix: String): List<String> {
        val qLower = prefix.lowercase()
        val fromRecent = recentYouTubeSearches.filter { it.contains(qLower, ignoreCase = true) }
        val loaded = (_youtubeVideosState.value as? UiState.Success)?.data.orEmpty()
        val fromTitles = loaded.asSequence()
            .flatMap { sequenceOf(it.title, it.channel) }
            .map { it.trim() }
            .filter { it.isNotBlank() && it.contains(qLower, ignoreCase = true) }
            .take(4)
            .toList()
        return (fromRecent + fromTitles).distinct().take(6)
    }

    fun onYouTubeSearchQueryChanged(query: String) {
        _youtubeSearchQuery.value = query
        youtubeSuggestJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            _youtubeSuggestions.value = emptyList()
            if (_youtubeActiveSearchQuery.value.isNotBlank()) {
                _youtubeActiveSearchQuery.value = ""
                val cat = _youtubeSelectedCategory.value
                fetchYouTubeFeed(
                    query = cat.query.orEmpty(),
                    liveOnly = cat.liveOnly,
                    append = false,
                    pageToken = null
                )
            }
            return
        }
        if (YouTubeRepository.extractVideoId(trimmed) == null) {
            val localImmediate = buildLocalFallbackSuggestions(trimmed)
            if (localImmediate.isNotEmpty()) {
                _youtubeSuggestions.value = localImmediate
            }
            youtubeSuggestJob = safeLaunch {
                delay(180L)
                val remote = runCatching { YouTubeRepository.fetchSearchSuggestions(trimmed) }
                    .getOrDefault(emptyList())
                if (_youtubeSearchQuery.value.trim() == trimmed) {
                    val combined = (remote + buildLocalFallbackSuggestions(trimmed)).distinct().take(8)
                    _youtubeSuggestions.value = combined
                }
            }
        } else {
            _youtubeSuggestions.value = emptyList()
        }
    }

    fun submitYouTubeSearch(query: String) {
        clearYouTubeSuggestions()
        val trimmed = query.trim()
        val directId = YouTubeRepository.extractVideoId(trimmed)
        if (directId != null && (trimmed.contains("youtu", ignoreCase = true) || trimmed.length == 11)) {
            openYouTubeVideo(
                YtVideoItem(
                    id = directId,
                    title = "YouTube Video ($directId)",
                    channel = "Direct Link",
                    thumb = YouTubeRepository.highResThumbUrl(directId),
                    durationSec = 0,
                    views = 0L,
                    isLive = false
                )
            )
            return
        }
        if (trimmed.isNotEmpty()) {
            recentYouTubeSearches.remove(trimmed)
            recentYouTubeSearches.addFirst(trimmed)
            while (recentYouTubeSearches.size > 10) {
                recentYouTubeSearches.removeLast()
            }
        }
        _youtubeSearchQuery.value = trimmed
        _youtubeActiveSearchQuery.value = trimmed
        val cat = _youtubeSelectedCategory.value
        val resolvedQuery = trimmed.ifBlank { cat.query.orEmpty() }
        fetchYouTubeFeed(
            query = resolvedQuery,
            liveOnly = trimmed.isEmpty() && cat.liveOnly,
            append = false,
            pageToken = null
        )
    }

    fun loadMoreYouTube() {
        val token = _youtubeNextPageToken.value ?: return
        if (_youtubeIsLoadingMore.value) return
        val trimmed = _youtubeActiveSearchQuery.value.trim()
        val cat = _youtubeSelectedCategory.value
        val activeQuery = trimmed.ifBlank { cat.query.orEmpty() }
        fetchYouTubeFeed(
            query = activeQuery,
            liveOnly = trimmed.isEmpty() && cat.liveOnly,
            append = true,
            pageToken = token
        )
    }

    fun openYouTubeVideo(video: YtVideoItem) {
        _activeVideo.value = null
        _activeYouTubeVideo.value = video
        _isYouTubeMinimized.value = false
        val seedRelated = (_youtubeVideosState.value as? UiState.Success)?.data.orEmpty()
            .filter { it.id != video.id }
            .distinctBy { it.id }
            .take(14)
        _youtubeRelatedVideos.value = seedRelated

        youtubeRelatedJob?.cancel()
        youtubeRelatedJob = safeLaunch {
            val relQuery = video.title
                .takeIf { it.isNotBlank() && !it.startsWith("YouTube Video (") }
                ?.take(70)
                ?: "trending bangladesh"
            val fetched = runCatching {
                YouTubeRepository.fetchVideos(
                    query = relQuery,
                    regionCode = "BD",
                    pageToken = null,
                    liveOnly = false
                ).first.filter { it.id != video.id }.distinctBy { it.id }.take(14)
            }.getOrNull()
            if (!fetched.isNullOrEmpty() && _activeYouTubeVideo.value?.id == video.id) {
                _youtubeRelatedVideos.value = fetched
            }
        }
    }

    fun minimizeYouTubeVideo() {
        if (_activeYouTubeVideo.value != null) {
            _isYouTubeMinimized.value = true
        }
    }

    fun expandYouTubeVideo() {
        if (_activeYouTubeVideo.value != null) {
            _isYouTubeMinimized.value = false
        }
    }

    fun closeYouTubeVideo() {
        youtubeRelatedJob?.cancel()
        _activeYouTubeVideo.value = null
        _youtubeRelatedVideos.value = emptyList()
        _isYouTubeMinimized.value = false
    }

    private fun currentLocalDayKey(): String {
        return java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
    }

    private fun fetchYouTubeFeed(
        query: String,
        liveOnly: Boolean,
        append: Boolean,
        pageToken: String?,
        silentRefresh: Boolean = false
    ) {
        if (!append) {
            youtubeJob?.cancel()
        }
        youtubeJob = safeLaunch {
            if (append) {
                _youtubeIsLoadingMore.value = true
            } else if (!silentRefresh) {
                _youtubeVideosState.value = UiState.Loading
                _youtubeNextPageToken.value = null
            }
            try {
                val (items, nextToken) = YouTubeRepository.fetchVideos(
                    query = query,
                    regionCode = "BD",
                    pageToken = pageToken,
                    liveOnly = liveOnly
                )
                val distinctItems = items.distinctBy { it.id }
                if (append) {
                    val existing = (_youtubeVideosState.value as? UiState.Success)?.data.orEmpty()
                    val merged = (existing + distinctItems).distinctBy { it.id }
                    _youtubeVideosState.value = UiState.Success(merged)
                } else {
                    if (!silentRefresh || distinctItems.isNotEmpty()) {
                        _youtubeVideosState.value = UiState.Success(distinctItems)
                    }
                    if (query.isBlank() && !liveOnly && distinctItems.isNotEmpty()) {
                        lastYouTubeAllSyncMs = System.currentTimeMillis()
                        lastYouTubeAllSyncDayKey = currentLocalDayKey()
                    }
                }
                _youtubeNextPageToken.value = nextToken
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                if (!append && !silentRefresh) {
                    _youtubeVideosState.value = UiState.Error(t.localizedMessage ?: "Could not load YouTube videos")
                } else if (append) {
                    _statusMessage.value = t.localizedMessage ?: "Could not load more videos"
                }
            } finally {
                _youtubeIsLoadingMore.value = false
            }
        }
    }

    fun toggleFavorite(
        rawKey: String,
        type: FavoriteType,
        title: String,
        subtitle: String?,
        imageUrl: String?,
        streamUrl: String?,
        isCurrentlyFavorite: Boolean
    ) {
        val repo = userRepository
        if (repo == null) {
            _statusMessage.value = "Favorites cloud sync is unavailable in guest mode."
            return
        }
        viewModelScope.launch {
            val result = repo.toggleFavorite(
                rawKey = rawKey,
                type = type,
                title = title,
                subtitle = subtitle,
                imageUrl = imageUrl,
                streamUrl = streamUrl,
                isCurrentlyFavorite = isCurrentlyFavorite
            )
            result.onSuccess {
                _statusMessage.value = if (isCurrentlyFavorite) {
                    "Removed from favorites"
                } else {
                    "Saved to favorites"
                }
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Could not update favorite"
            }
        }
    }

    fun removeFavorite(favoriteId: String) {
        val repo = userRepository ?: return
        viewModelScope.launch {
            repo.removeFavorite(favoriteId).onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Could not remove favorite"
            }
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun showStatusMessage(message: String) {
        _statusMessage.value = message
    }

    private companion object {
        const val TAG = "CricPlayVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
        const val YOUTUBE_ALL_AUTO_REFRESH_MS = 2L * 60L * 1000L
    }
}
