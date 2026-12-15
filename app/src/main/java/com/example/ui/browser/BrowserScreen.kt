package com.example.ui.browser

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.ui.player.PlaybackEnvironment
import com.example.ui.theme.DeepPitchSurface
import com.example.ui.theme.ElevatedPitchSurface
import com.example.ui.theme.FreshLime
import com.example.ui.theme.LimeContainer
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OutlinePitch
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarmGold
import kotlinx.coroutines.launch
import java.io.ByteArrayInputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

@Composable
fun BrowserScreen(
    onCloseBrowser: () -> Unit
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val storage = remember(appContext) { BrowserStorage(appContext) }
    val focusManager = LocalFocusManager.current
    val omniboxFocusRequester = remember { FocusRequester() }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    var defaultEngine by remember { mutableStateOf(storage.loadDefaultEngine()) }
    var defaultAdBlock by remember { mutableStateOf(storage.loadAdBlockEnabled()) }
    var defaultDarkReader by remember { mutableStateOf(storage.loadDarkReaderEnabled()) }
    var bookmarks by remember { mutableStateOf(storage.loadBookmarks()) }
    var history by remember { mutableStateOf(storage.loadHistory()) }

    val tabs = remember {
        mutableStateListOf(
            BrowserTab(
                id = UUID.randomUUID().toString(),
                engine = defaultEngine,
                adBlockEnabled = defaultAdBlock,
                isDarkReader = defaultDarkReader
            )
        )
    }
    var activeTabId by remember { mutableStateOf(tabs.first().id) }
    val activeTab = tabs.firstOrNull { it.id == activeTabId } ?: tabs.first()

    val webViews = remember { mutableStateMapOf<String, WebView>() }
    val adBlockLookup = remember { ConcurrentHashMap<String, Boolean>() }

    LaunchedEffect(tabs.toList()) {
        tabs.forEach { t -> adBlockLookup[t.id] = t.adBlockEnabled }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViews.values.forEach { PlaybackEnvironment.safeDestroyWebView(it) }
            webViews.clear()
        }
    }

    var isEditingOmnibox by remember(activeTab.id) { mutableStateOf(false) }
    var omniboxText by remember(activeTab.id, activeTab.url) { mutableStateOf(activeTab.url) }
    var findInPageVisible by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }

    var showToolsSheet by remember { mutableStateOf(false) }
    var showTabSwitcher by remember { mutableStateOf(false) }
    var showMultiEngineSheet by remember { mutableStateOf(false) }
    var bookmarksHistoryTab by remember { mutableIntStateOf(-1) }

    fun updateTab(tabId: String, transform: (BrowserTab) -> BrowserTab) {
        val idx = tabs.indexOfFirst { it.id == tabId }
        if (idx >= 0) {
            tabs[idx] = transform(tabs[idx])
        }
    }

    fun showMessage(msg: String) {
        coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
    }

    fun openUrlInTab(tabId: String, rawInput: String, engineOverride: SearchEngineOption? = null) {
        val tab = tabs.firstOrNull { it.id == tabId } ?: return
        val engine = engineOverride ?: tab.engine
        val targetUrl = BrowserEngineHelper.resolveOmniboxInput(rawInput, engine)
        if (targetUrl.isBlank()) return
        val inferredQuery = if (BrowserEngineHelper.isValidNavigableWebUrl(rawInput.trim())) {
            BrowserEngineHelper.extractQueryFromUrlOrEmpty(targetUrl)
        } else {
            rawInput.trim()
        }
        isEditingOmnibox = false
        focusManager.clearFocus()
        updateTab(tabId) { current ->
            current.copy(
                url = targetUrl,
                engine = engine,
                title = BrowserEngineHelper.extractDomain(targetUrl).ifBlank { current.title },
                isLoading = true,
                progress = 12,
                lastQuery = inferredQuery.ifBlank { current.lastQuery }
            )
        }
        webViews[tabId]?.loadUrl(targetUrl)
    }

    fun openNewTab(incognito: Boolean, initialUrl: String = "") {
        val newTab = BrowserTab(
            id = UUID.randomUUID().toString(),
            title = if (incognito) "Incognito Tab" else "New Tab",
            url = initialUrl,
            engine = defaultEngine,
            isIncognito = incognito,
            adBlockEnabled = defaultAdBlock,
            isDarkReader = defaultDarkReader
        )
        tabs.add(newTab)
        activeTabId = newTab.id
        isEditingOmnibox = false
        omniboxText = initialUrl
    }

    fun closeTab(tabId: String) {
        val wv = webViews.remove(tabId)
        PlaybackEnvironment.safeDestroyWebView(wv)
        adBlockLookup.remove(tabId)
        val removedIdx = tabs.indexOfFirst { it.id == tabId }
        if (removedIdx >= 0) {
            tabs.removeAt(removedIdx)
        }
        if (tabs.isEmpty()) {
            val fresh = BrowserTab(
                id = UUID.randomUUID().toString(),
                engine = defaultEngine,
                adBlockEnabled = defaultAdBlock,
                isDarkReader = defaultDarkReader
            )
            tabs.add(fresh)
            activeTabId = fresh.id
        } else if (activeTabId == tabId) {
            val nextIdx = (removedIdx - 1).coerceIn(0, tabs.lastIndex)
            activeTabId = tabs[nextIdx].id
        }
    }

    fun navigateHome(tabId: String) {
        isEditingOmnibox = false
        findInPageVisible = false
        webViews[tabId]?.stopLoading()
        updateTab(tabId) {
            it.copy(
                title = if (it.isIncognito) "Incognito Tab" else "New Tab",
                url = "",
                isLoading = false,
                progress = 0
            )
        }
    }

    BackHandler {
        when {
            showToolsSheet -> showToolsSheet = false
            showTabSwitcher -> showTabSwitcher = false
            showMultiEngineSheet -> showMultiEngineSheet = false
            bookmarksHistoryTab >= 0 -> bookmarksHistoryTab = -1
            findInPageVisible -> {
                findInPageVisible = false
                webViews[activeTab.id]?.clearMatches()
            }
            isEditingOmnibox -> {
                isEditingOmnibox = false
                focusManager.clearFocus()
                omniboxText = activeTab.url
            }
            webViews[activeTab.id]?.canGoBack() == true -> {
                webViews[activeTab.id]?.goBack()
            }
            activeTab.url.isNotBlank() -> navigateHome(activeTab.id)
            else -> onCloseBrowser()
        }
    }

    val isBookmarked = remember(bookmarks, activeTab.url) {
        activeTab.url.isNotBlank() && bookmarks.any { it.url.equals(activeTab.url, ignoreCase = true) }
    }

    val barContainerColor = if (activeTab.isIncognito) Color(0xFF171424) else DeepPitchSurface
    val omniboxFillColor = if (activeTab.isIncognito) Color(0xFF231E36) else ElevatedPitchSurface

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack),
        containerColor = ObsidianBlack,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(barContainerColor)
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Engine Selector Badge
                    val engineAccent = Color(activeTab.engine.accentColorHex)
                    Surface(
                        color = if (activeTab.isIncognito) Color(0xFF312E81) else omniboxFillColor,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, OutlinePitch),
                        modifier = Modifier
                            .height(42.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { showMultiEngineSheet = true }
                            .testTag("omnibox_engine_selector")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 9.dp)
                        ) {
                            if (activeTab.isIncognito) {
                                Icon(
                                    imageVector = Icons.Filled.VisibilityOff,
                                    contentDescription = "Incognito",
                                    tint = Color(0xFFDDD6FE),
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Text(
                                    text = activeTab.engine.shortBadge,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = engineAccent
                                )
                            }
                            Icon(
                                imageVector = Icons.Filled.KeyboardArrowDown,
                                contentDescription = "Switch Search Engine",
                                tint = TextSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    // Chrome Pill Omnibox
                    Surface(
                        color = omniboxFillColor,
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isEditingOmnibox) FreshLime else OutlinePitch
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .clickable {
                                if (!isEditingOmnibox) {
                                    isEditingOmnibox = true
                                    omniboxText = activeTab.url.ifBlank { activeTab.lastQuery }
                                }
                            }
                            .testTag("browser_omnibox_pill")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp)
                        ) {
                            if (isEditingOmnibox) {
                                Icon(
                                    imageVector = Icons.Filled.Search,
                                    contentDescription = null,
                                    tint = FreshLime,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(modifier = Modifier.weight(1f)) {
                                    if (omniboxText.isEmpty()) {
                                        Text(
                                            text = "Search ${activeTab.engine.displayName} or enter URL…",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    BasicTextField(
                                        value = omniboxText,
                                        onValueChange = { omniboxText = it },
                                        singleLine = true,
                                        cursorBrush = SolidColor(FreshLime),
                                        textStyle = TextStyle(
                                            color = TextPrimary,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium
                                        ),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                        keyboardActions = KeyboardActions(
                                            onGo = { openUrlInTab(activeTab.id, omniboxText) }
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .focusRequester(omniboxFocusRequester)
                                            .testTag("browser_omnibox_input")
                                    )
                                }
                                if (omniboxText.isNotEmpty()) {
                                    IconButton(
                                        onClick = { omniboxText = "" },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Clear URL",
                                            tint = TextSecondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            } else {
                                val hasWeb = activeTab.url.isNotBlank()
                                Icon(
                                    imageVector = when {
                                        !hasWeb -> Icons.Filled.Search
                                        BrowserEngineHelper.isHttpsUrl(activeTab.url) -> Icons.Filled.Lock
                                        else -> Icons.Filled.Public
                                    },
                                    contentDescription = null,
                                    tint = if (hasWeb && BrowserEngineHelper.isHttpsUrl(activeTab.url)) FreshLime else TextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (hasWeb) {
                                        BrowserEngineHelper.extractDomain(activeTab.url).ifBlank { activeTab.url }
                                    } else {
                                        "Search ${activeTab.engine.displayName} or URL"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (hasWeb) TextPrimary else TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (hasWeb) {
                                    IconButton(
                                        onClick = {
                                            val wv = webViews[activeTab.id]
                                            if (activeTab.isLoading) wv?.stopLoading() else wv?.reload()
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (activeTab.isLoading) Icons.Filled.Close else Icons.Filled.Refresh,
                                            contentDescription = if (activeTab.isLoading) "Stop" else "Reload",
                                            tint = FreshLime,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Close Browser button (returns to CricPlay app)
                    IconButton(
                        onClick = onCloseBrowser,
                        modifier = Modifier.testTag("close_browser_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Exit Browser",
                            tint = TextPrimary
                        )
                    }
                }

                // Multi-Search-Engine Quick Switcher Strip while typing in omnibox
                AnimatedVisibility(
                    visible = isEditingOmnibox,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    LaunchedEffect(isEditingOmnibox) {
                        if (isEditingOmnibox) runCatching { omniboxFocusRequester.requestFocus() }
                    }
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 10.dp, bottom = 8.dp)
                    ) {
                        items(SearchEngineOption.entries, key = { it.id }) { engine ->
                            val selected = engine == activeTab.engine
                            val accent = Color(engine.accentColorHex)
                            Surface(
                                color = if (selected) LimeContainer else ElevatedPitchSurface,
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, if (selected) FreshLime else OutlinePitch),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable {
                                        defaultEngine = engine
                                        storage.saveDefaultEngine(engine)
                                        if (omniboxText.isNotBlank()) {
                                            openUrlInTab(activeTab.id, omniboxText, engineOverride = engine)
                                        } else {
                                            updateTab(activeTab.id) { it.copy(engine = engine) }
                                        }
                                    }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = engine.shortBadge,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = accent
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = engine.displayName,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) FreshLime else TextPrimary
                                    )
                                }
                            }
                        }
                    }
                }

                // Find-in-Page Bar
                AnimatedVisibility(
                    visible = findInPageVisible,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ElevatedPitchSurface)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Filled.Search, contentDescription = null, tint = FreshLime, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        BasicTextField(
                            value = findQuery,
                            onValueChange = { q ->
                                findQuery = q
                                if (q.isBlank()) {
                                    webViews[activeTab.id]?.clearMatches()
                                } else {
                                    webViews[activeTab.id]?.findAllAsync(q)
                                }
                            },
                            singleLine = true,
                            cursorBrush = SolidColor(FreshLime),
                            textStyle = TextStyle(color = TextPrimary, fontSize = 14.sp),
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { webViews[activeTab.id]?.findNext(false) }) {
                            Icon(Icons.Filled.ArrowUpward, contentDescription = "Previous Match", tint = TextPrimary)
                        }
                        IconButton(onClick = { webViews[activeTab.id]?.findNext(true) }) {
                            Icon(Icons.Filled.ArrowDownward, contentDescription = "Next Match", tint = TextPrimary)
                        }
                        IconButton(onClick = {
                            findInPageVisible = false
                            findQuery = ""
                            webViews[activeTab.id]?.clearMatches()
                        }) {
                            Icon(Icons.Filled.Close, contentDescription = "Close Find", tint = TextSecondary)
                        }
                    }
                }

                // Slim Chrome Page Load Progress Bar
                if (activeTab.isLoading && activeTab.url.isNotBlank()) {
                    LinearProgressIndicator(
                        progress = { (activeTab.progress.coerceIn(5, 100)) / 100f },
                        color = FreshLime,
                        trackColor = OutlinePitch,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp)
                    )
                }
            }
        },
        bottomBar = {
            Surface(
                color = barContainerColor,
                border = BorderStroke(0.5.dp, OutlinePitch)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .height(56.dp)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    val activeWv = webViews[activeTab.id]
                    val canBack = activeTab.canGoBack || activeTab.url.isNotBlank()
                    IconButton(
                        enabled = canBack,
                        onClick = {
                            if (activeWv != null && activeWv.canGoBack()) {
                                activeWv.goBack()
                            } else {
                                navigateHome(activeTab.id)
                            }
                        },
                        modifier = Modifier.testTag("browser_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = if (canBack) TextPrimary else TextSecondary.copy(alpha = 0.35f)
                        )
                    }

                    IconButton(
                        enabled = activeTab.canGoForward,
                        onClick = { activeWv?.goForward() },
                        modifier = Modifier.testTag("browser_forward_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "Forward",
                            tint = if (activeTab.canGoForward) TextPrimary else TextSecondary.copy(alpha = 0.35f)
                        )
                    }

                    IconButton(
                        onClick = { navigateHome(activeTab.id) },
                        modifier = Modifier.testTag("browser_home_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Home,
                            contentDescription = "Browser Home",
                            tint = if (activeTab.url.isBlank()) FreshLime else TextPrimary
                        )
                    }

                    IconButton(
                        onClick = { showMultiEngineSheet = true },
                        modifier = Modifier.testTag("browser_multi_search_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.TravelExplore,
                            contentDescription = "Multi-Search Engines",
                            tint = FreshLime
                        )
                    }

                    IconButton(
                        enabled = BrowserEngineHelper.isValidNavigableWebUrl(activeTab.url),
                        onClick = {
                            bookmarks = storage.toggleBookmark(activeTab.title, activeTab.url)
                            showMessage(if (isBookmarked) "Bookmark removed" else "Bookmark saved")
                        },
                        modifier = Modifier.testTag("browser_bookmark_button")
                    ) {
                        Icon(
                            imageVector = if (isBookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                            contentDescription = "Toggle Bookmark",
                            tint = when {
                                !BrowserEngineHelper.isValidNavigableWebUrl(activeTab.url) -> TextSecondary.copy(alpha = 0.35f)
                                isBookmarked -> WarmGold
                                else -> TextPrimary
                            }
                        )
                    }

                    // Chrome Tab Counter Badge
                    IconButton(
                        onClick = { showTabSwitcher = true },
                        modifier = Modifier.testTag("browser_tabs_button")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(23.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color.Transparent)
                        ) {
                            Surface(
                                color = Color.Transparent,
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(
                                    2.dp,
                                    if (activeTab.isIncognito) Color(0xFFC4B5FD) else TextPrimary
                                ),
                                modifier = Modifier.size(22.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = tabs.size.coerceAtMost(99).toString(),
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (activeTab.isIncognito) Color(0xFFDDD6FE) else TextPrimary
                                    )
                                }
                            }
                        }
                    }

                    // Chrome Overflow Tools Menu
                    IconButton(
                        onClick = { showToolsSheet = true },
                        modifier = Modifier.testTag("browser_tools_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = "Browser Tools",
                            tint = TextPrimary
                        )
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
            if (activeTab.url.isBlank()) {
                ChromeNewTabHub(
                    activeTab = activeTab,
                    bookmarks = bookmarks,
                    history = history,
                    onFocusSearchBar = {
                        isEditingOmnibox = true
                        omniboxText = ""
                    },
                    onSelectEngine = { engine ->
                        defaultEngine = engine
                        storage.saveDefaultEngine(engine)
                        updateTab(activeTab.id) { it.copy(engine = engine) }
                        isEditingOmnibox = true
                    },
                    onOpenMultiEngineHub = { showMultiEngineSheet = true },
                    onOpenUrl = { url -> openUrlInTab(activeTab.id, url) },
                    onOpenBookmarksSheet = { idx -> bookmarksHistoryTab = idx },
                    onClearHistory = { history = storage.clearHistory() }
                )
            } else {
                val tabId = activeTab.id
                key(tabId) {
                    ChromeTabWebView(
                        tab = activeTab,
                        cachedWebViews = webViews,
                        adBlockLookup = adBlockLookup,
                        onUpdateTab = { transform -> updateTab(tabId, transform) },
                        onBlockedAd = {
                            mainHandler.post {
                                updateTab(tabId) { it.copy(blockedAdsCount = it.blockedAdsCount + 1) }
                            }
                        },
                        onRecordHistory = { title, url ->
                            if (!activeTab.isIncognito) {
                                history = storage.recordHistory(title, url)
                            }
                        },
                        onOpenExternalUri = { uri ->
                            runCatching {
                                val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                appContext.startActivity(intent)
                            }
                        }
                    )
                }
            }
        }
    }

    if (showToolsSheet) {
        BrowserToolsModal(
            activeTab = activeTab,
            isBookmarked = isBookmarked,
            onDismiss = { showToolsSheet = false },
            onForward = { webViews[activeTab.id]?.goForward() },
            onToggleBookmark = {
                bookmarks = storage.toggleBookmark(activeTab.title, activeTab.url)
                showMessage(if (isBookmarked) "Bookmark removed" else "Bookmark saved")
            },
            onReload = { webViews[activeTab.id]?.reload() },
            onShareUrl = {
                if (BrowserEngineHelper.isValidNavigableWebUrl(activeTab.url)) {
                    runCatching {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, activeTab.title)
                            putExtra(Intent.EXTRA_TEXT, activeTab.url)
                        }
                        val chooser = Intent.createChooser(shareIntent, "Share Link").apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        appContext.startActivity(chooser)
                    }
                }
            },
            onCopyUrl = {
                if (BrowserEngineHelper.isValidNavigableWebUrl(activeTab.url)) {
                    val cm = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("URL", activeTab.url))
                    showMessage("Link copied")
                }
            },
            onNewTab = { incognito -> openNewTab(incognito) },
            onOpenBookmarksHistory = { idx -> bookmarksHistoryTab = idx },
            onOpenMultiEngine = { showMultiEngineSheet = true },
            onFindInPage = { findInPageVisible = true },
            onToggleDesktopSite = { enabled ->
                updateTab(activeTab.id) { it.copy(isDesktopMode = enabled) }
                webViews[activeTab.id]?.let { wv ->
                    wv.settings.userAgentString = if (enabled) {
                        BrowserEngineHelper.DESKTOP_USER_AGENT
                    } else {
                        BrowserEngineHelper.MOBILE_USER_AGENT
                    }
                    wv.settings.useWideViewPort = true
                    wv.reload()
                }
            },
            onToggleAdBlock = { enabled ->
                defaultAdBlock = enabled
                storage.saveAdBlockEnabled(enabled)
                updateTab(activeTab.id) { it.copy(adBlockEnabled = enabled) }
            },
            onToggleDarkReader = { enabled ->
                defaultDarkReader = enabled
                storage.saveDarkReaderEnabled(enabled)
                updateTab(activeTab.id) { it.copy(isDarkReader = enabled) }
                webViews[activeTab.id]?.evaluateJavascript(
                    if (enabled) BrowserEngineHelper.DARK_READER_INJECT_JS else BrowserEngineHelper.DARK_READER_REMOVE_JS,
                    null
                )
            },
            onTranslatePage = { langCode ->
                val translated = BrowserEngineHelper.buildGoogleTranslateUrl(activeTab.url, langCode)
                if (translated.isNotBlank()) openUrlInTab(activeTab.id, translated)
            },
            onOpenExternal = {
                if (BrowserEngineHelper.isValidNavigableWebUrl(activeTab.url)) {
                    runCatching {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(activeTab.url)).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        appContext.startActivity(intent)
                    }
                }
            },
            onClearData = {
                history = storage.clearHistory()
                runCatching {
                    CookieManager.getInstance().removeAllCookies(null)
                    CookieManager.getInstance().flush()
                    webViews.values.forEach { it.clearCache(true) }
                }
                showMessage("History, cache & cookies cleared")
            }
        )
    }

    if (showTabSwitcher) {
        BrowserTabSwitcherModal(
            tabs = tabs.toList(),
            activeTabId = activeTab.id,
            onSelectTab = { id ->
                activeTabId = id
                isEditingOmnibox = false
            },
            onCloseTab = { id -> closeTab(id) },
            onNewTab = { incognito -> openNewTab(incognito) },
            onCloseAllTabs = {
                tabs.toList().forEach { closeTab(it.id) }
            },
            onDismiss = { showTabSwitcher = false }
        )
    }

    if (showMultiEngineSheet) {
        MultiSearchEngineSheet(
            initialQuery = activeTab.lastQuery.ifBlank {
                BrowserEngineHelper.extractQueryFromUrlOrEmpty(activeTab.url)
            },
            activeEngine = activeTab.engine,
            onSearchWithEngine = { query, engine ->
                if (query.isBlank()) {
                    openUrlInTab(activeTab.id, engine.homeUrl, engineOverride = engine)
                } else {
                    openUrlInTab(activeTab.id, query, engineOverride = engine)
                }
            },
            onSetDefaultEngine = { engine ->
                defaultEngine = engine
                storage.saveDefaultEngine(engine)
                updateTab(activeTab.id) { it.copy(engine = engine) }
            },
            onDismiss = { showMultiEngineSheet = false }
        )
    }

    if (bookmarksHistoryTab >= 0) {
        BookmarksHistorySheet(
            initialTabIndex = bookmarksHistoryTab,
            bookmarks = bookmarks,
            history = history,
            onOpenUrl = { url -> openUrlInTab(activeTab.id, url) },
            onRemoveBookmark = { id -> bookmarks = storage.removeBookmark(id) },
            onClearHistory = { history = storage.clearHistory() },
            onDismiss = { bookmarksHistoryTab = -1 }
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun ChromeTabWebView(
    tab: BrowserTab,
    cachedWebViews: MutableMap<String, WebView>,
    adBlockLookup: ConcurrentHashMap<String, Boolean>,
    onUpdateTab: ((BrowserTab) -> BrowserTab) -> Unit,
    onBlockedAd: () -> Unit,
    onRecordHistory: (String, String) -> Unit,
    onOpenExternalUri: (Uri) -> Unit
) {
    val latestDarkReader by androidx.compose.runtime.rememberUpdatedState(tab.isDarkReader)
    val latestIsIncognito by androidx.compose.runtime.rememberUpdatedState(tab.isIncognito)
    val latestOnRecordHistory by androidx.compose.runtime.rememberUpdatedState(onRecordHistory)

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            val existing = cachedWebViews[tab.id]
            if (existing != null) {
                (existing.parent as? ViewGroup)?.removeView(existing)
                return@AndroidView existing
            }

            WebView(ctx).apply {
                PlaybackEnvironment.configureSafeWebView(
                    webView = this,
                    userAgent = if (tab.isDesktopMode) {
                        BrowserEngineHelper.DESKTOP_USER_AGENT
                    } else {
                        BrowserEngineHelper.MOBILE_USER_AGENT
                    },
                    mediaPlaybackRequiresUserGesture = true,
                    forceSoftwareLayerOnEmulator = true
                )
                settings.apply {
                    setSupportZoom(true)
                    builtInZoomControls = true
                    displayZoomControls = false
                }
                if (tab.isIncognito) {
                    runCatching { CookieManager.getInstance().setAcceptCookie(false) }
                }

                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                        onUpdateTab {
                            it.copy(
                                progress = newProgress,
                                isLoading = newProgress in 1..99
                            )
                        }
                    }

                    override fun onReceivedTitle(view: WebView?, title: String?) {
                        val clean = title?.trim().orEmpty()
                        if (clean.isNotEmpty()) {
                            onUpdateTab { it.copy(title = clean) }
                        }
                    }
                }

                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): WebResourceResponse? {
                        val url = request?.url?.toString().orEmpty()
                        val blockEnabled = adBlockLookup[tab.id] ?: true
                        if (blockEnabled && BrowserEngineHelper.isBlockedAdHost(url)) {
                            onBlockedAd()
                            return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                        }
                        return super.shouldInterceptRequest(view, request)
                    }

                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val targetUri = request?.url ?: return false
                        val scheme = targetUri.scheme?.lowercase().orEmpty()
                        if (scheme == "http" || scheme == "https") {
                            return false
                        }
                        if (scheme == "mailto" || scheme == "tel") {
                            onOpenExternalUri(targetUri)
                        }
                        return true
                    }

                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                        val safeUrl = url?.trim().orEmpty()
                        onUpdateTab {
                            it.copy(
                                url = safeUrl.ifBlank { it.url },
                                isLoading = true,
                                canGoBack = view?.canGoBack() ?: it.canGoBack,
                                canGoForward = view?.canGoForward() ?: it.canGoForward
                            )
                        }
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        view?.evaluateJavascript(PlaybackEnvironment.EME_GUARD_JS, null)
                        if (latestDarkReader) {
                            view?.evaluateJavascript(BrowserEngineHelper.DARK_READER_INJECT_JS, null)
                        }
                        val safeUrl = url?.trim().orEmpty()
                        val title = view?.title?.trim().orEmpty().ifBlank {
                            BrowserEngineHelper.extractDomain(safeUrl)
                        }
                        onUpdateTab {
                            it.copy(
                                url = safeUrl.ifBlank { it.url },
                                title = title.ifBlank { it.title },
                                isLoading = false,
                                progress = 100,
                                canGoBack = view?.canGoBack() ?: false,
                                canGoForward = view?.canGoForward() ?: false
                            )
                        }
                        if (safeUrl.isNotBlank() && !latestIsIncognito) {
                            latestOnRecordHistory(title, safeUrl)
                        }
                    }

                    override fun onRenderProcessGone(
                        view: WebView?,
                        detail: RenderProcessGoneDetail?
                    ): Boolean {
                        PlaybackEnvironment.safeDestroyWebView(cachedWebViews.remove(tab.id))
                        onUpdateTab { it.copy(isLoading = false) }
                        return true
                    }
                }

                setDownloadListener { downloadUrl, _, _, _, _ ->
                    if (BrowserEngineHelper.isValidNavigableWebUrl(downloadUrl.orEmpty())) {
                        onOpenExternalUri(Uri.parse(downloadUrl))
                    }
                }

                cachedWebViews[tab.id] = this
                if (BrowserEngineHelper.isValidNavigableWebUrl(tab.url)) {
                    loadUrl(tab.url)
                }
            }
        },
        update = { wv ->
            val desiredUa = if (tab.isDesktopMode) {
                BrowserEngineHelper.DESKTOP_USER_AGENT
            } else {
                BrowserEngineHelper.MOBILE_USER_AGENT
            }
            if (wv.settings.userAgentString != desiredUa) {
                wv.settings.userAgentString = desiredUa
            }
            if (BrowserEngineHelper.isValidNavigableWebUrl(tab.url) &&
                wv.url.isNullOrBlank() &&
                !tab.isLoading
            ) {
                wv.loadUrl(tab.url)
            }
        },
        onRelease = { view ->
            (view.parent as? ViewGroup)?.removeView(view)
        }
    )
}
