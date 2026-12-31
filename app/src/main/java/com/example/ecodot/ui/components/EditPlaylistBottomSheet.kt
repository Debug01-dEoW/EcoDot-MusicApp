package com.example.ecodot.ui.components

import android.net.Uri
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.ecodot.data.local.entities.Playlist
import com.example.ecodot.data.local.entities.Track
import com.example.ecodot.ui.theme.Check
import com.example.ecodot.ui.theme.Close
import com.example.ecodot.ui.theme.Crop
import com.example.ecodot.ui.theme.DownloadDone
import com.example.ecodot.ui.theme.Favorite
import com.example.ecodot.ui.theme.Image
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import com.example.ecodot.ui.theme.MusicNote
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.theme.poppinsFamily
import com.example.ecodot.util.CustomCover
import com.example.ecodot.util.PlaylistCustomizer
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditPlaylistBottomSheet(
    playlist: Playlist,
    tracks: List<Track> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (name: String, description: String, coverArtUri: String?) -> Unit
) {
    val tokens = LocalEcoDotThemeTokens.current
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    val isLikedSongs = playlist.name.equals("Liked Songs", ignoreCase = true)
    val isDownloads = playlist.name.equals("Downloads", ignoreCase = true)
    val isSystemPlaylist = isLikedSongs || isDownloads

    val existingCustom = remember(playlist.coverArtUri) {
        PlaylistCustomizer.parseCustomCover(playlist.coverArtUri)
    }
    val existingPhoto = remember(playlist.coverArtUri) {
        PlaylistCustomizer.resolveCoverImageModel(playlist.coverArtUri)
    }
    val gradientPresets = PlaylistCustomizer.gradientPresets

    var name by remember(playlist.id) { mutableStateOf(playlist.name) }
    var description by remember(playlist.id) { mutableStateOf(playlist.description) }
    var photoUri by remember(playlist.id) { mutableStateOf(existingPhoto) }
    var isPrivate by remember(playlist.id) { mutableStateOf(existingCustom?.isPrivate ?: false) }
    var tagsText by remember(playlist.id) { mutableStateOf(existingCustom?.tags?.joinToString(", ") ?: "") }
    var pendingAdjustSource by remember { mutableStateOf<String?>(null) }

    var coverMode by remember(playlist.id) {
        mutableStateOf(
            when {
                existingCustom != null -> "Gradient"
                existingPhoto != null -> "Photo"
                else -> "Default"
            }
        )
    }
    var selectedPresetIndex by remember(playlist.id) {
        val idx = gradientPresets.indexOfFirst {
            it.first.equals(existingCustom?.startColor, ignoreCase = true)
        }
        mutableStateOf(if (idx >= 0) idx else 0)
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            pendingAdjustSource = uri.toString()
        }
    }

    pendingAdjustSource?.let { source ->
        CoverPhotoAdjustDialog(
            sourceModel = source,
            onDismiss = { pendingAdjustSource = null },
            onApply = { savedFileUri ->
                photoUri = savedFileUri
                coverMode = "Photo"
                pendingAdjustSource = null
            }
        )
    }

    val songArts = remember(tracks) {
        tracks.mapNotNull { it.albumArtUri?.takeIf { u -> u.isNotBlank() } }.distinct().take(16)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = tokens.surface,
        scrimColor = Color.Black.copy(alpha = 0.65f),
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                width = 36.dp,
                height = 4.dp,
                color = tokens.textMuted.copy(alpha = 0.35f)
            )
        },
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isSystemPlaylist) "Customize ${playlist.name}" else "Edit playlist",
                    fontFamily = poppinsFamily,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.3).sp,
                    color = tokens.textPrimary,
                    maxLines = 1
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        SimpIcons.Close,
                        contentDescription = "Close",
                        tint = tokens.textSecondary
                    )
                }
            }

            // Live Cover Preview (tap to pick photo from gallery)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                val preset = gradientPresets[selectedPresetIndex]
                val previewStart = PlaylistCustomizer.parseColorSafe(preset.first, Color(0xFF1DB954))
                val previewEnd = PlaylistCustomizer.parseColorSafe(preset.second, Color(0xFF0D2C1D))
                val interaction = remember { MutableInteractionSource() }
                val pressed by interaction.collectIsPressedAsState()
                val scale by animateFloatAsState(
                    targetValue = if (pressed) 0.94f else 1f,
                    animationSpec = spring(dampingRatio = 0.62f, stiffness = 480f),
                    label = "editCoverPreviewScale"
                )

                Box(
                    modifier = Modifier
                        .size(132.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(
                            interactionSource = interaction,
                            indication = null
                        ) {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        coverMode == "Photo" && !photoUri.isNullOrBlank() -> {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(photoUri)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = "Cover preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        coverMode == "Gradient" -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Brush.linearGradient(listOf(previewStart, previewEnd))),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = when {
                                        isLikedSongs -> SimpIcons.Favorite
                                        isDownloads -> SimpIcons.DownloadDone
                                        else -> SimpIcons.MusicNote
                                    },
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.78f),
                                    modifier = Modifier.size(40.dp)
                                )
                            }
                        }
                        isLikedSongs -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.linearGradient(
                                            listOf(tokens.accent, tokens.coolGradient, tokens.secondaryAccent)
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    SimpIcons.Favorite,
                                    contentDescription = null,
                                    tint = tokens.onAccent,
                                    modifier = Modifier.size(42.dp)
                                )
                            }
                        }
                        isDownloads && songArts.isEmpty() -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.linearGradient(listOf(tokens.coolGradient, tokens.surfaceElevated))
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    SimpIcons.DownloadDone,
                                    contentDescription = null,
                                    tint = tokens.textPrimary,
                                    modifier = Modifier.size(40.dp)
                                )
                            }
                        }
                        else -> {
                            PlaylistMosaicThumbnail(
                                playlist = playlist.copy(coverArtUri = null),
                                tracks = tracks,
                                modifier = Modifier.fillMaxSize(),
                                shape = RoundedCornerShape(20.dp),
                                iconSize = 36.dp
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 8.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.64f))
                            .padding(horizontal = 11.dp, vertical = 4.5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = SimpIcons.Image,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Change photo",
                            fontFamily = InterFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White
                        )
                    }
                }
            }

            // Cover Mode Switcher
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Photo", "Gradient", "Default").forEach { mode ->
                        val selected = coverMode == mode
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    if (selected) tokens.textPrimary
                                    else tokens.textPrimary.copy(alpha = 0.08f)
                                )
                                .clickable {
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    if (mode == "Photo" && photoUri.isNullOrBlank()) {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    } else {
                                        coverMode = mode
                                    }
                                }
                                .padding(horizontal = 15.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = mode,
                                fontFamily = InterFontFamily,
                                fontSize = 12.5.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) tokens.background else tokens.textSecondary
                            )
                        }
                    }
                }
            }

            // Photo controls + quick-pick from tracks inside this playlist
            AnimatedVisibility(visible = coverMode == "Photo") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(CircleShape)
                                .background(tokens.textPrimary.copy(alpha = 0.09f))
                                .clickable {
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = SimpIcons.Image,
                                contentDescription = null,
                                tint = tokens.textPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Gallery",
                                fontFamily = InterFontFamily,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = tokens.textPrimary
                            )
                        }
                        if (!photoUri.isNullOrBlank()) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .clip(CircleShape)
                                    .background(tokens.textPrimary.copy(alpha = 0.09f))
                                    .clickable {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        pendingAdjustSource = photoUri
                                    }
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = SimpIcons.Crop,
                                    contentDescription = null,
                                    tint = tokens.textPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "Adjust",
                                    fontFamily = InterFontFamily,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = tokens.textPrimary
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .height(42.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFFF7A73).copy(alpha = 0.14f))
                                    .clickable {
                                        photoUri = null
                                        coverMode = "Default"
                                    }
                                    .padding(horizontal = 14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Reset",
                                    fontFamily = InterFontFamily,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color(0xFFFF7A73)
                                )
                            }
                        }
                    }

                    if (songArts.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Or pick from tracks",
                                fontFamily = InterFontFamily,
                                fontSize = 12.sp,
                                color = tokens.textMuted
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(songArts) { artUrl ->
                                    val selected = photoUri == artUrl
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(artUrl)
                                            .size(120, 120)
                                            .crossfade(true)
                                            .build(),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(50.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .border(
                                                width = if (selected) 2.dp else 0.dp,
                                                color = if (selected) tokens.accent else Color.Transparent,
                                                shape = RoundedCornerShape(10.dp)
                                            )
                                            .clickable {
                                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                                photoUri = artUrl
                                            }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Gradient controls
            AnimatedVisibility(visible = coverMode == "Gradient") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        gradientPresets.forEachIndexed { index, (start, end) ->
                            val isSelected = selectedPresetIndex == index
                            val startColor = PlaylistCustomizer.parseColorSafe(start, Color.Gray)
                            val endColor = PlaylistCustomizer.parseColorSafe(end, Color.DarkGray)
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(startColor, endColor)))
                                    .border(
                                        width = if (isSelected) 2.5.dp else 0.dp,
                                        color = if (isSelected) Color.White else Color.Transparent,
                                        shape = CircleShape
                                    )
                                    .clickable {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        selectedPresetIndex = index
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Icon(
                                        SimpIcons.Check,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (!isSystemPlaylist) {
                        OutlinedTextField(
                            value = tagsText,
                            onValueChange = { tagsText = it },
                            label = { Text("Tags (comma separated)") },
                            placeholder = { Text("chill, night, workout", color = tokens.textMuted) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = tokens.textPrimary,
                                unfocusedTextColor = tokens.textPrimary,
                                focusedBorderColor = tokens.accent,
                                unfocusedBorderColor = tokens.textPrimary.copy(alpha = 0.14f),
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedLabelColor = tokens.accent,
                                unfocusedLabelColor = tokens.textSecondary
                            )
                        )
                    }
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { if (!isSystemPlaylist) name = it },
                enabled = !isSystemPlaylist,
                label = { Text("Playlist name") },
                supportingText = if (isSystemPlaylist) {
                    { Text("Built-in collection name is fixed", color = tokens.textMuted, fontSize = 11.5.sp) }
                } else null,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = tokens.textPrimary,
                    unfocusedTextColor = tokens.textPrimary,
                    disabledTextColor = tokens.textSecondary,
                    focusedBorderColor = tokens.accent,
                    unfocusedBorderColor = tokens.textPrimary.copy(alpha = 0.14f),
                    disabledBorderColor = tokens.textPrimary.copy(alpha = 0.08f),
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    disabledContainerColor = Color.Transparent,
                    focusedLabelColor = tokens.accent,
                    unfocusedLabelColor = tokens.textSecondary,
                    disabledLabelColor = tokens.textMuted
                )
            )

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Description (optional)") },
                singleLine = false,
                maxLines = 2,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = tokens.textPrimary,
                    unfocusedTextColor = tokens.textPrimary,
                    focusedBorderColor = tokens.accent,
                    unfocusedBorderColor = tokens.textPrimary.copy(alpha = 0.14f),
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedLabelColor = tokens.accent,
                    unfocusedLabelColor = tokens.textSecondary
                )
            )

            if (!isSystemPlaylist) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Private playlist",
                            color = tokens.textPrimary,
                            fontWeight = FontWeight.Medium,
                            fontFamily = InterFontFamily,
                            fontSize = 14.5.sp
                        )
                        Text(
                            text = "Only visible to you on this device",
                            color = tokens.textMuted,
                            fontFamily = InterFontFamily,
                            fontSize = 12.sp
                        )
                    }
                    Switch(
                        checked = isPrivate,
                        onCheckedChange = { isPrivate = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = tokens.onAccent,
                            checkedTrackColor = tokens.accent,
                            uncheckedThumbColor = tokens.textMuted,
                            uncheckedTrackColor = tokens.textPrimary.copy(alpha = 0.12f)
                        )
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = CircleShape
                ) {
                    Text(
                        "Cancel",
                        fontWeight = FontWeight.Medium,
                        fontFamily = InterFontFamily,
                        color = tokens.textSecondary
                    )
                }

                Button(
                    onClick = {
                        val finalName = if (isSystemPlaylist) playlist.name else name.trim()
                        if (finalName.isNotEmpty()) {
                            val finalCover = when (coverMode) {
                                "Photo" -> photoUri?.trim()?.takeIf { it.isNotEmpty() }
                                "Gradient" -> {
                                    val preset = gradientPresets[selectedPresetIndex]
                                    val parsedTags = tagsText.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                                    PlaylistCustomizer.serializeCustomCover(
                                        CustomCover(
                                            startColor = preset.first,
                                            endColor = preset.second,
                                            isPrivate = isPrivate,
                                            tags = parsedTags
                                        )
                                    )
                                }
                                else -> null
                            }
                            onSave(finalName, description.trim(), finalCover)
                            onDismiss()
                        }
                    },
                    enabled = (isSystemPlaylist || name.trim().isNotEmpty()),
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.accent,
                        contentColor = tokens.onAccent,
                        disabledContainerColor = tokens.textPrimary.copy(alpha = 0.10f),
                        disabledContentColor = tokens.textMuted
                    )
                ) {
                    Text("Save", fontWeight = FontWeight.SemiBold, fontFamily = poppinsFamily)
                }
            }
        }
    }
}
