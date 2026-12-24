package com.example.ecodot.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
import com.example.ecodot.ui.components.ecoMarquee
import com.example.ecodot.ui.theme.*
import com.example.ecodot.ui.viewmodel.MusicViewModel

private enum class MostPlayedRange(val label: String) {
    ALL_TIME("All Time"),
    THIS_WEEK("Last 7 Days")
}

private enum class MostPlayedSort(val label: String) {
    PLAYS("Most Plays"),
    TIME("Minutes Listened")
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
        EcoDotAmbientBackdrop(
            isPlaying = isPlaying,
            coolColorOverride = Color(0xFFFF6D00),
            warmColorOverride = Color(0xFFE91E63),
            topIntensity = 0.28f
        )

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
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = bottomPad + 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Top Bar
                item(key = "header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = onBack,
                            shape = CircleShape,
                            color = tokens.surfaceElevated.copy(alpha = 0.85f),
                            border = BorderStroke(0.75.dp, tokens.borderSubtle),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = SimpIcons.ArrowBack,
                                    contentDescription = "Back",
                                    tint = tokens.textPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Most Played",
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontFamily = poppinsFamily,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = tokens.textPrimary
                            )
                            Text(
                                text = "${insights.tracks.size} songs · ${insights.totalPlays} total plays · ${insights.formattedTotalTime}",
                                fontFamily = InterFontFamily,
                                fontSize = 12.sp,
                                color = tokens.textSecondary
                            )
                        }
                    }
                }

                // Range & Sort Controls + Play/Shuffle CTA
                item(key = "controls") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MostPlayedRange.entries.forEach { range ->
                                val selected = range == selectedRange
                                Surface(
                                    onClick = { selectedRange = range },
                                    shape = RoundedCornerShape(50),
                                    color = if (selected) tokens.accent else tokens.surfaceElevated,
                                    border = if (selected) null else BorderStroke(0.75.dp, tokens.borderSubtle)
                                ) {
                                    Text(
                                        text = range.label,
                                        color = if (selected) tokens.onAccent else tokens.textSecondary,
                                        fontFamily = InterFontFamily,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.weight(1f))
                            val nextSort = if (selectedSort == MostPlayedSort.PLAYS) MostPlayedSort.TIME else MostPlayedSort.PLAYS
                            Surface(
                                onClick = { selectedSort = nextSort },
                                shape = RoundedCornerShape(50),
                                color = tokens.surfaceElevated,
                                border = BorderStroke(0.75.dp, tokens.borderSubtle)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                ) {
                                    Icon(
                                        imageVector = SimpIcons.SwapVert,
                                        contentDescription = null,
                                        tint = tokens.accent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = selectedSort.label,
                                        color = tokens.textPrimary,
                                        fontFamily = InterFontFamily,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }

                        if (trackQueue.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = { viewModel.playTracks(trackQueue, startIndex = 0) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = tokens.accent,
                                        contentColor = tokens.onAccent
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                ) {
                                    Icon(SimpIcons.PlayArrow, null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Play Top Mix", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                }
                                OutlinedButton(
                                    onClick = { viewModel.playTracks(trackQueue.shuffled(), startIndex = 0) },
                                    border = BorderStroke(1.dp, tokens.borderStrong),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = tokens.textPrimary),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                ) {
                                    Icon(SimpIcons.Shuffle, null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Shuffle", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                }
                            }
                        }
                    }
                }

                // Stat Highlights Row (Plays, Time, Tracks, Artists)
                item(key = "stats_grid") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MostPlayedStatCard(
                            label = "Plays",
                            value = insights.totalPlays.toString(),
                            accent = Color(0xFFFF8F00),
                            modifier = Modifier.weight(1f)
                        )
                        MostPlayedStatCard(
                            label = "Listened",
                            value = insights.formattedTotalTime,
                            accent = Color(0xFFE91E63),
                            modifier = Modifier.weight(1f)
                        )
                        MostPlayedStatCard(
                            label = "Songs",
                            value = insights.tracks.size.toString(),
                            accent = Color(0xFF00C853),
                            modifier = Modifier.weight(1f)
                        )
                        MostPlayedStatCard(
                            label = "Artists",
                            value = insights.artists.size.toString(),
                            accent = tokens.accent,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // #1 Top Song Spotlight Card
                val champion = insights.tracks.firstOrNull()
                if (champion != null) {
                    item(key = "spotlight") {
                        Surface(
                            onClick = {
                                val idx = trackQueue.indexOfFirst { it.id == champion.track.id }.coerceAtLeast(0)
                                viewModel.playTracks(trackQueue, startIndex = idx)
                            },
                            shape = RoundedCornerShape(18.dp),
                            color = tokens.surfaceElevated,
                            border = BorderStroke(0.75.dp, tokens.accent.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier.background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            Color(0xFFFF8F00).copy(alpha = 0.16f),
                                            tokens.accent.copy(alpha = 0.10f),
                                            Color.Transparent
                                        )
                                    )
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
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
                                            .size(68.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                    )
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "#1 MOST REPLAYED",
                                            color = Color(0xFFFFB300),
                                            fontFamily = InterFontFamily,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.9.sp
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = champion.track.title,
                                            color = tokens.textPrimary,
                                            fontFamily = poppinsFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 16.sp,
                                            maxLines = 1,
                                            modifier = Modifier.fillMaxWidth().ecoMarquee()
                                        )
                                        Text(
                                            text = champion.track.artist,
                                            color = tokens.textSecondary,
                                            fontFamily = InterFontFamily,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            modifier = Modifier.fillMaxWidth().ecoMarquee()
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "${champion.playCount} plays · ${ListeningRecapCalculator.formatListeningDuration(champion.minutesListened)} listened",
                                            color = tokens.accent,
                                            fontFamily = InterFontFamily,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Top Artists Breakdown
                if (insights.artists.isNotEmpty()) {
                    item(key = "top_artists") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Top Artists Breakdown",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = poppinsFamily,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = tokens.textPrimary
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(insights.artists.take(12), key = { it.name }) { artist ->
                                    Surface(
                                        onClick = { onArtistClick(artist) },
                                        shape = RoundedCornerShape(16.dp),
                                        color = tokens.surfaceElevated,
                                        border = BorderStroke(0.75.dp, tokens.borderSubtle),
                                        modifier = Modifier.width(156.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            AsyncImage(
                                                model = ImageRequest.Builder(context)
                                                    .data(artist.artworkUrl)
                                                    .size(120, 120)
                                                    .crossfade(true)
                                                    .build(),
                                                contentDescription = artist.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(44.dp)
                                                    .clip(CircleShape)
                                                    .background(tokens.surfaceHighest)
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = artist.name,
                                                    color = tokens.textPrimary,
                                                    fontFamily = InterFontFamily,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 13.sp,
                                                    maxLines = 1,
                                                    modifier = Modifier.fillMaxWidth().ecoMarquee()
                                                )
                                                Text(
                                                    text = "${artist.playCount} plays · ${artist.minutesListened}m",
                                                    color = tokens.textSecondary,
                                                    fontFamily = InterFontFamily,
                                                    fontSize = 11.sp,
                                                    maxLines = 1
                                                )
                                                Text(
                                                    text = "${artist.uniqueTracks} ${if (artist.uniqueTracks == 1) "track" else "tracks"}",
                                                    color = tokens.textMuted,
                                                    fontFamily = InterFontFamily,
                                                    fontSize = 10.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Filter Search Box
                if (insights.tracks.isNotEmpty()) {
                    item(key = "search_filter") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(tokens.surfaceElevated)
                                .border(0.75.dp, tokens.borderSubtle, RoundedCornerShape(14.dp))
                                .padding(horizontal = 14.dp, vertical = 10.dp),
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
                                                text = "Filter most played songs or artists...",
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
                    }
                }

                // Empty State or Ranked Songs
                if (sortedTracks.isEmpty()) {
                    item(key = "empty") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = tokens.surfaceElevated,
                            border = BorderStroke(0.75.dp, tokens.borderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = SimpIcons.TrendingUp,
                                    contentDescription = null,
                                    tint = tokens.accent,
                                    modifier = Modifier.size(36.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = if (searchQuery.isNotBlank()) "No matching tracks" else "No plays recorded yet",
                                    color = tokens.textPrimary,
                                    fontFamily = poppinsFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 16.sp
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (searchQuery.isNotBlank()) {
                                        "Try another song or artist name."
                                    } else {
                                        "Listen to songs on EcoDot to build your ranked chart, artist breakdown, and minutes listened."
                                    },
                                    color = tokens.textSecondary,
                                    fontFamily = InterFontFamily,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                } else {
                    itemsIndexed(sortedTracks, key = { idx, row -> "mp_${row.track.id}_$idx" }) { index, row ->
                        val isCurrent = currentTrack?.id == row.track.id
                        val rankColor = when (index) {
                            0 -> Color(0xFFFFC107)
                            1 -> Color(0xFFE0E0E0)
                            2 -> Color(0xFFFF8A65)
                            else -> tokens.textMuted
                        }

                        SwipeToQueueBox(
                            onAddToQueue = { viewModel.addToQueue(row.track) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (isCurrent) tokens.accent.copy(alpha = 0.14f)
                                        else tokens.surface.copy(alpha = 0.72f)
                                    )
                                    .clickable {
                                        viewModel.playTracks(trackQueue, startIndex = index)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier.width(30.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${index + 1}",
                                        color = if (isCurrent) tokens.accent else rankColor,
                                        fontFamily = poppinsFamily,
                                        fontWeight = if (index < 3 || isCurrent) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 14.sp
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .size(50.dp)
                                        .clip(RoundedCornerShape(10.dp))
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
                                                .background(Color.Black.copy(alpha = 0.48f)),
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
                                        modifier = Modifier.fillMaxWidth().ecoMarquee()
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = buildString {
                                            append(row.track.artist)
                                            if (row.track.duration > 0L) {
                                                append(" · ")
                                                append(formatTrackDuration(row.track.duration))
                                            }
                                        },
                                        color = tokens.textSecondary,
                                        fontFamily = InterFontFamily,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        modifier = Modifier.fillMaxWidth().ecoMarquee()
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(horizontalAlignment = Alignment.End) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = tokens.surfaceElevated,
                                        border = BorderStroke(0.6.dp, tokens.borderSubtle)
                                    ) {
                                        Text(
                                            text = "${row.playCount}×",
                                            color = tokens.accent,
                                            fontFamily = poppinsFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 11.5.sp,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                    if (row.minutesListened > 0) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = ListeningRecapCalculator.formatListeningDuration(row.minutesListened),
                                            color = tokens.textMuted,
                                            fontFamily = InterFontFamily,
                                            fontSize = 10.5.sp
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onOptionsClick(row.track) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = SimpIcons.MoreVert,
                                        contentDescription = "Track options",
                                        tint = tokens.textSecondary,
                                        modifier = Modifier.size(18.dp)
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
private fun MostPlayedStatCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val tokens = LocalEcoDotThemeTokens.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = tokens.surfaceElevated,
        border = BorderStroke(0.75.dp, tokens.borderSubtle),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
        ) {
            Text(
                text = value,
                color = accent,
                fontFamily = poppinsFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                color = tokens.textMuted,
                fontFamily = InterFontFamily,
                fontSize = 11.sp,
                maxLines = 1
            )
        }
    }
}

private fun formatTrackDuration(ms: Long): String {
    val sec = (ms / 1000L).coerceAtLeast(0L)
    return "%d:%02d".format(sec / 60, sec % 60)
}
