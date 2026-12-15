package com.example.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Stadium
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ScoreMatchItem
import com.example.data.model.ScoreSportType
import com.example.data.model.ScoreStatus
import com.example.ui.theme.DeepPitchSurface
import com.example.ui.theme.ElevatedPitchSurface
import com.example.ui.theme.FreshLime
import com.example.ui.theme.LimeContainer
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.LiveCrimsonContainer
import com.example.ui.theme.MintGlow
import com.example.ui.theme.OutlinePitch
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarmGold

@Composable
internal fun SportScoreCard(match: ScoreMatchItem) {
    when (match.sport) {
        ScoreSportType.CRICKET -> CricketScoreCard(match)
        ScoreSportType.FOOTBALL -> FootballScoreCard(match)
        ScoreSportType.TENNIS -> TennisScoreCard(match)
        ScoreSportType.BASKETBALL, ScoreSportType.HOCKEY -> CourtArenaScoreCard(match)
    }
}

@Composable
private fun CricketScoreCard(match: ScoreMatchItem) {
    val isLive = match.status == ScoreStatus.LIVE
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cric_score_card_${match.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = DeepPitchSurface),
        border = BorderStroke(
            width = 1.dp,
            color = if (isLive) FreshLime.copy(alpha = 0.55f) else OutlinePitch
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            ScoreCardHeader(match = match)
            Spacer(modifier = Modifier.height(12.dp))
            CricketTeamRow(
                name = match.team1,
                logoUrl = match.team1Logo,
                score = match.team1Score,
                isBatting = match.team1Active,
                isUpcoming = match.status == ScoreStatus.UPCOMING
            )
            Spacer(modifier = Modifier.height(10.dp))
            CricketTeamRow(
                name = match.team2,
                logoUrl = match.team2Logo,
                score = match.team2Score,
                isBatting = match.team2Active,
                isUpcoming = match.status == ScoreStatus.UPCOMING
            )
            ScoreCardMetaStrip(match = match)
        }
    }
}

@Composable
private fun CricketTeamRow(
    name: String,
    logoUrl: String?,
    score: String?,
    isBatting: Boolean,
    isUpcoming: Boolean
) {
    val cleanScore = score?.trim()?.takeIf { it.isNotBlank() }.orEmpty()
    val (runsPart, oversPart) = remember(cleanScore) {
        val ovMatch = Regex("""^(.+?)\s*(\([^)]+\))$""").find(cleanScore)
        if (ovMatch != null) {
            ovMatch.groupValues[1].trim() to ovMatch.groupValues[2].trim()
        } else {
            cleanScore to ""
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            TeamCrestBadge(name = name, logoUrl = logoUrl, sizeDp = 34)
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isBatting) FontWeight.Bold else FontWeight.SemiBold,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (isBatting) {
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(FreshLime)
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            if (oversPart.isNotEmpty()) {
                Text(
                    text = oversPart,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1,
                    modifier = Modifier.padding(end = 6.dp, bottom = 1.dp)
                )
            }
            Text(
                text = runsPart.ifBlank { if (isUpcoming) "Yet to bat" else "—" },
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                    fontFeatureSettings = "tnum"
                ),
                color = when {
                    isBatting -> FreshLime
                    runsPart.isNotBlank() -> TextPrimary
                    else -> TextSecondary
                },
                maxLines = 1
            )
        }
    }
}

@Composable
private fun FootballScoreCard(match: ScoreMatchItem) {
    val isLive = match.status == ScoreStatus.LIVE
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("foot_score_card_${match.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = DeepPitchSurface),
        border = BorderStroke(
            width = 1.dp,
            color = if (isLive) FreshLime.copy(alpha = 0.55f) else OutlinePitch
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            ScoreCardHeader(match = match)
            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f)
                ) {
                    TeamCrestBadge(name = match.team1, logoUrl = match.team1Logo, sizeDp = 42)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = match.team1,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 10.dp)
                ) {
                    val hasScore = !match.team1Score.isNullOrBlank() || !match.team2Score.isNullOrBlank()
                    Surface(
                        color = if (isLive) LimeContainer else ElevatedPitchSurface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            1.dp,
                            if (isLive) FreshLime.copy(alpha = 0.65f) else OutlinePitch
                        )
                    ) {
                        Text(
                            text = if (hasScore) {
                                "${match.team1Score ?: "0"}  -  ${match.team2Score ?: "0"}"
                            } else {
                                "VS"
                            },
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = if (hasScore) 21.sp else 16.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = if (isLive) FreshLime else TextPrimary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp)
                        )
                    }
                    if (!match.periodScores.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(5.dp))
                        Text(
                            text = match.periodScores,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            maxLines = 1
                        )
                    } else if (match.status == ScoreStatus.UPCOMING && match.timeLabel.isNotBlank()) {
                        Spacer(modifier = Modifier.height(5.dp))
                        Text(
                            text = match.timeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = WarmGold,
                            textAlign = TextAlign.Center,
                            maxLines = 1
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f)
                ) {
                    TeamCrestBadge(name = match.team2, logoUrl = match.team2Logo, sizeDp = 42)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = match.team2,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            ScoreCardMetaStrip(match = match)
        }
    }
}

