package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.DataSaverOn
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Scoreboard
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.DeepPitchSurface
import com.example.ui.theme.ElevatedPitchSurface
import com.example.ui.theme.FreshLime
import com.example.ui.theme.LimeContainer
import com.example.ui.theme.MintGlow
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OnLimeDark
import com.example.ui.theme.OutlinePitch
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun CricPlayDrawerContent(
    dataSaverEnabled: Boolean,
    savedPlaylistsCount: Int,
    onNetworkStreamClick: () -> Unit,
    onPlaylistsClick: () -> Unit,
    onLiveScoreClick: () -> Unit,
    onToggleDataSaver: (Boolean) -> Unit,
    onPrivacyPolicyClick: () -> Unit,
    onTelegramClick: () -> Unit,
    onShareClick: () -> Unit
) {
    ModalDrawerSheet(
        drawerContainerColor = DeepPitchSurface,
        drawerContentColor = TextPrimary,
        modifier = Modifier
            .width(304.dp)
            .fillMaxHeight()
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
        ) {
            // Branded Header matching reference screenshot layout with CricPlay theme
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color(0xFF1F3810),
                                Color(0xFF152210),
                                DeepPitchSurface
                            )
                        )
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 18.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        color = ObsidianBlack.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, FreshLime.copy(alpha = 0.5f)),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.cricplay_logo),
                            contentDescription = androidx.compose.ui.res.stringResource(com.example.R.string.app_name),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.padding(6.dp)
                        )
                    }
                    Column {
                        Text(
                            text = androidx.compose.ui.res.stringResource(com.example.R.string.app_name),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = FreshLime
                        )
                        Text(
                            text = "Sports • Music • Cinema",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Sensors,
                        contentDescription = null,
                        tint = FreshLime,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Live Sports • HD Streaming",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = TextPrimary
                    )
                }
            }

            // Glowing accent divider matching reference screenshot
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(2.5.dp)
                    .clip(RoundedCornerShape(50))
                    .background(
                        Brush.horizontalGradient(
                            listOf(FreshLime, MintGlow)
                        )
                    )
            )

            Spacer(modifier = Modifier.height(10.dp))

            DrawerActionRow(
                icon = Icons.Filled.Language,
                title = "Network Stream",
                subtitle = "Play m3u8 / stream link",
                onClick = onNetworkStreamClick,
                testTag = "drawer_network_stream"
            )

            DrawerActionRow(
                icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                title = "Playlists",
                subtitle = "Local M3U, m3u8 & JSON",
                badgeText = if (savedPlaylistsCount > 0) savedPlaylistsCount.toString() else null,
                onClick = onPlaylistsClick,
                testTag = "drawer_playlists"
            )

            if (com.example.BuildConfig.FLAVOR != "cinenova") DrawerActionRow(
                icon = Icons.Filled.Scoreboard,
                title = "Live Score",
                subtitle = "Cricket, Football, Tennis, Basketball & Hockey",
                badgeText = "LIVE",
                iconTint = FreshLime,
                onClick = onLiveScoreClick,
                testTag = "drawer_live_score"
            )

            // Data Saver toggle row matching switch row style in screenshot
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleDataSaver(!dataSaverEnabled) }
                    .padding(horizontal = 18.dp, vertical = 8.dp)
                    .testTag("drawer_data_saver_row"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.DataSaverOn,
                    contentDescription = "Data Saver",
                    tint = if (dataSaverEnabled) FreshLime else TextPrimary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(18.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Data Saver",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (dataSaverEnabled) FreshLime else TextPrimary
                    )
                    Text(
                        text = if (dataSaverEnabled) "Low bandwidth mode ON" else "Reduce video bitrate",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
                Switch(
                    checked = dataSaverEnabled,
                    onCheckedChange = onToggleDataSaver,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = OnLimeDark,
                        checkedTrackColor = FreshLime,
                        uncheckedThumbColor = TextSecondary,
                        uncheckedTrackColor = ElevatedPitchSurface,
                        uncheckedBorderColor = OutlinePitch
                    ),
                    modifier = Modifier.testTag("drawer_data_saver_switch")
                )
            }

            DrawerActionRow(
                icon = Icons.Filled.Policy,
                title = "Privacy Policy",
                onClick = onPrivacyPolicyClick,
                testTag = "drawer_privacy_policy"
            )

            Spacer(modifier = Modifier.height(6.dp))
            HorizontalDivider(
                color = OutlinePitch,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "Communicate",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = FreshLime,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp)
            )

            DrawerActionRow(
                icon = Icons.AutoMirrored.Filled.Send,
                title = "Telegram",
                subtitle = "https://t.me/cricplay01",
                iconTint = FreshLime,
                onClick = onTelegramClick,
                testTag = "drawer_telegram"
            )

            DrawerActionRow(
                icon = Icons.Filled.Share,
                title = "Share",
                subtitle = "Invite friends",
                onClick = onShareClick,
                testTag = "drawer_share"
            )

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun DrawerActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    badgeText: String? = null,
    iconTint: Color = TextPrimary,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 13.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = iconTint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(18.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (!badgeText.isNullOrBlank()) {
            Surface(
                color = LimeContainer,
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, FreshLime.copy(alpha = 0.6f))
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = FreshLime,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
    }
}
