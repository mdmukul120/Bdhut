package com.example.ui.screens

import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import com.example.R
import com.example.ui.theme.DeepPitchSurface
import com.example.ui.theme.ElevatedPitchSurface
import com.example.ui.theme.FreshLime
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.OnLimeDark
import com.example.ui.theme.OutlinePitch
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun rememberCricPlayShimmerBrush(): Brush {
    val transition = rememberInfiniteTransition(label = "cricplay_shimmer")
    val progress by transition.animateFloat(
        initialValue = -0.6f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1050, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "cricplay_shimmer_sweep"
    )
    val startX = progress * 540f
    return Brush.linearGradient(
        colors = listOf(
            ElevatedPitchSurface.copy(alpha = 0.50f),
            ElevatedPitchSurface.copy(alpha = 0.94f),
            FreshLime.copy(alpha = 0.14f),
            ElevatedPitchSurface.copy(alpha = 0.94f),
            ElevatedPitchSurface.copy(alpha = 0.50f)
        ),
        start = Offset(startX, 0f),
        end = Offset(startX + 280f, 190f)
    )
}

@Composable
fun SkeletonBox(
    modifier: Modifier = Modifier,
    brush: Brush = rememberCricPlayShimmerBrush(),
    shape: Shape = RoundedCornerShape(8.dp)
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(brush)
    )
}

@Composable
fun StateLoadingView(
    @Suppress("UNUSED_PARAMETER") label: String = "Loading…",
    modifier: Modifier = Modifier
) {
    val shimmer = rememberCricPlayShimmerBrush()
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        repeat(5) {
            Surface(
                color = DeepPitchSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, OutlinePitch.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SkeletonBox(
                        brush = shimmer,
                        shape = CircleShape,
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SkeletonBox(
                            brush = shimmer,
                            modifier = Modifier
                                .fillMaxWidth(0.75f)
                                .height(14.dp)
                        )
                        SkeletonBox(
                            brush = shimmer,
                            modifier = Modifier
                                .fillMaxWidth(0.48f)
                                .height(11.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StateErrorView(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = DeepPitchSurface,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, OutlinePitch)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Filled.ErrorOutline,
                    contentDescription = null,
                    tint = LiveCrimson,
                    modifier = Modifier.size(40.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextPrimary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FreshLime,
                        contentColor = OnLimeDark
                    ),
                    modifier = Modifier.testTag("retry_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Retry")
                }
            }
        }
    }
}

@Composable
fun EmptyStateView(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                color = FreshLime.copy(alpha = 0.12f),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.size(64.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = FreshLime,
                    modifier = Modifier.padding(16.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun SearchInputBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearchSubmit: () -> Unit,
    placeholder: String,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val keyboard = LocalSoftwareKeyboardController.current
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(placeholder, color = TextSecondary) },
        singleLine = true,
        leadingIcon = {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = "Search",
                tint = FreshLime
            )
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            keyboard?.hide()
                            onSearchSubmit()
                        },
                        modifier = Modifier.testTag("${testTag}_submit")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "Submit Search",
                            tint = FreshLime
                        )
                    }
                    IconButton(
                        onClick = {
                            onQueryChange("")
                        },
                        modifier = Modifier.testTag("${testTag}_clear")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Clear Search",
                            tint = TextSecondary
                        )
                    }
                }
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(
            onSearch = {
                keyboard?.hide()
                onSearchSubmit()
            }
        ),
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = FreshLime,
            unfocusedBorderColor = OutlinePitch,
            focusedContainerColor = DeepPitchSurface,
            unfocusedContainerColor = DeepPitchSurface,
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary,
            cursorColor = FreshLime
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTag)
    )
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    trailingAction: @Composable (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        }
        trailingAction?.invoke()
    }
}

