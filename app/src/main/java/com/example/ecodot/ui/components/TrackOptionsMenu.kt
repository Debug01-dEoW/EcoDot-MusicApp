package com.example.ecodot.ui.components
import com.example.ecodot.ui.theme.Add
import com.example.ecodot.ui.theme.Album
import com.example.ecodot.ui.theme.ArrowBack
import com.example.ecodot.ui.theme.Cancel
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

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showSleepTimerChooser by remember { mutableStateOf(false) }
    var showVideoQualityChooser by remember { mutableStateOf(false) }
    val tokens = LocalEcoDotThemeTokens.current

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
            .size(160, 160)
            .crossfade(false)
            .build()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.surface,
        contentColor = tokens.textPrimary,
        scrimColor = Color.Black.copy(alpha = 0.65f),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = {
            BottomSheetDefaults.DragHandle(color = tokens.borderStrong)
        }
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Track summary header
            item(key = "track_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(
                        model = headerImageRequest,
                        contentDescription = track.title,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(tokens.surfaceElevated),
                        contentScale = ContentScale.Crop
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = poppinsFamily),
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.textPrimary,
                            maxLines = 1,
                            modifier = Modifier.fillMaxWidth().ecoMarquee()
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        val subtitle = remember(track.artist, track.album) {
                            buildString {
                                append(track.artist.ifBlank { "Unknown Artist" })
                                if (track.album.isNotBlank() && track.album != "Unknown Album") {
                                    append(" · ")
                                    append(track.album)
                                }
                            }
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = InterFontFamily),
                            color = tokens.textSecondary,
                            maxLines = 1,
                            modifier = Modifier.fillMaxWidth().ecoMarquee()
                        )
                        if (isDownloaded || track.isYouTube) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (isDownloaded) {
                                    Icon(
                                        imageVector = SimpIcons.DownloadDone,
                                        contentDescription = null,
                                        tint = tokens.accent,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "Downloaded",
                                        fontFamily = InterFontFamily,
                                        fontSize = 11.sp,
                                        color = tokens.accent,
                                        fontWeight = FontWeight.Medium
                                    )
                                } else {
                                    Text(
                                        text = "Stream",
                                        fontFamily = InterFontFamily,
                                        fontSize = 11.sp,
                                        color = tokens.textMuted,
                                        fontWeight = FontWeight.Normal
                                    )
                                }
                            }
                        }
                    }
                    IconButton(onClick = onLikeToggle) {
                        Icon(
                            imageVector = if (isLiked) SimpIcons.Favorite else SimpIcons.FavoriteBorder,
                            contentDescription = if (isLiked) "Remove from Liked Songs" else "Like",
                            tint = if (isLiked) tokens.accent else tokens.textSecondary
                        )
                    }
                }
            }

            if (showVideoQualityChooser && onSelectVideoQuality != null) {
                item(key = "video_quality_chooser") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showVideoQualityChooser = false }
                                .padding(horizontal = 4.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                SimpIcons.ArrowBack,
                                contentDescription = "Back",
                                tint = tokens.textPrimary
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "Video Quality",
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = poppinsFamily),
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.textPrimary
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        SheetActionCard {
                            val qualityChoices = listOf(
                                VideoQuality.HIGH to ("High · 1080p" to "Full HD streaming (recommended)"),
                                VideoQuality.NORMAL to ("Normal · 720p" to "Balanced HD quality"),
                                VideoQuality.LOW to ("Low · 360p" to "Saves mobile data")
                            )
                            qualityChoices.forEachIndexed { idx, (q, labels) ->
                                val isCurrent = q == videoQuality
                                SheetActionRow(
                                    icon = SimpIcons.Movie,
                                    iconTint = if (isCurrent) tokens.accent else tokens.textPrimary,
                                    title = labels.first,
                                    titleColor = if (isCurrent) tokens.accent else tokens.textPrimary,
                                    subtitle = labels.second,
                                    trailingBadge = if (isCurrent) "Active" else null,
                                    trailingBadgeColor = tokens.accent,
                                    onClick = { dismissSmoothly { onSelectVideoQuality(q) } }
                                )
                                if (idx < qualityChoices.lastIndex) {
                                    SheetHairlineDivider()
                                }
                            }
                        }
                    }
                }
            } else if (showSleepTimerChooser) {
                item(key = "sleep_timer_chooser") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showSleepTimerChooser = false }
                                .padding(horizontal = 4.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                SimpIcons.ArrowBack,
                                contentDescription = "Back",
                                tint = tokens.textPrimary
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "Sleep Timer",
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = poppinsFamily),
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.textPrimary
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        SheetActionCard {
                            if (sleepTimerRemaining != null) {
                                SheetActionRow(
                                    icon = SimpIcons.Cancel,
                                    title = "Turn Off Sleep Timer",
                                    subtitle = "Active — $timerStatusText",
                                    iconTint = Color(0xFFFF6B6B),
                                    titleColor = Color(0xFFFF6B6B),
                                    onClick = { dismissSmoothly { onCancelSleepTimer() } }
                                )
                                SheetHairlineDivider()
                            }

                            val durations = listOf(5, 15, 30, 45, 60)
                            durations.forEach { minutes ->
                                SheetActionRow(
                                    icon = SimpIcons.Timer,
                                    title = "$minutes minutes",
                                    onClick = { dismissSmoothly { onSetSleepTimer(minutes) } }
                                )
                                SheetHairlineDivider()
                            }

                            SheetActionRow(
                                icon = SimpIcons.QueueMusic,
                                title = "End of current track",
                                onClick = { dismissSmoothly { onSetSleepTimerAtEndOfTrack() } }
                            )
                        }
                    }
                }
            } else {
                // Primary quick-action strip
                item(key = "quick_actions") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(if (onRemoveFromQueue != null) 8.dp else 10.dp)
                    ) {
                        QuickActionTile(
                            icon = SimpIcons.QueuePlayNext,
                            label = "Play Next",
                            onClick = { dismissSmoothly { onPlayNext() } },
                            modifier = Modifier.weight(1f)
                        )
                        QuickActionTile(
                            icon = SimpIcons.QueueMusic,
                            label = "Add Queue",
                            onClick = { dismissSmoothly { onAddToQueue() } },
                            modifier = Modifier.weight(1f)
                        )
                        if (onRemoveFromQueue != null) {
                            QuickActionTile(
                                icon = SimpIcons.RemoveCircleOutline,
                                label = "Remove",
                                onClick = { dismissSmoothly { onRemoveFromQueue() } },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        QuickActionTile(
                            icon = SimpIcons.PlaylistAdd,
                            label = "Playlist",
                            onClick = { onAddToPlaylist() },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Group 1: Library, Playlist & Offline
                item(key = "group_library") {
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        SheetActionCard {
                            if (onPlayNow != null) {
                                SheetActionRow(
                                    icon = SimpIcons.PlayArrow,
                                    title = "Play Now",
                                    onClick = { dismissSmoothly { onPlayNow() } }
                                )
                                SheetHairlineDivider()
                            }

                            if (onRemoveFromQueue != null) {
                                SheetActionRow(
                                    icon = SimpIcons.RemoveCircleOutline,
                                    title = "Remove from Queue",
                                    onClick = { dismissSmoothly { onRemoveFromQueue() } }
                                )
                                SheetHairlineDivider()
                            }

                            SheetActionRow(
                                icon = if (isLiked) SimpIcons.Favorite else SimpIcons.FavoriteBorder,
                                iconTint = if (isLiked) tokens.accent else tokens.textPrimary,
                                title = if (isLiked) "Remove from Liked Songs" else "Save to Liked Songs",
                                onClick = { dismissSmoothly { onLikeToggle() } }
                            )

                            SheetHairlineDivider()
                            SheetActionRow(
                                icon = SimpIcons.PlaylistAdd,
                                title = "Add to Playlist",
                                onClick = { onAddToPlaylist() }
                            )

                            if (isDownloaded || track.isYouTube) {
                                SheetHairlineDivider()
                                when {
                                    isDownloaded -> {
                                        SheetActionRow(
                                            icon = SimpIcons.Delete,
                                            iconTint = Color(0xFFFF6B6B),
                                            title = "Remove Download",
                                            titleColor = Color(0xFFFF6B6B),
                                            subtitle = "Free offline storage for this song",
                                            onClick = { dismissSmoothly { onDeleteDownload() } }
                                        )
                                    }
                                    downloadProgress != null -> {
                                        val pct = (downloadProgress * 100).toInt()
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 13.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            CircularProgressIndicator(
                                                progress = { downloadProgress },
                                                modifier = Modifier.size(22.dp),
                                                color = tokens.accent,
                                                strokeWidth = 2.dp,
                                                trackColor = tokens.surfaceHighest
                                            )
                                            Spacer(modifier = Modifier.width(16.dp))
                                            Column {
                                                Text(
                                                    text = "Downloading... $pct%",
                                                    color = tokens.textPrimary,
                                                    fontFamily = InterFontFamily,
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                                Text(
                                                    text = "Saving high quality audio",
                                                    color = tokens.textMuted,
                                                    fontFamily = InterFontFamily,
                                                    fontSize = 12.sp
                                                )
                                            }
                                        }
                                    }
                                    else -> {
                                        SheetActionRow(
                                            icon = SimpIcons.Download,
                                            title = "Download Track",
                                            subtitle = "Listen offline in high quality",
                                            onClick = { dismissSmoothly { onDownload() } }
                                        )
                                    }
                                }
                            }

                            if (onRemoveFromPlaylist != null) {
                                SheetHairlineDivider()
                                SheetActionRow(
                                    icon = SimpIcons.RemoveCircleOutline,
                                    iconTint = Color(0xFFFF6B6B),
                                    title = "Remove from this playlist",
                                    titleColor = Color(0xFFFF6B6B),
                                    onClick = { dismissSmoothly { onRemoveFromPlaylist() } }
                                )
                            }
                        }
                    }
                }

                // Group 2: Playback, Player & Audio Tools
                item(key = "group_tools") {
                    val showStyleOption = onSwitchPlayerStyle != null
                    val showSpeedPitchOption = onSpeedPitchClick != null
                    val showEqOption = onEqualizerClick != null
                    val showRingtoneOption = onSetAsRingtone != null && (isDownloaded || !track.isYouTube)
                    val isSpeedPitchModified = kotlin.math.abs(playbackSpeed - 1.0f) >= 0.01f ||
                        kotlin.math.abs(playbackPitch - 1.0f) >= 0.01f
                    val speedPitchBadge = if (isSpeedPitchModified) {
                        String.format(java.util.Locale.US, "%.2f× · %.2f×", playbackSpeed, playbackPitch)
                    } else {
                        "1.0×"
                    }

                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        SheetActionCard {

                            if (isVideoMode && onSelectVideoQuality != null) {
                                val qualityBadge = when (videoQuality) {
                                    VideoQuality.HIGH -> "1080p High"
                                    VideoQuality.NORMAL -> "720p Normal"
                                    VideoQuality.LOW -> "360p Low"
                                }
                                SheetActionRow(
                                    icon = SimpIcons.Movie,
                                    iconTint = tokens.accent,
                                    title = "Video Quality",
                                    trailingBadge = qualityBadge,
                                    trailingBadgeColor = tokens.accent,
                                    showChevron = true,
                                    onClick = { showVideoQualityChooser = true }
                                )
                                SheetHairlineDivider()
                            }

                            SheetActionRow(
                                icon = SimpIcons.Timer,
                                iconTint = if (sleepTimerRemaining != null) tokens.accent else tokens.textPrimary,
                                title = "Sleep Timer",
                                trailingBadge = timerStatusText,
                                trailingBadgeColor = if (sleepTimerRemaining != null) tokens.accent else tokens.textMuted,
                                showChevron = true,
                                onClick = { showSleepTimerChooser = true }
                            )

                            if (showStyleOption) {
                                SheetHairlineDivider()
                                SheetActionRow(
                                    icon = SimpIcons.Style,
                                    title = "Now Playing Style",
                                    subtitle = "Material Cube, Apple Music, Spotify & Classic",
                                    onClick = { dismissSmoothly { onSwitchPlayerStyle?.invoke() } }
                                )
                            }

                            if (showSpeedPitchOption) {
                                SheetHairlineDivider()
                                SheetActionRow(
                                    icon = SimpIcons.GraphicEq,
                                    iconTint = if (isSpeedPitchModified) tokens.accent else tokens.textPrimary,
                                    title = "Speed & Pitch",
                                    subtitle = "Slowed, Nightcore & custom tempo",
                                    trailingBadge = speedPitchBadge,
                                    trailingBadgeColor = if (isSpeedPitchModified) tokens.accent else tokens.textMuted,
                                    showChevron = true,
                                    onClick = { dismissSmoothly { onSpeedPitchClick?.invoke() } }
                                )
                            }

                            if (showEqOption) {
                                SheetHairlineDivider()
                                SheetActionRow(
                                    icon = SimpIcons.Tune,
                                    title = "Equalizer",
                                    onClick = { dismissSmoothly { onEqualizerClick?.invoke() } }
                                )
                            }

                            if (showRingtoneOption) {
                                SheetHairlineDivider()
                                SheetActionRow(
                                    icon = SimpIcons.ContentCut,
                                    title = "Set as Ringtone",
                                    onClick = { dismissSmoothly { onSetAsRingtone?.invoke() } }
                                )
                            }
                        }
                    }
                }

                // Group 3: Navigate to Album / Artist
                val showAlbum = track.album.isNotBlank() && track.album != "Unknown Album"
                val showArtist = track.artist.isNotBlank()
                if (showAlbum || showArtist) {
                    item(key = "group_nav") {
                        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                            SheetActionCard {
                                if (showAlbum) {
                                    SheetActionRow(
                                        icon = SimpIcons.Album,
                                        title = "Go to Album",
                                        subtitle = track.album,
                                        showChevron = true,
                                        onClick = { dismissSmoothly { onGoToAlbum() } }
                                    )
                                }
                                if (showAlbum && showArtist) {
                                    SheetHairlineDivider()
                                }
                                if (showArtist) {
                                    SheetActionRow(
                                        icon = SimpIcons.Person,
                                        title = "Go to Artist",
                                        subtitle = track.artist,
                                        showChevron = true,
                                        onClick = { dismissSmoothly { onGoToArtist() } }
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

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalEcoDotThemeTokens.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(tokens.surfaceElevated)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tokens.textPrimary,
            modifier = Modifier.size(21.dp)
        )
        Text(
            text = label,
            color = tokens.textSecondary,
            fontFamily = InterFontFamily,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SheetActionCard(
    content: @Composable ColumnScope.() -> Unit
) {
    val tokens = LocalEcoDotThemeTokens.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(tokens.surfaceElevated),
        content = content
    )
}

@Composable
private fun SheetHairlineDivider() {
    val tokens = LocalEcoDotThemeTokens.current
    HorizontalDivider(
        color = tokens.borderSubtle,
        thickness = 0.5.dp,
        modifier = Modifier.padding(start = 52.dp)
    )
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
    onClick: () -> Unit
) {
    val tokens = LocalEcoDotThemeTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = titleColor,
                fontFamily = InterFontFamily,
                fontSize = 15.sp,
                fontWeight = FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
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
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }
        if (showChevron) {
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = SimpIcons.ChevronRight,
                contentDescription = null,
                tint = tokens.textMuted,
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
                        model = playlistCoverUri,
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