@Composable
private fun TennisScoreCard(match: ScoreMatchItem) {
    val isLive = match.status == ScoreStatus.LIVE
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tennis_score_card_${match.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = DeepPitchSurface),
        border = BorderStroke(
            width = 1.dp,
            color = if (isLive) FreshLime.copy(alpha = 0.55f) else OutlinePitch
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            ScoreCardHeader(match = match)
            Spacer(modifier = Modifier.height(12.dp))
            CompactScoreRow(
                name = match.team1,
                logoUrl = match.team1Logo,
                score = match.team1Score,
                isActive = match.team1Active,
                isUpcoming = match.status == ScoreStatus.UPCOMING
            )
            Spacer(modifier = Modifier.height(10.dp))
            CompactScoreRow(
                name = match.team2,
                logoUrl = match.team2Logo,
                score = match.team2Score,
                isActive = match.team2Active,
                isUpcoming = match.status == ScoreStatus.UPCOMING
            )
            if (!match.periodScores.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = ElevatedPitchSurface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, OutlinePitch.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = match.periodScores,
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = FreshLime,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
            ScoreCardMetaStrip(match = match)
        }
    }
}

@Composable
private fun CourtArenaScoreCard(match: ScoreMatchItem) {
    val isLive = match.status == ScoreStatus.LIVE
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("${match.sport.slug}_score_card_${match.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = DeepPitchSurface),
        border = BorderStroke(
            width = 1.dp,
            color = if (isLive) FreshLime.copy(alpha = 0.55f) else OutlinePitch
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            ScoreCardHeader(match = match)
            Spacer(modifier = Modifier.height(12.dp))
            val score1Int = match.team1Score?.toIntOrNull()
            val score2Int = match.team2Score?.toIntOrNull()
            val lead1 = score1Int != null && score2Int != null && score1Int > score2Int
            val lead2 = score1Int != null && score2Int != null && score2Int > score1Int

            CompactScoreRow(
                name = match.team1,
                logoUrl = match.team1Logo,
                score = match.team1Score,
                isActive = lead1,
                isUpcoming = match.status == ScoreStatus.UPCOMING
            )
            Spacer(modifier = Modifier.height(10.dp))
            CompactScoreRow(
                name = match.team2,
                logoUrl = match.team2Logo,
                score = match.team2Score,
                isActive = lead2,
                isUpcoming = match.status == ScoreStatus.UPCOMING
            )
            if (!match.periodScores.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = ElevatedPitchSurface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, OutlinePitch.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = match.periodScores,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
            ScoreCardMetaStrip(match = match)
        }
    }
}

@Composable
private fun CompactScoreRow(
    name: String,
    logoUrl: String?,
    score: String?,
    isActive: Boolean,
    isUpcoming: Boolean
) {
    val cleanScore = score?.trim()?.takeIf { it.isNotBlank() }.orEmpty()
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            TeamCrestBadge(name = name, logoUrl = logoUrl, sizeDp = 34)
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (isActive) {
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(FreshLime)
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = cleanScore.ifBlank { if (isUpcoming) "—" else "0" },
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.ExtraBold,
                fontSize = 16.sp,
                fontFeatureSettings = "tnum"
            ),
            color = when {
                isActive -> FreshLime
                cleanScore.isNotBlank() -> TextPrimary
                else -> TextSecondary
            },
            maxLines = 1
        )
    }
}

@Composable
private fun ScoreCardHeader(match: ScoreMatchItem) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = Icons.Filled.EmojiEvents,
                contentDescription = null,
                tint = WarmGold,
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = match.tournament,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        StatusPill(
            status = match.status,
            sport = match.sport,
            rawStatusText = match.statusText
        )
    }
}

