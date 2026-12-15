package com.example
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material.icons.filled.SportsCricket
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material.icons.outlined.SportsCricket
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.download.OfflineDownloadManager
import com.example.data.firebase.UserRepository
import com.example.data.local.LocalMediaStore
import com.example.data.model.DownloadMediaType
import com.example.data.model.DownloadStatus
import com.example.data.model.FavoriteType
import com.example.data.model.MatchStream
import com.example.data.model.MusicTrack
import com.example.data.model.OfflineDownloadItem
import com.example.data.model.ScoreSportType
import com.example.data.youtube.YouTubeRepository
import com.example.data.youtube.YtVideoItem
import com.example.ui.auth.SplashLoadingScreen
import com.example.ui.auth.attemptAutoSignIn
import com.example.ui.auth.authStateFlow
import com.example.ui.auth.isFirebaseInitialized
import com.example.ui.auth.safeCreateCredentialManager
import com.example.ui.browser.BrowserScreen
import com.example.ui.components.CricPlayDrawerContent
import com.example.ui.components.CustomPlaylistsDialog
import com.example.ui.components.NetworkStreamDialog
import com.example.ui.components.PrivacyPolicyDialog
import com.example.ui.download.MovieDownloadService
import com.example.ui.player.AudioMiniPlayer
import com.example.ui.player.ExpandedMusicPlayer
import com.example.ui.player.MusicPlaybackController
import com.example.ui.player.VideoPlayerOverlay
import com.example.ui.player.YouTubeMiniPlayer
import com.example.ui.player.YouTubePlayerOverlay
import com.example.ui.screens.ChannelsScreen
import com.example.ui.screens.DownloadScreen
import com.example.ui.screens.LiveMatchesScreen
import com.example.ui.screens.MoviesScreen
import com.example.ui.screens.MusicScreen
import com.example.ui.screens.ScoreScreen
import com.example.ui.screens.YouTubeDownloadSheet
import com.example.ui.screens.YouTubeScreen
import com.example.ui.theme.CricPlayTheme
import com.example.ui.theme.DeepPitchSurface
import com.example.ui.theme.FreshLime
import com.example.ui.theme.LimeContainer
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OutlinePitch
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.CricPlayViewModel
import com.example.ui.viewmodel.PlaybackContentType
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

object Routes {
    const val LIVE = "live"
    const val SPORTS = "sports"
    const val TV = "tv"
    const val MUSIC = "music"
    const val MOVIES = "movies"
    const val YOUTUBE = "youtube"
    const val DOWNLOAD = "download"
    const val LIVE_SCORE = "live_score"
}

private data class TopTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

class MainActivity : ComponentActivity() {
    private val openDownloadsSignal = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent?.getBooleanExtra(MovieDownloadService.EXTRA_OPEN_DOWNLOADS_TAB, false) == true) {
            intent?.removeExtra(MovieDownloadService.EXTRA_OPEN_DOWNLOADS_TAB)
            openDownloadsSignal.intValue += 1
        }
        runCatching { enableEdgeToEdge() }
        setContent {
            CricPlayTheme {
                CricPlayRoot(openDownloadsTrigger = openDownloadsSignal.intValue)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(MovieDownloadService.EXTRA_OPEN_DOWNLOADS_TAB, false)) {
            intent.removeExtra(MovieDownloadService.EXTRA_OPEN_DOWNLOADS_TAB)
            openDownloadsSignal.intValue += 1
        }
    }
}

@Composable
fun CricPlayRoot(openDownloadsTrigger: Int = 0) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val firebaseReady = remember(context) { isFirebaseInitialized(context) }
    val auth = remember(firebaseReady) {
        if (firebaseReady) runCatching { Firebase.auth }.getOrNull() else null
    }
    val credentialManager = remember(context) { safeCreateCredentialManager(context) }

    var splashDone by remember { mutableStateOf(false) }
    val currentUserFlow = remember(auth) { auth?.authStateFlow() ?: flowOf(null) }
    val currentUser by currentUserFlow.collectAsState(initial = runCatching { auth?.currentUser }.getOrNull())

    LaunchedEffect(firebaseReady) {
        if (firebaseReady) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {},
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    if (!splashDone) {
        SplashLoadingScreen(onFinished = { splashDone = true })
    } else {
        val user = currentUser
        key(user?.uid ?: "guest_session") {
            AuthenticatedCricPlayApp(
                user = user,
                openDownloadsTrigger = openDownloadsTrigger
            )
        }
    }
}

