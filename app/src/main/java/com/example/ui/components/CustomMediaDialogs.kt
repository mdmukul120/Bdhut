package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddLink
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.CustomPlaylist
import com.example.data.local.CustomSourceType
import com.example.data.local.LocalMediaStore
import com.example.data.model.ChannelItem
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
import kotlinx.coroutines.launch
import java.util.UUID

@Composable
fun NetworkStreamDialog(
    onDismiss: () -> Unit,
    onPlayStream: (ChannelItem) -> Unit,
    onSaveAndPlay: (CustomPlaylist, ChannelItem) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var userAgent by remember { mutableStateOf("") }
    var referer by remember { mutableStateOf("") }
    var showHeaders by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = DeepPitchSurface,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, OutlinePitch),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Language,
                            contentDescription = null,
                            tint = FreshLime,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Network Stream",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Paste an m3u8, mpd, mp4, or live stream link to watch directly.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )

                Spacer(modifier = Modifier.height(14.dp))
                CricPlayField(
                    value = title,
                    onValueChange = { title = it },
                    label = "Stream Title (optional)",
                    placeholder = "e.g. Live Cricket HD",
                    singleLine = true,
                    testTag = "network_stream_title"
                )

                Spacer(modifier = Modifier.height(10.dp))
                CricPlayField(
                    value = url,
                    onValueChange = {
                        url = it
                        errorMessage = null
                    },
                    label = "Stream URL (m3u8 / mpd / mp4)",
                    placeholder = "https://example.com/live/index.m3u8",
                    singleLine = false,
                    maxLines = 3,
                    testTag = "network_stream_url"
                )

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (showHeaders) "Hide Custom Headers" else "+ Optional User-Agent / Referer",
                    style = MaterialTheme.typography.labelMedium,
                    color = FreshLime,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showHeaders = !showHeaders }
                        .padding(vertical = 4.dp)
                )

                AnimatedVisibility(visible = showHeaders) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Spacer(modifier = Modifier.height(4.dp))
                        CricPlayField(
                            value = userAgent,
                            onValueChange = { userAgent = it },
                            label = "User-Agent (optional)",
                            placeholder = "Mozilla/5.0 ...",
                            singleLine = true,
                            testTag = "network_stream_ua"
                        )
                        CricPlayField(
                            value = referer,
                            onValueChange = { referer = it },
                            label = "Referer (optional)",
                            placeholder = "https://example.com/",
                            singleLine = true,
                            testTag = "network_stream_referer"
                        )
                    }
                }

                if (errorMessage != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = LiveCrimson
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val trimmedUrl = url.trim()
                            if (trimmedUrl.isEmpty()) {
                                errorMessage = "Please enter a stream URL."
                                return@OutlinedButton
                            }
                            val ch = LocalMediaStore.buildDirectChannelItem(
                                name = title.ifBlank { "Network Stream" },
                                rawUrl = trimmedUrl,
                                userAgent = userAgent,
                                referrer = referer
                            )
                            val playlist = CustomPlaylist(
                                id = UUID.randomUUID().toString(),
                                name = ch.name,
                                sourceType = CustomSourceType.DIRECT_LINK,
                                sourceLocation = ch.streamUrl,
                                channels = listOf(ch)
                            )
                            onSaveAndPlay(playlist, ch)
                            onDismiss()
                        },
                        border = BorderStroke(1.dp, FreshLime),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = FreshLime),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("network_stream_save_play")
                    ) {
                        Text("Save & Play", fontWeight = FontWeight.SemiBold)
                    }

                    Button(
                        onClick = {
                            val trimmedUrl = url.trim()
                            if (trimmedUrl.isEmpty()) {
                                errorMessage = "Please enter a stream URL."
                                return@Button
                            }
                            val ch = LocalMediaStore.buildDirectChannelItem(
                                name = title.ifBlank { "Network Stream" },
                                rawUrl = trimmedUrl,
                                userAgent = userAgent,
                                referrer = referer
                            )
                            onPlayStream(ch)
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FreshLime,
                            contentColor = OnLimeDark
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("network_stream_play_now")
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Play", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun CustomPlaylistsDialog(
    localMediaStore: LocalMediaStore,
    playlists: List<CustomPlaylist>,
    onPlaylistsChanged: (List<CustomPlaylist>) -> Unit,
    onPlayChannel: (ChannelItem) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var showPasteEditor by remember { mutableStateOf(false) }
    var inputTitle by remember { mutableStateOf("") }
    var inputBody by remember { mutableStateOf("") }
    var isImporting by remember { mutableStateOf(false) }
    var feedbackError by remember { mutableStateOf<String?>(null) }
    var expandedPlaylistId by remember(playlists.firstOrNull()?.id) {
        mutableStateOf(playlists.firstOrNull()?.id)
    }

    // Zero-permission Android Storage Access Framework document picker for local .m3u / .m3u8 / .json files
    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isImporting = true
                feedbackError = null
                localMediaStore.importFromDocumentUri(uri)
                    .onSuccess { imported ->
                        val updated = localMediaStore.addPlaylist(imported)
                        onPlaylistsChanged(updated)
                        expandedPlaylistId = imported.id
                    }
                    .onFailure { err ->
                        feedbackError = err.localizedMessage ?: "Failed to read file"
                    }
                isImporting = false
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = DeepPitchSurface,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, OutlinePitch),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 640.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                            contentDescription = null,
                            tint = FreshLime,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "My Playlists",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Text(
                                text = "Local M3U, m3u8 link & JSON storage",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Primary Import Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            documentPickerLauncher.launch(arrayOf("*/*"))
                        },
                        enabled = !isImporting,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FreshLime,
                            contentColor = OnLimeDark
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pick_local_playlist_file")
                    ) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Local File", fontWeight = FontWeight.Bold, maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = { showPasteEditor = !showPasteEditor },
                        enabled = !isImporting,
                        border = BorderStroke(1.dp, FreshLime),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = FreshLime),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("toggle_paste_playlist")
                    ) {
                        Icon(Icons.Filled.AddLink, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("URL / JSON", fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }

                AnimatedVisibility(visible = showPasteEditor) {
                    Surface(
                        color = ElevatedPitchSurface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, OutlinePitch),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CricPlayField(
                                value = inputTitle,
                                onValueChange = { inputTitle = it },
                                label = "Playlist / Stream Name",
                                placeholder = "e.g. My Bangla TV",
                                singleLine = true,
                                testTag = "custom_playlist_name_input"
                            )
                            CricPlayField(
                                value = inputBody,
                                onValueChange = {
                                    inputBody = it
                                    feedbackError = null
                                },
                                label = "M3U URL, m3u8 Link, or JSON",
                                placeholder = "Paste M3U/JSON URL or #EXTM3U / JSON text…",
                                singleLine = false,
                                maxLines = 5,
                                testTag = "custom_playlist_body_input"
                            )
                            Button(
                                onClick = {
                                    scope.launch {
                                        isImporting = true
                                        feedbackError = null
                                        localMediaStore.importFromTextOrUrl(inputTitle, inputBody)
                                            .onSuccess { imported ->
                                                val updated = localMediaStore.addPlaylist(imported)
                                                onPlaylistsChanged(updated)
                                                expandedPlaylistId = imported.id
                                                inputTitle = ""
                                                inputBody = ""
                                                showPasteEditor = false
                                            }
                                            .onFailure { err ->
                                                feedbackError = err.localizedMessage ?: "Import failed"
                                            }
                                        isImporting = false
                                    }
                                },
                                enabled = !isImporting,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = FreshLime,
                                    contentColor = OnLimeDark
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("save_custom_playlist_button")
                            ) {
                                if (isImporting) {
                                    CircularProgressIndicator(
                                        color = OnLimeDark,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    Text("Import & Save Locally", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                if (feedbackError != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = feedbackError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = LiveCrimson
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (playlists.isEmpty()) {
                    Surface(
                        color = ElevatedPitchSurface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, OutlinePitch),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "No local playlists saved yet",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = TextPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Pick an M3U/JSON file from your device storage or add an m3u8 / playlist URL above.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                    ) {
                        items(playlists, key = { it.id }) { playlist ->
                            val isExpanded = expandedPlaylistId == playlist.id
                            Surface(
                                color = ElevatedPitchSurface,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (isExpanded) FreshLime.copy(alpha = 0.6f) else OutlinePitch
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                expandedPlaylistId = if (isExpanded) null else playlist.id
                                            }
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = playlist.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Surface(
                                                    color = LimeContainer,
                                                    shape = RoundedCornerShape(6.dp)
                                                ) {
                                                    Text(
                                                        text = playlist.sourceType.label,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = FreshLime,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                                Text(
                                                    text = "${playlist.channels.size} streams",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = TextSecondary
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = {
                                                val updated = localMediaStore.deletePlaylist(playlist.id)
                                                onPlaylistsChanged(updated)
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.DeleteOutline,
                                                contentDescription = "Delete Playlist",
                                                tint = TextSecondary
                                            )
                                        }
                                        Icon(
                                            imageVector = if (isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                            contentDescription = if (isExpanded) "Collapse" else "Expand",
                                            tint = FreshLime
                                        )
                                    }

                                    AnimatedVisibility(visible = isExpanded) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            playlist.channels.forEach { ch ->
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(ObsidianBlack.copy(alpha = 0.7f))
                                                        .clickable {
                                                            onDismiss()
                                                            onPlayChannel(ch)
                                                        }
                                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    CricPlayAsyncImage(
                                                        imageUrl = ch.logoUrl,
                                                        contentDescription = ch.name,
                                                        contentScale = ContentScale.Fit,
                                                        fallbackLogoPadding = 4.dp,
                                                        modifier = Modifier
                                                            .size(36.dp)
                                                            .clip(RoundedCornerShape(8.dp))
                                                    )
                                                    Spacer(modifier = Modifier.width(10.dp))
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = ch.name,
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = TextPrimary,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = ch.group,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = TextSecondary,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    Surface(
                                                        color = FreshLime,
                                                        shape = CircleShape,
                                                        modifier = Modifier.size(30.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.PlayArrow,
                                                            contentDescription = "Play ${ch.name}",
                                                            tint = OnLimeDark,
                                                            modifier = Modifier.padding(5.dp)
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
        }
    }
}

@Composable
fun PrivacyPolicyDialog(
    onOpenTelegram: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = DeepPitchSurface,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, OutlinePitch),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Policy,
                            contentDescription = null,
                            tint = FreshLime,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Privacy Policy",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "CricPlay respects your privacy and keeps your custom media strictly under your control.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(10.dp))
                PolicyBullet(
                    title = "Local Playlists & Links",
                    body = "Any M3U playlists, m3u8 links, or JSON files you import are stored locally on your device inside app-private storage and are never uploaded or shared."
                )
                PolicyBullet(
                    title = "Account & Sync",
                    body = "If you sign in with Google, only your display name and saved favorites are stored securely in Firebase to sync across sessions."
                )
                PolicyBullet(
                    title = "Network & Data Saver",
                    body = "Enabling Data Saver limits video streaming quality inside CricPlay to reduce mobile data consumption."
                )
                PolicyBullet(
                    title = "Support & Community",
                    body = "For updates, feedback, or copyright inquiries, reach us on Telegram at https://t.me/cricplay01."
                )

                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onOpenTelegram()
                        },
                        border = BorderStroke(1.dp, FreshLime),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = FreshLime),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Telegram")
                    }
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FreshLime,
                            contentColor = OnLimeDark
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Got It", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun PolicyBullet(title: String, body: String) {
    Column(modifier = Modifier.padding(vertical = 5.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = FreshLime
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
    }
}

@Composable
private fun CricPlayField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    singleLine: Boolean,
    maxLines: Int = if (singleLine) 1 else 4,
    testTag: String
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = { Text(placeholder, color = TextSecondary.copy(alpha = 0.6f)) },
        singleLine = singleLine,
        maxLines = maxLines,
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary,
            focusedBorderColor = FreshLime,
            unfocusedBorderColor = OutlinePitch,
            focusedLabelColor = FreshLime,
            unfocusedLabelColor = TextSecondary,
            cursorColor = FreshLime
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    )
}