@Composable
private fun StatusPill(
    status: ScoreStatus,
    sport: ScoreSportType,
    rawStatusText: String
) {
    when (status) {
        ScoreStatus.LIVE -> {
            val pulse = rememberInfiniteTransition(label = "live_pulse")
            val dotAlpha by pulse.animateFloat(
                initialValue = 1f,
                targetValue = 0.25f,
                animationSpec = infiniteRepeatable(
                    animation = tween(700),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "dot_alpha"
            )
            val shortClock = rawStatusText.trim().takeIf {
                it.length <= 10 && !it.equals("LIVE", true)
            }
            val pillLabel = if (!shortClock.isNullOrBlank()) {
                "LIVE • ${shortClock.uppercase()}"
            } else {
                "LIVE"
            }

            Surface(
                color = LiveCrimsonContainer,
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, LiveCrimson.copy(alpha = 0.7f))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .alpha(dotAlpha)
                            .clip(CircleShape)
                            .background(LiveCrimson)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = pillLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1
                    )
                }
            }
        }
        ScoreStatus.UPCOMING -> {
            Surface(
                color = ElevatedPitchSurface,
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, OutlinePitch)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Schedule,
                        contentDescription = null,
                        tint = WarmGold,
                        modifier = Modifier.size(11.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = rawStatusText.takeIf { it.isNotBlank() && !it.equals("Upcoming", true) && it.length <= 10 }
                            ?: "UPCOMING",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = WarmGold,
                        maxLines = 1
                    )
                }
            }
        }
        ScoreStatus.FINISHED -> {
            val doneLabel = when {
                sport == ScoreSportType.FOOTBALL && rawStatusText.equals("AET", true) -> "AET"
                sport == ScoreSportType.FOOTBALL && rawStatusText.equals("AP", true) -> "AP"
                sport == ScoreSportType.FOOTBALL -> "FT"
                rawStatusText.equals("FT", true) -> "FT"
                else -> "RESULT"
            }
            Surface(
                color = ElevatedPitchSurface,
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, OutlinePitch)
            ) {
                Text(
                    text = doneLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    fontWeight = FontWeight.SemiBold,
                    color = MintGlow,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
private fun ScoreCardMetaStrip(match: ScoreMatchItem) {
    val summary = buildDescriptiveSummary(match)
    val showTime = match.timeLabel.isNotBlank() &&
        !(match.sport == ScoreSportType.FOOTBALL && match.status == ScoreStatus.UPCOMING && match.periodScores.isNullOrBlank())
    val showVenue = !match.venue.isNullOrBlank()
    if (summary == null && !showTime && !showVenue) return

    Spacer(modifier = Modifier.height(10.dp))

    if (summary != null) {
        Surface(
            color = ElevatedPitchSurface,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, OutlinePitch.copy(alpha = 0.65f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = summary,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = if (match.status == ScoreStatus.FINISHED) MintGlow else TextPrimary,
                textAlign = if (match.sport == ScoreSportType.FOOTBALL) TextAlign.Center else TextAlign.Start,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
    }

    if (showTime || showVenue) {
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showTime) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Schedule,
                        contentDescription = null,
                        tint = if (match.status == ScoreStatus.UPCOMING) WarmGold else TextSecondary,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = match.timeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (match.status == ScoreStatus.UPCOMING) WarmGold else TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (showVenue) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Stadium,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = match.venue.orEmpty(),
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

private fun buildDescriptiveSummary(match: ScoreMatchItem): String? {
    val note = match.matchNote?.trim().orEmpty()
    if (note.isNotBlank() && !isGenericStatusLabel(note)) return note
    val detail = match.statusText.trim()
    if (detail.isBlank() || isGenericStatusLabel(detail)) return null
    if (detail.length <= 10) return null
    return detail
}

private fun isGenericStatusLabel(text: String): Boolean {
    return when (text.trim().lowercase()) {
        "live", "upcoming", "finished", "completed", "scheduled", "full time", "ft", "result", "ns", "ht", "aet", "ap" -> true
        else -> false
    }
}

@Composable
internal fun TeamCrestBadge(
    name: String,
    logoUrl: String?,
    sizeDp: Int
) {
    val initials = remember(name) {
        name.split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .mapNotNull { it.firstOrNull()?.uppercaseChar() }
            .joinToString("")
            .ifBlank { "CP" }
    }
    val hasLogo = !logoUrl.isNullOrBlank()
    Surface(
        color = if (hasLogo) Color(0xFFF3F7F2) else ElevatedPitchSurface,
        shape = CircleShape,
        border = BorderStroke(1.dp, OutlinePitch),
        modifier = Modifier.size(sizeDp.dp)
    ) {
        CricPlayAsyncImage(
            imageUrl = logoUrl,
            contentDescription = name,
            contentScale = ContentScale.Fit,
            fallbackInitials = initials,
            fallbackContainerColor = ElevatedPitchSurface,
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .padding(if (hasLogo) 4.dp else 0.dp)
        )
    }
}
