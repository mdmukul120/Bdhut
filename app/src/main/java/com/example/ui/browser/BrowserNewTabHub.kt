package com.example.ui.browser

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.DeepPitchSurface
import com.example.ui.theme.ElevatedPitchSurface
import com.example.ui.theme.FreshLime
import com.example.ui.theme.LimeContainer
import com.example.ui.theme.MintGlow
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OutlinePitch
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarmGold

@Composable
fun ChromeNewTabHub(
    activeTab: BrowserTab,
    bookmarks: List<BrowserBookmark>,
    history: List<BrowserHistoryEntry>,
    onFocusSearchBar: () -> Unit,
    onSelectEngine: (SearchEngineOption) -> Unit,
    onOpenMultiEngineHub: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onOpenBookmarksSheet: (Int) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isIncognito = activeTab.isIncognito
    val engineAccent = Color(activeTab.engine.accentColorHex)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(if (isIncognito) Color(0xFF0E0D16) else ObsidianBlack),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
        ) {
            // Hero Chrome-style Banner & Search Box
            item(key = "chrome_hero") {
                Surface(
                    color = Color.Transparent,
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isIncognito) Color(0xFF7C3AED).copy(alpha = 0.45f) else OutlinePitch
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = if (isIncognito) {
                                        listOf(Color(0xFF231B38), Color(0xFF13111E))
                                    } else {
                                        listOf(LimeContainer.copy(alpha = 0.45f), DeepPitchSurface)
                                    }
                                )
                            )
                            .padding(horizontal = 18.dp, vertical = 20.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isIncognito) Color(0xFF4C1D95) else FreshLime.copy(alpha = 0.18f)
                                    )
                            ) {
                                Icon(
                                    imageVector = if (isIncognito) Icons.Filled.VisibilityOff else Icons.Filled.Public,
                                    contentDescription = null,
                                    tint = if (isIncognito) Color(0xFFDDD6FE) else FreshLime,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = if (isIncognito) "Incognito Search" else "CricPlay Chrome",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = TextPrimary
                                )
                                Text(
                                    text = if (isIncognito) {
                                        "History won't be saved on this tab"
                                    } else {
                                        "Engine: ${activeTab.engine.displayName} • Fast Multi-Search"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isIncognito) Color(0xFFC4B5FD) else TextSecondary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Chrome-style large search pill
                        Surface(
                            color = if (isIncognito) Color(0xFF1F1B2E) else ElevatedPitchSurface,
                            shape = RoundedCornerShape(28.dp),
                            border = BorderStroke(1.dp, if (isIncognito) Color(0xFF6D28D9) else OutlinePitch),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(28.dp))
                                .clickable(onClick = onFocusSearchBar)
                                .testTag("browser_hero_search_pill")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(engineAccent.copy(alpha = 0.22f))
                                ) {
                                    Text(
                                        text = activeTab.engine.shortBadge,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = engineAccent
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Search ${activeTab.engine.displayName} or type URL…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = Icons.Filled.Search,
                                    contentDescription = "Search",
                                    tint = if (isIncognito) Color(0xFFC4B5FD) else FreshLime,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Privacy / AdBlocker + Multi-Search badge strip
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = if (activeTab.adBlockEnabled) MintGlow.copy(alpha = 0.14f) else ElevatedPitchSurface,
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(
                                    1.dp,
                                    if (activeTab.adBlockEnabled) MintGlow.copy(alpha = 0.45f) else OutlinePitch
                                )
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Shield,
                                        contentDescription = null,
                                        tint = if (activeTab.adBlockEnabled) MintGlow else TextSecondary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = if (activeTab.adBlockEnabled) "AdShield Active" else "AdShield Off",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (activeTab.adBlockEnabled) MintGlow else TextSecondary
                                    )
                                }
                            }

                            Surface(
                                color = LimeContainer,
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, FreshLime.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable(onClick = onOpenMultiEngineHub)
                                    .testTag("open_multi_engine_hub_chip")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.TravelExplore,
                                        contentDescription = null,
                                        tint = FreshLime,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "All 10 Search Engines",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = FreshLime
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Multi-Search-Engine Carousel
            item(key = "engine_carousel") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Search Engines",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(SearchEngineOption.entries, key = { it.id }) { engine ->
                            val selected = engine == activeTab.engine
                            val accent = Color(engine.accentColorHex)
                            Surface(
                                color = if (selected) LimeContainer else DeepPitchSurface,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) FreshLime else OutlinePitch
                                ),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onSelectEngine(engine) }
                                    .testTag("home_engine_chip_${engine.id}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .background(accent.copy(alpha = 0.22f))
                                    ) {
                                        Text(
                                            text = engine.shortBadge,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            fontWeight = FontWeight.ExtraBold,
                                            color = accent
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(7.dp))
                                    Text(
                                        text = engine.displayName,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) FreshLime else TextPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Speed Dial Shortcuts (4 columns x 2 rows)
            item(key = "speed_dials") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Quick Shortcuts",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    val rows = BrowserEngineHelper.defaultSpeedDials.chunked(4)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        rows.forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowItems.forEach { dial ->
                                    val accent = Color(dial.accentHex)
                                    Surface(
                                        color = DeepPitchSurface,
                                        shape = RoundedCornerShape(16.dp),
                                        border = BorderStroke(1.dp, OutlinePitch),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(16.dp))
                                            .clickable { onOpenUrl(dial.url) }
                                            .testTag("speed_dial_${dial.title.lowercase()}")
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 12.dp)
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(CircleShape)
                                                    .background(accent.copy(alpha = 0.20f))
                                            ) {
                                                Text(
                                                    text = dial.badge,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = accent
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = dial.title,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bookmarks Section
            if (bookmarks.isNotEmpty()) {
                item(key = "bookmarks_strip") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.Bookmark,
                                    contentDescription = null,
                                    tint = WarmGold,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Bookmarks",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                            }
                            TextButton(onClick = { onOpenBookmarksSheet(0) }) {
                                Text("See All", color = FreshLime, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(bookmarks.take(10), key = { it.id }) { bm ->
                                Surface(
                                    color = DeepPitchSurface,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, OutlinePitch),
                                    modifier = Modifier
                                        .widthIn(min = 120.dp, max = 180.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { onOpenUrl(bm.url) }
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text(
                                            text = bm.title,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = BrowserEngineHelper.extractDomain(bm.url),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary,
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

            // Recent History
            if (history.isNotEmpty() && !isIncognito) {
                item(key = "recent_history_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.History,
                                contentDescription = null,
                                tint = MintGlow,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Recent Visits",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                        }
                        TextButton(onClick = onClearHistory) {
                            Text("Clear", color = TextSecondary)
                        }
                    }
                }
                items(history.take(5), key = { it.id }) { item ->
                    Surface(
                        color = DeepPitchSurface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, OutlinePitch),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onOpenUrl(item.url) }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Public,
                                contentDescription = null,
                                tint = FreshLime,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = BrowserEngineHelper.extractDomain(item.url),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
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
