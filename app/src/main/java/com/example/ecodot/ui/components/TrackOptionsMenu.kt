package com.example.ecodot.ui.components
import com.example.ecodot.ui.theme.Add
import com.example.ecodot.ui.theme.Album
import com.example.ecodot.ui.theme.ArrowBack
import com.example.ecodot.ui.theme.Cancel
import com.example.ecodot.ui.theme.Check
import com.example.ecodot.ui.theme.ChevronRight
import com.example.ecodot.ui.theme.ContentCut
import com.example.ecodot.ui.theme.Delete
import com.example.ecodot.ui.theme.Download
import com.example.ecodot.ui.theme.DownloadDone
import com.example.ecodot.ui.theme.Favorite
import com.example.ecodot.ui.theme.FavoriteBorder
import com.example.ecodot.ui.theme.GraphicEq
import com.example.ecodot.ui.theme.Movie
import com.example.ecodot.ui.theme.MusicNote
import com.example.ecodot.ui.theme.Person
import com.example.ecodot.ui.theme.PlayArrow
import com.example.ecodot.ui.theme.PlayCircle
import com.example.ecodot.ui.theme.PlaylistAdd
import com.example.ecodot.ui.theme.QueueMusic
import com.example.ecodot.ui.theme.QueuePlayNext
import com.example.ecodot.ui.theme.RemoveCircleOutline
import com.example.ecodot.ui.theme.Style
import com.example.ecodot.ui.theme.Timer

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.ecodot.data.local.entities.Playlist
import com.example.ecodot.data.local.entities.Track
import com.example.ecodot.data.local.prefs.VideoQuality
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.theme.Tune
import com.example.ecodot.ui.theme.poppinsFamily
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackOptionsBottomSheet(
    track: Track,
    onDismiss: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onGoToAlbum: () -> Unit,
    onGoToArtist: () -> Unit,
    isDownloaded: Boolean = false,
    downloadProgress: Float? = null,
    onDownload: () -> Unit = {},
    onDeleteDownload: () -> Unit = {},
    isLiked: Boolean = false,
    onLikeToggle: () -> Unit = {},
    onAddToPlaylist: () -> Unit = {},
    onSetSleepTimer: (Int) -> Unit = {},
    onSetSleepTimerAtEndOfTrack: () -> Unit = {},
    onCancelSleepTimer: () -> Unit = {},
    sleepTimerRemaining: Long? = null,
    onSetAsRingtone: (() -> Unit)? = null,
    onEqualizerClick: (() -> Unit)? = null,
    playbackSpeed: Float = 1.0f,
    playbackPitch: Float = 1.0f,
    onSpeedPitchClick: (() -> Unit)? = null,
    isVideoMode: Boolean = false,
    videoQuality: VideoQuality = VideoQuality.HIGH,
    onSelectVideoQuality: ((VideoQuality) -> Unit)? = null,
    onSwitchPlayerStyle: (() -> Unit)? = null,
    onPlayNow: (() -> Unit)? = null,
    onRemoveFromPlaylist: (() -> Unit)? = null,
    onRemoveFromQueue: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showSleepTimerChooser by remember { mutableStateOf(false) }
    var showVideoQualityChooser by remember { mutableStateOf(false) }
    val tokens = LocalEcoDotThemeTokens.current
    val dangerColor = Color(0xFFFF7A73)

    fun dismissSmoothly(afterHide: (() -> Unit)? = null) {
        scope.launch {
            sheetState.hide()
        }.invokeOnCompletion {
            afterHide?.invoke()
            onDismiss()
        }
    }

    val timerStatusText = remember(sleepTimerRemaining) {
        when (sleepTimerRemaining) {
            null -> "Off"
            0L -> "End of track"
            else -> String.format("%02d:%02d", sleepTimerRemaining / 60, sleepTimerRemaining % 60)
        }
    }

    val headerImageRequest = remember(track.albumArtUri, context) {
        ImageRequest.Builder(context)
            .data(track.albumArtUri)
            .size(200, 200)
            .crossfade(true)
            .build()
    }

    val activePage = when {
        showVideoQualityChooser && onSelectVideoQuality != null -> 2
        showSleepTimerChooser -> 1
        else -> 0
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.surface,
        contentColor = tokens.textPrimary,
        scrimColor = Color.Black.copy(alpha = 0.65f),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                width = 36.dp,
                height = 4.dp,
                color = tokens.textMuted.copy(alpha = 0.35f)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 20.dp)
        ) {
            // Frameless track hero header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 18.dp, top = 4.dp, bottom = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AsyncImage(
                    model = headerImageRequest,
                    contentDescription = track.title,
                    modifier = Modifier
                        .size(60.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(tokens.textPrimary.copy(alpha = 0.08f)),
                    contentScale = ContentScale.Crop
                )
                Spacer(modifier = Modifier.width(15.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        fontFamily = poppinsFamily,
                        fontSize = 18.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.2).sp,
                        color = tokens.textPrimary,
                        maxLines = 1,
                        modifier = Modifier.fillMaxWidth().ecoMarquee()
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    val subtitle = remember(track.artist, track.album) {
                        buildString {
                            append(track.artist.ifBlank { "Unknown Artist" })
                            if (track.album.isNotBlank() && !track.album.equals("Unknown Album", true)) {
                                append(" · ")
                                append(track.album)
                            }
                        }
                    }
                    Text(
                        text = subtitle,
                        fontFamily = InterFontFamily,
                        fontSize = 13.5.sp,
                        color = tokens.textSecondary,
                        maxLines = 1,
                        modifier = Modifier.fillMaxWidth().ecoMarquee()
                    )
                    if (isDownloaded || downloadProgress != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = if (downloadProgress != null) SimpIcons.Download else SimpIcons.DownloadDone,
                                contentDescription = null,
                                tint = tokens.accent,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = if (downloadProgress != null) {
                                    "Saving ${(downloadProgress * 100).toInt()}%"
                                } else {
                                    "Saved offline"
                                },
                                fontFamily = InterFontFamily,
                                fontSize = 11.5.sp,
                                color = tokens.accent,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                val likeInteraction = remember { MutableInteractionSource() }
                val likePressed by likeInteraction.collectIsPressedAsState()
                val likeScale by animateFloatAsState(
                    targetValue = if (likePressed) 0.88f else 1f,
                    animationSpec = spring(dampingRatio = 0.55f, stiffness = 500f),
                    label = "sheetLikeScale"
                )
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .graphicsLayer {
                            scaleX = likeScale
                            scaleY = likeScale
                        }
                        .clip(CircleShape)
                        .background(
                            if (isLiked) tokens.accent.copy(alpha = 0.16f)
                            else tokens.textPrimary.copy(alpha = 0.08f)
                        )
                        .clickable(
                            interactionSource = likeInteraction,
                            indication = null
                        ) {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            onLikeToggle()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isLiked) SimpIcons.Favorite else SimpIcons.FavoriteBorder,
                        contentDescription = if (isLiked) "Remove from Liked Songs" else "Like",
                        tint = if (isLiked) tokens.accent else tokens.textPrimary,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }

            AnimatedContent(
                targetState = activePage,
                transitionSpec = {
                    if (targetState > initialState) {
                        (slideInHorizontally(animationSpec = tween(220)) { it / 6 } + fadeIn(tween(180))) togetherWith
                            (slideOutHorizontally(animationSpec = tween(180)) { -it / 6 } + fadeOut(tween(140)))
                    } else {
                        (slideInHorizontally(animationSpec = tween(220)) { -it / 6 } + fadeIn(tween(180))) togetherWith
                            (slideOutHorizontally(animationSpec = tween(180)) { it / 6 } + fadeOut(tween(140)))
                    }
                },
                label = "trackOptionsSheetPage"
            ) { page ->
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(bottom = 8.dp)
                ) {
                    when (page) {
                        2 -> {
                            item(key = "video_quality_chooser") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp)
                                ) {
                                    SheetSubpageHeader(
                                        title = "Video quality",
                                        onBack = { showVideoQualityChooser = false }
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    val qualityChoices = listOf(
                                        VideoQuality.HIGH to ("High · 1080p" to "Full HD streaming (recommended)"),
                                        VideoQuality.NORMAL to ("Normal · 720p" to "Balanced HD quality"),
                                        VideoQuality.LOW to ("Low · 360p" to "Saves mobile data")
                                    )
                                    qualityChoices.forEach { (q, labels) ->
                                        val isCurrent = q == videoQuality
                                        SheetActionRow(
                                            icon = SimpIcons.Movie,
                                            iconTint = if (isCurrent) tokens.accent else tokens.textPrimary,
                                            title = labels.first,
                                            titleColor = if (isCurrent) tokens.accent else tokens.textPrimary,
                                            subtitle = labels.second,
                                            isSelected = isCurrent,
                                            onClick = { dismissSmoothly { onSelectVideoQuality?.invoke(q) } }
                                        )
                                    }
                                }
                            }
                        }

                        1 -> {
                            item(key = "sleep_timer_chooser") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp)
                                ) {
                                    SheetSubpageHeader(
                                        title = "Sleep timer",
                                        onBack = { showSleepTimerChooser = false }
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    if (sleepTimerRemaining != null) {
                                        SheetActionRow(
                                            icon = SimpIcons.Cancel,
                                            title = "Turn off sleep timer",
                                            subtitle = "Active · $timerStatusText",
                                            iconTint = dangerColor,
                                            titleColor = dangerColor,
                                            onClick = { dismissSmoothly { onCancelSleepTimer() } }
                                        )
                                    }
                                    listOf(5, 15, 30, 45, 60).forEach { minutes ->
                                        SheetActionRow(
                                            icon = SimpIcons.Timer,
                                            title = "$minutes minutes",
                                            onClick = { dismissSmoothly { onSetSleepTimer(minutes) } }
                                        )
                                    }
                                    SheetActionRow(
                                        icon = SimpIcons.QueueMusic,
                                        title = "End of current track",
                                        isSelected = sleepTimerRemaining == 0L,
                                        onClick = { dismissSmoothly { onSetSleepTimerAtEndOfTrack() } }
                                    )
                                }
                            }
                        }

                        else -> {
                            // Balanced circular tonal quick actions
                            item(key = "quick_actions") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp)
                                        .padding(bottom = 22.dp),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    QuickActionTile(
                                        icon = SimpIcons.QueuePlayNext,
                                        label = "Play next",
                                        onClick = { dismissSmoothly { onPlayNext() } },
                                        modifier = Modifier.weight(1f)
                                    )
                                    QuickActionTile(
                                        icon = SimpIcons.QueueMusic,
                                        label = "Queue",
                                        onClick = { dismissSmoothly { onAddToQueue() } },
                                        modifier = Modifier.weight(1f)
                                    )
                                    QuickActionTile(
                                        icon = SimpIcons.PlaylistAdd,
                                        label = "Playlist",
                                        onClick = { onAddToPlaylist() },
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (isDownloaded || track.isYouTube) {
                                        val dlActive = downloadProgress != null
                                        QuickActionTile(
                                            icon = if (isDownloaded) SimpIcons.DownloadDone else SimpIcons.Download,
                                            label = when {
                                                dlActive -> "${((downloadProgress ?: 0f) * 100).toInt()}%"
                                                isDownloaded -> "Saved"
                                                else -> "Download"
                                            },
                                            accentActive = isDownloaded || dlActive,
                                            progress = downloadProgress,
                                            enabled = !dlActive,
                                            onClick = {
                                                dismissSmoothly {
                                                    if (isDownloaded) onDeleteDownload() else onDownload()
                                                }
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }

                            // Playback group (container-free)
                            item(key = "group_playback") {
                                val isSpeedPitchModified = kotlin.math.abs(playbackSpeed - 1.0f) >= 0.01f ||
                                    kotlin.math.abs(playbackPitch - 1.0f) >= 0.01f
                                val speedPitchBadge = if (isSpeedPitchModified) {
                                    String.format(java.util.Locale.US, "%.2f× · %.2f×", playbackSpeed, playbackPitch)
                                } else {
                                    "1.0×"
                                }

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp)
                                ) {
                                    SheetSectionHeader("Playback")

                                    if (onPlayNow != null) {
                                        SheetActionRow(
                                            icon = SimpIcons.PlayArrow,
                                            title = "Play now",
                                            onClick = { dismissSmoothly { onPlayNow() } }
                                        )
                                    }

                                    SheetActionRow(
                                        icon = SimpIcons.Timer,
                                        iconTint = if (sleepTimerRemaining != null) tokens.accent else tokens.textPrimary,
                                        title = "Sleep timer",
                                        trailingBadge = timerStatusText,
                                        trailingBadgeColor = if (sleepTimerRemaining != null) tokens.accent else tokens.textMuted,
                                        showChevron = true,
                                        onClick = { showSleepTimerChooser = true }
                                    )

                                    if (onSpeedPitchClick != null) {
                                        SheetActionRow(
                                            icon = SimpIcons.GraphicEq,
                                            iconTint = if (isSpeedPitchModified) tokens.accent else tokens.textPrimary,
                                            title = "Speed & pitch",
                                            subtitle = "Tempo and presets",
                                            trailingBadge = speedPitchBadge,
                                            trailingBadgeColor = if (isSpeedPitchModified) tokens.accent else tokens.textMuted,
                                            showChevron = true,
                                            onClick = { dismissSmoothly { onSpeedPitchClick() } }
                                        )
                                    }

                                    if (onEqualizerClick != null) {
                                        SheetActionRow(
                                            icon = SimpIcons.Tune,
                                            title = "Equalizer",
                                            subtitle = "Headphone profiles & tuning",
                                            showChevron = true,
                                            onClick = { dismissSmoothly { onEqualizerClick() } }
                                        )
                                    }

                                    if (onSwitchPlayerStyle != null) {
                                        SheetActionRow(
                                            icon = SimpIcons.Style,
                                            title = "Player style",
                                            subtitle = "Material Cube & Apple Music",
                                            showChevron = true,
                                            onClick = { dismissSmoothly { onSwitchPlayerStyle() } }
                                        )
                                    }

                                    if (isVideoMode && onSelectVideoQuality != null) {
                                        val qualityBadge = when (videoQuality) {
                                            VideoQuality.HIGH -> "1080p"
                                            VideoQuality.NORMAL -> "720p"
                                            VideoQuality.LOW -> "360p"
                                        }
                                        SheetActionRow(
                                            icon = SimpIcons.Movie,
                                            iconTint = tokens.accent,
                                            title = "Video quality",
                                            trailingBadge = qualityBadge,
                                            trailingBadgeColor = tokens.accent,
                                            showChevron = true,
                                            onClick = { showVideoQualityChooser = true }
                                        )
                                    }
                                }
                            }

                            // Track navigation & management group (container-free)
                            val showAlbum = track.album.isNotBlank() && !track.album.equals("Unknown Album", true)
                            val showArtist = track.artist.isNotBlank()
                            val showRingtoneOption = onSetAsRingtone != null && (isDownloaded || !track.isYouTube)
                            val hasTrackSection = showAlbum || showArtist || showRingtoneOption ||
                                onRemoveFromPlaylist != null || onRemoveFromQueue != null

                            if (hasTrackSection) {
                                item(key = "group_track") {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp)
                                            .padding(top = 18.dp)
                                    ) {
                                        SheetSectionHeader("Track")

                                        if (showAlbum) {
                                            SheetActionRow(
                                                icon = SimpIcons.Album,
                                                title = "Go to album",
                                                subtitle = track.album,
                                                showChevron = true,
                                                onClick = { dismissSmoothly { onGoToAlbum() } }
                                            )
                                        }
                                        if (showArtist) {
                                            SheetActionRow(
                                                icon = SimpIcons.Person,
                                                title = "Go to artist",
                                                subtitle = track.artist,
                                                showChevron = true,
                                                onClick = { dismissSmoothly { onGoToArtist() } }
                                            )
                                        }
                                        if (showRingtoneOption) {
                                            SheetActionRow(
                                                icon = SimpIcons.ContentCut,
                                                title = "Set as ringtone",
                                                onClick = { dismissSmoothly { onSetAsRingtone?.invoke() } }
                                            )
                                        }
                                        if (onRemoveFromQueue != null) {
                                            SheetActionRow(
                                                icon = SimpIcons.RemoveCircleOutline,
                                                iconTint = dangerColor,
                                                title = "Remove from queue",
                                                titleColor = dangerColor,
                                                onClick = { dismissSmoothly { onRemoveFromQueue() } }
                                            )
                                        }
                                        if (onRemoveFromPlaylist != null) {
                                            SheetActionRow(
                                                icon = SimpIcons.RemoveCircleOutline,
                                                iconTint = dangerColor,
                                                title = "Remove from playlist",
                                                titleColor = dangerColor,
                                                onClick = { dismissSmoothly { onRemoveFromPlaylist() } }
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

@Composable
private fun SheetSectionHeader(title: String) {
    val tokens = LocalEcoDotThemeTokens.current
    Text(
        text = title,
        fontFamily = InterFontFamily,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.4.sp,
        color = tokens.textMuted.copy(alpha = 0.78f),
        modifier = Modifier.padding(start = 10.dp, bottom = 6.dp)
    )
}

@Composable
private fun SheetSubpageHeader(
    title: String,
    onBack: () -> Unit
) {
    val tokens = LocalEcoDotThemeTokens.current
    val view = LocalView.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable {
                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onBack()
            }
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(tokens.textPrimary.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                SimpIcons.ArrowBack,
                contentDescription = "Back",
                tint = tokens.textPrimary,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = title,
            fontFamily = poppinsFamily,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = tokens.textPrimary
        )
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    accentActive: Boolean = false,
    progress: Float? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalEcoDotThemeTokens.current
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
        label = "sheetQuickScale"
    )
    val contentTint = if (accentActive) tokens.accent else tokens.textPrimary

    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(16.dp))
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onClick()
                }
            )
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(CircleShape)
                .background(
                    if (accentActive) tokens.accent.copy(alpha = 0.16f)
                    else tokens.textPrimary.copy(alpha = 0.08f)
                ),
            contentAlignment = Alignment.Center
        ) {
            if (progress != null) {
                CircularProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier.size(20.dp),
                    color = tokens.accent,
                    strokeWidth = 2.dp,
                    trackColor = tokens.textPrimary.copy(alpha = 0.14f)
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = contentTint,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
        Text(
            text = label,
            color = if (accentActive) tokens.accent else tokens.textSecondary,
            fontFamily = InterFontFamily,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SheetActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    iconTint: Color = LocalEcoDotThemeTokens.current.textPrimary,
    titleColor: Color = LocalEcoDotThemeTokens.current.textPrimary,
    trailingBadge: String? = null,
    trailingBadgeColor: Color = LocalEcoDotThemeTokens.current.textMuted,
    showChevron: Boolean = false,
    isSelected: Boolean = false,
    onClick: () -> Unit
) {
    val tokens = LocalEcoDotThemeTokens.current
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 520f),
        label = "sheetRowScale"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onClick()
                }
            )
            .padding(horizontal = 10.dp, vertical = 12.5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(28.dp), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(21.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = titleColor,
                fontFamily = poppinsFamily,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = subtitle,
                    color = tokens.textMuted,
                    fontFamily = InterFontFamily,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (!trailingBadge.isNullOrBlank()) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = trailingBadge,
                color = trailingBadgeColor,
                fontFamily = InterFontFamily,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium
            )
        }
        if (isSelected) {
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = SimpIcons.Check,
                contentDescription = "Selected",
                tint = tokens.accent,
                modifier = Modifier.size(19.dp)
            )
        } else if (showChevron) {
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = SimpIcons.ChevronRight,
                contentDescription = null,
                tint = tokens.textMuted.copy(alpha = 0.72f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToPlaylistDialog(
    track: Track,
    playlists: List<Playlist>,
    onDismiss: () -> Unit,
    onPlaylistSelected: (Playlist) -> Unit,
    onCreatePlaylist: (String) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    val tokens = LocalEcoDotThemeTokens.current

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = tokens.surfaceElevated,
            title = {
                Text(
                    "New Playlist",
                    color = tokens.textPrimary,
                    fontFamily = poppinsFamily,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    singleLine = true,
                    label = { Text("Playlist Name", color = tokens.textSecondary) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = tokens.textPrimary,
                        unfocusedTextColor = tokens.textPrimary,
                        focusedBorderColor = tokens.accent,
                        unfocusedBorderColor = tokens.borderSubtle,
                        focusedContainerColor = tokens.surface,
                        unfocusedContainerColor = tokens.surface
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newPlaylistName.isNotBlank()) {
                        onCreatePlaylist(newPlaylistName.trim())
                        showCreateDialog = false
                        newPlaylistName = ""
                    }
                }) { Text("Create", color = tokens.accent, fontWeight = FontWeight.SemiBold, fontFamily = InterFontFamily) }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text("Cancel", color = tokens.textSecondary, fontFamily = InterFontFamily)
                }
            }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tokens.surfaceElevated,
        title = {
            Text(
                text = "Add to Playlist",
                color = tokens.textPrimary,
                fontFamily = poppinsFamily,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp)) {
                // "+ Create Playlist" Button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showCreateDialog = true }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(tokens.accent.copy(alpha = 0.16f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(SimpIcons.Add, contentDescription = null, tint = tokens.accent)
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Text(
                        "Create New Playlist",
                        color = tokens.accent,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Medium
                    )
                }

                HorizontalDivider(color = tokens.borderSubtle, modifier = Modifier.padding(vertical = 8.dp))

                // Playlists List
                val displayPlaylists = playlists.filter { it.name != "Downloads" }
                if (displayPlaylists.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("No playlists yet", color = tokens.textMuted, fontFamily = InterFontFamily)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(displayPlaylists, key = { it.id }) { playlist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onPlaylistSelected(playlist) }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .background(tokens.surfaceHighest, RoundedCornerShape(8.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        SimpIcons.QueueMusic,
                                        contentDescription = null,
                                        tint = tokens.textSecondary
                                    )
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Column {
                                    Text(
                                        text = playlist.name,
                                        color = tokens.textPrimary,
                                        fontFamily = InterFontFamily,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = playlist.description.ifEmpty { "User playlist" },
                                        color = tokens.textMuted,
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = InterFontFamily),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = tokens.textSecondary, fontFamily = InterFontFamily)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumOptionsBottomSheet(
    albumTitle: String,
    albumArtist: String,
    albumArtUri: String?,
    isSaved: Boolean,
    onDismiss: () -> Unit,
    onPlayAlbum: () -> Unit,
    onSaveToggle: () -> Unit,
    onGoToArtist: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val tokens = LocalEcoDotThemeTokens.current

    fun dismissSmoothly(afterHide: (() -> Unit)? = null) {
        scope.launch {
            sheetState.hide()
        }.invokeOnCompletion {
            afterHide?.invoke()
            onDismiss()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.surface,
        contentColor = tokens.textPrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = tokens.borderStrong) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
        ) {
            // Header with Album Info
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AsyncImage(
                    model = albumArtUri,
                    contentDescription = null,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(8.dp)),
                    contentScale = ContentScale.Crop
                )
                Spacer(modifier = Modifier.width(16.dp))
                Column {
                    Text(
                        text = albumTitle,
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = poppinsFamily),
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = albumArtist,
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = InterFontFamily),
                        color = tokens.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            HorizontalDivider(color = tokens.borderSubtle, modifier = Modifier.padding(vertical = 8.dp))

            // Actions
            ListItem(
                headlineContent = { Text("Play Album", color = tokens.textPrimary, fontFamily = InterFontFamily) },
                leadingContent = { Icon(SimpIcons.PlayArrow, contentDescription = null, tint = tokens.textPrimary) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clickable { dismissSmoothly { onPlayAlbum() } }
            )

            ListItem(
                headlineContent = { Text(if (isSaved) "Remove from Library" else "Save Album", color = tokens.textPrimary, fontFamily = InterFontFamily) },
                leadingContent = {
                    Icon(
                        imageVector = if (isSaved) SimpIcons.Favorite else SimpIcons.FavoriteBorder,
                        contentDescription = null,
                        tint = if (isSaved) tokens.accent else tokens.textPrimary
                    )
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clickable { dismissSmoothly { onSaveToggle() } }
            )

            ListItem(
                headlineContent = { Text("Go to Artist", color = tokens.textPrimary, fontFamily = InterFontFamily) },
                leadingContent = { Icon(SimpIcons.Person, contentDescription = null, tint = tokens.textPrimary) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clickable { dismissSmoothly { onGoToArtist() } }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistOptionsBottomSheet(
    playlistName: String,
    playlistCoverUri: String?,
    isCustom: Boolean,
    onDismiss: () -> Unit,
    onPlayPlaylist: () -> Unit,
    onAddToQueue: () -> Unit,
    onEditPlaylist: (() -> Unit)? = null,
    onDeletePlaylist: (() -> Unit)? = null
) {
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val tokens = LocalEcoDotThemeTokens.current

    fun dismissSmoothly(afterHide: (() -> Unit)? = null) {
        scope.launch {
            sheetState.hide()
        }.invokeOnCompletion {
            afterHide?.invoke()
            onDismiss()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.surface,
        contentColor = tokens.textPrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = tokens.borderStrong) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
        ) {
            // Header with Playlist Info
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val parsedCustom = com.example.ecodot.util.PlaylistCustomizer.parseCustomCover(playlistCoverUri)
                val resolvedPhoto = com.example.ecodot.util.PlaylistCustomizer.resolveCoverImageModel(playlistCoverUri)
                if (parsedCustom != null) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                androidx.compose.ui.graphics.Brush.linearGradient(
                                    colors = listOf(
                                        Color(android.graphics.Color.parseColor(parsedCustom.startColor)),
                                        Color(android.graphics.Color.parseColor(parsedCustom.endColor))
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            SimpIcons.QueueMusic,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.6f),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                } else {
                    AsyncImage(
                        model = resolvedPhoto ?: playlistCoverUri,
                        contentDescription = null,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(8.dp)),
                        contentScale = ContentScale.Crop
                    )
                }
                Spacer(modifier = Modifier.width(16.dp))
                Column {
                    Text(
                        text = playlistName,
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = poppinsFamily),
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Playlist",
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = InterFontFamily),
                        color = tokens.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            HorizontalDivider(color = tokens.borderSubtle, modifier = Modifier.padding(vertical = 8.dp))

            // Actions
            ListItem(
                headlineContent = { Text("Play Playlist", color = tokens.textPrimary, fontFamily = InterFontFamily) },
                leadingContent = { Icon(SimpIcons.PlayArrow, contentDescription = null, tint = tokens.textPrimary) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clickable { dismissSmoothly { onPlayPlaylist() } }
            )

            ListItem(
                headlineContent = { Text("Add to Queue", color = tokens.textPrimary, fontFamily = InterFontFamily) },
                leadingContent = { Icon(SimpIcons.QueueMusic, contentDescription = null, tint = tokens.textPrimary) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clickable { dismissSmoothly { onAddToQueue() } }
            )

            if (isCustom) {
                if (onEditPlaylist != null) {
                    ListItem(
                        headlineContent = { Text("Edit Playlist", color = tokens.textPrimary, fontFamily = InterFontFamily) },
                        leadingContent = { Icon(SimpIcons.PlaylistAdd, contentDescription = null, tint = tokens.textPrimary) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable { dismissSmoothly { onEditPlaylist() } }
                    )
                }
                if (onDeletePlaylist != null) {
                    ListItem(
                        headlineContent = { Text("Delete Playlist", color = Color(0xFFFF6B6B), fontFamily = InterFontFamily) },
                        leadingContent = { Icon(SimpIcons.Delete, contentDescription = null, tint = Color(0xFFFF6B6B)) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable { dismissSmoothly { onDeletePlaylist() } }
                    )
                }
            }
        }
    }
}
