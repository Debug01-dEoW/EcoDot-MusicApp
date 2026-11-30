package com.example.ecodot.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import com.example.ecodot.ui.components.IOSSwitch
import com.example.ecodot.ui.components.LiquidGlassCard
import com.example.ecodot.ui.components.LocalLiquidGlassEnabled
import com.example.ecodot.ui.components.liquidGlass
import com.example.ecodot.ui.theme.ArrowBack
import com.example.ecodot.ui.theme.AutoAwesome
import com.example.ecodot.ui.theme.Check
import com.example.ecodot.ui.theme.CheckCircle
import com.example.ecodot.ui.theme.Close
import com.example.ecodot.ui.theme.Download
import com.example.ecodot.ui.theme.ErrorOutline
import com.example.ecodot.ui.theme.Favorite
import com.example.ecodot.ui.theme.Info
import com.example.ecodot.ui.theme.Link
import com.example.ecodot.ui.theme.MusicNote
import com.example.ecodot.ui.theme.PlayArrow
import com.example.ecodot.ui.theme.PlaylistAdd
import com.example.ecodot.ui.theme.QueueMusic
import com.example.ecodot.ui.theme.Refresh
import com.example.ecodot.ui.theme.Search
import com.example.ecodot.ui.theme.SelectAll
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.theme.SwapVert
import com.example.ecodot.ui.theme.UploadFile
import com.example.ecodot.ui.viewmodel.MusicViewModel
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

