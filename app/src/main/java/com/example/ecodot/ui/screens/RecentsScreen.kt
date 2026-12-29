package com.example.ecodot.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.ecodot.data.local.entities.PlaybackHistoryWithTrack
import com.example.ecodot.ui.components.AdaptiveCenteredBox
import com.example.ecodot.ui.components.LocalBottomContentPadding
import com.example.ecodot.ui.theme.ArrowBack
import com.example.ecodot.ui.theme.DeleteSweep
import com.example.ecodot.ui.theme.EcoDotAmbientBackdrop
import com.example.ecodot.ui.theme.History
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.theme.poppinsFamily
import com.example.ecodot.ui.viewmodel.MusicViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pure helper deduplicating playback history so each track appears once at its most recent play.
 */
internal fun deduplicateRecentsHistory(
    items: List<PlaybackHistoryWithTrack>
): List<PlaybackHistoryWithTrack> {
    val seen = HashSet<String>()
    return items
        .sortedByDescending { it.history.timestamp }
        .filter { seen.add(it.track.id) }
}

@Composable
fun RecentsScreen(
    viewModel: MusicViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val historyItems by viewModel.playbackHistory.collectAsState()
    val currentTrack by viewModel.currentTrack.collectAsState()
    val uniqueRecents = remember(historyItems) { deduplicateRecentsHistory(historyItems) }
    val uniqueTracks = remember(uniqueRecents) { uniqueRecents.map { it.track } }
    val tokens = LocalEcoDotThemeTokens.current
    val bottomPad = LocalBottomContentPadding.current
    var showClearDialog by remember { mutableStateOf(false) }

    val timeFormat = remember { SimpleDateFormat("MMM d · hh:mm a", Locale.getDefault()) }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = tokens.surfaceElevated,
            title = {
                Text(
                    "Clear Recents",
                    color = tokens.textPrimary,
                    fontFamily = poppinsFamily,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Text(
                    "This clears your listening history across the app. Your likes and playlists won't be affected.",
                    color = tokens.textSecondary,
                    fontFamily = InterFontFamily
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.clearPlaybackHistory()
                        showClearDialog = false
                    }
                ) {
                    Text("Clear", color = Color(0xFFFF6B6B), fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Cancel", color = tokens.textSecondary)
                }
            }
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background)
    ) {
        EcoDotAmbientBackdrop(isPlaying = tokens.isPlaying, drawBaseBackground = false)
        AdaptiveCenteredBox(maxWidth = 860.dp, modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .displayCutoutPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = SimpIcons.ArrowBack,
                            contentDescription = "Back",
                            tint = tokens.textPrimary
                        )
                    }
                    Text(
                        text = "Recents",
                        color = tokens.textPrimary,
                        fontFamily = poppinsFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 21.sp,
                        modifier = Modifier.weight(1f)
                    )
                    if (uniqueRecents.isNotEmpty()) {
                        IconButton(onClick = { showClearDialog = true }) {
                            Icon(
                                imageVector = SimpIcons.DeleteSweep,
                                contentDescription = "Clear recents",
                                tint = tokens.textSecondary
                            )
                        }
                    }
                }

                if (uniqueRecents.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = SimpIcons.History,
                            contentDescription = null,
                            tint = tokens.textMuted,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "No recent tracks yet",
                            color = tokens.textPrimary,
                            fontFamily = poppinsFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 18.sp
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Songs you play will appear here once — no repeats.",
                            color = tokens.textSecondary,
                            fontFamily = InterFontFamily,
                            fontSize = 14.sp
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 4.dp, bottom = bottomPad + 20.dp)
                    ) {
                        itemsIndexed(
                            items = uniqueRecents,
                            key = { _, item -> item.track.id }
                        ) { index, item ->
                            val isActive = currentTrack?.id == item.track.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.playQueue(uniqueTracks, startIndex = index)
                                    }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AsyncImage(
                                    model = item.track.albumArtUri,
                                    contentDescription = item.track.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(tokens.surfaceHighest)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.track.title,
                                        color = if (isActive) tokens.accent else tokens.textPrimary,
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                                            fontSize = 15.sp
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = item.track.artist.ifBlank { "Unknown Artist" },
                                        color = tokens.textSecondary,
                                        fontFamily = InterFontFamily,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = timeFormat.format(Date(item.history.timestamp)),
                                    color = tokens.textMuted,
                                    fontFamily = InterFontFamily,
                                    fontSize = 11.5.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
