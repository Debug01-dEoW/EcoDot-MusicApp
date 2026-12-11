package com.example.ecodot.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.example.ecodot.data.importer.MatchConfidence
import com.example.ecodot.data.importer.MatchedSpotifyItem
import com.example.ecodot.data.importer.SpotifyImportDestination
import com.example.ecodot.data.local.entities.Track
import com.example.ecodot.ui.components.AdaptiveCenteredBox
import com.example.ecodot.ui.components.IOSSwitch
import com.example.ecodot.ui.components.LiquidGlassCard
import com.example.ecodot.ui.theme.ArrowBack
import com.example.ecodot.ui.theme.AutoAwesome
import com.example.ecodot.ui.theme.Check
import com.example.ecodot.ui.theme.CheckCircle
import com.example.ecodot.ui.theme.Close
import com.example.ecodot.ui.theme.Download
import com.example.ecodot.ui.theme.EcoDotAmbientBackdrop
import com.example.ecodot.ui.theme.ErrorOutline
import com.example.ecodot.ui.theme.Favorite
import com.example.ecodot.ui.theme.FolderOpen
import com.example.ecodot.ui.theme.Info
import com.example.ecodot.ui.theme.LibraryMusic
import com.example.ecodot.ui.theme.Link
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import com.example.ecodot.ui.theme.MusicNote
import com.example.ecodot.ui.theme.Pause
import com.example.ecodot.ui.theme.PlayArrow
import com.example.ecodot.ui.theme.PlaylistAdd
import com.example.ecodot.ui.theme.PlaylistPlay
import com.example.ecodot.ui.theme.QueueMusic
import com.example.ecodot.ui.theme.Refresh
import com.example.ecodot.ui.theme.Search
import com.example.ecodot.ui.theme.SelectAll
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.theme.SwapVert
import com.example.ecodot.ui.theme.UploadFile
import com.example.ecodot.ui.viewmodel.MusicViewModel

private val SpotifyGreen = Color(0xFF1ED760)
private val ConflictAmber = Color(0xFFFFB74D)
private const val SAMPLE_SPOTIFY_URL = "https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M"

private enum class TrackReviewFilter(val label: String) {
    ALL("All"),
    READY("Matched"),
    UNMATCHED("Unmatched"),
    NEW_ONLY("New Only")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpotifyImportScreen(
    viewModel: MusicViewModel,
    navController: NavController
) {
    val state by viewModel.spotifyImportState.collectAsState()
    val allPlaylists by viewModel.allPlaylists.collectAsState()
    val currentPlayingTrack by viewModel.currentTrack.collectAsState()
    val isPlaybackActive by viewModel.isPlaying.collectAsState()
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current

    var spotifyUrlInput by remember(state.lastInputUrl) { mutableStateOf(state.lastInputUrl) }
    var trackSearchQuery by remember(state.collections) { mutableStateOf("") }
    var activeFilter by remember(state.collections) { mutableStateOf(TrackReviewFilter.ALL) }
    var showGuideExpanded by remember { mutableStateOf(false) }
    var showHelpDialog by remember { mutableStateOf(false) }
    var itemIndexForSwap by remember { mutableStateOf<Int?>(null) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.loadSpotifyFromFile(uri)
        }
    }

    val isReviewStage = state.collections.isNotEmpty()
    val activeCollection = state.collections.getOrNull(state.selectedCollectionIndex)

    // System back button returns to Stage 1 cleanly from Stage 2 without exiting the importer
    BackHandler(enabled = isReviewStage) {
        viewModel.returnToSpotifySourceStep()
    }

    val userExistingPlaylists = remember(allPlaylists) {
        allPlaylists.filter { it.name != "Liked Songs" && it.name != "Downloads" }
    }

    // Override protection: detect name collision in NEW_PLAYLIST mode
    val desiredNewName = remember(state.customPlaylistName, activeCollection) {
        state.customPlaylistName.trim().ifBlank { activeCollection?.name ?: "Spotify Import" }
    }
    val conflictingPlaylist = remember(state.destination, desiredNewName, allPlaylists) {
        if (state.destination == SpotifyImportDestination.NEW_PLAYLIST) {
            allPlaylists.find { it.name.trim().equals(desiredNewName, ignoreCase = true) }
        } else null
    }
    val safeResolvedNewName = remember(desiredNewName, allPlaylists, conflictingPlaylist) {
        if (conflictingPlaylist != null) viewModel.resolveUniquePlaylistName(desiredNewName) else desiredNewName
    }

    val selectedReadyTracks = remember(state.matchedItems) {
        state.matchedItems.filter { it.isSelected && it.selectedTrack != null }
    }
    val matchedTotalCount = remember(state.matchedItems) {
        state.matchedItems.count { it.selectedTrack != null }
    }
    val unmatchedCount = remember(state.matchedItems) {
        state.matchedItems.count { it.confidence == MatchConfidence.NOT_FOUND }
    }
    val duplicateOverlapCount = remember(state.matchedItems, state.destinationExistingTrackIds) {
        if (state.destinationExistingTrackIds.isEmpty()) 0
        else state.matchedItems.count { it.selectedTrack?.id in state.destinationExistingTrackIds }
    }
    val effectiveNewSelectedCount = remember(
        selectedReadyTracks,
        state.destination,
        state.skipDuplicates,
        state.destinationExistingTrackIds
    ) {
        val uniqueSelected = selectedReadyTracks.distinctBy { it.selectedTrack?.id }
        if (state.destination != SpotifyImportDestination.NEW_PLAYLIST && state.skipDuplicates) {
            uniqueSelected.count { it.selectedTrack?.id !in state.destinationExistingTrackIds }
        } else {
            uniqueSelected.size
        }
    }
    val skippedDuplicateCount = remember(selectedReadyTracks, effectiveNewSelectedCount) {
        (selectedReadyTracks.distinctBy { it.selectedTrack?.id }.size - effectiveNewSelectedCount).coerceAtLeast(0)
    }