private val SpotifyGreen = Color(0xFF1ED760)
private val ScreenBg = Color(0xFF07080D)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpotifyImportScreen(
    viewModel: MusicViewModel,
    navController: NavController
) {
    val state by viewModel.spotifyImportState.collectAsState()
    val allPlaylists by viewModel.allPlaylists.collectAsState()
    val liquidGlassEnabled = LocalLiquidGlassEnabled.current
    val context = LocalContext.current

    val hazeState = remember { HazeState() }
    var spotifyUrlInput by remember { mutableStateOf("") }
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

    val userExistingPlaylists = remember(allPlaylists) {
        allPlaylists.filter { it.name != "Liked Songs" && it.name != "Downloads" }
    }
    val selectedReadyCount = remember(state.matchedItems) {
        state.matchedItems.count { it.isSelected && it.selectedTrack != null }
    }
    val matchedTotalCount = remember(state.matchedItems) {
        state.matchedItems.count { it.selectedTrack != null }
    }
    val unmatchedCount = remember(state.matchedItems) {
        state.matchedItems.count { it.confidence == MatchConfidence.NOT_FOUND }
    }
    val activeCollection = state.collections.getOrNull(state.selectedCollectionIndex)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ScreenBg)
            .drawBehind {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            SpotifyGreen.copy(alpha = 0.16f),
                            Color(0xFF0E1320).copy(alpha = 0.55f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.1f),
                        radius = size.width * 1.15f
                    )
                )
            }
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(hazeState),
            contentPadding = PaddingValues(
                top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 74.dp,
                bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 120.dp
            )
        ) {
            // ── Error Banner ──────────────────────────────────────────────────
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
                                color = Color.White.copy(alpha = 0.9f),
                                fontSize = 13.sp,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // ── Completion Card ───────────────────────────────────────────────
            state.importDoneMessage?.let { doneMsg ->
                item(key = "done_banner") {
                    LiquidGlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(22.dp),
                        tintColor = Color(0xFF0F2418),
                        specularAlpha = 0.4f,
                        // Inside LazyColumn.hazeSource — never pass parent hazeState or HWUI hits RenderNode cycle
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
                                        color = Color.White.copy(alpha = 0.78f),
                                        fontSize = 13.sp
                                    )
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (state.lastImportedTracks.isNotEmpty()) {
                                    Button(
                                        onClick = {
                                            viewModel.playQueue(state.lastImportedTracks, startIndex = 0)
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = SpotifyGreen,
                                            contentColor = Color.Black
                                        ),
                                        shape = RoundedCornerShape(50),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(SimpIcons.PlayArrow, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Play Mix", fontWeight = FontWeight.Bold)
                                    }
                                }
                                OutlinedButton(
                                    onClick = { navController.popBackStack() },
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Back to Library", color = Color.White, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }

            // ══════════════════════════════════════════════════════════════════
            // STAGE 1: Source Input Cards (Paste Link OR Pick CSV / JSON File)
            // ══════════════════════════════════════════════════════════════════
            if (state.collections.isEmpty()) {
                item(key = "link_import_card") {
                    LiquidGlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        shape = RoundedCornerShape(24.dp),
                        tintColor = Color(0xFF131622),
                        specularAlpha = 0.36f,
                        // Inside LazyColumn.hazeSource — never pass parent hazeState (HWUI cycle)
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
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.5.sp
                                    )
                                    Text(
                                        text = "Playlists, Albums & Tracks · Zero API key needed",
                                        color = Color.White.copy(alpha = 0.56f),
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
                                    onClick = { viewModel.fetchSpotifyFromUrl(spotifyUrlInput) },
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
                                        Text("Fetching...", fontWeight = FontWeight.Bold)
                                    } else {
                                        Text("Fetch Spotify Tracks", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    }
                                }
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
                        tintColor = Color(0xFF131622),
                        specularAlpha = 0.34f,
                        // Inside LazyColumn.hazeSource — never pass parent hazeState (HWUI cycle)
                        hazeState = null
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFF9E8CFF).copy(alpha = 0.18f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = SimpIcons.UploadFile,
                                        contentDescription = null,
                                        tint = Color(0xFFB5A7FF),
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Import File (Liked Songs & Private)",
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.5.sp
                                    )
                                    Text(
                                        text = "Best for Liked Songs & full private libraries",
                                        color = Color.White.copy(alpha = 0.56f),
                                        fontSize = 12.sp
                                    )
                                }
                            }

                            Spacer(Modifier.height(14.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf("Exportify .csv", "YourLibrary.json", "Playlist*.json", "TXT").forEach { tag ->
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
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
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
                                color = Color.White.copy(alpha = 0.07f),
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, Color(0xFFB5A7FF).copy(alpha = 0.42f)),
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
                                        tint = Color(0xFFB5A7FF),
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "Choose CSV / JSON / TXT File",
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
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
                                        text = "1. Quickest (no files): In Spotify mobile/desktop, select tracks in Liked Songs → Add to new playlist → make it Public → copy link & paste above.",
                                        color = Color.White.copy(alpha = 0.78f),
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp
                                    )
                                    Text(
                                        text = "2. Exportify / Soundiiz: Log in to exportify.net or soundiiz.com and download Liked Songs or playlists as .csv, then choose that file here.",
                                        color = Color.White.copy(alpha = 0.78f),
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp
                                    )
                                    Text(
                                        text = "3. Spotify Account Data: Request your data zip from spotify.com/account/privacy and import YourLibrary.json or Playlist1.json directly.",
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
                // ══════════════════════════════════════════════════════════════
                // STAGE 2: Collection Header, Destination Preferences & Matching
                // ══════════════════════════════════════════════════════════════

                // Multi-playlist selector chips when file had > 1 playlist (e.g. Playlist1.json)
                if (state.collections.size > 1) {
                    item(key = "multi_collection_tabs") {
                        Column(modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)) {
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
                                itemsIndexed(state.collections) { idx, col ->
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

                // Source & Live Matching Card
                item(key = "source_summary_card") {
                    LiquidGlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(22.dp),
                        tintColor = Color(0xFF131622),
                        specularAlpha = 0.34f,
                        // Inside LazyColumn.hazeSource — never pass parent hazeState (HWUI cycle)
                        hazeState = null
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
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
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (state.isMatching) {
                                            "Matching on YouTube Music (${state.matchedCompletedCount}/${state.matchedItems.size})..."
                                        } else {
                                            "$matchedTotalCount of ${state.matchedItems.size} songs matched"
                                        },
                                        color = if (state.isMatching) SpotifyGreen else Color.White.copy(alpha = 0.65f),
                                        fontSize = 12.5.sp
                                    )
                                }
                                Surface(
                                    onClick = { viewModel.resetSpotifyImport() },
                                    color = Color.White.copy(alpha = 0.08f),
                                    shape = RoundedCornerShape(50),
                                    border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.14f))
                                ) {
                                    Text(
                                        text = "New",
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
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
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    Text(
                                        text = "Stop matching",
                                        color = Color(0xFFFF6B6B),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.clickable { viewModel.cancelSpotifyMatching() }
                                    )
                                }
                            } else if (unmatchedCount > 0) {
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "$unmatchedCount unmatched (tap any row to pick manually)",
                                        color = Color(0xFFFFD54F),
                                        fontSize = 11.5.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Surface(
                                        onClick = { viewModel.retryUnmatchedSpotifyTracks() },
                                        color = Color.White.copy(alpha = 0.08f),
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(SimpIcons.Refresh, null, tint = Color.White, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Retry", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // User Library Destination Preference Card
                item(key = "destination_pref_card") {
                    LiquidGlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(22.dp),
                        tintColor = Color(0xFF131622),
                        specularAlpha = 0.32f,
                        // Inside LazyColumn.hazeSource — never pass parent hazeState (HWUI cycle)
                        hazeState = null
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "WHERE SHOULD THESE SONGS GO?",
                                color = Color.White.copy(alpha = 0.45f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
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
                                    activeColor = Color(0xFF9E8CFF),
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
                                    label = { Text("New Playlist Name", color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp) },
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
                            } else if (state.destination == SpotifyImportDestination.EXISTING_PLAYLIST) {
                                Spacer(Modifier.height(12.dp))
                                if (userExistingPlaylists.isEmpty()) {
                                    Text(
                                        text = "No personal playlists yet — switch to New Playlist or Liked Songs.",
                                        color = Color.White.copy(alpha = 0.55f),
                                        fontSize = 12.5.sp
                                    )
                                } else {
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        itemsIndexed(userExistingPlaylists) { _, pl ->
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
                                                Text(
                                                    text = pl.name,
                                                    color = if (chosen) Color.Black else Color.White,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 12.5.sp,
                                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                                                )
                                            }
                                        }
                                    }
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
                                        color = Color.White.copy(alpha = 0.5f),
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

                // Selection Toolbar Header
                item(key = "selection_strip") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "MATCHED TRACKS ($selectedReadyCount SELECTED)",
                            color = Color.White.copy(alpha = 0.5f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                        val allChosen = matchedTotalCount > 0 && selectedReadyCount == matchedTotalCount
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

                // Per-Song Review List
                itemsIndexed(state.matchedItems, key = { idx, _ -> "matched_$idx" }) { idx, item ->
                    MatchedSpotifyTrackRow(
                        item = item,
                        onToggleSelect = { viewModel.toggleSpotifyItemSelected(idx) },
                        onSwapMatchClick = { itemIndexForSwap = idx }
                    )
                }
            }
        }

        // ── Floating Liquid Glass Top Bar ──────────────────────────────────────
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 8.dp)
                .align(Alignment.TopCenter)
                .liquidGlass(
                    shape = RoundedCornerShape(22.dp),
                    tintColor = Color(0xFF101320),
                    specularAlpha = 0.35f,
                    elevation = 10.dp,
                    hazeState = if (liquidGlassEnabled) hazeState else null
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { navController.popBackStack() }, modifier = Modifier.size(38.dp)) {
                    Icon(SimpIcons.ArrowBack, "Back", tint = Color.White)
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "Spotify Importer",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { showHelpDialog = true }, modifier = Modifier.size(38.dp)) {
                    Icon(SimpIcons.Info, "Import Guide", tint = SpotifyGreen, modifier = Modifier.size(20.dp))
                }
            }
        }

        // ── Floating Bottom Import Action Bar ──────────────────────────────────
        if (state.collections.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .align(Alignment.BottomCenter)
                    .liquidGlass(
                        shape = RoundedCornerShape(24.dp),
                        tintColor = Color(0xFF111522),
                        specularAlpha = 0.38f,
                        elevation = 14.dp,
                        hazeState = if (liquidGlassEnabled) hazeState else null
                    )
                    .padding(10.dp)
            ) {
                val destLabel = when (state.destination) {
                    SpotifyImportDestination.LIKED_SONGS -> "Liked Songs"
                    SpotifyImportDestination.NEW_PLAYLIST -> state.customPlaylistName.ifBlank { "New Playlist" }
                    SpotifyImportDestination.EXISTING_PLAYLIST ->
                        userExistingPlaylists.find { it.id == state.selectedExistingPlaylistId }?.name ?: "Playlist"
                }

                Button(
                    onClick = { viewModel.saveImportedSpotifyTracks() },
                    enabled = selectedReadyCount > 0 && !state.isSavingImport,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SpotifyGreen,
                        contentColor = Color.Black,
                        disabledContainerColor = Color.White.copy(alpha = 0.1f),
                        disabledContentColor = Color.White.copy(alpha = 0.45f)
                    ),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .fillMaxWidth()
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
                        Text(
                            text = "Add $selectedReadyCount to $destLabel",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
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
                containerColor = Color(0xFF161926),
                titleContentColor = Color.White,
                textContentColor = Color.White.copy(alpha = 0.84f),
                title = { Text("Importing from Spotify", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "• Public Playlists / Albums: Copy any Spotify share URL and paste it cleanly—zero login or API key needed.",
                            fontSize = 13.sp
                        )
                        Text(
                            text = "• Private Liked Songs: Export as .csv (via Exportify / Soundiiz) or request Spotify's YourLibrary.json / Playlist1.json and pick the file.",
                            fontSize = 13.sp
                        )
                        Text(
                            text = "• Full Control: Review every matched song, swap versions if needed, and send tracks straight to Liked Songs, a new playlist, or an existing playlist.",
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
private fun DestinationChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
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
            modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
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
    onToggleSelect: () -> Unit,
    onSwapMatchClick: () -> Unit
) {
    val matched = item.selectedTrack
    val borderColor = when {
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
                    .size(26.dp)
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
                        modifier = Modifier.size(15.dp),
                        strokeWidth = 2.dp,
                        color = SpotifyGreen
                    )
                    MatchConfidence.NOT_FOUND -> Icon(
                        SimpIcons.Close,
                        contentDescription = "Not found",
                        tint = Color(0xFFFF6B6B),
                        modifier = Modifier.size(15.dp)
                    )
                    else -> if (item.isSelected) {
                        Icon(
                            SimpIcons.Check,
                            contentDescription = "Selected",
                            tint = Color.Black,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.width(10.dp))

            // Matched Artwork Thumbnail
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.06f)),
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
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = matched?.title ?: item.source.title,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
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
                if (matched != null && (!matched.title.equals(item.source.title, ignoreCase = true) || item.confidence != MatchConfidence.EXACT)) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Spotify: ${item.source.title}${if (item.source.artist.isNotBlank()) " · ${item.source.artist}" else ""}",
                        color = SpotifyGreen.copy(alpha = 0.78f),
                        fontSize = 10.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(
                onClick = onSwapMatchClick,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = SimpIcons.SwapVert,
                    contentDescription = "Change matched song",
                    tint = Color.White.copy(alpha = 0.65f),
                    modifier = Modifier.size(19.dp)
                )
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

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF141724),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 6.dp)
        ) {
            Text(
                text = "Pick Match for \"${item.source.title}\"",
                color = Color.White,
                fontWeight = FontWeight.Bold,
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
                    itemsIndexed(displayed) { idx, track ->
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
                                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)),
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
