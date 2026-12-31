package com.example.ecodot.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.ecodot.data.local.entities.Track
import com.example.ecodot.domain.model.ListeningRecapCalculator
import com.example.ecodot.domain.model.ListeningRecapCalculator.MostPlayedArtistRow
import com.example.ecodot.domain.model.ListeningRecapCalculator.MostPlayedTrackRow
import com.example.ecodot.ui.components.AdaptiveCenteredBox
import com.example.ecodot.ui.components.LocalBottomContentPadding
import com.example.ecodot.ui.components.PlayingIndicator
import com.example.ecodot.ui.components.SwipeToQueueBox
import com.example.ecodot.ui.theme.ArrowBack
import com.example.ecodot.ui.theme.Close
import com.example.ecodot.ui.theme.EcoDotAmbientBackdrop
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import com.example.ecodot.ui.theme.MoreVert
import com.example.ecodot.ui.theme.PlayArrow
import com.example.ecodot.ui.theme.Search
import com.example.ecodot.ui.theme.Shuffle
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.theme.SwapVert
import com.example.ecodot.ui.theme.TrendingUp
import com.example.ecodot.ui.theme.poppinsFamily
import com.example.ecodot.ui.viewmodel.MusicViewModel

private enum class MostPlayedRange(val label: String) {
    ALL_TIME("All Time"),
    THIS_WEEK("Last 7 Days")
}

private enum class MostPlayedSort(val label: String) {
    PLAYS("Plays"),
    TIME("Time")
}

