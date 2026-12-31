package com.example.ecodot.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.ecodot.ui.theme.DownloadDone
import com.example.ecodot.ui.theme.Favorite
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.theme.poppinsFamily
import com.example.ecodot.util.PlaylistCustomizer

internal val AestheticCardShape = RoundedCornerShape(22.dp)

@Composable
private fun EmptySleeve(
    shape: Shape,
    modifier: Modifier
) {
    val tokens = LocalEcoDotThemeTokens.current
    val outline = tokens.textPrimary.copy(alpha = 0.18f)
    val fill = tokens.textPrimary.copy(alpha = 0.03f)
    Box(
        modifier = modifier.drawBehind {
            val sleeveOutline = shape.createOutline(size, layoutDirection, this)
            drawOutline(sleeveOutline, fill)
            drawOutline(
                outline = sleeveOutline,
                color = outline,
                style = Stroke(
                    width = 1.4.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.5.dp.toPx()))
                )
            )
        }
    )
}

/**
 * Up to [slots] sleeves fanned out from the centre, each [tilt] degrees and [spread] further out,
 * with the newest artwork rendered last on top.
 */
@Composable
fun SleeveFan(
    thumbnails: List<String>?,
    slots: Int,
    sleeve: Dp,
    spread: Dp,
    tilt: Float,
    round: Boolean,
    ring: Color,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        val shape = if (round) CircleShape else RoundedCornerShape(12.dp)
        val covers = thumbnails?.filter { it.isNotBlank() }?.take(slots) ?: emptyList()
        val count = if (covers.isEmpty()) slots else covers.size

        for (i in 0 until count) {
            val step = i - (count - 1) / 2f
            val placed = Modifier
                .size(sleeve)
                .graphicsLayer {
                    translationX = (spread * step).toPx()
                    rotationZ = tilt * step
                }

            if (covers.isEmpty()) {
                EmptySleeve(shape = shape, modifier = placed)
            } else {
                val thumbUrl = covers[count - 1 - i]
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(thumbUrl)
                        .crossfade(true)
                        .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = placed
                        .clip(shape)
                        .border(2.dp, ring, shape)
                )
            }
        }
    }
}

