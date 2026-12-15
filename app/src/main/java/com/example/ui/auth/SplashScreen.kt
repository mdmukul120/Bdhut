package com.example.ui.auth

import android.content.Context
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.ui.theme.FreshLime
import com.example.ui.theme.LimeContainer
import com.example.ui.theme.LimeVibrant
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay

object AppVersionTracker {
    private const val PREFS_NAME = "cricplay_version_prefs"
    private const val KEY_LAST_VERSION_CODE = "last_seen_version_code"
    private const val KEY_LAST_VERSION_NAME = "last_seen_version_name"

    fun isFreshUpdate(
        lastSeenCode: Int,
        currentCode: Int,
        lastSeenName: String?,
        currentName: String
    ): Boolean {
        if (lastSeenCode > 0 && lastSeenCode != currentCode) return true
        if (!lastSeenName.isNullOrBlank() && lastSeenName != currentName) return true
        return false
    }

    fun formatVersionBadge(versionName: String, isUpdated: Boolean): String {
        val clean = versionName.trim().removePrefix("v").removePrefix("V").ifBlank { "1.0" }
        return if (isUpdated) "Updated • v$clean" else "Version $clean"
    }

    fun checkAndPersistVersion(
        context: Context,
        currentCode: Int = BuildConfig.VERSION_CODE,
        currentName: String = BuildConfig.VERSION_NAME
    ): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastCode = prefs.getInt(KEY_LAST_VERSION_CODE, -1)
        val lastName = prefs.getString(KEY_LAST_VERSION_NAME, null)
        val updated = isFreshUpdate(lastCode, currentCode, lastName, currentName)
        if (lastCode != currentCode || lastName != currentName) {
            prefs.edit()
                .putInt(KEY_LAST_VERSION_CODE, currentCode)
                .putString(KEY_LAST_VERSION_NAME, currentName)
                .apply()
        }
        return updated
    }
}

@Composable
fun SplashLoadingScreen(
    onFinished: () -> Unit
) {
    val context = LocalContext.current
    val versionName = remember { BuildConfig.VERSION_NAME }
    val versionCode = remember { BuildConfig.VERSION_CODE }
    val isUpdatedLaunch = remember(context, versionCode, versionName) {
        runCatching {
            AppVersionTracker.checkAndPersistVersion(
                context = context,
                currentCode = versionCode,
                currentName = versionName
            )
        }.getOrDefault(false)
    }
    val versionBadgeText = remember(versionName, isUpdatedLaunch) {
        AppVersionTracker.formatVersionBadge(versionName, isUpdatedLaunch)
    }

    var visible by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (visible) 1f else 0.72f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 260f),
        label = "logo_scale"
    )
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 550),
        label = "logo_alpha"
    )
    val badgeScale by animateFloatAsState(
        targetValue = if (visible) 1f else 0.84f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 240f),
        label = "version_badge_scale"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "glow_pulse")
    val glowScale by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow_scale"
    )

    LaunchedEffect(Unit) {
        visible = true
        delay(1450L)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        FreshLime.copy(alpha = 0.16f),
                        ObsidianBlack,
                        ObsidianBlack
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(240.dp)
                .scale(glowScale)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            LimeVibrant.copy(alpha = 0.24f),
                            Color.Transparent
                        )
                    )
                )
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .padding(32.dp)
                .alpha(alpha)
        ) {
            Image(
                painter = painterResource(id = R.drawable.cricplay_logo),
                contentDescription = stringResource(id = R.string.app_name),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth(0.70f)
                    .height(96.dp)
                    .scale(scale)
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = stringResource(id = R.string.tagline),
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(14.dp))
            Surface(
                color = LimeContainer,
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, FreshLime.copy(alpha = 0.65f)),
                modifier = Modifier
                    .scale(badgeScale)
                    .testTag("splash_version_badge")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(FreshLime)
                    )
                    Spacer(modifier = Modifier.width(7.dp))
                    Text(
                        text = versionBadgeText,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = FreshLime
                    )
                }
            }
            Spacer(modifier = Modifier.height(26.dp))
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth(0.55f)
                    .height(5.dp)
                    .clip(RoundedCornerShape(50)),
                color = FreshLime,
                trackColor = Color(0xFF32274B)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(id = R.string.splash_loading),
                style = MaterialTheme.typography.labelMedium,
                color = FreshLime
            )
        }

        Text(
            text = "v$versionName ($versionCode)",
            style = MaterialTheme.typography.labelSmall,
            color = TextPrimary.copy(alpha = 0.55f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 20.dp)
                .alpha(alpha)
                .testTag("splash_version_footer")
        )
    }
}

