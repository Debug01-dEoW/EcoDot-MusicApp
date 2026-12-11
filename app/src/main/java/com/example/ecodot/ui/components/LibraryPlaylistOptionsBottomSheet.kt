package com.example.ecodot.ui.components
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.theme.AddToQueue
import com.example.ecodot.ui.theme.Delete
import com.example.ecodot.ui.theme.Edit
import com.example.ecodot.ui.theme.PlayArrow
import com.example.ecodot.ui.theme.PushPin
import com.example.ecodot.ui.theme.QueueMusic

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ecodot.data.local.entities.Playlist
import com.example.ecodot.data.local.entities.Track
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import com.example.ecodot.ui.theme.poppinsFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryPlaylistOptionsBottomSheet(
    playlist: Playlist,
    tracks: List<Track>,
    isPinned: Boolean,
    onDismiss: () -> Unit,
    onPlay: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onTogglePin: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val isSystemPlaylist = playlist.name == "Liked Songs" || playlist.name == "Downloads"
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val tokens = LocalEcoDotThemeTokens.current

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = tokens.surfaceElevated,
            title = {
                Text(
                    text = "Delete playlist?",
                    color = tokens.textPrimary,
                    fontFamily = poppinsFamily,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Text(
                    text = "Are you sure you want to delete \"${playlist.name}\"? This action cannot be undone.",
                    color = tokens.textSecondary,
                    fontFamily = InterFontFamily
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                        onDismiss()
                    }
                ) {
                    Text("Delete", color = Color(0xFFFF6B6B), fontWeight = FontWeight.SemiBold, fontFamily = InterFontFamily)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel", color = tokens.textSecondary, fontFamily = InterFontFamily)
                }
            }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = tokens.surface,
        scrimColor = Color.Black.copy(alpha = 0.65f),
        dragHandle = {
            BottomSheetDefaults.DragHandle(color = tokens.borderStrong)
        },
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header: Artwork + Title + Song count
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                PlaylistMosaicThumbnail(
                    playlist = playlist,
                    tracks = tracks,
                    modifier = Modifier.size(56.dp),
                    shape = RoundedCornerShape(10.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = playlist.name,
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = poppinsFamily),
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Playlist • ${tracks.size} songs",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = InterFontFamily),
                        color = tokens.textSecondary
                    )
                }
            }

            HorizontalDivider(
                color = tokens.borderSubtle,
                thickness = 0.8.dp,
                modifier = Modifier.padding(bottom = 4.dp)
            )

            // Play option
            LibraryPlaylistOptionRow(
                icon = SimpIcons.PlayArrow,
                title = "Play",
                onClick = {
                    onPlay()
                    onDismiss()
                }
            )

            // Play next
            LibraryPlaylistOptionRow(
                icon = SimpIcons.QueueMusic,
                title = "Play Next",
                onClick = {
                    onPlayNext()
                    onDismiss()
                }
            )

            // Add to queue
            LibraryPlaylistOptionRow(
                icon = SimpIcons.AddToQueue,
                title = "Add to Queue",
                onClick = {
                    onAddToQueue()
                    onDismiss()
                }
            )

            // Pin / Unpin
            LibraryPlaylistOptionRow(
                icon = SimpIcons.PushPin,
                title = if (isPinned) "Unpin from top" else "Pin to top",
                tint = if (isPinned) tokens.accent else tokens.textPrimary,
                onClick = {
                    onTogglePin()
                    onDismiss()
                }
            )

            // Edit & Delete (only for custom playlists)
            if (!isSystemPlaylist) {
                LibraryPlaylistOptionRow(
                    icon = SimpIcons.Edit,
                    title = "Edit Playlist",
                    onClick = {
                        onDismiss()
                        onEdit()
                    }
                )

                LibraryPlaylistOptionRow(
                    icon = SimpIcons.Delete,
                    title = "Delete Playlist",
                    tint = Color(0xFFFF6B6B),
                    onClick = {
                        showDeleteConfirm = true
                    }
                )
            }
        }
    }
}

@Composable
private fun LibraryPlaylistOptionRow(
    icon: ImageVector,
    title: String,
    tint: Color = LocalEcoDotThemeTokens.current.textPrimary,
    onClick: () -> Unit
) {
    val tokens = LocalEcoDotThemeTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(if (tint == tokens.textPrimary) tokens.surfaceElevated else tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge.copy(fontFamily = InterFontFamily),
            fontWeight = FontWeight.Normal,
            color = tint
        )
    }
}