/**
 * Tactile, borderless hero card for Liked Songs with spring press, long-press cover editing,
 * and full support for custom gallery photo / gradient themes.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FavoriteCard(
    count: Int,
    thumbnails: List<String>,
    customCoverArtUri: String? = null,
    container: Color = LocalEcoDotThemeTokens.current.surface,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val tokens = LocalEcoDotThemeTokens.current
    val view = LocalView.current
    val isCompact = LocalWindowInfo.current.isCompactHeight
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.968f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 460f),
        label = "favCardScale"
    )

    val customCover = remember(customCoverArtUri) {
        PlaylistCustomizer.parseCustomCover(customCoverArtUri)
    }
    val customPhoto = remember(customCoverArtUri) {
        PlaylistCustomizer.resolveCoverImageModel(customCoverArtUri)
    }
    val bgBrush = remember(customCover, tokens.accent, container) {
        if (customCover != null) {
            Brush.linearGradient(
                listOf(
                    PlaylistCustomizer.parseColorSafe(customCover.startColor, tokens.accent).copy(alpha = 0.55f),
                    PlaylistCustomizer.parseColorSafe(customCover.endColor, container).copy(alpha = 0.90f)
                )
            )
        } else {
            Brush.linearGradient(
                listOf(
                    tokens.accent.copy(alpha = 0.16f),
                    container.copy(alpha = 0.85f)
                )
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(if (isCompact) 98.dp else 132.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(AestheticCardShape)
            .background(bgBrush)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onClick()
                },
                onLongClick = onLongClick?.let {
                    {
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        it()
                    }
                }
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp)
            ) {
                Text(
                    text = "Liked Songs",
                    fontFamily = poppinsFamily,
                    fontSize = if (isCompact) 18.sp else 21.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.3).sp,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = when {
                        count == 0 -> "Songs you love appear here"
                        count == 1 -> "1 song · Hold to customize"
                        else -> "$count songs"
                    },
                    fontFamily = InterFontFamily,
                    fontSize = 12.5.sp,
                    color = if (count > 0) tokens.accent else tokens.textSecondary,
                    fontWeight = if (count > 0) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (customPhoto != null) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(customPhoto)
                        .crossfade(true)
                        .build(),
                    contentDescription = "Liked Songs cover",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(if (isCompact) 66.dp else 88.dp)
                        .graphicsLayer { rotationZ = 4f }
                        .clip(RoundedCornerShape(16.dp))
                )
            } else if (customCover != null) {
                Box(
                    modifier = Modifier
                        .size(if (isCompact) 62.dp else 80.dp)
                        .graphicsLayer { rotationZ = 4f }
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    PlaylistCustomizer.parseColorSafe(customCover.startColor, Color(0xFF450AF5)),
                                    PlaylistCustomizer.parseColorSafe(customCover.endColor, Color(0xFF141418))
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = SimpIcons.Favorite,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
            } else {
                SleeveFan(
                    thumbnails = thumbnails,
                    slots = 3,
                    sleeve = if (isCompact) 54.dp else 74.dp,
                    spread = if (isCompact) 26.dp else 36.dp,
                    tilt = 11f,
                    round = false,
                    ring = container.copy(alpha = 0.8f),
                    modifier = Modifier.size(
                        width = if (isCompact) 114.dp else 148.dp,
                        height = if (isCompact) 78.dp else 108.dp
                    )
                )
            }
        }
    }
}

/**
 * Tactile, borderless 2-column collection card for Followed, Most Played, Downloaded, Cached.
 * Supports custom cover photos/gradients and long-press customization where editable.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CollectionCard(
    title: String,
    countText: String,
    thumbnails: List<String>,
    round: Boolean,
    customCoverArtUri: String? = null,
    tintColor: Color? = null,
    container: Color = LocalEcoDotThemeTokens.current.surfaceElevated,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val tokens = LocalEcoDotThemeTokens.current
    val view = LocalView.current
    val isCompact = LocalWindowInfo.current.isCompactHeight
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 460f),
        label = "colCardScale"
    )

    val customCover = remember(customCoverArtUri) {
        PlaylistCustomizer.parseCustomCover(customCoverArtUri)
    }
    val customPhoto = remember(customCoverArtUri) {
        PlaylistCustomizer.resolveCoverImageModel(customCoverArtUri)
    }

    val bgBrush = remember(customCover, tintColor, container) {
        when {
            customCover != null -> Brush.linearGradient(
                listOf(
                    PlaylistCustomizer.parseColorSafe(customCover.startColor, container).copy(alpha = 0.50f),
                    PlaylistCustomizer.parseColorSafe(customCover.endColor, container).copy(alpha = 0.88f)
                )
            )
            tintColor != null -> Brush.linearGradient(
                listOf(tintColor.copy(alpha = 0.16f), container.copy(alpha = 0.78f))
            )
            else -> Brush.linearGradient(
                listOf(container.copy(alpha = 0.84f), container.copy(alpha = 0.66f))
            )
        }
    }

    Box(
        modifier = modifier
            .height(if (isCompact) 94.dp else 118.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(AestheticCardShape)
            .background(bgBrush)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onClick()
                },
                onLongClick = onLongClick?.let {
                    {
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        it()
                    }
                }
            )
    ) {
        if (customPhoto != null) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(customPhoto)
                    .crossfade(true)
                    .build(),
                contentDescription = "$title cover",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 12.dp, end = 12.dp)
                    .size(if (isCompact) 42.dp else 52.dp)
                    .graphicsLayer { rotationZ = 5f }
                    .clip(RoundedCornerShape(12.dp))
            )
        } else if (customCover != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 12.dp, end = 12.dp)
                    .size(if (isCompact) 42.dp else 52.dp)
                    .graphicsLayer { rotationZ = 5f }
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                PlaylistCustomizer.parseColorSafe(customCover.startColor, Color(0xFF0F7A5A)),
                                PlaylistCustomizer.parseColorSafe(customCover.endColor, Color(0xFF0B3A2C))
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = SimpIcons.DownloadDone,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        } else {
            SleeveFan(
                thumbnails = thumbnails,
                slots = 2,
                sleeve = if (isCompact) 34.dp else 44.dp,
                spread = if (isCompact) 16.dp else 20.dp,
                tilt = 9f,
                round = round,
                ring = container,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = if (isCompact) 10.dp else 12.dp, end = 12.dp)
                    .size(
                        width = if (isCompact) 54.dp else 68.dp,
                        height = if (isCompact) 40.dp else 50.dp
                    )
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 15.dp, vertical = if (isCompact) 10.dp else 13.dp)
        ) {
            Text(
                text = title,
                fontFamily = poppinsFamily,
                fontSize = if (isCompact) 13.5.sp else 15.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.2).sp,
                color = tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = countText,
                fontFamily = InterFontFamily,
                fontSize = if (isCompact) 11.sp else 11.5.sp,
                color = tokens.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Aesthetic borderless Library Hero Tiling layout:
 * - Portrait: Wide Liked Songs Card + 2x2 collection grid
 * - Wide/Landscape: Wide Liked Songs Card + 4-column horizontal collection row
 */