@Composable
private fun AuthenticatedCricPlayApp(
    user: FirebaseUser?,
    openDownloadsTrigger: Int = 0
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val vmKey = user?.uid ?: "local_session"
    val viewModel: CricPlayViewModel = viewModel(
        key = vmKey,
        factory = viewModelFactory {
            initializer {
                val resolvedContext = this[APPLICATION_KEY] ?: appContext
                val repo = if (user != null && isFirebaseInitialized(resolvedContext)) {
                    runCatching {
                        val databaseId = resolvedContext.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        UserRepository(db)
                    }.getOrNull()
                } else {
                    null
                }
                CricPlayViewModel(
                    userRepository = repo,
                    currentUserId = user?.uid
                )
            }
        }
    )

    LaunchedEffect(user?.uid) {
        if (user != null) {
            viewModel.ensureProfileExists(
                displayName = user.displayName ?: "CricPlay Fan",
                email = user.email,
                photoUrl = user.photoUrl?.toString()
            )
        }
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: Routes.MOVIES

    val matchesState by viewModel.matchesState.collectAsStateWithLifecycle()
    val matchCounts by viewModel.matchCountsState.collectAsStateWithLifecycle()
    val selectedMatchCategory by viewModel.selectedMatchCategory.collectAsStateWithLifecycle()
    val sportsChannelsState by viewModel.sportsChannelsState.collectAsStateWithLifecycle()
    val tvChannelsState by viewModel.tvChannelsState.collectAsStateWithLifecycle()
    val playlistsState by viewModel.playlistsState.collectAsStateWithLifecycle()
    val tracksState by viewModel.tracksState.collectAsStateWithLifecycle()
    val moviesState by viewModel.moviesState.collectAsStateWithLifecycle()
    val movieHomeSectionsState by viewModel.movieHomeSectionsState.collectAsStateWithLifecycle()
    val selectedMovieCategory by viewModel.selectedMovieCategory.collectAsStateWithLifecycle()
    val movieHasMore by viewModel.movieHasMore.collectAsStateWithLifecycle()
    val movieIsLoadingMore by viewModel.movieIsLoadingMore.collectAsStateWithLifecycle()
    val selectedMovieDetail by viewModel.selectedMovieDetail.collectAsStateWithLifecycle()
    val favoritesState by viewModel.favoritesState.collectAsStateWithLifecycle()
    val activeVideo by viewModel.activeVideo.collectAsStateWithLifecycle()
    val musicSearchQuery by viewModel.musicSearchQuery.collectAsStateWithLifecycle()
    val youtubeVideosState by viewModel.youtubeVideosState.collectAsStateWithLifecycle()
    val youtubeSelectedCategory by viewModel.youtubeSelectedCategory.collectAsStateWithLifecycle()
    val youtubeSearchQuery by viewModel.youtubeSearchQuery.collectAsStateWithLifecycle()
    val youtubeActiveSearchQuery by viewModel.youtubeActiveSearchQuery.collectAsStateWithLifecycle()
    val youtubeSuggestions by viewModel.youtubeSuggestions.collectAsStateWithLifecycle()
    val youtubeRelatedVideos by viewModel.youtubeRelatedVideos.collectAsStateWithLifecycle()
    val youtubeNextPageToken by viewModel.youtubeNextPageToken.collectAsStateWithLifecycle()
    val youtubeIsLoadingMore by viewModel.youtubeIsLoadingMore.collectAsStateWithLifecycle()
    val activeYouTubeVideo by viewModel.activeYouTubeVideo.collectAsStateWithLifecycle()
    val isYouTubeMinimized by viewModel.isYouTubeMinimized.collectAsStateWithLifecycle()
    val selectedScoreSport by viewModel.selectedScoreSport.collectAsStateWithLifecycle()
    val scoreStates by viewModel.scoreStates.collectAsStateWithLifecycle()
    val refreshingScoreSports by viewModel.refreshingScoreSports.collectAsStateWithLifecycle()
    val soccerStageChips by viewModel.soccerStageChips.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    val offlineDownloadManager = remember(appContext) { OfflineDownloadManager.getInstance(appContext) }
    val offlineDownloads by offlineDownloadManager.downloads.collectAsStateWithLifecycle()
    val hasActiveDownloads = remember(offlineDownloads) {
        offlineDownloads.any { it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED }
    }

    val musicController = remember(appContext) { MusicPlaybackController(appContext) }
    DisposableEffect(musicController) {
        onDispose { musicController.release() }
    }
    val musicPlayerState by musicController.uiState.collectAsStateWithLifecycle()
    var isMusicExpanded by remember { mutableStateOf(false) }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = {}
    )
    val requestNotificationPermissionIfNeeded: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                val granted = ContextCompat.checkSelfPermission(
                    appContext,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) {
                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
    }

    LaunchedEffect(activeVideo, activeYouTubeVideo) {
        if (activeVideo != null || activeYouTubeVideo != null) {
            musicController.pause()
            isMusicExpanded = false
        }
    }

    val uiScope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val localMediaStore = remember(appContext) { LocalMediaStore(appContext) }
    var dataSaverEnabled by remember { mutableStateOf(localMediaStore.isDataSaverEnabled()) }
    var customPlaylists by remember { mutableStateOf(localMediaStore.loadPlaylists()) }
    var selectedLiveSport by remember { mutableStateOf<String?>(null) }
    var showNetworkStreamDialog by remember { mutableStateOf(false) }
    var showCustomPlaylistsDialog by remember { mutableStateOf(false) }
    var showPrivacyPolicyDialog by remember { mutableStateOf(false) }
    var showBrowser by rememberSaveable { mutableStateOf(false) }
    var downloadTargetYouTubeVideo by remember { mutableStateOf<YtVideoItem?>(null) }

    val openTelegramChannel: () -> Unit = {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/cricplay01")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
        }
    }

    val shareAppInvite: () -> Unit = {
        runCatching {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(
                    Intent.EXTRA_TEXT,
                    if (BuildConfig.FLAVOR == "cinenova") "Discover movies and series on CineNova" else "Watch Live Cricket, Sports TV, Music & Movies on CricPlay! Join our Telegram: https://t.me/cricplay01"
                )
            }
            val chooser = Intent.createChooser(shareIntent, "Share ${appContext.getString(R.string.app_name)}").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(chooser)
        }
    }

    val favorites = (favoritesState as? com.example.data.model.UiState.Success)?.data.orEmpty()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusMessage) {
        val msg = statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    val downloadTabLabel = stringResource(R.string.nav_download)
    val tabs = remember(downloadTabLabel) {
        if (BuildConfig.FLAVOR == "cinenova") listOf(
            TopTab(Routes.MOVIES, "Discover", Icons.Filled.Movie, Icons.Outlined.Movie),
            TopTab(Routes.TV, "TV", Icons.Filled.Tv, Icons.Outlined.Tv),
            TopTab(Routes.DOWNLOAD, downloadTabLabel, Icons.Filled.Download, Icons.Outlined.Download)
        ) else listOf(
            TopTab(Routes.MOVIES, "Cinema", Icons.Filled.Movie, Icons.Outlined.Movie),
            TopTab(Routes.LIVE, "Live", Icons.Filled.SportsCricket, Icons.Outlined.SportsCricket),
            TopTab(Routes.SPORTS, "Sports", Icons.Filled.LiveTv, Icons.Outlined.LiveTv),
            TopTab(Routes.TV, "TV", Icons.Filled.Tv, Icons.Outlined.Tv),
            TopTab(Routes.MUSIC, "Music", Icons.Filled.MusicNote, Icons.Outlined.MusicNote),
            TopTab(Routes.YOUTUBE, "YouTube", Icons.Filled.SmartDisplay, Icons.Outlined.SmartDisplay),
            TopTab(Routes.DOWNLOAD, downloadTabLabel, Icons.Filled.Download, Icons.Outlined.Download)
        )
    }

    val navigateToTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(openDownloadsTrigger) {
        if (openDownloadsTrigger > 0) {
            navigateToTab(Routes.DOWNLOAD)
        }
    }

    val playChannelItem: (com.example.data.model.ChannelItem, PlaybackContentType) -> Unit = { ch, type ->
        viewModel.playVideo(
            title = ch.name,
            subtitle = ch.group,
            streamUrl = ch.streamUrl,
            contentType = type,
            userAgent = ch.userAgent,
            referrer = ch.referrer,
            origin = ch.origin,
            headers = ch.headers,
            drmScheme = ch.drmScheme,
            drmLicenseUrl = ch.drmLicenseUrl,
            clearKey = ch.clearKey
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 840.dp || androidx.compose.ui.platform.LocalConfiguration.current.uiMode.and(android.content.res.Configuration.UI_MODE_TYPE_MASK) == android.content.res.Configuration.UI_MODE_TYPE_TELEVISION

        ModalNavigationDrawer(
            drawerState = drawerState,
            gesturesEnabled = activeVideo == null &&
                (activeYouTubeVideo == null || isYouTubeMinimized) &&
                !isMusicExpanded &&
                !showBrowser &&
                currentRoute != Routes.YOUTUBE,
            drawerContent = {
                CricPlayDrawerContent(
                    dataSaverEnabled = dataSaverEnabled,
                    savedPlaylistsCount = customPlaylists.size,
                    onNetworkStreamClick = {
                        uiScope.launch { drawerState.close() }
                        showNetworkStreamDialog = true
                    },
                    onPlaylistsClick = {
                        uiScope.launch { drawerState.close() }
                        showCustomPlaylistsDialog = true
                    },
                    onLiveScoreClick = {
                        uiScope.launch { drawerState.close() }
                        viewModel.loadSportScores(selectedScoreSport)
                        navController.navigate(Routes.LIVE_SCORE) {
                            launchSingleTop = true
                        }
                    },
                    onToggleDataSaver = { enabled ->
                        dataSaverEnabled = enabled
                        localMediaStore.setDataSaverEnabled(enabled)
                    },
                    onPrivacyPolicyClick = {
                        uiScope.launch { drawerState.close() }
                        showPrivacyPolicyDialog = true
                    },
                    onTelegramClick = {
                        uiScope.launch { drawerState.close() }
                        openTelegramChannel()
                    },
                    onShareClick = {
                        uiScope.launch { drawerState.close() }
                        shareAppInvite()
                    }
                )
            }
        ) {
            Row(modifier = Modifier.fillMaxSize()) {
            if (useNavRail) {
                NavigationRail(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    containerColor = DeepPitchSurface,
                    contentColor = TextPrimary
                ) {
                    tabs.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateToTab(tab.route) },
                            icon = {
                                Box {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                    if (tab.route == Routes.DOWNLOAD && hasActiveDownloads) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(FreshLime)
                                        )
                                    }
                                }
                            },
                            label = { Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = FreshLime,
                                selectedTextColor = FreshLime,
                                indicatorColor = LimeContainer,
                                unselectedIconColor = TextSecondary,
                                unselectedTextColor = TextSecondary
                            ),
                            modifier = Modifier.testTag("nav_rail_${tab.route}")
                        )
                    }
                }
            }

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = ObsidianBlack,
                contentWindowInsets = WindowInsets.statusBars,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        val miniYouTube = activeYouTubeVideo
                        if (miniYouTube != null && isYouTubeMinimized && activeVideo == null) {
                            YouTubeMiniPlayer(
                                video = miniYouTube,
                                onExpand = { viewModel.expandYouTubeVideo() },
                                onClose = { viewModel.closeYouTubeVideo() },
                                modifier = if (useNavRail) Modifier.navigationBarsPadding() else Modifier
                            )
                        } else if (musicPlayerState.currentTrack != null && !isMusicExpanded) {
                            AudioMiniPlayer(
                                playerState = musicPlayerState,
                                onTogglePlayPause = { musicController.togglePlayPause() },
                                onPrevious = { musicController.skipToPrevious() },
                                onNext = { musicController.skipToNext() },
                                onSeekTo = { musicController.seekTo(it) },
                                onExpand = { isMusicExpanded = true },
                                onClose = {
                                    isMusicExpanded = false
                                    musicController.stopAndClear()
                                },
                                modifier = if (useNavRail) Modifier.navigationBarsPadding() else Modifier
                            )
                        }
                        if (!useNavRail) {
                            val navShape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
                            Surface(
                                color = DeepPitchSurface,
                                tonalElevation = 4.dp,
                                shadowElevation = 10.dp,
                                shape = navShape,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .drawWithContent {
                                        drawContent()
                                        val r = 22.dp.toPx()
                                        val strokeWidth = 1.dp.toPx()
                                        val halfStroke = strokeWidth / 2f
                                        val path = Path().apply {
                                            moveTo(halfStroke, r)
                                            arcTo(
                                                rect = Rect(halfStroke, halfStroke, r * 2f - halfStroke, r * 2f - halfStroke),
                                                startAngleDegrees = 180f,
                                                sweepAngleDegrees = 90f,
                                                forceMoveTo = false
                                            )
                                            lineTo(size.width - r, halfStroke)
                                            arcTo(
                                                rect = Rect(size.width - r * 2f + halfStroke, halfStroke, size.width - halfStroke, r * 2f - halfStroke),
                                                startAngleDegrees = 270f,
                                                sweepAngleDegrees = 90f,
                                                forceMoveTo = false
                                            )
                                        }
                                        drawPath(
                                            path = path,
                                            color = OutlinePitch,
                                            style = Stroke(width = strokeWidth)
                                        )
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .navigationBarsPadding()
                                        .height(56.dp)
                                        .padding(horizontal = 2.dp)
                                        .selectableGroup(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    tabs.forEach { tab ->
                                        val selected = currentRoute == tab.route
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center,
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .clip(RoundedCornerShape(14.dp))
                                                .selectable(
                                                    selected = selected,
                                                    onClick = { navigateToTab(tab.route) },
                                                    role = Role.Tab
                                                )
                                                .testTag("nav_tab_${tab.route}")
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(50))
                                                    .background(
                                                        if (selected) LimeContainer else Color.Transparent
                                                    )
                                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                    contentDescription = tab.label,
                                                    tint = if (selected) FreshLime else TextSecondary,
                                                    modifier = Modifier.size(19.dp)
                                                )
                                                if (tab.route == Routes.DOWNLOAD && hasActiveDownloads) {
                                                    Box(
                                                        modifier = Modifier
                                                            .align(Alignment.TopEnd)
                                                            .size(6.dp)
                                                            .clip(CircleShape)
                                                            .background(FreshLime)
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = tab.label,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 9.sp,
                                                    lineHeight = 11.sp
                                                ),
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                                color = if (selected) FreshLime else TextSecondary,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = Routes.MOVIES,
                        enterTransition = { fadeIn(animationSpec = tween(140)) },
                        exitTransition = { fadeOut(animationSpec = tween(140)) },
                        popEnterTransition = { fadeIn(animationSpec = tween(140)) },
                        popExitTransition = { fadeOut(animationSpec = tween(140)) }
                    ) {
                        composable(Routes.LIVE) {
                            LiveMatchesScreen(
                                matchesState = matchesState,
                                matchCounts = matchCounts,
                                selectedCategory = selectedMatchCategory,
                                selectedSportFilter = selectedLiveSport,
                                favorites = favorites,
                                onSelectSportFilter = { selectedLiveSport = it },
                                onOpenDrawer = { uiScope.launch { drawerState.open() } },
                                onSelectCategory = { viewModel.selectMatchCategory(it) },
                                onRefresh = { viewModel.loadMatches() },
                                onOpenBrowser = { showBrowser = true },
                                onWatchStream = { match, stream ->
                                    viewModel.playVideo(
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
                                },
                                onToggleFavorite = { match, isFav ->
                                    viewModel.toggleFavorite(
                                        rawKey = match.id,
                                        type = FavoriteType.MATCH,
                                        title = match.title,
                                        subtitle = match.tournament,
                                        imageUrl = match.team1Logo,
                                        streamUrl = match.streams.firstOrNull()?.url,
                                        isCurrentlyFavorite = isFav
                                    )
                                }
                            )
                        }

                        composable(Routes.SPORTS) {
                            ChannelsScreen(
                                screenTitle = "Sports",
                                screenSubtitle = "Live cricket & global sports channels",
                                channelsState = sportsChannelsState,
                                favorites = favorites,
                                isSportsGrid = true,
                                onOpenDrawer = { uiScope.launch { drawerState.open() } },
                                onRefresh = { viewModel.loadSportsChannels() },
                                onOpenBrowser = { showBrowser = true },
                                onPlayChannel = { ch ->
                                    playChannelItem(ch, PlaybackContentType.SPORTS_CHANNEL)
                                },
                                onToggleFavorite = { ch, isFav ->
                                    viewModel.toggleFavorite(
                                        rawKey = ch.id,
                                        type = FavoriteType.CHANNEL,
                                        title = ch.name,
                                        subtitle = ch.group,
                                        imageUrl = ch.logoUrl,
                                        streamUrl = ch.streamUrl,
                                        isCurrentlyFavorite = isFav
                                    )
                                }
                            )
                        }

                        composable(Routes.TV) {
                            ChannelsScreen(
                                screenTitle = "Categories",
                                screenSubtitle = "Live news, Bangla, entertainment & regional TV",
                                channelsState = tvChannelsState,
                                favorites = favorites,
                                isSportsGrid = false,
                                onOpenDrawer = { uiScope.launch { drawerState.open() } },
                                onRefresh = { viewModel.loadTvChannels() },
                                onOpenBrowser = { showBrowser = true },
                                onPlayChannel = { ch ->
                                    playChannelItem(ch, PlaybackContentType.TV_CHANNEL)
                                },
                                onToggleFavorite = { ch, isFav ->
                                    viewModel.toggleFavorite(
                                        rawKey = ch.id,
                                        type = FavoriteType.CHANNEL,
                                        title = ch.name,
                                        subtitle = ch.group,
                                        imageUrl = ch.logoUrl,
                                        streamUrl = ch.streamUrl,
                                        isCurrentlyFavorite = isFav
                                    )
                                }
                            )
                        }

                        composable(Routes.MUSIC) {
                            MusicScreen(
                                playlistsState = playlistsState,
                                tracksState = tracksState,
                                activeTrack = musicPlayerState.currentTrack,
                                isPlaying = musicPlayerState.isPlaying,
                                favorites = favorites,
                                downloads = offlineDownloads,
                                searchQuery = musicSearchQuery,
                                onOpenDrawer = { uiScope.launch { drawerState.open() } },
                                onSearchQueryChange = { viewModel.onMusicSearchQueryChanged(it) },
                                onSelectPlaylist = { viewModel.loadPlaylistTracks(it.id) },
                                onSearchSongs = { viewModel.searchMusic(it) },
                                onPlayTrack = { track, queue ->
                                    requestNotificationPermissionIfNeeded()
                                    viewModel.closeYouTubeVideo()
                                    musicController.playTrack(track, queue)
                                },
                                onPlayQueue = { tracks, shuffle ->
                                    requestNotificationPermissionIfNeeded()
                                    viewModel.closeYouTubeVideo()
                                    musicController.playQueue(tracks, startIndex = 0, shuffle = shuffle)
                                },
                                onToggleFavorite = { track, isFav ->
                                    viewModel.toggleFavorite(
                                        rawKey = track.id,
                                        type = FavoriteType.TRACK,
                                        title = track.title,
                                        subtitle = track.artist,
                                        imageUrl = track.imageUrl,
                                        streamUrl = track.audioUrl,
                                        isCurrentlyFavorite = isFav
                                    )
                                },
                                onDownloadTrack = { track ->
                                    requestNotificationPermissionIfNeeded()
                                    offlineDownloadManager.enqueueMusicDownload(track)
                                    viewModel.showStatusMessage("Download started: ${track.title}")
                                },
                                onOpenOfflineMusic = {
                                    navigateToTab(Routes.DOWNLOAD)
                                },
                                onRetry = { viewModel.loadMusicInitial() },
                                onOpenBrowser = { showBrowser = true }
                            )
                        }

                        composable(Routes.MOVIES) {
                            MoviesScreen(
                                moviesState = moviesState,
                                homeSectionsState = movieHomeSectionsState,
                                selectedDetailState = selectedMovieDetail,
                                favorites = favorites,
                                selectedCategory = selectedMovieCategory,
                                hasMoreMovies = movieHasMore,
                                isLoadingMore = movieIsLoadingMore,
                                showDetailDialog = activeVideo == null,
                                onOpenDrawer = { uiScope.launch { drawerState.open() } },
                                onSelectCategory = { viewModel.selectMovieCategory(it) },
                                onSearchMovies = { viewModel.searchMovies(it) },
                                onOpenMovie = { viewModel.openMovieDetail(it.id) },
                                onDismissDetail = { viewModel.dismissMovieDetail() },
                                onPlayMovieStream = { movie, stream ->
                                    val matchedEp = movie.episodes.firstOrNull { ep ->
                                        ep.streams.any { it.url == stream.url }
                                    } ?: movie.episodes.firstOrNull()
                                    val cleanBase = matchedEp?.let { ep ->
                                        if (movie.title.endsWith(" • ${ep.title}")) {
                                            movie.title.removeSuffix(" • ${ep.title}")
                                        } else movie.title
                                    } ?: movie.title
                                    val displayTitle = if (matchedEp != null && !movie.title.endsWith(" • ${matchedEp.title}")) {
                                        "$cleanBase • ${matchedEp.title}"
                                    } else {
                                        movie.title
                                    }
                                    viewModel.playVideo(
                                        title = displayTitle,
                                        subtitle = stream.label,
                                        streamUrl = stream.url,
                                        contentType = PlaybackContentType.MOVIE,
                                        userAgent = stream.userAgent,
                                        referrer = stream.referrer,
                                        origin = stream.origin,
                                        headers = stream.headers,
                                        isWebEmbed = stream.isWebEmbed,
                                        streamType = stream.streamType,
                                        alternativeStreams = movie.streams.map { ms ->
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
                                        },
                                        episodes = movie.episodes,
                                        selectedEpisodeNumber = matchedEp?.number,
                                        subtitles = movie.subtitles,
                                        baseTitle = cleanBase
                                    )
                                },
                                onToggleFavorite = { movie, isFav ->
                                    viewModel.toggleFavorite(
                                        rawKey = movie.id,
                                        type = FavoriteType.MOVIE,
                                        title = movie.title,
                                        subtitle = movie.year,
                                        imageUrl = movie.posterUrl,
                                        streamUrl = null,
                                        isCurrentlyFavorite = isFav
                                    )
                                },
                                onLoadMore = { viewModel.loadMoreMovies() },
                                onRetry = { viewModel.refreshMovies() },
                                onOpenBrowser = { showBrowser = true }
                            )
                        }

                        composable(Routes.YOUTUBE) {
                            YouTubeScreen(
                                videosState = youtubeVideosState,
                                selectedCategory = youtubeSelectedCategory,
                                searchQuery = youtubeSearchQuery,
                                activeSearchQuery = youtubeActiveSearchQuery,
                                suggestions = youtubeSuggestions,
                                hasMore = youtubeNextPageToken != null,
                                isLoadingMore = youtubeIsLoadingMore,
                                favorites = favorites,
                                hasMiniPlayer = (activeYouTubeVideo != null && isYouTubeMinimized) ||
                                    musicPlayerState.currentTrack != null,
                                onOpenDrawer = { uiScope.launch { drawerState.open() } },
                                onResetHome = { viewModel.resetYouTubeToHome() },
                                onSelectCategory = { viewModel.selectYouTubeCategory(it) },
                                onSearchQueryChange = { viewModel.onYouTubeSearchQueryChanged(it) },
                                onSearchSubmit = { viewModel.submitYouTubeSearch(it) },
                                onClearSearch = { viewModel.clearYouTubeSearch() },
                                onSuggestionClick = { suggestion -> viewModel.submitYouTubeSearch(suggestion) },
                                onClearSuggestions = { viewModel.clearYouTubeSuggestions() },
                                onOpenVideo = { video ->
                                    musicController.pause()
                                    isMusicExpanded = false
                                    requestNotificationPermissionIfNeeded()
                                    viewModel.openYouTubeVideo(video)
                                },
                                onDownloadVideo = { video ->
                                    requestNotificationPermissionIfNeeded()
                                    downloadTargetYouTubeVideo = video
                                },
                                onLoadMore = { viewModel.loadMoreYouTube() },
                                onToggleFavorite = { video, isFav ->
                                    viewModel.toggleFavorite(
                                        rawKey = video.id,
                                        type = FavoriteType.VIDEO,
                                        title = video.title,
                                        subtitle = video.channel,
                                        imageUrl = video.thumb,
                                        streamUrl = "https://youtu.be/${video.id}",
                                        isCurrentlyFavorite = isFav
                                    )
                                },
                                onRetry = { viewModel.loadYouTubeInitial() },
                                onAutoRefreshAll = { viewModel.syncYouTubeAllIfNeeded() },
                                onOpenBrowser = { showBrowser = true }
                            )
                        }

                        composable(Routes.DOWNLOAD) {
                            DownloadScreen(
                                downloads = offlineDownloads,
                                hasMiniPlayer = (activeYouTubeVideo != null && isYouTubeMinimized) ||
                                    musicPlayerState.currentTrack != null,
                                onOpenDrawer = { uiScope.launch { drawerState.open() } },
                                onOpenBrowser = { showBrowser = true },
                                onBrowseMusic = { navigateToTab(Routes.MUSIC) },
                                onBrowseYouTube = { navigateToTab(Routes.YOUTUBE) },
                                onPauseDownload = { offlineDownloadManager.pauseDownload(it) },
                                onResumeDownload = { id ->
                                    requestNotificationPermissionIfNeeded()
                                    offlineDownloadManager.resumeDownload(id)
                                },
                                onDeleteDownload = { offlineDownloadManager.deleteDownload(it) },
                                onPlayOffline = { item ->
                                    val localUri = offlineDownloadManager.getPlayableLocalUri(item)
                                    if (localUri == null) {
                                        viewModel.showStatusMessage("Offline file not found. Please re-download.")
                                    } else if (item.mediaType == DownloadMediaType.VIDEO ||
                                        OfflineDownloadManager.isPlayableVideoFile(item)
                                    ) {
                                        musicController.pause()
                                        isMusicExpanded = false
                                        viewModel.closeYouTubeVideo()
                                        viewModel.playVideo(
                                            title = item.title,
                                            subtitle = listOfNotNull(
                                                item.subtitle.takeIf { it.isNotBlank() },
                                                item.quality.takeIf { it.isNotBlank() },
                                                "Offline Video"
                                            ).joinToString(" • "),
                                            streamUrl = localUri,
                                            contentType = PlaybackContentType.MOVIE
                                        )
                                    } else {
                                        val offlineAudioQueue = offlineDownloads
                                            .filter {
                                                it.status == DownloadStatus.COMPLETED &&
                                                    OfflineDownloadManager.isPlayableAudioFile(it)
                                            }
                                            .mapNotNull { dlItem ->
                                                val uri = offlineDownloadManager.getPlayableLocalUri(dlItem)
                                                    ?: return@mapNotNull null
                                                val parts = dlItem.subtitle.split(" • ")
                                                MusicTrack(
                                                    id = dlItem.id,
                                                    title = dlItem.title,
                                                    artist = parts.firstOrNull()?.takeIf { it.isNotBlank() }
                                                        ?: "Offline Audio",
                                                    album = parts.getOrNull(1) ?: dlItem.quality,
                                                    durationSeconds = 0,
                                                    imageUrl = dlItem.posterUrl,
                                                    audioUrl = uri
                                                )
                                            }
                                        val selectedTrack = offlineAudioQueue.firstOrNull { it.id == item.id }
                                            ?: MusicTrack(
                                                id = item.id,
                                                title = item.title,
                                                artist = item.subtitle.ifBlank { "Offline Audio" },
                                                album = item.quality,
                                                durationSeconds = 0,
                                                imageUrl = item.posterUrl,
                                                audioUrl = localUri
                                            )
                                        requestNotificationPermissionIfNeeded()
                                        viewModel.closeVideo()
                                        viewModel.closeYouTubeVideo()
                                        musicController.playTrack(
                                            selectedTrack,
                                            offlineAudioQueue.ifEmpty { listOf(selectedTrack) }
                                        )
                                        isMusicExpanded = true
                                    }
                                }
                            )
                        }

                        composable(Routes.LIVE_SCORE) {
                            LaunchedEffect(selectedScoreSport) {
                                viewModel.loadSportScores(selectedScoreSport)
                            }
                            ScoreScreen(
                                selectedSport = selectedScoreSport,
                                scoreStates = scoreStates,
                                refreshingSports = refreshingScoreSports,
                                soccerStages = soccerStageChips,
                                onBack = { navController.popBackStack() },
                                onOpenDrawer = { uiScope.launch { drawerState.open() } },
                                onSelectSport = { sport -> viewModel.selectScoreSport(sport) },
                                onRefresh = { sport, forceRefresh ->
                                    viewModel.loadSportScores(sport, forceRefresh = forceRefresh)
                                    if (sport == ScoreSportType.FOOTBALL) {
                                        viewModel.loadSoccerStages(forceRefresh = forceRefresh)
                                    }
                                },
                                onSearchStages = { query ->
                                    viewModel.loadSoccerStages(query = query)
                                },
                                onWatchMatch = { matchId -> viewModel.watchMatchById(matchId) },
                                onOpenBrowser = { showBrowser = true }
                            )
                        }
                    }
                }
            }
        }
        }

        if (showNetworkStreamDialog) {
            NetworkStreamDialog(
                onDismiss = { showNetworkStreamDialog = false },
                onPlayStream = { ch ->
                    playChannelItem(ch, PlaybackContentType.TV_CHANNEL)
                },
                onSaveAndPlay = { playlist, ch ->
                    customPlaylists = localMediaStore.addPlaylist(playlist)
                    playChannelItem(ch, PlaybackContentType.TV_CHANNEL)
                }
            )
        }

        if (showCustomPlaylistsDialog) {
            CustomPlaylistsDialog(
                localMediaStore = localMediaStore,
                playlists = customPlaylists,
                onPlaylistsChanged = { customPlaylists = it },
                onPlayChannel = { ch ->
                    playChannelItem(ch, PlaybackContentType.TV_CHANNEL)
                },
                onDismiss = { showCustomPlaylistsDialog = false }
            )
        }

        if (showPrivacyPolicyDialog) {
            PrivacyPolicyDialog(
                onOpenTelegram = openTelegramChannel,
                onDismiss = { showPrivacyPolicyDialog = false }
            )
        }

        AnimatedVisibility(
            visible = isMusicExpanded && musicPlayerState.currentTrack != null && activeVideo == null && activeYouTubeVideo == null,
            enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut()
        ) {
            val activeMusicTrack = musicPlayerState.currentTrack
            val isMusicFav = activeMusicTrack != null && favorites.any {
                it.itemType == FavoriteType.TRACK.name && it.streamUrl == activeMusicTrack.audioUrl
            }
            val activeMusicDownload = activeMusicTrack?.let { track ->
                offlineDownloads.firstOrNull { it.remoteUrl.equals(track.audioUrl.trim(), ignoreCase = true) }
            }
            ExpandedMusicPlayer(
                playerState = musicPlayerState,
                isFavorite = isMusicFav,
                isDownloaded = activeMusicDownload?.status == DownloadStatus.COMPLETED ||
                    (activeMusicTrack != null && OfflineDownloadManager.isLocalOfflineUri(activeMusicTrack.audioUrl)),
                isDownloading = activeMusicDownload?.status == DownloadStatus.DOWNLOADING ||
                    activeMusicDownload?.status == DownloadStatus.QUEUED,
                onToggleFavorite = { track ->
                    viewModel.toggleFavorite(
                        rawKey = track.id,
                        type = FavoriteType.TRACK,
                        title = track.title,
                        subtitle = track.artist,
                        imageUrl = track.imageUrl,
                        streamUrl = track.audioUrl,
                        isCurrentlyFavorite = isMusicFav
                    )
                },
                onDownloadTrack = { track ->
                    requestNotificationPermissionIfNeeded()
                    offlineDownloadManager.enqueueMusicDownload(track)
                    viewModel.showStatusMessage("Download started: ${track.title}")
                },
                onTogglePlayPause = { musicController.togglePlayPause() },
                onPrevious = { musicController.skipToPrevious() },
                onNext = { musicController.skipToNext() },
                onSeekTo = { musicController.seekTo(it) },
                onSelectSpeed = { musicController.setPlaybackSpeed(it) },
                onToggleShuffle = { musicController.toggleShuffle() },
                onCycleRepeat = { musicController.cycleRepeatMode() },
                onSelectQueueTrack = { idx ->
                    musicController.playQueue(
                        tracks = musicPlayerState.queue,
                        startIndex = idx,
                        shuffle = musicPlayerState.shuffleEnabled
                    )
                },
                onMinimize = { isMusicExpanded = false },
                onClose = {
                    isMusicExpanded = false
                    musicController.stopAndClear()
                }
            )
        }

        val currentVideo = activeVideo
        if (currentVideo != null) {
            val loadedMatches = (matchesState as? com.example.data.model.UiState.Success)?.data.orEmpty()
            val loadedSportsChannels = (sportsChannelsState as? com.example.data.model.UiState.Success)?.data.orEmpty()
            val loadedTvChannels = (tvChannelsState as? com.example.data.model.UiState.Success)?.data.orEmpty()
            val loadedMovies = (moviesState as? com.example.data.model.UiState.Success)?.data.orEmpty()
            val playerMatches = remember(loadedMatches) {
                loadedMatches
                    .filter { it.category != com.example.data.model.MatchCategory.ENDED }
                    .sortedWith(
                        compareBy(
                            {
                                when (it.category) {
                                    com.example.data.model.MatchCategory.LIVE -> 0
                                    com.example.data.model.MatchCategory.TODAY -> 1
                                    com.example.data.model.MatchCategory.TOMORROW -> 2
                                    com.example.data.model.MatchCategory.UPCOMING -> 3
                                    com.example.data.model.MatchCategory.ENDED -> 4
                                }
                            },
                            { it.startTimeMillis ?: Long.MAX_VALUE }
                        )
                    )
            }
            VideoPlayerOverlay(
                playback = currentVideo,
                dataSaverEnabled = dataSaverEnabled,
                relatedMatches = playerMatches,
                relatedSportsChannels = loadedSportsChannels,
                relatedTvChannels = loadedTvChannels,
                relatedMovies = loadedMovies,
                selectedMovieDetail = selectedMovieDetail,
                onSelectStream = { stream -> viewModel.switchActiveStream(stream) },
                onSelectEpisode = { ep -> viewModel.switchMovieEpisode(ep) },
                onSelectRelatedMatch = { match, stream ->
                    viewModel.playVideo(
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
                },
                onSelectRelatedSportsChannel = { ch ->
                    viewModel.playVideo(
                        title = ch.name,
                        subtitle = ch.group,
                        streamUrl = ch.streamUrl,
                        contentType = PlaybackContentType.SPORTS_CHANNEL,
                        userAgent = ch.userAgent,
                        referrer = ch.referrer,
                        origin = ch.origin,
                        headers = ch.headers,
                        drmScheme = ch.drmScheme,
                        drmLicenseUrl = ch.drmLicenseUrl,
                        clearKey = ch.clearKey
                    )
                },
                onSelectRelatedTvChannel = { ch ->
                    viewModel.playVideo(
                        title = ch.name,
                        subtitle = ch.group,
                        streamUrl = ch.streamUrl,
                        contentType = PlaybackContentType.TV_CHANNEL,
                        userAgent = ch.userAgent,
                        referrer = ch.referrer,
                        origin = ch.origin,
                        headers = ch.headers,
                        drmScheme = ch.drmScheme,
                        drmLicenseUrl = ch.drmLicenseUrl,
                        clearKey = ch.clearKey
                    )
                },
                onOpenRelatedMovie = { movie -> viewModel.openMovieDetail(movie.id) },
                onDismissMovieDetail = { viewModel.dismissMovieDetail() },
                onPlayMovieStream = { movie, stream ->
                    val matchedEp = movie.episodes.firstOrNull { ep ->
                        ep.streams.any { it.url == stream.url }
                    } ?: movie.episodes.firstOrNull()
                    val cleanBase = matchedEp?.let { ep ->
                        if (movie.title.endsWith(" • ${ep.title}")) {
                            movie.title.removeSuffix(" • ${ep.title}")
                        } else movie.title
                    } ?: movie.title
                    val displayTitle = if (matchedEp != null && !movie.title.endsWith(" • ${matchedEp.title}")) {
                        "$cleanBase • ${matchedEp.title}"
                    } else {
                        movie.title
                    }
                    viewModel.playVideo(
                        title = displayTitle,
                        subtitle = stream.label,
                        streamUrl = stream.url,
                        contentType = PlaybackContentType.MOVIE,
                        userAgent = stream.userAgent,
                        referrer = stream.referrer,
                        origin = stream.origin,
                        headers = stream.headers,
                        isWebEmbed = stream.isWebEmbed,
                        streamType = stream.streamType,
                        alternativeStreams = movie.streams.map { ms ->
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
                        },
                        episodes = movie.episodes,
                        selectedEpisodeNumber = matchedEp?.number,
                        subtitles = movie.subtitles,
                        baseTitle = cleanBase
                    )
                },
                onRefreshMatches = { viewModel.loadMatches() },
                onDismiss = { viewModel.closeVideo() }
            )
        }

        val currentYouTube = activeYouTubeVideo
        if (currentYouTube != null) {
            val loadedYouTubeVideos = (youtubeVideosState as? com.example.data.model.UiState.Success)?.data.orEmpty()
            val isYouTubeFav = favorites.any {
                it.itemType == FavoriteType.VIDEO.name && it.streamUrl == "https://youtu.be/${currentYouTube.id}"
            }
            YouTubePlayerOverlay(
                video = currentYouTube,
                relatedVideos = youtubeRelatedVideos.ifEmpty { loadedYouTubeVideos },
                isMinimized = isYouTubeMinimized,
                isFavorite = isYouTubeFav,
                onToggleFavorite = {
                    viewModel.toggleFavorite(
                        rawKey = currentYouTube.id,
                        type = FavoriteType.VIDEO,
                        title = currentYouTube.title,
                        subtitle = currentYouTube.channel,
                        imageUrl = currentYouTube.thumb,
                        streamUrl = "https://youtu.be/${currentYouTube.id}",
                        isCurrentlyFavorite = isYouTubeFav
                    )
                },
                onMinimize = { viewModel.minimizeYouTubeVideo() },
                onDownloadVideo = {
                    requestNotificationPermissionIfNeeded()
                    downloadTargetYouTubeVideo = currentYouTube
                },
                onSelectVideo = {
                    requestNotificationPermissionIfNeeded()
                    viewModel.openYouTubeVideo(it)
                },
                onDismiss = { viewModel.closeYouTubeVideo() }
            )
        }

        downloadTargetYouTubeVideo?.let { targetYt ->
            YouTubeDownloadSheet(
                video = targetYt,
                onDismiss = { downloadTargetYouTubeVideo = null },
                onStatusMessage = { msg -> viewModel.showStatusMessage(msg) },
                onOpenDownloads = { navigateToTab(Routes.DOWNLOAD) },
                onPlayOfflineItem = { item ->
                    val localUri = offlineDownloadManager.getPlayableLocalUri(item)
                    if (localUri == null) {
                        viewModel.showStatusMessage("Offline file not found.")
                    } else if (item.mediaType == DownloadMediaType.VIDEO ||
                        OfflineDownloadManager.isPlayableVideoFile(item)
                    ) {
                        musicController.pause()
                        isMusicExpanded = false
                        viewModel.closeYouTubeVideo()
                        viewModel.playVideo(
                            title = item.title,
                            subtitle = "${item.quality} • Offline Video",
                            streamUrl = localUri,
                            contentType = PlaybackContentType.MOVIE
                        )
                    } else {
                        val track = MusicTrack(
                            id = item.id,
                            title = item.title,
                            artist = item.subtitle.ifBlank { "Offline Audio" },
                            album = item.quality,
                            durationSeconds = 0,
                            imageUrl = item.posterUrl,
                            audioUrl = localUri
                        )
                        viewModel.closeVideo()
                        viewModel.closeYouTubeVideo()
                        musicController.playTrack(track, listOf(track))
                        isMusicExpanded = true
                    }
                }
            )
        }

        AnimatedVisibility(
            visible = showBrowser,
            enter = slideInVertically(initialOffsetY = { it / 4 }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it / 4 }) + fadeOut()
        ) {
            BrowserScreen(
                onCloseBrowser = { showBrowser = false }
            )
        }
    }
}