    val filteredMatchedItems = remember(
        state.matchedItems,
        activeFilter,
        trackSearchQuery,
        state.destinationExistingTrackIds
    ) {
        val q = trackSearchQuery.trim().lowercase()
        state.matchedItems.filter { item ->
            val filterPass = when (activeFilter) {
                TrackReviewFilter.ALL -> true
                TrackReviewFilter.READY -> item.selectedTrack != null
                TrackReviewFilter.UNMATCHED -> item.confidence == MatchConfidence.NOT_FOUND
                TrackReviewFilter.NEW_ONLY -> {
                    val sel = item.selectedTrack
                    sel != null && sel.id !in state.destinationExistingTrackIds
                }
            }
            val queryPass = if (q.isEmpty()) true else {
                item.source.title.lowercase().contains(q) ||
                    item.source.artist.lowercase().contains(q) ||
                    (item.selectedTrack?.title?.lowercase()?.contains(q) == true) ||
                    (item.selectedTrack?.artist?.lowercase()?.contains(q) == true)
            }
            filterPass && queryPass
        }
    }

    val navigateToLibrary: () -> Unit = {
        navController.navigate("library") {
            launchSingleTop = true
        }
    }

    val openPlaylistAfterImport: (Long) -> Unit = { playlistId ->
        viewModel.requestOpenPlaylistInLibrary(playlistId)
        val popped = navController.popBackStack("library", inclusive = false)
        if (!popped) {
            navController.navigate("library") {
                launchSingleTop = true
            }
        }
    }
    val tokens = LocalEcoDotThemeTokens.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background)
    ) {
        EcoDotAmbientBackdrop(
            isPlaying = tokens.isPlaying,
            coolColorOverride = SpotifyGreen.copy(alpha = 0.72f),
            warmColorOverride = tokens.warmGradient,
            topIntensity = 0.78f,
            drawBaseBackground = false,
            modifier = Modifier.fillMaxSize()
        )
        // 3-zone docked Column layout: prevents header or bottom bar from overlapping/overriding list items
        AdaptiveCenteredBox(
            maxWidth = 860.dp,
            modifier = Modifier
                .fillMaxSize()
                .displayCutoutPadding()
        ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // ══════════════════════════════════════════════════════════════════
            // 1. DOCKED TOP NAVIGATION HEADER & INTERACTIVE STEPPER
            // ══════════════════════════════════════════════════════════════════
            Surface(
                color = tokens.surface.copy(alpha = 0.94f),
                tonalElevation = 0.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = {
                                if (isReviewStage) viewModel.returnToSpotifySourceStep()
                                else navController.popBackStack()
                            },
                            color = tokens.surfaceElevated,
                            shape = CircleShape,
                            border = BorderStroke(0.6.dp, tokens.borderSubtle),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = SimpIcons.ArrowBack,
                                    contentDescription = if (isReviewStage) "Back to Source" else "Back",
                                    tint = tokens.textPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Spacer(Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isReviewStage) "Review & Import" else "Spotify Importer",
                                color = tokens.textPrimary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isReviewStage) {
                                    "Step 2 of 2 · ${state.matchedItems.size} songs"
                                } else {
                                    "Step 1 of 2 · Choose link or file"
                                },
                                color = SpotifyGreen.copy(alpha = 0.9f),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }

                        // Quick Library Navigation pill
                        Surface(
                            onClick = navigateToLibrary,
                            color = Color.White.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.14f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = SimpIcons.LibraryMusic,
                                    contentDescription = "Open Library",
                                    tint = Color.White,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "Library",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        Spacer(Modifier.width(6.dp))

                        IconButton(
                            onClick = { showHelpDialog = true },
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                imageVector = SimpIcons.Info,
                                contentDescription = "Import Guide",
                                tint = SpotifyGreen,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // Interactive Stepper Breadcrumb Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StepPill(
                            stepNumber = "1",
                            label = "Source Link / File",
                            active = !isReviewStage,
                            completed = isReviewStage,
                            enabled = isReviewStage,
                            onClick = { if (isReviewStage) viewModel.returnToSpotifySourceStep() },
                            modifier = Modifier.weight(1f)
                        )
                        StepPill(
                            stepNumber = "2",
                            label = if (isReviewStage) "Review (${state.matchedItems.size})" else "Review & Destination",
                            active = isReviewStage,
                            completed = state.importDoneMessage != null,
                            enabled = false,
                            onClick = {},
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 0.8.dp)

            // ══════════════════════════════════════════════════════════════════
            // 2. NON-OVERLAPPING SCROLLABLE CONTENT VIEWPORT
            // ══════════════════════════════════════════════════════════════════
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp)
            ) {
                // ── Error Banner ──────────────────────────────────────────────
                state.errorMessage?.let { errorMsg ->
                    item(key = "error_banner") {
                        Surface(
                            color = Color(0xFF331419),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(0.8.dp, Color(0xFFFF5A5F).copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = SimpIcons.ErrorOutline,
                                    contentDescription = null,
                                    tint = Color(0xFFFF6B6B),
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = errorMsg,
                                    color = Color.White.copy(alpha = 0.92f),
                                    fontSize = 13.sp,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                // ── Completion Banner ─────────────────────────────────────────
                state.importDoneMessage?.let { doneMsg ->
                    item(key = "done_banner") {
                        LiquidGlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(22.dp),
                            tintColor = Color(0xFF0F2418),
                            specularAlpha = 0.4f,
                            hazeState = null
                        ) {
                            Column(modifier = Modifier.padding(18.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = SimpIcons.CheckCircle,
                                        contentDescription = null,
                                        tint = SpotifyGreen,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Import Complete",
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp
                                        )
                                        Text(
                                            text = doneMsg,
                                            color = Color.White.copy(alpha = 0.82f),
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                                Spacer(Modifier.height(14.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    val savedId = state.lastSavedPlaylistId
                                    if (savedId != null) {
                                        Button(
                                            onClick = { openPlaylistAfterImport(savedId) },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = SpotifyGreen,
                                                contentColor = Color.Black
                                            ),
                                            shape = RoundedCornerShape(50),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(SimpIcons.FolderOpen, null, modifier = Modifier.size(17.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = "Open ${state.lastSavedPlaylistName ?: "Playlist"}",
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    if (state.lastImportedTracks.isNotEmpty()) {
                                        OutlinedButton(
                                            onClick = { viewModel.playQueue(state.lastImportedTracks, startIndex = 0) },
                                            border = BorderStroke(1.dp, SpotifyGreen.copy(alpha = 0.55f)),
                                            shape = RoundedCornerShape(50),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                            modifier = Modifier.weight(if (savedId != null) 0.72f else 1f)
                                        ) {
                                            Icon(SimpIcons.PlayArrow, null, tint = SpotifyGreen, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Play", color = Color.White, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = { viewModel.resetSpotifyImport() },
                                    border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.2f)),
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Import Another Playlist or Liked List", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }

                // ══════════════════════════════════════════════════════════════
                // STAGE 1: Source Input Cards (Paste Link OR Pick CSV / JSON File)
                // ══════════════════════════════════════════════════════════════
                if (!isReviewStage) {
                    item(key = "link_import_card") {
                        LiquidGlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            shape = RoundedCornerShape(24.dp),
                            tintColor = tokens.surface,
                            specularAlpha = 0.24f,
                            hazeState = null
                        ) {
                            Column(modifier = Modifier.padding(18.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(SpotifyGreen.copy(alpha = 0.16f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = SimpIcons.Link,
                                            contentDescription = null,
                                            tint = SpotifyGreen,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = "Paste Public Spotify Link",
                                            color = tokens.textPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 16.5.sp
                                        )
                                        Text(
                                            text = "Playlists, Albums & Tracks · Zero API key needed",
                                            color = tokens.textSecondary,
                                            fontSize = 12.sp
                                        )
                                    }
                                }

                                Spacer(Modifier.height(14.dp))

                                OutlinedTextField(
                                    value = spotifyUrlInput,
                                    onValueChange = { spotifyUrlInput = it },
                                    singleLine = true,
                                    placeholder = {
                                        Text(
                                            text = "https://open.spotify.com/playlist/...",
                                            color = Color.White.copy(alpha = 0.32f),
                                            fontSize = 13.sp
                                        )
                                    },
                                    trailingIcon = {
                                        if (spotifyUrlInput.isNotEmpty()) {
                                            IconButton(onClick = { spotifyUrlInput = "" }) {
                                                Icon(SimpIcons.Close, "Clear", tint = Color.White.copy(alpha = 0.55f), modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    },
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                    keyboardActions = KeyboardActions(
                                        onGo = {
                                            if (spotifyUrlInput.isNotBlank() && !state.isLoadingSource) {
                                                focusManager.clearFocus()
                                                viewModel.fetchSpotifyFromUrl(spotifyUrlInput)
                                            }
                                        }
                                    ),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                        focusedBorderColor = SpotifyGreen,
                                        unfocusedBorderColor = Color.White.copy(alpha = 0.16f),
                                        cursorColor = SpotifyGreen
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Spacer(Modifier.height(12.dp))

                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            val clipText = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                            if (clipText.isNotBlank()) {
                                                spotifyUrlInput = clipText.trim()
                                            } else {
                                                Toast.makeText(context, "Clipboard is empty", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.18f)),
                                        shape = RoundedCornerShape(50),
                                        modifier = Modifier.height(44.dp)
                                    ) {
                                        Text("Paste", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                    }

                                    Button(
                                        onClick = {
                                            focusManager.clearFocus()
                                            viewModel.fetchSpotifyFromUrl(spotifyUrlInput)
                                        },
                                        enabled = spotifyUrlInput.isNotBlank() && !state.isLoadingSource,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = SpotifyGreen,
                                            contentColor = Color.Black
                                        ),
                                        shape = RoundedCornerShape(50),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(44.dp)
                                    ) {
                                        if (state.isLoadingSource) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp,
                                                color = Color.Black
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text("Fetching...", fontWeight = FontWeight.SemiBold)
                                        } else {
                                            Text("Fetch Spotify Tracks", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                        }
                                    }
                                }

                                Spacer(Modifier.height(12.dp))

                                // Quick Interactive Sample & Navigation Bar
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ActionAssistChip(
                                        icon = SimpIcons.AutoAwesome,
                                        label = "Try Sample Playlist",
                                        tint = SpotifyGreen,
                                        onClick = {
                                            if (!state.isLoadingSource) {
                                                spotifyUrlInput = SAMPLE_SPOTIFY_URL
                                                focusManager.clearFocus()
                                                viewModel.fetchSpotifyFromUrl(SAMPLE_SPOTIFY_URL)
                                            }
                                        }
                                    )
                                    ActionAssistChip(
                                        icon = SimpIcons.FolderOpen,
                                        label = "Open My Playlists",
                                        tint = tokens.accent,
                                        onClick = navigateToLibrary
                                    )
                                }
                            }
                        }
                    }

                    item(key = "file_import_card") {
                        LiquidGlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            shape = RoundedCornerShape(24.dp),
                            tintColor = tokens.surface,
                            specularAlpha = 0.24f,
                            hazeState = null
                        ) {
                            Column(modifier = Modifier.padding(18.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(tokens.accent.copy(alpha = 0.16f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = SimpIcons.UploadFile,
                                            contentDescription = null,
                                            tint = tokens.accent,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = "Import File (Liked Songs & Private)",
                                            color = tokens.textPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 16.5.sp
                                        )
                                        Text(
                                            text = "Best for Liked Songs & full private libraries",
                                            color = tokens.textSecondary,
                                            fontSize = 12.sp
                                        )
                                    }
                                }

                                Spacer(Modifier.height(14.dp))

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf("Exportify .csv", "YourLibrary.json", "Playlist*.json", "Soundiiz .txt").forEach { tag ->
                                        Surface(
                                            color = Color.White.copy(alpha = 0.06f),
                                            shape = RoundedCornerShape(50),
                                            border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.12f))
                                        ) {
                                            Text(
                                                text = tag,
                                                color = Color.White.copy(alpha = 0.8f),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }

                                Spacer(Modifier.height(14.dp))

                                Surface(
                                    onClick = {
                                        if (!state.isLoadingSource) {
                                            filePickerLauncher.launch(arrayOf("*/*"))
                                        }
                                    },
                                    color = tokens.surfaceElevated,
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(0.85.dp, tokens.accent.copy(alpha = 0.42f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(vertical = 15.dp, horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = SimpIcons.UploadFile,
                                            contentDescription = null,
                                            tint = tokens.accent,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "Choose CSV / JSON / TXT File",
                                            color = tokens.textPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 14.5.sp
                                        )
                                    }
                                }

                                Spacer(Modifier.height(12.dp))

                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { showGuideExpanded = !showGuideExpanded }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = SimpIcons.Info,
                                        contentDescription = null,
                                        tint = SpotifyGreen,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (showGuideExpanded) "Hide export instructions" else "How to export Liked Songs from Spotify",
                                        color = SpotifyGreen,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                AnimatedVisibility(
                                    visible = showGuideExpanded,
                                    enter = expandVertically() + fadeIn(),
                                    exit = shrinkVertically() + fadeOut()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .padding(top = 8.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(Color.White.copy(alpha = 0.04f))
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "1. Quickest (no files): In Spotify, select tracks in Liked Songs -> Add to new playlist -> make it Public -> copy link & paste above.",
                                            color = Color.White.copy(alpha = 0.78f),
                                            fontSize = 12.sp,
                                            lineHeight = 17.sp
                                        )
                                        Text(
                                            text = "2. Exportify / Soundiiz: Download Liked Songs or playlists as .csv, then choose that file here.",
                                            color = Color.White.copy(alpha = 0.78f),
                                            fontSize = 12.sp,
                                            lineHeight = 17.sp
                                        )
                                        Text(
                                            text = "3. Spotify Account Data: Request your data archive from spotify.com/account/privacy and import YourLibrary.json or Playlist1.json.",
                                            color = Color.White.copy(alpha = 0.78f),
                                            fontSize = 12.sp,
                                            lineHeight = 17.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // ══════════════════════════════════════════════════════════
                    // STAGE 2: Collection Header, Destination & Track Review
                    // ══════════════════════════════════════════════════════════

                    if (state.collections.size > 1) {
                        item(key = "multi_collection_tabs") {
                            Column(modifier = Modifier.padding(top = 2.dp, bottom = 8.dp)) {
                                Text(
                                    text = "FOUND ${state.collections.size} PLAYLISTS IN FILE",
                                    color = Color.White.copy(alpha = 0.45f),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp,
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    itemsIndexed(
                                        items = state.collections,
                                        key = { idx, col -> "sp_col_${idx}_${col.name}" }
                                    ) { idx, col ->
                                        val isSel = idx == state.selectedCollectionIndex
                                        Surface(
                                            onClick = { viewModel.selectSpotifyCollection(idx) },
                                            color = if (isSel) SpotifyGreen else Color.White.copy(alpha = 0.06f),
                                            shape = RoundedCornerShape(50),
                                            border = BorderStroke(
                                                0.8.dp,
                                                if (isSel) SpotifyGreen else Color.White.copy(alpha = 0.14f)
                                            )
                                        ) {
                                            Text(
                                                text = "${col.name} (${col.tracks.size})",
                                                color = if (isSel) Color.Black else Color.White,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.5.sp,
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Source & Matching Card (non-colliding rows)
                    item(key = "source_summary_card") {
                        LiquidGlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(22.dp),
                            tintColor = tokens.surface,
                            specularAlpha = 0.24f,
                            hazeState = null
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(58.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(SpotifyGreen.copy(alpha = 0.16f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (!activeCollection?.coverUrl.isNullOrBlank()) {
                                            AsyncImage(
                                                model = activeCollection?.coverUrl,
                                                contentDescription = null,
                                                modifier = Modifier.fillMaxSize(),
                                                contentScale = ContentScale.Crop
                                            )
                                        } else {
                                            Icon(
                                                imageVector = SimpIcons.MusicNote,
                                                contentDescription = null,
                                                tint = SpotifyGreen,
                                                modifier = Modifier.size(26.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = activeCollection?.name ?: "Spotify Import",
                                            color = tokens.textPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 16.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.height(3.dp))
                                        Text(
                                            text = if (state.isMatching) {
                                                "Matching on YouTube Music (${state.matchedCompletedCount}/${state.matchedItems.size})..."
                                            } else {
                                                "$matchedTotalCount matched · ${selectedReadyTracks.size} selected" +
                                                    if (duplicateOverlapCount > 0) " · $duplicateOverlapCount already saved" else ""
                                            },
                                            color = if (state.isMatching) SpotifyGreen else Color.White.copy(alpha = 0.68f),
                                            fontSize = 12.sp
                                        )
                                    }
                                }

                                if (state.isMatching && state.matchedItems.isNotEmpty()) {
                                    Spacer(Modifier.height(12.dp))
                                    val prog = (state.matchedCompletedCount.toFloat() / state.matchedItems.size.toFloat()).coerceIn(0f, 1f)
                                    LinearProgressIndicator(
                                        progress = { prog },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(5.dp)
                                            .clip(RoundedCornerShape(3.dp)),
                                        color = SpotifyGreen,
                                        trackColor = Color.White.copy(alpha = 0.1f)
                                    )
                                }

                                Spacer(Modifier.height(12.dp))

                                // Clean non-overlapping action strip
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ActionAssistChip(
                                        icon = SimpIcons.ArrowBack,
                                        label = "Change Source",
                                        tint = Color.White,
                                        onClick = { viewModel.returnToSpotifySourceStep() }
                                    )
                                    if (state.isMatching) {
                                        ActionAssistChip(
                                            icon = SimpIcons.Close,
                                            label = "Stop Matching",
                                            tint = Color(0xFFFF6B6B),
                                            onClick = { viewModel.cancelSpotifyMatching() }
                                        )
                                    } else if (unmatchedCount > 0) {
                                        ActionAssistChip(
                                            icon = SimpIcons.Refresh,
                                            label = "Retry $unmatchedCount Unmatched",
                                            tint = ConflictAmber,
                                            onClick = { viewModel.retryUnmatchedSpotifyTracks() }
                                        )
                                    }
                                    ActionAssistChip(
                                        icon = SimpIcons.PlaylistPlay,
                                        label = "Preview Ready",
                                        tint = SpotifyGreen,
                                        onClick = {
                                            val playable = selectedReadyTracks.mapNotNull { it.selectedTrack }
                                            if (playable.isNotEmpty()) viewModel.playQueue(playable, startIndex = 0)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Destination & Override Prevention Card
                    item(key = "destination_pref_card") {
                        LiquidGlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(22.dp),
                            tintColor = tokens.surface,
                            specularAlpha = 0.22f,
                            hazeState = null
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = "DESTINATION & OVERRIDE SAFETY",
                                    color = tokens.textMuted,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    letterSpacing = 1.1.sp
                                )
                                Spacer(Modifier.height(10.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    DestinationChip(
                                        label = "Liked Songs",
                                        icon = SimpIcons.Favorite,
                                        selected = state.destination == SpotifyImportDestination.LIKED_SONGS,
                                        activeColor = Color(0xFFFF5A79),
                                        onClick = { viewModel.setSpotifyDestination(SpotifyImportDestination.LIKED_SONGS) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    DestinationChip(
                                        label = "New Playlist",
                                        icon = SimpIcons.PlaylistAdd,
                                        selected = state.destination == SpotifyImportDestination.NEW_PLAYLIST,
                                        activeColor = SpotifyGreen,
                                        onClick = { viewModel.setSpotifyDestination(SpotifyImportDestination.NEW_PLAYLIST) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    DestinationChip(
                                        label = "Existing",
                                        icon = SimpIcons.QueueMusic,
                                        selected = state.destination == SpotifyImportDestination.EXISTING_PLAYLIST,
                                        activeColor = tokens.accent,
                                        onClick = { viewModel.setSpotifyDestination(SpotifyImportDestination.EXISTING_PLAYLIST) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                if (state.destination == SpotifyImportDestination.NEW_PLAYLIST) {
                                    Spacer(Modifier.height(12.dp))
                                    OutlinedTextField(
                                        value = state.customPlaylistName,
                                        onValueChange = { viewModel.setSpotifyCustomPlaylistName(it) },
                                        singleLine = true,
                                        label = {
                                            Text("New Playlist Name", color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp)
                                        },
                                        trailingIcon = {
                                            if (state.customPlaylistName.isNotEmpty()) {
                                                IconButton(onClick = { viewModel.setSpotifyCustomPlaylistName("") }) {
                                                    Icon(SimpIcons.Close, "Clear name", tint = Color.White.copy(alpha = 0.55f), modifier = Modifier.size(16.dp))
                                                }
                                            }
                                        },
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedTextColor = Color.White,
                                            unfocusedTextColor = Color.White,
                                            focusedBorderColor = if (conflictingPlaylist != null) ConflictAmber else SpotifyGreen,
                                            unfocusedBorderColor = if (conflictingPlaylist != null) ConflictAmber.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.16f),
                                            cursorColor = SpotifyGreen
                                        ),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    // Explicit Override-Prevention Warning when a playlist of the same name already exists
                                    if (conflictingPlaylist != null) {
                                        Spacer(Modifier.height(10.dp))
                                        Surface(
                                            color = ConflictAmber.copy(alpha = 0.1f),
                                            shape = RoundedCornerShape(14.dp),
                                            border = BorderStroke(0.8.dp, ConflictAmber.copy(alpha = 0.45f)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(12.dp)) {
                                                Text(
                                                    text = "\"${conflictingPlaylist.name}\" already exists. To prevent overriding it, EcoDot will create \"$safeResolvedNewName\" instead.",
                                                    color = ConflictAmber,
                                                    fontSize = 12.sp,
                                                    lineHeight = 16.5.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                                Spacer(Modifier.height(8.dp))
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .horizontalScroll(rememberScrollState()),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    ActionAssistChip(
                                                        icon = SimpIcons.Check,
                                                        label = "Use \"$safeResolvedNewName\"",
                                                        tint = SpotifyGreen,
                                                        onClick = { viewModel.setSpotifyCustomPlaylistName(safeResolvedNewName) }
                                                    )
                                                    if (conflictingPlaylist.name != "Liked Songs" && conflictingPlaylist.name != "Downloads") {
                                                        ActionAssistChip(
                                                            icon = SimpIcons.QueueMusic,
                                                            label = "Add into Existing",
                                                            tint = Color(0xFFB5A7FF),
                                                            onClick = {
                                                                viewModel.setSpotifyExistingPlaylistId(conflictingPlaylist.id)
                                                                viewModel.setSpotifyDestination(SpotifyImportDestination.EXISTING_PLAYLIST)
                                                            }
                                                        )
                                                    } else if (conflictingPlaylist.name == "Liked Songs") {
                                                        ActionAssistChip(
                                                            icon = SimpIcons.Favorite,
                                                            label = "Switch to Liked Songs",
                                                            tint = Color(0xFFFF5A79),
                                                            onClick = {
                                                                viewModel.setSpotifyDestination(SpotifyImportDestination.LIKED_SONGS)
                                                            }
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } else if (state.destination == SpotifyImportDestination.EXISTING_PLAYLIST) {
                                    Spacer(Modifier.height(12.dp))
                                    if (userExistingPlaylists.isEmpty()) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "No personal playlists yet.",
                                                color = Color.White.copy(alpha = 0.6f),
                                                fontSize = 12.5.sp
                                            )
                                            ActionAssistChip(
                                                icon = SimpIcons.LibraryMusic,
                                                label = "Open Library",
                                                tint = Color(0xFFB5A7FF),
                                                onClick = navigateToLibrary
                                            )
                                        }
                                    } else {
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            itemsIndexed(
                                                items = userExistingPlaylists,
                                                key = { _, pl -> "sp_pl_${pl.id}" }
                                            ) { _, pl ->
                                                val chosen = state.selectedExistingPlaylistId == pl.id
                                                Surface(
                                                    onClick = { viewModel.setSpotifyExistingPlaylistId(pl.id) },
                                                    color = if (chosen) Color(0xFF9E8CFF) else Color.White.copy(alpha = 0.06f),
                                                    shape = RoundedCornerShape(50),
                                                    border = BorderStroke(
                                                        0.7.dp,
                                                        if (chosen) Color(0xFF9E8CFF) else Color.White.copy(alpha = 0.14f)
                                                    )
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        if (chosen) {
                                                            Icon(
                                                                SimpIcons.Check,
                                                                contentDescription = null,
                                                                tint = Color.Black,
                                                                modifier = Modifier.size(14.dp)
                                                            )
                                                            Spacer(Modifier.width(5.dp))
                                                        }
                                                        Text(
                                                            text = pl.name,
                                                            color = if (chosen) Color.Black else Color.White,
                                                            fontWeight = FontWeight.SemiBold,
                                                            fontSize = 12.5.sp
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Duplicate-skip toggle for existing destinations (keeps already-saved order intact)
                                if (state.destination != SpotifyImportDestination.NEW_PLAYLIST) {
                                    Spacer(Modifier.height(12.dp))
                                    HorizontalDivider(color = Color.White.copy(alpha = 0.07f))
                                    Spacer(Modifier.height(10.dp))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { viewModel.setSpotifySkipDuplicates(!state.skipDuplicates) },
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = SimpIcons.CheckCircle,
                                            contentDescription = null,
                                            tint = Color(0xFF64B5F6),
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Skip already-saved songs",
                                                color = Color.White,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = if (duplicateOverlapCount > 0) {
                                                    "$duplicateOverlapCount matched songs are already here and won't be overwritten"
                                                } else {
                                                    "Preserve existing playlist order and avoid duplicates"
                                                },
                                                color = Color.White.copy(alpha = 0.52f),
                                                fontSize = 11.5.sp
                                            )
                                        }
                                        IOSSwitch(
                                            checked = state.skipDuplicates,
                                            onCheckedChange = { viewModel.setSpotifySkipDuplicates(it) }
                                        )
                                    }
                                }

                                Spacer(Modifier.height(12.dp))
                                HorizontalDivider(color = Color.White.copy(alpha = 0.07f))
                                Spacer(Modifier.height(10.dp))

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { viewModel.setSpotifyDownloadAfterImport(!state.downloadAfterImport) },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = SimpIcons.Download,
                                        contentDescription = null,
                                        tint = SpotifyGreen,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Download offline after adding",
                                            color = Color.White,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "Queue all imported tracks into Downloads",
                                            color = Color.White.copy(alpha = 0.52f),
                                            fontSize = 11.5.sp
                                        )
                                    }
                                    IOSSwitch(
                                        checked = state.downloadAfterImport,
                                        onCheckedChange = { viewModel.setSpotifyDownloadAfterImport(it) }
                                    )
                                }
                            }
                        }
                    }

                    // Filter & Track Search Toolbar
                    item(key = "selection_strip") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            if (state.matchedItems.size > 4) {
                                OutlinedTextField(
                                    value = trackSearchQuery,
                                    onValueChange = { trackSearchQuery = it },
                                    singleLine = true,
                                    leadingIcon = {
                                        Icon(SimpIcons.Search, null, tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.size(18.dp))
                                    },
                                    trailingIcon = {
                                        if (trackSearchQuery.isNotEmpty()) {
                                            IconButton(onClick = { trackSearchQuery = "" }) {
                                                Icon(SimpIcons.Close, "Clear search", tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    },
                                    placeholder = {
                                        Text("Filter tracks by title or artist...", color = Color.White.copy(alpha = 0.35f), fontSize = 12.5.sp)
                                    },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                        focusedBorderColor = SpotifyGreen,
                                        unfocusedBorderColor = Color.White.copy(alpha = 0.14f)
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(Modifier.height(10.dp))
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val filterCounts = mapOf(
                                    TrackReviewFilter.ALL to state.matchedItems.size,
                                    TrackReviewFilter.READY to matchedTotalCount,
                                    TrackReviewFilter.UNMATCHED to unmatchedCount,
                                    TrackReviewFilter.NEW_ONLY to state.matchedItems.count { item ->
                                        val sel = item.selectedTrack
                                        sel != null && sel.id !in state.destinationExistingTrackIds
                                    }
                                )
                                TrackReviewFilter.entries.forEach { filter ->
                                    if (filter == TrackReviewFilter.NEW_ONLY && duplicateOverlapCount == 0) return@forEach
                                    if (filter == TrackReviewFilter.UNMATCHED && unmatchedCount == 0) return@forEach
                                    val selected = activeFilter == filter
                                    Surface(
                                        onClick = { activeFilter = filter },
                                        color = if (selected) SpotifyGreen else Color.White.copy(alpha = 0.06f),
                                        shape = RoundedCornerShape(50),
                                        border = BorderStroke(
                                            0.6.dp,
                                            if (selected) SpotifyGreen else Color.White.copy(alpha = 0.14f)
                                        )
                                    ) {
                                        Text(
                                            text = "${filter.label} (${filterCounts[filter] ?: 0})",
                                            color = if (selected) Color.Black else Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "TRACKS (${filteredMatchedItems.size} SHOWN · ${selectedReadyTracks.size} SELECTED)",
                                    color = Color.White.copy(alpha = 0.52f),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.9.sp
                                )
                                val allChosen = matchedTotalCount > 0 && selectedReadyTracks.size == matchedTotalCount
                                Surface(
                                    onClick = { viewModel.setAllSpotifyItemsSelected(!allChosen) },
                                    color = Color.White.copy(alpha = 0.08f),
                                    shape = RoundedCornerShape(50),
                                    border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.14f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(SimpIcons.SelectAll, null, tint = SpotifyGreen, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            text = if (allChosen) "Deselect All" else "Select All",
                                            color = Color.White,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (filteredMatchedItems.isEmpty()) {
                        item(key = "empty_filter_state") {
                            Surface(
                                color = Color.White.copy(alpha = 0.04f),
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.08f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "No tracks match the current filter.",
                                        color = Color.White.copy(alpha = 0.72f),
                                        fontSize = 13.sp
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    TextButton(onClick = {
                                        activeFilter = TrackReviewFilter.ALL
                                        trackSearchQuery = ""
                                    }) {
                                        Text("Reset Filter", color = SpotifyGreen, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    } else {
                        // Per-Song Review List with interactive preview & duplicate badge
                        itemsIndexed(
                            items = filteredMatchedItems,
                            key = { _, item -> "matched_${item.index}" }
                        ) { _, item ->
                            val matchedTrack = item.selectedTrack
                            val isAlreadyInDest = matchedTrack != null && matchedTrack.id in state.destinationExistingTrackIds
                            val isThisPlaying = matchedTrack != null &&
                                currentPlayingTrack?.id == matchedTrack.id &&
                                isPlaybackActive

                            MatchedSpotifyTrackRow(
                                item = item,
                                isAlreadyInDestination = isAlreadyInDest,
                                isCurrentlyPlaying = isThisPlaying,
                                onToggleSelect = { viewModel.toggleSpotifyItemSelected(item.index) },
                                onPreviewPlayClick = {
                                    if (matchedTrack != null) {
                                        if (currentPlayingTrack?.id == matchedTrack.id) {
                                            viewModel.togglePlayback()
                                        } else {
                                            viewModel.playTrack(matchedTrack)
                                        }
                                    } else {
                                        itemIndexForSwap = item.index
                                    }
                                },
                                onSwapMatchClick = { itemIndexForSwap = item.index }
                            )
                        }
                    }
                }
            }

            // ══════════════════════════════════════════════════════════════════
            // 3. DOCKED NON-OVERLAPPING BOTTOM IMPORT ACTION PANEL
            // ══════════════════════════════════════════════════════════════════
            AnimatedVisibility(
                visible = isReviewStage,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Surface(
                    color = tokens.surface.copy(alpha = 0.96f),
                    tonalElevation = 0.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(0.8.dp, tokens.borderSubtle)
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        val destLabel = when (state.destination) {
                            SpotifyImportDestination.LIKED_SONGS -> "Liked Songs"
                            SpotifyImportDestination.NEW_PLAYLIST -> safeResolvedNewName
                            SpotifyImportDestination.EXISTING_PLAYLIST ->
                                userExistingPlaylists.find { it.id == state.selectedExistingPlaylistId }?.name ?: "Playlist"
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Target: $destLabel",
                                color = if (conflictingPlaylist != null) ConflictAmber else Color.White.copy(alpha = 0.72f),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = buildString {
                                    append("$effectiveNewSelectedCount new")
                                    if (skippedDuplicateCount > 0) append(" · $skippedDuplicateCount skipped")
                                },
                                color = SpotifyGreen,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val ctaEnabled = (if (state.skipDuplicates) effectiveNewSelectedCount > 0 else selectedReadyTracks.isNotEmpty()) &&
                                !state.isSavingImport
                            Button(
                                onClick = { viewModel.saveImportedSpotifyTracks() },
                                enabled = ctaEnabled,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SpotifyGreen,
                                    contentColor = Color.Black,
                                    disabledContainerColor = Color.White.copy(alpha = 0.1f),
                                    disabledContentColor = Color.White.copy(alpha = 0.45f)
                                ),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                if (state.isSavingImport) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = Color.Black
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Saving to Library...", fontWeight = FontWeight.Bold)
                                } else {
                                    Icon(SimpIcons.PlaylistAdd, null, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(8.dp))
                                    val countToShow = if (state.skipDuplicates) effectiveNewSelectedCount else selectedReadyTracks.size
                                    Text(
                                        text = if (countToShow == 0 && skippedDuplicateCount > 0) {
                                            "All Selected Songs Already Saved"
                                        } else {
                                            "Add $countToShow to $destLabel"
                                        },
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            val quickSavedId = state.lastSavedPlaylistId
                            if (quickSavedId != null) {
                                FilledTonalIconButton(
                                    onClick = { openPlaylistAfterImport(quickSavedId) },
                                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = Color.White.copy(alpha = 0.1f),
                                        contentColor = SpotifyGreen
                                    ),
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = SimpIcons.FolderOpen,
                                        contentDescription = "Open Saved Playlist"
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        }

        // ── Manual Match Swap & Search Bottom Sheet ────────────────────────────
        itemIndexForSwap?.let { idx ->
            val item = state.matchedItems.getOrNull(idx)
            if (item != null) {
                SwapMatchBottomSheet(
                    item = item,
                    viewModel = viewModel,
                    onPickExistingCandidate = { candIdx ->
                        viewModel.selectSpotifyCandidateForItem(idx, candIdx)
                        itemIndexForSwap = null
                    },
                    onPickCustomTrack = { track ->
                        viewModel.applyCustomMatchToItem(idx, track)
                        itemIndexForSwap = null
                    },
                    onDismiss = { itemIndexForSwap = null }
                )
            }
        }

        if (showHelpDialog) {
            AlertDialog(
                onDismissRequest = { showHelpDialog = false },
                containerColor = tokens.surfaceElevated,
                titleContentColor = tokens.textPrimary,
                textContentColor = tokens.textSecondary,
                title = { Text("Importing from Spotify", fontWeight = FontWeight.SemiBold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "• Public Playlists / Albums: Copy any Spotify share URL and paste cleanly—zero login or API key needed.",
                            fontSize = 13.sp
                        )
                        Text(
                            text = "• Private Liked Songs: Export as .csv (via Exportify / Soundiiz) or Spotify's YourLibrary.json / Playlist1.json and pick the file.",
                            fontSize = 13.sp
                        )
                        Text(
                            text = "• Preview & Swap: Tap any track's cover art to listen to its matched YouTube Music version before importing, or tap Swap to pick a different version.",
                            fontSize = 13.sp
                        )
                        Text(
                            text = "• Override Protection: Choosing New Playlist with an existing playlist name auto-creates a unique name instead of overwriting, and Skip Duplicates preserves existing playlist order.",
                            fontSize = 13.sp
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showHelpDialog = false }) {
                        Text("Got it", color = SpotifyGreen, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
    }
}

@Composable
private fun StepPill(
    stepNumber: String,
    label: String,
    active: Boolean,
    completed: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = when {
        active -> SpotifyGreen.copy(alpha = 0.16f)
        completed -> SpotifyGreen.copy(alpha = 0.08f)
        else -> Color.White.copy(alpha = 0.05f)
    }
    val border = when {
        active -> SpotifyGreen
        completed -> SpotifyGreen.copy(alpha = 0.45f)
        else -> Color.White.copy(alpha = 0.1f)
    }
    Surface(
        onClick = onClick,
        enabled = enabled,
        color = bg,
        shape = RoundedCornerShape(50),
        border = BorderStroke(0.8.dp, border),
        modifier = modifier.height(34.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(if (active || completed) SpotifyGreen else Color.White.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                if (completed && !active) {
                    Icon(SimpIcons.Check, null, tint = Color.Black, modifier = Modifier.size(12.dp))
                } else {
                    Text(
                        text = stepNumber,
                        color = if (active || completed) Color.Black else Color.White,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                color = if (active || completed) Color.White else Color.White.copy(alpha = 0.6f),
                fontSize = 11.5.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ActionAssistChip(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = tint.copy(alpha = 0.11f),
        shape = RoundedCornerShape(50),
        border = BorderStroke(0.7.dp, tint.copy(alpha = 0.34f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun DestinationChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        color = if (selected) activeColor.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.05f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) activeColor else Color.White.copy(alpha = 0.1f)
        ),
        modifier = modifier.height(54.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) activeColor else Color.White.copy(alpha = 0.65f),
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = label,
                color = if (selected) Color.White else Color.White.copy(alpha = 0.72f),
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MatchedSpotifyTrackRow(
    item: MatchedSpotifyItem,
    isAlreadyInDestination: Boolean,
    isCurrentlyPlaying: Boolean,
    onToggleSelect: () -> Unit,
    onPreviewPlayClick: () -> Unit,
    onSwapMatchClick: () -> Unit
) {
    val matched = item.selectedTrack
    val borderColor = when {
        isCurrentlyPlaying -> SpotifyGreen
        item.confidence == MatchConfidence.NOT_FOUND -> Color(0xFFFF6B6B).copy(alpha = 0.35f)
        item.isSelected && matched != null -> SpotifyGreen.copy(alpha = 0.3f)
        else -> Color.White.copy(alpha = 0.08f)
    }

    Surface(
        color = if (item.isSelected && matched != null) Color.White.copy(alpha = 0.055f)
        else Color.White.copy(alpha = 0.025f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(0.7.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable {
                if (matched != null) onToggleSelect() else onSwapMatchClick()
            }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Selection indicator / Status
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            matched == null -> Color.White.copy(alpha = 0.06f)
                            item.isSelected -> SpotifyGreen
                            else -> Color.White.copy(alpha = 0.08f)
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                when (item.confidence) {
                    MatchConfidence.SEARCHING -> CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = SpotifyGreen
                    )
                    MatchConfidence.NOT_FOUND -> Icon(
                        SimpIcons.Close,
                        contentDescription = "Not found",
                        tint = Color(0xFFFF6B6B),
                        modifier = Modifier.size(14.dp)
                    )
                    else -> if (item.isSelected) {
                        Icon(
                            SimpIcons.Check,
                            contentDescription = "Selected",
                            tint = Color.Black,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.width(10.dp))

            // Interactive Preview Artwork Thumbnail
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.06f))
                    .clickable(enabled = matched != null) { onPreviewPlayClick() },
                contentAlignment = Alignment.Center
            ) {
                if (matched?.albumArtUri != null) {
                    AsyncImage(
                        model = matched.albumArtUri,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Icon(
                        imageVector = SimpIcons.MusicNote,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.45f),
                        modifier = Modifier.size(20.dp)
                    )
                }
                if (matched != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = if (isCurrentlyPlaying) 0.48f else 0.28f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isCurrentlyPlaying) SimpIcons.Pause else SimpIcons.PlayArrow,
                            contentDescription = if (isCurrentlyPlaying) "Pause preview" else "Preview song",
                            tint = if (isCurrentlyPlaying) SpotifyGreen else Color.White.copy(alpha = 0.92f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = matched?.title ?: item.source.title,
                    color = Color.White,
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = matched?.artist ?: item.source.artist.ifBlank { "Searching artist..." },
                    color = Color.White.copy(alpha = 0.62f),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isAlreadyInDestination || (matched != null && (!matched.title.equals(item.source.title, ignoreCase = true) || item.confidence != MatchConfidence.EXACT))) {
                    Spacer(Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isAlreadyInDestination) {
                            Surface(
                                color = Color(0xFF64B5F6).copy(alpha = 0.16f),
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(0.5.dp, Color(0xFF64B5F6).copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = "Already saved",
                                    color = Color(0xFF90CAF9),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (matched != null && (!matched.title.equals(item.source.title, ignoreCase = true) || item.confidence != MatchConfidence.EXACT)) {
                            Text(
                                text = "Spotify: ${item.source.title}",
                                color = SpotifyGreen.copy(alpha = 0.78f),
                                fontSize = 10.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.width(6.dp))

            // Explicit Swap / Find Button
            Surface(
                onClick = onSwapMatchClick,
                color = Color.White.copy(alpha = 0.07f),
                shape = RoundedCornerShape(50),
                border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.14f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = SimpIcons.SwapVert,
                        contentDescription = "Change matched song",
                        tint = if (matched == null) ConflictAmber else Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = if (matched == null) "Find" else "Swap",
                        color = if (matched == null) ConflictAmber else Color.White.copy(alpha = 0.85f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwapMatchBottomSheet(
    item: MatchedSpotifyItem,
    viewModel: MusicViewModel,
    onPickExistingCandidate: (Int) -> Unit,
    onPickCustomTrack: (Track) -> Unit,
    onDismiss: () -> Unit
) {
    var searchQuery by remember(item) {
        mutableStateOf("${item.source.title} ${item.source.artist}".trim())
    }
    var customResults by remember { mutableStateOf<List<Track>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    val tokens = LocalEcoDotThemeTokens.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = tokens.surfaceElevated,
        contentColor = tokens.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 6.dp)
        ) {
            Text(
                text = "Pick Match for \"${item.source.title}\"",
                color = tokens.textPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (item.source.artist.isNotBlank()) {
                Text(
                    text = "Spotify Artist: ${item.source.artist}",
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 12.5.sp
                )
            }

            Spacer(Modifier.height(12.dp))

            // Quick custom YouTube search bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    placeholder = { Text("Search YouTube Music...", color = Color.White.copy(alpha = 0.35f), fontSize = 13.sp) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = SpotifyGreen,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.16f)
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        isSearching = true
                        viewModel.searchCustomMatchForItem(searchQuery) { results ->
                            customResults = results
                            isSearching = false
                        }
                    },
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(SpotifyGreen)
                ) {
                    if (isSearching) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.Black)
                    } else {
                        Icon(SimpIcons.Search, "Search", tint = Color.Black)
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            val displayed = if (customResults.isNotEmpty()) customResults else item.candidates
            if (displayed.isEmpty()) {
                Text(
                    text = "No results yet — try editing the search keywords above and tap Search.",
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 20.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 340.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(
                        items = displayed,
                        key = { idx, track -> "sp_pick_${idx}_${track.id}" }
                    ) { idx, track ->
                        val isCurrent = customResults.isEmpty() && idx == item.selectedCandidateIndex
                        Surface(
                            onClick = {
                                if (customResults.isNotEmpty()) onPickCustomTrack(track)
                                else onPickExistingCandidate(idx)
                            },
                            color = if (isCurrent) SpotifyGreen.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.05f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                0.7.dp,
                                if (isCurrent) SpotifyGreen else Color.White.copy(alpha = 0.08f)
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AsyncImage(
                                    model = track.albumArtUri,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(8.dp)),
                                    contentScale = ContentScale.Crop
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val dur = if (track.duration > 0L) " · ${viewModel.formatDuration(track.duration)}" else ""
                                    Text(
                                        text = "${track.artist}$dur",
                                        color = Color.White.copy(alpha = 0.6f),
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (isCurrent) {
                                    Icon(SimpIcons.CheckCircle, null, tint = SpotifyGreen, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}