@Composable
fun MostPlayedScreen(
    viewModel: MusicViewModel,
    onBack: () -> Unit,
    onOptionsClick: (Track) -> Unit,
    onArtistClick: (MostPlayedArtistRow) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val tokens = LocalEcoDotThemeTokens.current
    val bottomPad = LocalBottomContentPadding.current

    val mostPlayedTracks by viewModel.mostPlayed.collectAsState()
    val playbackHistory by viewModel.playbackHistory.collectAsState()
    val currentTrack by viewModel.currentTrack.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()

    var selectedRange by remember { mutableStateOf(MostPlayedRange.ALL_TIME) }
    var selectedSort by remember { mutableStateOf(MostPlayedSort.PLAYS) }
    var searchQuery by remember { mutableStateOf("") }

    val insights = remember(mostPlayedTracks, playbackHistory, selectedRange) {
        ListeningRecapCalculator.calculateMostPlayedInsights(
            mostPlayedTracks = mostPlayedTracks,
            playbackHistory = playbackHistory,
            lastSevenDaysOnly = selectedRange == MostPlayedRange.THIS_WEEK
        )
    }

    val sortedTracks = remember(insights.tracks, selectedSort, searchQuery) {
        val base = when (selectedSort) {
            MostPlayedSort.PLAYS -> insights.tracks
            MostPlayedSort.TIME -> insights.tracks.sortedWith(
                compareByDescending<MostPlayedTrackRow> { it.minutesListened }
                    .thenByDescending { it.playCount }
            )
        }
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) base
        else base.filter {
            it.track.title.lowercase().contains(q) ||
                it.track.artist.lowercase().contains(q) ||
                it.track.album.lowercase().contains(q)
        }
    }

    val trackQueue = remember(sortedTracks) { sortedTracks.map { it.track } }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background)
    ) {
        EcoDotAmbientBackdrop(isPlaying = isPlaying, drawBaseBackground = false)

        AdaptiveCenteredBox(
            maxWidth = 860.dp,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .displayCutoutPadding()
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = 6.dp,
                    bottom = bottomPad + 28.dp
                )
            ) {
                // Clean container-free top header
                item(key = "header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = SimpIcons.ArrowBack,
                                contentDescription = "Back",
                                tint = tokens.textPrimary
                            )
                        }
                        Spacer(modifier = Modifier.width(2.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Listening Stats",
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontFamily = poppinsFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 22.sp
                                ),
                                color = tokens.textPrimary
                            )
                            Text(
                                text = "${insights.tracks.size} songs · ${insights.totalPlays} plays" +
                                    if (insights.totalMinutesListened > 0) " · ${insights.formattedTotalTime}" else "",
                                fontFamily = InterFontFamily,
                                fontSize = 12.5.sp,
                                color = tokens.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Underline-style filter tabs + clean sort toggle
                item(key = "controls") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                                MostPlayedRange.entries.forEach { range ->
                                    val selected = range == selectedRange
                                    Column(
                                        modifier = Modifier
                                            .clickable { selectedRange = range }
                                            .padding(vertical = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = range.label,
                                            color = if (selected) tokens.textPrimary else tokens.textMuted,
                                            fontFamily = InterFontFamily,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                            fontSize = 14.sp
                                        )
                                        Spacer(modifier = Modifier.height(5.dp))
                                        Box(
                                            modifier = Modifier
                                                .width(if (selected) 28.dp else 0.dp)
                                                .height(2.5.dp)
                                                .clip(CircleShape)
                                                .background(if (selected) tokens.accent else Color.Transparent)
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.weight(1f))
                            val nextSort = if (selectedSort == MostPlayedSort.PLAYS) MostPlayedSort.TIME else MostPlayedSort.PLAYS
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { selectedSort = nextSort }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = SimpIcons.SwapVert,
                                    contentDescription = null,
                                    tint = tokens.accent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Sort: ${selectedSort.label}",
                                    color = tokens.textSecondary,
                                    fontFamily = InterFontFamily,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        if (trackQueue.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = { viewModel.playTracks(trackQueue, startIndex = 0) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = tokens.accent,
                                        contentColor = tokens.onAccent
                                    ),
                                    shape = CircleShape,
                                    modifier = Modifier.height(42.dp)
                                ) {
                                    Icon(SimpIcons.PlayArrow, null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Play Top Mix", fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
                                }
                                TextButton(
                                    onClick = { viewModel.playTracks(trackQueue.shuffled(), startIndex = 0) }
                                ) {
                                    Icon(
                                        SimpIcons.Shuffle,
                                        null,
                                        tint = tokens.textPrimary,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        "Shuffle",
                                        color = tokens.textPrimary,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 13.5.sp
                                    )
                                }
                            }
                        }
                    }
                }

                // Clean open typographic metrics strip (zero card boxes)
                item(key = "stats_strip") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        HorizontalDivider(color = tokens.borderSubtle, thickness = 0.6.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatMetricColumn(
                                value = insights.totalPlays.toString(),
                                label = "Plays",
                                modifier = Modifier.weight(1f)
                            )
                            StatVerticalHairline()
                            StatMetricColumn(
                                value = if (insights.totalMinutesListened > 0) insights.formattedTotalTime else "—",
                                label = "Listened",
                                modifier = Modifier.weight(1f)
                            )
                            StatVerticalHairline()
                            StatMetricColumn(
                                value = insights.tracks.size.toString(),
                                label = "Songs",
                                modifier = Modifier.weight(1f)
                            )
                            StatVerticalHairline()
                            StatMetricColumn(
                                value = insights.artists.size.toString(),
                                label = "Artists",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        HorizontalDivider(color = tokens.borderSubtle, thickness = 0.6.dp)
                    }
                }

                // Container-free #1 Most Replayed spotlight
                val champion = insights.tracks.firstOrNull()
                if (champion != null) {
                    item(key = "spotlight") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val idx = trackQueue.indexOfFirst { it.id == champion.track.id }.coerceAtLeast(0)
                                    viewModel.playTracks(trackQueue, startIndex = idx)
                                }
                                .padding(horizontal = 16.dp, vertical = 18.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(champion.track.albumArtUri)
                                    .size(220, 220)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = champion.track.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(tokens.surfaceHighest)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "#1 MOST REPLAYED",
                                    color = tokens.accent,
                                    fontFamily = InterFontFamily,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.9.sp
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = champion.track.title,
                                    color = tokens.textPrimary,
                                    fontFamily = poppinsFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 17.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = champion.track.artist,
                                    color = tokens.textSecondary,
                                    fontFamily = InterFontFamily,
                                    fontSize = 13.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                val timeSuffix = if (champion.minutesListened > 0) {
                                    " · ${ListeningRecapCalculator.formatListeningDuration(champion.minutesListened)}"
                                } else ""
                                Text(
                                    text = "${champion.playCount} plays$timeSuffix",
                                    color = tokens.textMuted,
                                    fontFamily = InterFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                // Clean open Top Artists strip (no boxy cards, circular avatars)
                if (insights.artists.isNotEmpty()) {
                    item(key = "top_artists") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp, bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Top Artists",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = poppinsFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 16.sp
                                ),
                                color = tokens.textPrimary,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                items(insights.artists.take(12), key = { it.name }) { artist ->
                                    Column(
                                        modifier = Modifier
                                            .width(84.dp)
                                            .clickable { onArtistClick(artist) },
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context)
                                                .data(artist.artworkUrl)
                                                .size(180, 180)
                                                .crossfade(true)
                                                .build(),
                                            contentDescription = artist.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(66.dp)
                                                .clip(CircleShape)
                                                .background(tokens.surfaceHighest)
                                        )
                                        Spacer(modifier = Modifier.height(7.dp))
                                        Text(
                                            text = artist.name,
                                            color = tokens.textPrimary,
                                            fontFamily = InterFontFamily,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 12.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${artist.playCount} plays",
                                            color = tokens.textMuted,
                                            fontFamily = InterFontFamily,
                                            fontSize = 11.sp,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Minimal underline filter input (no heavy bordered box)
                if (insights.tracks.isNotEmpty()) {
                    item(key = "search_filter") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = SimpIcons.Search,
                                    contentDescription = null,
                                    tint = tokens.textMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    singleLine = true,
                                    cursorBrush = SolidColor(tokens.accent),
                                    textStyle = TextStyle(
                                        color = tokens.textPrimary,
                                        fontFamily = InterFontFamily,
                                        fontSize = 14.sp
                                    ),
                                    decorationBox = { innerTextField ->
                                        Box {
                                            if (searchQuery.isEmpty()) {
                                                Text(
                                                    text = "Filter songs or artists…",
                                                    color = tokens.textMuted,
                                                    fontFamily = InterFontFamily,
                                                    fontSize = 14.sp
                                                )
                                            }
                                            innerTextField()
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                if (searchQuery.isNotEmpty()) {
                                    Icon(
                                        imageVector = SimpIcons.Close,
                                        contentDescription = "Clear",
                                        tint = tokens.textSecondary,
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clickable { searchQuery = "" }
                                    )
                                }
                            }
                            HorizontalDivider(color = tokens.borderSubtle, thickness = 0.6.dp)
                        }
                    }
                }

                // Section label
                if (sortedTracks.isNotEmpty()) {
                    item(key = "songs_header") {
                        Text(
                            text = "Top Songs",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = poppinsFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 16.sp
                            ),
                            color = tokens.textPrimary,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)
                        )
                    }
                }

                // Empty State or Clean Flat Ranked Songs
                if (sortedTracks.isEmpty()) {
                    item(key = "empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 32.dp, vertical = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = SimpIcons.TrendingUp,
                                contentDescription = null,
                                tint = tokens.textMuted,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = if (searchQuery.isNotBlank()) "No matching tracks" else "No plays recorded yet",
                                color = tokens.textPrimary,
                                fontFamily = poppinsFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 17.sp
                            )
                            Spacer(modifier = Modifier.height(5.dp))
                            Text(
                                text = if (searchQuery.isNotBlank()) {
                                    "Try another song or artist name."
                                } else {
                                    "Songs you actually listen to will appear here with real play counts."
                                },
                                color = tokens.textSecondary,
                                fontFamily = InterFontFamily,
                                fontSize = 13.5.sp
                            )
                        }
                    }
                } else {
                    itemsIndexed(sortedTracks, key = { idx, row -> "mp_${row.track.id}_$idx" }) { index, row ->
                        val isCurrent = currentTrack?.id == row.track.id
                        val rankColor = when (index) {
                            0 -> tokens.accent
                            1 -> tokens.textPrimary.copy(alpha = 0.85f)
                            2 -> tokens.secondaryAccent
                            else -> tokens.textMuted
                        }

                        SwipeToQueueBox(
                            onAddToQueue = { viewModel.addToQueue(row.track) }
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(if (isCurrent) tokens.accent.copy(alpha = 0.08f) else Color.Transparent)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            viewModel.playTracks(trackQueue, startIndex = index)
                                        }
                                        .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${index + 1}",
                                        color = if (isCurrent) tokens.accent else rankColor,
                                        fontFamily = poppinsFamily,
                                        fontWeight = if (index < 3 || isCurrent) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 14.sp,
                                        modifier = Modifier.width(26.dp)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(tokens.surfaceHighest),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context)
                                                .data(row.track.albumArtUri)
                                                .size(160, 160)
                                                .crossfade(true)
                                                .build(),
                                            contentDescription = row.track.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        if (isCurrent && isPlaying) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(Color.Black.copy(alpha = 0.45f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                PlayingIndicator(color = tokens.accent)
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = row.track.title,
                                            color = if (isCurrent) tokens.accent else tokens.textPrimary,
                                            fontFamily = InterFontFamily,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 14.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = buildString {
                                                append(row.track.artist.ifBlank { "Unknown Artist" })
                                                if (row.minutesListened > 0) {
                                                    append(" · ")
                                                    append(ListeningRecapCalculator.formatListeningDuration(row.minutesListened))
                                                }
                                            },
                                            color = tokens.textSecondary,
                                            fontFamily = InterFontFamily,
                                            fontSize = 12.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "${row.playCount}×",
                                        color = if (isCurrent) tokens.accent else tokens.textSecondary,
                                        fontFamily = poppinsFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.5.sp
                                    )
                                    IconButton(
                                        onClick = { onOptionsClick(row.track) },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = SimpIcons.MoreVert,
                                            contentDescription = "Track options",
                                            tint = tokens.textMuted,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                HorizontalDivider(
                                    color = tokens.borderSubtle.copy(alpha = 0.5f),
                                    thickness = 0.5.dp,
                                    modifier = Modifier.padding(start = 90.dp, end = 16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatMetricColumn(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    val tokens = LocalEcoDotThemeTokens.current
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            color = tokens.textPrimary,
            fontFamily = poppinsFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            color = tokens.textMuted,
            fontFamily = InterFontFamily,
            fontSize = 11.5.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun StatVerticalHairline() {
    val tokens = LocalEcoDotThemeTokens.current
    Box(
        modifier = Modifier
            .width(0.6.dp)
            .height(28.dp)
            .background(tokens.borderSubtle)
    )
}