@Composable
fun CricPlayAsyncImage(
    imageUrl: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    fallbackUrl: String? = null,
    contentScale: ContentScale = ContentScale.Crop,
    fallbackInitials: String? = null,
    fallbackContainerColor: Color = ElevatedPitchSurface,
    fallbackLogoPadding: Dp = 10.dp
) {
    val context = LocalContext.current
    val normalizedPrimary = remember(imageUrl) {
        imageUrl?.trim()?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
    }
    val normalizedFallback = remember(fallbackUrl) {
        fallbackUrl?.trim()?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
    }

    var activeUrl by remember(normalizedPrimary, normalizedFallback) {
        mutableStateOf(normalizedPrimary ?: normalizedFallback)
    }
    var triedFallback by remember(normalizedPrimary, normalizedFallback) {
        mutableStateOf(normalizedPrimary == null)
    }

    val currentUrl = activeUrl
    if (currentUrl == null) {
        CricPlayImageFallback(
            contentDescription = contentDescription,
            initials = fallbackInitials,
            containerColor = fallbackContainerColor,
            logoPadding = fallbackLogoPadding,
            modifier = modifier
        )
        return
    }

    var loadState by remember(currentUrl) {
        mutableStateOf<AsyncImagePainter.State>(AsyncImagePainter.State.Empty)
    }

    val decodeScale = remember(contentScale) {
        if (contentScale == ContentScale.Fit || contentScale == ContentScale.Inside) {
            Scale.FIT
        } else {
            Scale.FILL
        }
    }
    val request = remember(context, currentUrl, decodeScale) {
        ImageRequest.Builder(context)
            .data(currentUrl)
            .precision(Precision.INEXACT)
            .scale(decodeScale)
            .allowHardware(Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
            .crossfade(120)
            .build()
    }

    Box(modifier = modifier) {
        if (loadState is AsyncImagePainter.State.Loading || loadState is AsyncImagePainter.State.Empty) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(fallbackContainerColor)
            )
        }

        if (loadState is AsyncImagePainter.State.Error &&
            (triedFallback || normalizedFallback == null || normalizedFallback == currentUrl)
        ) {
            CricPlayImageFallback(
                contentDescription = contentDescription,
                initials = fallbackInitials,
                containerColor = fallbackContainerColor,
                logoPadding = fallbackLogoPadding,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            AsyncImage(
                model = request,
                contentDescription = contentDescription,
                contentScale = contentScale,
                filterQuality = FilterQuality.Medium,
                onState = { state ->
                    if (state is AsyncImagePainter.State.Error &&
                        !triedFallback &&
                        normalizedFallback != null &&
                        normalizedFallback != currentUrl
                    ) {
                        triedFallback = true
                        activeUrl = normalizedFallback
                    } else {
                        loadState = state
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun CricPlayImageFallback(
    contentDescription: String?,
    initials: String?,
    containerColor: Color,
    logoPadding: Dp,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.background(containerColor)
    ) {
        val cleanInitials = initials?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanInitials != null) {
            Text(
                text = cleanInitials,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.ExtraBold,
                color = FreshLime,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        } else {
            Image(
                painter = painterResource(id = R.drawable.cricplay_logo),
                contentDescription = contentDescription,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(logoPadding)
            )
        }
    }
}

@Composable
fun <T> CricPlayUnderlineTabRow(
    items: List<T>,
    selectedItem: T?,
    labelOf: (T) -> String,
    testTagOf: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    scrollable: Boolean = true
) {
    Column(modifier = modifier.fillMaxWidth()) {
        val rowModifier = if (scrollable) {
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        } else {
            Modifier.fillMaxWidth()
        }
        Row(
            modifier = rowModifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                val selected = item == selectedItem
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .then(if (scrollable) Modifier.widthIn(min = 56.dp) else Modifier.weight(1f))
                        .clickable { onSelect(item) }
                        .padding(horizontal = 12.dp)
                        .testTag(testTagOf(item))
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .height(45.dp)
                    ) {
                        Text(
                            text = labelOf(item),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) FreshLime else TextSecondary,
                            maxLines = 1
                        )
                    }
                    Box(
                        modifier = Modifier
                            .then(
                                if (scrollable) Modifier.width(34.dp) else Modifier.fillMaxWidth(0.62f)
                            )
                            .height(3.dp)
                            .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                            .background(if (selected) FreshLime else Color.Transparent)
                    )
                }
            }
        }
        HorizontalDivider(
            color = OutlinePitch.copy(alpha = 0.55f),
            thickness = 1.dp
        )
    }
}

