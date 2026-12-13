package com.example.ecodot.ui.screens

import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.palette.graphics.Palette
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.ecodot.data.local.entities.Playlist
import com.example.ecodot.data.local.entities.Track
import com.example.ecodot.ui.components.*
import com.example.ecodot.ui.components.player.PlayerStyleBottomSheet
import com.example.ecodot.ui.theme.*
import com.example.ecodot.ui.viewmodel.MusicViewModel
import com.example.ecodot.util.CustomCover
import com.example.ecodot.util.PlaylistCustomizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistDetailScreen(
    playlist: Playlist,
    viewModel: MusicViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onGoToAlbum: ((Track) -> Unit)? = null,
    onGoToArtist: ((Track) -> Unit)? = null,
    onEqualizerClick: (() -> Unit)? = null,
    onWatchVideo: ((Track) -> Unit)? = null
) {
    val context = LocalContext.current
    val playlistFlow = remember(playlist.id) { viewModel.getPlaylistByIdFlow(playlist.id) }
    val playlistState by playlistFlow.collectAsState(initial = playlist)
    val activePlaylist = playlistState ?: playlist

    val tracksFlow = remember(activePlaylist.id) { viewModel.getTracksInPlaylistFlow(activePlaylist.id) }
    val tracks by tracksFlow.collectAsState(initial = emptyList())
    val downloadedTracks by viewModel.downloadedTracks.collectAsState()
    val downloadedTrackIds by viewModel.downloadedTrackIds.collectAsState()
    val likedTrackIds by viewModel.likedTrackIds.collectAsState()
    val downloadProgressMap by viewModel.downloadProgress.collectAsState()
    val currentTrack by viewModel.currentTrack.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val isVideoMode by viewModel.isVideoMode.collectAsState()
    val sleepTimerRemaining by viewModel.sleepTimerRemaining.collectAsState()
    val playerStyle by viewModel.playerStyle.collectAsState()
    val allPlaylists by viewModel.allPlaylists.collectAsState()
    val tokens = LocalEcoDotThemeTokens.current

    var showEditDialog by remember { mutableStateOf(false) }
    var editName by remember { mutableStateOf(activePlaylist.name) }
    var editDesc by remember { mutableStateOf(activePlaylist.description) }
    var editCoverUrl by remember { mutableStateOf(activePlaylist.coverArtUri ?: "") }
    var editStartColor by remember { mutableStateOf("#FF1DB954") }
    var editEndColor by remember { mutableStateOf("#FF0D2C1D") }
    var editIsPrivate by remember { mutableStateOf(false) }
    var editTags by remember { mutableStateOf("") }
    var editCoverType by remember { mutableStateOf("Gradient") }

    var isEditMode by remember { mutableStateOf(false) }
    var showPlaylistPicker by remember { mutableStateOf<Track?>(null) }
    var optionsMenuTrack by remember { mutableStateOf<Track?>(null) }
    var ringtoneClipperTrack by remember { mutableStateOf<Track?>(null) }
    var showPlayerStyleSheet by remember { mutableStateOf(false) }
    var showPlaylistOptionsSheet by remember { mutableStateOf(false) }
    var showDeletePlaylistConfirm by remember { mutableStateOf(false) }

    var localTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var draggingIndex by remember { mutableStateOf<Int?>(null) }
    var dragOffset by remember { mutableStateOf(0f) }

    val isDownloadsPlaylistPreview = activePlaylist.name.equals("Downloads", ignoreCase = true)
    val effectiveTracks = if (isDownloadsPlaylistPreview) downloadedTracks else tracks

    LaunchedEffect(effectiveTracks) {
        if (draggingIndex == null) {
            localTracks = effectiveTracks
        }
    }

    // Dismiss active overlays/dialogs or reorder mode on system back press before closing the playlist
    BackHandler(
        enabled = isEditMode || showEditDialog || showPlaylistPicker != null ||
            optionsMenuTrack != null || ringtoneClipperTrack != null ||
            showPlayerStyleSheet || showPlaylistOptionsSheet || showDeletePlaylistConfirm
    ) {
        when {
            showDeletePlaylistConfirm -> showDeletePlaylistConfirm = false
            ringtoneClipperTrack != null -> ringtoneClipperTrack = null
            showPlayerStyleSheet -> showPlayerStyleSheet = false
            optionsMenuTrack != null -> optionsMenuTrack = null
            showPlaylistPicker != null -> showPlaylistPicker = null
            showPlaylistOptionsSheet -> showPlaylistOptionsSheet = false
            showEditDialog -> showEditDialog = false
            isEditMode -> isEditMode = false
        }
    }

    // Launcher for selecting an image from the gallery
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val localPath = copyUriToInternalStorage(context, uri)
            if (localPath != null) {
                editCoverUrl = localPath
            }
        }
    }

    // Keep state values in sync when dialog opens
    LaunchedEffect(showEditDialog) {
        if (showEditDialog) {
            editName = activePlaylist.name
            editDesc = activePlaylist.description
            val custom = PlaylistCustomizer.parseCustomCover(activePlaylist.coverArtUri)
            if (custom != null) {
                editCoverType = "Gradient"
                editStartColor = custom.startColor
                editEndColor = custom.endColor
                editIsPrivate = custom.isPrivate
                editTags = custom.tags.joinToString(", ")
                editCoverUrl = ""
            } else {
                editCoverType = if (activePlaylist.coverArtUri.isNullOrEmpty()) "Gradient" else "Image"
                editCoverUrl = activePlaylist.coverArtUri ?: ""
                editStartColor = "#FF1DB954"
                editEndColor = "#FF0D2C1D"
                editIsPrivate = false
                editTags = ""
            }
        }
    }

    // Edit Details dialog
    if (showEditDialog) {
        val colorOptions = listOf(
            Pair("#FF1DB954", "#FF0D2C1D"), // Spotify Green
            Pair("#FFF857A6", "#FFFF5858"), // Sunset Pink
            Pair("#FF4FACFE", "#FF00F2FE"), // Neon Blue
            Pair("#FFFF416C", "#FFFF4B2B"), // Red Orange
            Pair("#FF7F00FF", "#FFE100FF"), // Midnight Violet
            Pair("#FF3A7BD5", "#FF3A6073")  // Slate Blue
        )

        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            containerColor = tokens.surfaceElevated,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    "Edit Playlist Details",
                    color = tokens.textPrimary,
                    fontFamily = poppinsFamily,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = editName,
                        onValueChange = { editName = it },
                        singleLine = true,
                        label = { Text("Playlist Name", color = tokens.textSecondary) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = tokens.textPrimary,
                            unfocusedTextColor = tokens.textPrimary,
                            focusedBorderColor = tokens.accent,
                            unfocusedBorderColor = tokens.borderSubtle
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = editDesc,
                        onValueChange = { editDesc = it },
                        singleLine = false,
                        maxLines = 3,
                        label = { Text("Description", color = tokens.textSecondary) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = tokens.textPrimary,
                            unfocusedTextColor = tokens.textPrimary,
                            focusedBorderColor = tokens.accent,
                            unfocusedBorderColor = tokens.borderSubtle
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Cover Type selector (Gradient vs Image)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        FilterChip(
                            selected = editCoverType == "Gradient",
                            onClick = { editCoverType = "Gradient" },
                            label = { Text("Gradient Theme", color = if (editCoverType == "Gradient") tokens.onAccent else tokens.textPrimary) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = tokens.accent)
                        )
                        FilterChip(
                            selected = editCoverType == "Image",
                            onClick = { editCoverType = "Image" },
                            label = { Text("Image Cover", color = if (editCoverType == "Image") tokens.onAccent else tokens.textPrimary) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = tokens.accent)
                        )
                    }

                    if (editCoverType == "Gradient") {
                        // Predefined gradient theme row
                        Text("Theme Color", color = tokens.textSecondary, style = MaterialTheme.typography.bodySmall)
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(colorOptions) { (startColor, endColor) ->
                                val startParsed = PlaylistCustomizer.parseColorSafe(startColor, Color.Gray)
                                val endParsed = PlaylistCustomizer.parseColorSafe(endColor, Color.Black)
                                val isSelected = editStartColor == startColor && editEndColor == endColor
                                
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(startParsed, endParsed)))
                                        .border(
                                            width = if (isSelected) 2.dp else 0.dp,
                                            color = if (isSelected) tokens.textPrimary else Color.Transparent,
                                            shape = CircleShape
                                        )
                                        .clickable {
                                            editStartColor = startColor
                                            editEndColor = endColor
                                        }
                                )
                            }
                        }

                        // Privacy toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Private Playlist", color = tokens.textPrimary, style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = editIsPrivate,
                                onCheckedChange = { editIsPrivate = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = tokens.onAccent,
                                    checkedTrackColor = tokens.accent,
                                    uncheckedThumbColor = tokens.textSecondary,
                                    uncheckedTrackColor = tokens.surfaceHighest
                                )
                            )
                        }

                        // Tags text input
                        OutlinedTextField(
                            value = editTags,
                            onValueChange = { editTags = it },
                            label = { Text("Tags (comma separated)", color = tokens.textSecondary) },
                            singleLine = true,
                            placeholder = { Text("chill, workout, focus", color = tokens.textMuted) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = tokens.textPrimary,
                                unfocusedTextColor = tokens.textPrimary,
                                focusedBorderColor = tokens.accent,
                                unfocusedBorderColor = tokens.borderSubtle
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        // Image Cover Inputs
                        OutlinedTextField(
                            value = editCoverUrl,
                            onValueChange = { editCoverUrl = it },
                            singleLine = true,
                            label = { Text("Cover Image URL / Path", color = tokens.textSecondary) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = tokens.textPrimary,
                                unfocusedTextColor = tokens.textPrimary,
                                focusedBorderColor = tokens.accent,
                                unfocusedBorderColor = tokens.borderSubtle
                            ),
                            placeholder = { Text("https://example.com/image.jpg", color = tokens.textMuted) },
                            modifier = Modifier.fillMaxWidth()
                        )

                        Button(
                            onClick = { galleryLauncher.launch("image/*") },
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.surfaceHighest),
                            shape = RoundedCornerShape(10.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, tokens.borderSubtle),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(SimpIcons.Image, contentDescription = null, tint = tokens.textPrimary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Choose from Gallery", color = tokens.textPrimary, fontWeight = FontWeight.Medium)
                        }

                        val songArts = tracks.mapNotNull { it.albumArtUri }.distinct()
                        if (songArts.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "Or tap a song cover to use it:",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tokens.textSecondary
                                )
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    items(songArts) { artUrl ->
                                        AsyncImage(
                                            model = artUrl,
                                            contentDescription = null,
                                            modifier = Modifier
                                                .size(50.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(tokens.surface)
                                                .animatedClickable {
                                                    editCoverUrl = artUrl
                                                },
                                            contentScale = ContentScale.Crop
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (editName.isNotBlank()) {
                        val finalCover = if (editCoverType == "Gradient") {
                            val tagsList = editTags.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                            val customCoverObj = CustomCover(
                                startColor = editStartColor,
                                endColor = editEndColor,
                                isPrivate = editIsPrivate,
                                tags = tagsList
                            )
                            PlaylistCustomizer.serializeCustomCover(customCoverObj)
                        } else {
                            if (editCoverUrl.isBlank()) null else editCoverUrl.trim()
                        }

                        viewModel.updatePlaylistDetails(
                            playlist = activePlaylist,
                            name = editName.trim(),
                            description = editDesc.trim(),
                            coverArtUri = finalCover
                        )
                        showEditDialog = false
                    }
                }) { Text("Save", color = tokens.accent, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) {
                    Text("Cancel", color = tokens.textSecondary)
                }
            }
        )
    }

    val density = LocalDensity.current
    val itemHeightPx = remember(density) { with(density) { 68.dp.toPx() } }
    val listState = rememberLazyListState()

    val isLikedSongs = activePlaylist.name.equals("Liked Songs", ignoreCase = true)
    val isDownloadsPlaylist = activePlaylist.name.equals("Downloads", ignoreCase = true)
    val isSystemPlaylist = isLikedSongs || isDownloadsPlaylist
    val customCover = remember(activePlaylist.coverArtUri) {
        PlaylistCustomizer.parseCustomCover(activePlaylist.coverArtUri)
    }
    // Use Spotify's signature purple heart cover for Liked Songs unless user picked a local/custom cover
    val useLikedSongsSignatureArt = isLikedSongs && customCover == null &&
        (activePlaylist.coverArtUri.isNullOrEmpty() || activePlaylist.coverArtUri.startsWith("http"))

    val paletteImageSource = remember(activePlaylist.coverArtUri, localTracks, useLikedSongsSignatureArt) {
        when {
            customCover != null -> null
            useLikedSongsSignatureArt -> null
            !activePlaylist.coverArtUri.isNullOrEmpty() -> activePlaylist.coverArtUri
            else -> localTracks.firstOrNull { !it.albumArtUri.isNullOrBlank() }?.albumArtUri
        }
    }

    val defaultAccentColor = remember(activePlaylist.name, customCover) {
        when {
            customCover != null -> PlaylistCustomizer.parseColorSafe(customCover.startColor, Color(0xFF282E3D))
            isLikedSongs -> Color(0xFF4B2CE0)
            isDownloadsPlaylist -> Color(0xFF145C46)
            else -> Color(0xFF272D3C)
        }
    }

    var extractedHeaderColor by remember(activePlaylist.id) { mutableStateOf(defaultAccentColor) }

    LaunchedEffect(paletteImageSource, defaultAccentColor) {
        if (paletteImageSource == null) {
            extractedHeaderColor = defaultAccentColor
            return@LaunchedEffect
        }
        val colorFromArt = withContext(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(paletteImageSource)
                    .size(128, 128)
                    .allowHardware(false)
                    .build()
                val result = context.imageLoader.execute(request) as? SuccessResult
                val bitmap = (result?.drawable as? BitmapDrawable)?.bitmap ?: return@runCatching null
                val palette = Palette.from(bitmap).generate()
                val rgb = palette.darkVibrantSwatch?.rgb
                    ?: palette.vibrantSwatch?.rgb
                    ?: palette.dominantSwatch?.rgb
                    ?: palette.mutedSwatch?.rgb
                rgb?.let { Color(it) }
            }.getOrNull()
        }
        extractedHeaderColor = colorFromArt ?: defaultAccentColor
    }

    val headerAccentColor by animateColorAsState(
        targetValue = extractedHeaderColor,
        animationSpec = tween(durationMillis = 450),
        label = "playlist_header_accent"
    )

    val topBarProgress by remember {
        derivedStateOf {
            when {
                listState.firstVisibleItemIndex > 0 -> 1f
                else -> (listState.firstVisibleItemScrollOffset / 520f).coerceIn(0f, 1f)
            }
        }
    }

    val accentTint = tokens.accent
    val onAccentTint = tokens.onAccent
    val baseBackground = tokens.background
    val downloadableTracks = remember(localTracks, downloadedTrackIds) {
        localTracks.filter { it.isYouTube || it.id in downloadedTrackIds }
    }
    val downloadedIdSet = downloadedTrackIds
    val allDownloaded = downloadableTracks.isNotEmpty() && downloadableTracks.all { it.id in downloadedIdSet }
    val anyDownloading = localTracks.any { it.id in downloadProgressMap }
    val totalDurationMs = remember(localTracks) { localTracks.sumOf { it.duration.coerceAtLeast(0L) } }
    val isThisPlaylistActive = currentTrack != null && localTracks.any { it.id == currentTrack?.id }

    val bottomPad = LocalBottomContentPadding.current
    val windowInfo = LocalWindowInfo.current
    val isTwoPane = windowInfo.playerLayoutMode == PlayerLayoutMode.SIDE_BY_SIDE

    val renderPlaylistHero: @Composable (Dp) -> Unit = { coverSize ->
        Column(modifier = Modifier.fillMaxWidth()) {
            // Centered square playlist artwork
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = if (isTwoPane) 12.dp else 22.dp),
                contentAlignment = Alignment.Center
            ) {
                val coverShape = RoundedCornerShape(8.dp)
                val coverModifier = Modifier
                    .size(coverSize)
                    .shadow(elevation = 24.dp, shape = coverShape, clip = false)
                    .clip(coverShape)

                when {
                    useLikedSongsSignatureArt -> {
                        Box(
                            modifier = coverModifier.background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        Color(0xFF450AF5),
                                        Color(0xFF7B6DF6),
                                        Color(0xFFC4EFD9)
                                    )
                                )
                            ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = SimpIcons.Favorite,
                                contentDescription = "Liked Songs",
                                tint = Color.White,
                                modifier = Modifier.size((coverSize.value * 0.36f).coerceIn(32f, 78f).dp)
                            )
                        }
                    }
                    isDownloadsPlaylist && activePlaylist.coverArtUri.isNullOrEmpty() && localTracks.isEmpty() -> {
                        Box(
                            modifier = coverModifier.background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        Color(0xFF0F7A5A),
                                        Color(0xFF0B3A2C)
                                    )
                                )
                            ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = SimpIcons.DownloadDone,
                                contentDescription = "Downloads",
                                tint = Color.White,
                                modifier = Modifier.size((coverSize.value * 0.34f).coerceIn(30f, 70f).dp)
                            )
                        }
                    }
                    else -> {
                        PlaylistMosaicThumbnail(
                            playlist = activePlaylist,
                            tracks = localTracks,
                            modifier = coverModifier,
                            shape = coverShape,
                            iconSize = (coverSize.value * 0.32f).coerceIn(28f, 68f).dp
                        )
                    }
                }
            }

            // Title, description, creator & duration metadata
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isTwoPane) 8.dp else 20.dp),
                verticalArrangement = Arrangement.spacedBy(if (isTwoPane) 4.dp else 6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = activePlaylist.name,
                        color = tokens.textPrimary,
                        fontFamily = poppinsFamily,
                        fontSize = if (isTwoPane) 20.sp else 24.sp,
                        lineHeight = if (isTwoPane) 24.sp else 29.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.4).sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (customCover?.isPrivate == true) {
                        Icon(
                            SimpIcons.Lock,
                            contentDescription = "Private",
                            tint = tokens.textMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                if (activePlaylist.description.isNotBlank()) {
                    Text(
                        text = activePlaylist.description,
                        color = tokens.textSecondary,
                        fontFamily = InterFontFamily,
                        fontSize = 13.sp,
                        lineHeight = 17.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (customCover != null && customCover.tags.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        items(customCover.tags) { tag ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.White.copy(alpha = 0.12f))
                                    .border(0.6.dp, tokens.borderSubtle, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = tag,
                                    fontFamily = InterFontFamily,
                                    fontSize = 11.sp,
                                    color = tokens.textPrimary.copy(alpha = 0.88f),
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                // Creator line + count + total runtime
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(accentTint, tokens.secondaryAccent)
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = SimpIcons.GraphicEq,
                            contentDescription = null,
                            tint = onAccentTint,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    val countLabel = "${localTracks.size} ${if (localTracks.size == 1) "song" else "songs"}"
                    val durationSuffix = formatPlaylistDuration(totalDurationMs)?.let { " · $it" } ?: ""
                    Text(
                        text = "EcoDot",
                        color = tokens.textPrimary,
                        fontFamily = InterFontFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = " · $countLabel$durationSuffix",
                        color = tokens.textSecondary,
                        fontFamily = InterFontFamily,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Normal
                    )
                }
            }

            // Action Controls Row: Left icons + Right Shuffle & Accent Play FAB
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = if (isTwoPane) 0.dp else 10.dp,
                        end = if (isTwoPane) 4.dp else 20.dp,
                        top = if (isTwoPane) 8.dp else 12.dp,
                        bottom = 4.dp
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (downloadableTracks.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            downloadableTracks
                                .filter { it.id !in downloadedIdSet && it.id !in downloadProgressMap }
                                .forEach { viewModel.downloadTrack(it) }
                        }
                    ) {
                        when {
                            anyDownloading -> {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    color = accentTint,
                                    strokeWidth = 2.dp,
                                    trackColor = Color.White.copy(alpha = 0.16f)
                                )
                            }
                            allDownloaded -> {
                                Icon(
                                    imageVector = SimpIcons.DownloadForOffline,
                                    contentDescription = "All songs downloaded",
                                    tint = accentTint,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            else -> {
                                Icon(
                                    imageVector = SimpIcons.DownloadForOffline,
                                    contentDescription = "Download playlist",
                                    tint = tokens.textSecondary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }
                }

                if (localTracks.size > 1) {
                    IconButton(onClick = { isEditMode = !isEditMode }) {
                        Icon(
                            imageVector = if (isEditMode) SimpIcons.Check else SimpIcons.SwapVert,
                            contentDescription = if (isEditMode) "Done reordering" else "Reorder tracks",
                            tint = if (isEditMode) accentTint else tokens.textSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                IconButton(onClick = { showPlaylistOptionsSheet = true }) {
                    Icon(
                        imageVector = SimpIcons.MoreVert,
                        contentDescription = "Playlist options",
                        tint = tokens.textSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                if (localTracks.isNotEmpty()) {
                    IconButton(onClick = { viewModel.shufflePlaylist(activePlaylist) }) {
                        Icon(
                            imageVector = SimpIcons.Shuffle,
                            contentDescription = "Shuffle",
                            tint = tokens.textPrimary.copy(alpha = 0.85f),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        onClick = {
                            if (isThisPlaylistActive && isPlaying) {
                                viewModel.togglePlayback()
                            } else {
                                viewModel.playPlaylist(activePlaylist)
                            }
                        },
                        shape = CircleShape,
                        color = accentTint,
                        modifier = Modifier.size(if (isTwoPane) 46.dp else 54.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Icon(
                                imageVector = if (isThisPlaylistActive && isPlaying) SimpIcons.Pause else SimpIcons.PlayArrow,
                                contentDescription = if (isThisPlaylistActive && isPlaying) "Pause" else "Play",
                                tint = onAccentTint,
                                modifier = Modifier.size(if (isTwoPane) 28.dp else 32.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    val renderPlaylistTrackRows: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {
        if (isEditMode && localTracks.size > 1) {
            item(key = "reorder_hint") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(tokens.surfaceElevated)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Drag handles to reorder tracks",
                        color = tokens.textSecondary,
                        fontFamily = InterFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Normal
                    )
                    Text(
                        text = "Done",
                        color = accentTint,
                        fontFamily = InterFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { isEditMode = false }
                    )
                }
            }
        }

        // Track list
        if (localTracks.isEmpty()) {
            item(key = "empty_playlist") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 32.dp, vertical = 56.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = SimpIcons.MusicNote,
                            contentDescription = null,
                            tint = tokens.textMuted.copy(alpha = 0.45f),
                            modifier = Modifier.size(56.dp)
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = "This playlist is empty",
                            color = tokens.textPrimary,
                            fontFamily = poppinsFamily,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Add songs from Search, Home, or any player menu.",
                            color = tokens.textSecondary,
                            fontFamily = InterFontFamily,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        } else {
            itemsIndexed(items = localTracks, key = { _, t -> t.id }) { index, track ->
                val isDragging = index == draggingIndex
                PlaylistTrackItem(
                    track = track,
                    isPlaying = currentTrack?.id == track.id,
                    isDownloaded = track.id in downloadedIdSet,
                    downloadProgress = downloadProgressMap[track.id],
                    isEditMode = isEditMode,
                    onPlay = { viewModel.playTracks(localTracks, index) },
                    onAddToQueue = { viewModel.addToQueue(track) },
                    onMoreClick = { optionsMenuTrack = track },
                    onDragStart = {
                        draggingIndex = index
                        dragOffset = 0f
                    },
                    onDrag = { deltaY ->
                        dragOffset += deltaY
                        val fromIndex = draggingIndex
                        if (fromIndex != null) {
                            if (dragOffset > itemHeightPx / 2f && fromIndex < localTracks.size - 1) {
                                val targetIndex = fromIndex + 1
                                val list = localTracks.toMutableList()
                                java.util.Collections.swap(list, fromIndex, targetIndex)
                                localTracks = list
                                draggingIndex = targetIndex
                                dragOffset -= itemHeightPx
                            } else if (dragOffset < -itemHeightPx / 2f && fromIndex > 0) {
                                val targetIndex = fromIndex - 1
                                val list = localTracks.toMutableList()
                                java.util.Collections.swap(list, fromIndex, targetIndex)
                                localTracks = list
                                draggingIndex = targetIndex
                                dragOffset += itemHeightPx
                            }
                        }
                    },
                    onDragEnd = {
                        val finalIndex = draggingIndex
                        if (finalIndex != null) {
                            viewModel.savePlaylistTrackOrder(activePlaylist.id, localTracks.map { it.id })
                        }
                        draggingIndex = null
                        dragOffset = 0f
                    },
                    modifier = Modifier
                        .graphicsLayer {
                            if (isDragging) {
                                translationY = dragOffset
                                shadowElevation = 8.dp.toPx()
                                scaleX = 1.03f
                                scaleY = 1.03f
                            }
                        }
                        .zIndex(if (isDragging) 10f else 1f)
                        .then(if (isDragging) Modifier else Modifier.animateItem())
                )
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(baseBackground)
    ) {
        EcoDotAmbientBackdrop(
            isPlaying = tokens.isPlaying,
            coolColorOverride = headerAccentColor,
            drawBaseBackground = false,
            topIntensity = 0.85f
        )
        if (isTwoPane) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(240.dp)
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to headerAccentColor.copy(alpha = 0.52f),
                                0.55f to headerAccentColor.copy(alpha = 0.18f),
                                1.0f to Color.Transparent
                            )
                        )
                    )
            )
            AdaptiveCenteredBox(
                maxWidth = 1120.dp,
                modifier = Modifier.fillMaxSize()
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .displayCutoutPadding()
                ) {
                    val coverSize = minOf(
                        (maxHeight.value - 205f).coerceAtLeast(88f),
                        maxWidth.value * 0.22f,
                        184f
                    ).coerceIn(88f, 184f).dp

                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .padding(top = 50.dp, start = 14.dp, end = 14.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(0.43f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState())
                                .padding(bottom = bottomPad)
                        ) {
                            renderPlaylistHero(coverSize)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .weight(0.57f)
                                .fillMaxHeight(),
                            contentPadding = PaddingValues(top = 4.dp, bottom = bottomPad),
                            content = renderPlaylistTrackRows
                        )
                    }
                }
            }
        } else {
            AdaptiveCenteredBox(
                maxWidth = 900.dp,
                modifier = Modifier.fillMaxSize()
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .displayCutoutPadding(),
                    contentPadding = PaddingValues(bottom = bottomPad)
                ) {
                    item(key = "spotify_playlist_header") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        colorStops = arrayOf(
                                            0.0f to headerAccentColor.copy(alpha = 0.68f),
                                            0.52f to headerAccentColor.copy(alpha = 0.28f),
                                            0.86f to headerAccentColor.copy(alpha = 0.08f),
                                            1.0f to Color.Transparent
                                        )
                                    )
                                )
                                .statusBarsPadding()
                                .padding(top = 52.dp, bottom = 8.dp)
                        ) {
                            renderPlaylistHero(212.dp)
                        }
                    }

                    renderPlaylistTrackRows()
                }
            }
        }

        // Floating sticky header bar with scroll-linked background & title fade
        val barTitleAlpha = if (isTwoPane) 1f else ((topBarProgress - 0.55f) / 0.45f).coerceIn(0f, 1f)
        val barBgColor = Color(
            red = (headerAccentColor.red * 0.28f + baseBackground.red * 0.72f),
            green = (headerAccentColor.green * 0.28f + baseBackground.green * 0.72f),
            blue = (headerAccentColor.blue * 0.28f + baseBackground.blue * 0.72f),
            alpha = if (isTwoPane) 0.72f else (topBarProgress * 0.96f).coerceIn(0f, 0.96f)
        )
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = if (isTwoPane) 1120.dp else 900.dp)
                .fillMaxWidth()
                .background(barBgColor)
                .displayCutoutPadding()
                .statusBarsPadding()
                .height(54.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                if (isEditMode) isEditMode = false else onBack()
            }) {
                Icon(
                    imageVector = SimpIcons.ArrowBack,
                    contentDescription = "Back",
                    tint = tokens.textPrimary
                )
            }
            Text(
                text = activePlaylist.name,
                color = tokens.textPrimary,
                fontFamily = poppinsFamily,
                fontSize = 16.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp)
                    .graphicsLayer { alpha = barTitleAlpha }
            )
            if (isEditMode) {
                TextButton(onClick = { isEditMode = false }) {
                    Text("Done", color = accentTint, fontWeight = FontWeight.SemiBold)
                }
            } else {
                IconButton(onClick = { showEditDialog = true }) {
                    Icon(
                        imageVector = SimpIcons.Edit,
                        contentDescription = "Edit playlist",
                        tint = tokens.textPrimary.copy(alpha = 0.85f),
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
        }
    }

    // Full scrollable TrackOptionsBottomSheet for every track 3-dots tap
    optionsMenuTrack?.let { track ->
        val trackIndex = remember(localTracks, track.id) { localTracks.indexOfFirst { it.id == track.id }.coerceAtLeast(0) }
        val isDownloaded = track.id in downloadedIdSet
        val downloadProgress = downloadProgressMap[track.id]
        val isLiked = track.id in likedTrackIds
        val isActiveTrack = currentTrack?.id == track.id
        val trackInVideoMode = isActiveTrack && (isVideoMode || viewModel.isTrackVideo(track))
        val isInQueue = viewModel.playbackQueue.collectAsState().value.any { it.id == track.id }

        TrackOptionsBottomSheet(
            track = track,
            onDismiss = { optionsMenuTrack = null },
            onPlayNow = { viewModel.playTracks(localTracks, trackIndex) },
            onPlayNext = { viewModel.playNext(track) },
            onAddToQueue = { viewModel.addToQueue(track) },
            onRemoveFromQueue = if (isInQueue) { { viewModel.removeTrackFromQueue(track) } } else null,
            onGoToAlbum = {
                optionsMenuTrack = null
                onGoToAlbum?.invoke(track) ?: run {
                    if (track.album.isNotBlank()) {
                        viewModel.performSearch(track.album)
                    }
                }
            },
            onGoToArtist = {
                optionsMenuTrack = null
                onGoToArtist?.invoke(track) ?: run {
                    if (track.artist.isNotBlank()) {
                        viewModel.performSearch(track.artist)
                    }
                }
            },
            isDownloaded = isDownloaded,
            downloadProgress = downloadProgress,
            onDownload = { viewModel.downloadTrack(track) },
            onDeleteDownload = { viewModel.deleteDownload(track) },
            isLiked = isLiked,
            onLikeToggle = { viewModel.toggleTrackLike(track) },
            onAddToPlaylist = {
                optionsMenuTrack = null
                showPlaylistPicker = track
            },
            onRemoveFromPlaylist = if (!isDownloadsPlaylist) {
                {
                    if (isLikedSongs) {
                        viewModel.toggleTrackLike(track)
                    } else {
                        viewModel.removeTrackFromPlaylist(activePlaylist.id, track.id)
                    }
                }
            } else null,
            onSetSleepTimer = { viewModel.setSleepTimer(it) },
            onSetSleepTimerAtEndOfTrack = { viewModel.setSleepTimerAtEndOfTrack() },
            onCancelSleepTimer = { viewModel.cancelSleepTimer() },
            sleepTimerRemaining = sleepTimerRemaining,
            isVideoMode = trackInVideoMode,
            onSwitchPlayerStyle = { showPlayerStyleSheet = true },
            onEqualizerClick = onEqualizerClick,
            onSetAsRingtone = { ringtoneClipperTrack = track }
        )
    }

    // Playlist Options Bottom Sheet
    if (showPlaylistOptionsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showPlaylistOptionsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = tokens.surfaceElevated,
            contentColor = tokens.textPrimary,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            dragHandle = { BottomSheetDefaults.DragHandle(color = tokens.borderStrong) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = activePlaylist.name,
                    color = tokens.textPrimary,
                    fontFamily = poppinsFamily,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                )
                HorizontalDivider(color = tokens.borderSubtle, modifier = Modifier.padding(vertical = 6.dp))

                PlaylistSheetActionItem(
                    icon = SimpIcons.QueuePlayNext,
                    label = "Play Next"
                ) {
                    viewModel.playPlaylistNext(activePlaylist)
                    showPlaylistOptionsSheet = false
                }
                PlaylistSheetActionItem(
                    icon = SimpIcons.QueueMusic,
                    label = "Add Playlist to Queue"
                ) {
                    viewModel.addPlaylistToQueue(activePlaylist)
                    showPlaylistOptionsSheet = false
                }
                if (localTracks.size > 1) {
                    PlaylistSheetActionItem(
                        icon = SimpIcons.SwapVert,
                        label = if (isEditMode) "Finish Reordering" else "Reorder Tracks"
                    ) {
                        isEditMode = !isEditMode
                        showPlaylistOptionsSheet = false
                    }
                }
                PlaylistSheetActionItem(
                    icon = SimpIcons.Edit,
                    label = "Edit Playlist Details"
                ) {
                    showPlaylistOptionsSheet = false
                    showEditDialog = true
                }
                if (!isSystemPlaylist) {
                    PlaylistSheetActionItem(
                        icon = SimpIcons.DeleteOutline,
                        label = "Delete Playlist",
                        tint = Color(0xFFFF6B6B)
                    ) {
                        showPlaylistOptionsSheet = false
                        showDeletePlaylistConfirm = true
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showDeletePlaylistConfirm) {
        AlertDialog(
            onDismissRequest = { showDeletePlaylistConfirm = false },
            containerColor = tokens.surfaceElevated,
            title = { Text("Delete playlist?", color = tokens.textPrimary, fontFamily = poppinsFamily, fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    text = "Are you sure you want to delete \"${activePlaylist.name}\"?",
                    color = tokens.textSecondary,
                    fontFamily = InterFontFamily
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeletePlaylistConfirm = false
                        viewModel.deletePlaylist(activePlaylist)
                        onBack()
                    }
                ) {
                    Text("Delete", color = Color(0xFFFF6B6B), fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeletePlaylistConfirm = false }) {
                    Text("Cancel", color = tokens.textSecondary)
                }
            }
        )
    }

    showPlaylistPicker?.let { track ->
        AddToPlaylistDialog(
            track = track,
            playlists = allPlaylists,
            onDismiss = { showPlaylistPicker = null },
            onPlaylistSelected = { selectedPlaylist ->
                viewModel.addTrackToPlaylist(selectedPlaylist.id, track)
                showPlaylistPicker = null
            },
            onCreatePlaylist = { name ->
                viewModel.createPlaylist(name)
            }
        )
    }

    ringtoneClipperTrack?.let { track ->
        RingtoneClipperBottomSheet(
            track = track,
            viewModel = viewModel,
            onDismiss = { ringtoneClipperTrack = null }
        )
    }

    if (showPlayerStyleSheet) {
        PlayerStyleBottomSheet(
            currentStyle = playerStyle,
            accentColor = tokens.accent,
            onStyleSelected = { viewModel.setPlayerStyle(it) },
            onDismiss = { showPlayerStyleSheet = false }
        )
    }
}

@Composable
private fun PlaylistSheetActionItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = LocalEcoDotThemeTokens.current.textPrimary,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Text(text = label, color = tint, fontFamily = InterFontFamily, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

private fun formatPlaylistDuration(totalMs: Long): String? {
    if (totalMs <= 0L) return null
    val totalMinutes = (totalMs / 60_000L).toInt().coerceAtLeast(1)
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (hours > 0) "${hours}h ${minutes}m" else "${minutes} min"
}

@Composable
private fun PlaylistTrackItem(
    track: Track,
    isPlaying: Boolean = false,
    isDownloaded: Boolean = false,
    downloadProgress: Float? = null,
    isEditMode: Boolean = false,
    onPlay: () -> Unit,
    onAddToQueue: () -> Unit,
    onMoreClick: () -> Unit,
    onDragStart: () -> Unit = {},
    onDrag: (Float) -> Unit = {},
    onDragEnd: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val tokens = LocalEcoDotThemeTokens.current
    val accentTint = tokens.accent

    SwipeToQueueBox(
        onAddToQueue = onAddToQueue,
        enabled = !isEditMode
    ) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .animatedClickable(onClick = onPlay)
                .padding(start = 18.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(track.albumArtUri)
                    .size(160, 160)
                    .crossfade(160)
                    .build(),
                contentDescription = track.title,
                modifier = Modifier
                    .size(50.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(tokens.surfaceElevated),
                contentScale = ContentScale.Crop
            )

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isPlaying) {
                        PlayingIndicator(color = accentTint)
                    }
                    Text(
                        text = track.title,
                        color = if (isPlaying) accentTint else tokens.textPrimary,
                        fontFamily = InterFontFamily,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                Spacer(Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (downloadProgress != null) {
                        CircularProgressIndicator(
                            progress = { downloadProgress },
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .size(13.dp),
                            color = accentTint,
                            strokeWidth = 1.8.dp,
                            trackColor = Color.White.copy(alpha = 0.14f)
                        )
                    } else if (isDownloaded) {
                        Icon(
                            imageVector = SimpIcons.DownloadForOffline,
                            contentDescription = "Downloaded",
                            tint = accentTint,
                            modifier = Modifier
                                .padding(end = 5.dp)
                                .size(14.dp)
                        )
                    }
                    if (track.isExplicit || track.title.contains("explicit", true) || track.album.contains("explicit", true)) {
                        ExplicitBadge(modifier = Modifier.padding(end = 5.dp))
                    }
                    Text(
                        text = track.artist,
                        color = tokens.textSecondary,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (isEditMode) {
                Icon(
                    imageVector = SimpIcons.DragIndicator,
                    contentDescription = "Drag to reorder",
                    tint = tokens.textSecondary,
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .size(26.dp)
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { onDragStart() },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    onDrag(dragAmount.y)
                                },
                                onDragEnd = { onDragEnd() },
                                onDragCancel = { onDragEnd() }
                            )
                        }
                )
            } else {
                IconButton(onClick = onMoreClick) {
                    Icon(
                        imageVector = SimpIcons.MoreVert,
                        contentDescription = "Track options",
                        tint = tokens.textMuted
                    )
                }
            }
        }
    }
}

// Helper to copy selected Gallery photo URIs to app private storage
private fun copyUriToInternalStorage(context: android.content.Context, uri: android.net.Uri): String? {
    return try {
        val inputStream = context.contentResolver.openInputStream(uri) ?: return null
        val fileName = "playlist_cover_${System.currentTimeMillis()}.jpg"
        val file = java.io.File(context.filesDir, fileName)
        val outputStream = java.io.FileOutputStream(file)
        inputStream.use { input ->
            outputStream.use { output ->
                input.copyTo(output)
            }
        }
        file.absolutePath
    } catch (e: Exception) {
        e.printStackTrace()
        null
    }
}