@Composable
fun LibraryTilingBox(
    favoriteCount: Int,
    favoriteThumbnails: List<String>,
    favoriteCustomCoverUri: String? = null,
    onFavoriteClick: () -> Unit,
    onFavoriteLongClick: (() -> Unit)? = null,
    followedCount: Int,
    followedThumbnails: List<String>,
    onFollowedClick: () -> Unit,
    mostPlayedCount: Int,
    mostPlayedThumbnails: List<String>,
    onMostPlayedClick: () -> Unit,
    downloadedCount: Int,
    downloadedThumbnails: List<String>,
    downloadedCustomCoverUri: String? = null,
    onDownloadedClick: () -> Unit,
    onDownloadedLongClick: (() -> Unit)? = null,
    cachedCount: Int,
    cachedThumbnails: List<String>,
    onCachedClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = LocalEcoDotThemeTokens.current.surfaceElevated
) {
    val tokens = LocalEcoDotThemeTokens.current
    val windowInfo = LocalWindowInfo.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        FavoriteCard(
            count = favoriteCount,
            thumbnails = favoriteThumbnails,
            customCoverArtUri = favoriteCustomCoverUri,
            container = containerColor,
            onClick = onFavoriteClick,
            onLongClick = onFavoriteLongClick
        )

        if (windowInfo.isWideScreen) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CollectionCard(
                    title = "Followed",
                    countText = "$followedCount artists",
                    thumbnails = followedThumbnails,
                    round = true,
                    container = containerColor,
                    modifier = Modifier.weight(1f),
                    onClick = onFollowedClick
                )
                CollectionCard(
                    title = "Most Played",
                    countText = "$mostPlayedCount songs",
                    thumbnails = mostPlayedThumbnails,
                    round = false,
                    container = containerColor,
                    modifier = Modifier.weight(1f),
                    onClick = onMostPlayedClick
                )
                CollectionCard(
                    title = "Downloaded",
                    countText = "$downloadedCount songs",
                    thumbnails = downloadedThumbnails,
                    round = false,
                    customCoverArtUri = downloadedCustomCoverUri,
                    tintColor = tokens.secondaryAccent,
                    container = containerColor,
                    modifier = Modifier.weight(1f),
                    onClick = onDownloadedClick,
                    onLongClick = onDownloadedLongClick
                )
                CollectionCard(
                    title = "Cached",
                    countText = "$cachedCount songs",
                    thumbnails = cachedThumbnails,
                    round = false,
                    container = containerColor,
                    modifier = Modifier.weight(1f),
                    onClick = onCachedClick
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CollectionCard(
                    title = "Followed",
                    countText = "$followedCount artists",
                    thumbnails = followedThumbnails,
                    round = true,
                    container = containerColor,
                    modifier = Modifier.weight(1f),
                    onClick = onFollowedClick
                )
                CollectionCard(
                    title = "Most Played",
                    countText = "$mostPlayedCount songs",
                    thumbnails = mostPlayedThumbnails,
                    round = false,
                    container = containerColor,
                    modifier = Modifier.weight(1f),
                    onClick = onMostPlayedClick
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CollectionCard(
                    title = "Downloaded",
                    countText = "$downloadedCount songs",
                    thumbnails = downloadedThumbnails,
                    round = false,
                    customCoverArtUri = downloadedCustomCoverUri,
                    tintColor = tokens.secondaryAccent,
                    container = containerColor,
                    modifier = Modifier.weight(1f),
                    onClick = onDownloadedClick,
                    onLongClick = onDownloadedLongClick
                )
                CollectionCard(
                    title = "Cached",
                    countText = "$cachedCount songs",
                    thumbnails = cachedThumbnails,
                    round = false,
                    container = containerColor,
                    modifier = Modifier.weight(1f),
                    onClick = onCachedClick
                )
            }
        }
    }
}
