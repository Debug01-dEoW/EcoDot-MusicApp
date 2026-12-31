package com.example.ecodot.ui.components.player

import com.example.ecodot.ui.components.EcoDotLoadingIndicator

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.ecodot.data.local.entities.Track
import com.example.ecodot.ui.screens.CardFontStyle
import com.example.ecodot.ui.screens.CardImageMode
import com.example.ecodot.ui.screens.CardTextAlign
import com.example.ecodot.ui.screens.CardTextCase
import com.example.ecodot.ui.screens.CardTextSize
import com.example.ecodot.ui.screens.CardThemePreset
import com.example.ecodot.ui.screens.LyricsCardCustomStyle
import com.example.ecodot.ui.screens.MAX_SHARE_LYRIC_LINES
import com.example.ecodot.ui.screens.PlacedSticker
import com.example.ecodot.ui.screens.ShareLyricsCard
import com.example.ecodot.ui.screens.ShareLyricsHighlighter
import com.example.ecodot.ui.screens.ShareLyricsSelection
import com.example.ecodot.ui.screens.TRENDING_LYRIC_STICKERS
import com.example.ecodot.ui.screens.resolveCardBackgroundColor
import com.example.ecodot.ui.screens.resolveShareCardArtistPhoto
import com.example.ecodot.ui.screens.saveLyricsCardToGallery
import com.example.ecodot.ui.screens.shareCardInkColor
import com.example.ecodot.ui.screens.shareLyricsCard
import com.example.ecodot.ui.screens.shareLyricsTonalPalette
import com.example.ecodot.ui.screens.shareTintOn
import com.example.ecodot.ui.theme.Check
import com.example.ecodot.ui.theme.Close
import com.example.ecodot.ui.theme.DeleteOutline
import com.example.ecodot.ui.theme.Download
import com.example.ecodot.ui.theme.Image as ImageIcon
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.KeyboardArrowDown
import com.example.ecodot.ui.theme.PoppinsFontFamily
import com.example.ecodot.ui.theme.RotateRight
import com.example.ecodot.ui.theme.Share
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.viewmodel.LyricLine
import kotlinx.coroutines.launch

private enum class ShareLyricsStep {
    SELECT_LINES,
    PREVIEW
}

private enum class CardMode {
    ANIMATED_3D,
    CUSTOM_COLOR
}

private enum class ColorEditorTab {
    COLOR,
    IMAGES,
    TEXT,
    STICKERS
}

/**
 * Lyric Share Bottom Sheet:
 * 1. Contiguous multi-line picker with Instagram-style Chorus/Hook auto-suggestion.
 * 2. Preview supporting:
 *    - **3D Themes** (5 animated Octane 3D renders, zero clutter)
 *    - **Color** (Spotify-style customization ONLY on Color mode: dynamic dark-to-light tonal
 *      palette from cover color, Song Cover & Artist images, 5 aesthetic fonts + alignment/size/case,
 *      and 30 trending 3D draggable/scalable/rotatable stickers clamped inside the card area!)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareStoryCardBottomSheet(
    track: Track,
    syncedLyrics: List<LyricLine>,
    plainLyrics: String? = null,
    activeLineIndex: Int = 0,
    dominantColor: Color,
    accentColor: Color,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val selectableData = remember(track.id, syncedLyrics, plainLyrics, activeLineIndex) {
        if (syncedLyrics.isNotEmpty()) {
            val nonBlank = syncedLyrics.mapIndexedNotNull { origIdx, line ->
                val trimmed = line.text.trim()
                if (trimmed.isNotEmpty()) Triple(origIdx, trimmed, line.timeMs) else null
            }
            val lines = nonBlank.map { it.second }
            val timestamps = nonBlank.map { it.third }
            val mappedActive = nonBlank.indexOfFirst { it.first >= activeLineIndex }
                .let { idx -> if (idx >= 0) idx else (nonBlank.lastIndex).coerceAtLeast(0) }
            Triple(lines, mappedActive, timestamps)
        } else if (!plainLyrics.isNullOrBlank()) {
            val lines = plainLyrics.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toList()
            Triple(lines, 0, emptyList<Long>())
        } else {
            Triple(emptyList<String>(), 0, emptyList<Long>())
        }
    }
    val selectableLines = selectableData.first
    val initialLineIndex = selectableData.second
    val selectableTimestamps = selectableData.third
    val suggestedClip = remember(track.id, selectableLines, selectableTimestamps) {
        ShareLyricsHighlighter.suggestBestClip(selectableLines, track.title, selectableTimestamps)
    }
    val suggestedBestRange = suggestedClip?.range

    // Dynamic 4-swatch palette (Vibrant -> Deep Dark -> Soft Pastel -> Airy Light) from song cover color!
    val rawSeed = remember(dominantColor, accentColor) {
        when {
            dominantColor != Color.Unspecified && dominantColor != Color.Black && dominantColor.luminance() >= 0.015f -> dominantColor
            accentColor != Color.Unspecified && accentColor != Color.Black -> lerp(accentColor, Color(0xFF3A1E3E), 0.35f)
            else -> Color(0xFF7D2553)
        }
    }
    val tonalPalette = remember(rawSeed) { shareLyricsTonalPalette(rawSeed) }

    var step by remember(track.id) {
        mutableStateOf(
            if (selectableLines.isNotEmpty()) ShareLyricsStep.SELECT_LINES else ShareLyricsStep.PREVIEW
        )
    }
    var selectedRange by remember(track.id, initialLineIndex, selectableLines.size) {
        mutableStateOf(
            suggestedBestRange ?: if (selectableLines.isNotEmpty()) initialLineIndex..initialLineIndex else null
        )
    }
    var cardMode by remember(track.id) { mutableStateOf(CardMode.CUSTOM_COLOR) }
    var selectedTheme by remember(track.id) { mutableStateOf<CardThemePreset>(CardThemePreset.PAPER_JOURNAL) }
    var cardColor by remember(track.id) { mutableStateOf(tonalPalette.first()) }
    var colorShade by remember(track.id) { mutableFloatStateOf(0.50f) }
    var customStyle by remember(track.id) { mutableStateOf(LyricsCardCustomStyle()) }
    var activeEditorTab by remember(track.id) { mutableStateOf<ColorEditorTab?>(null) }
    var selectedStickerId by remember(track.id) { mutableStateOf<Long?>(null) }
    var nextStickerUid by remember(track.id) { mutableLongStateOf(1L) }
    var isWorking by remember { mutableStateOf(false) }
    var savedSuccess by remember { mutableStateOf(false) }

    // Lazily fetch artist photo once for the `images` tab
    LaunchedEffect(track.id, track.artistId, track.artist) {
        val artistUrl = resolveShareCardArtistPhoto(context, track)
        if (!artistUrl.isNullOrBlank()) {
            customStyle = customStyle.copy(artistImageUrl = artistUrl)
        }
    }

    val activeThemePreset = if (cardMode == CardMode.ANIMATED_3D) selectedTheme else null
    val activeCustomStyle = if (cardMode == CardMode.CUSTOM_COLOR) customStyle else null
    val backdropSeed = remember(cardMode, selectedTheme, cardColor, rawSeed) {
        val raw = if (cardMode == CardMode.ANIMATED_3D) {
            resolveCardBackgroundColor(selectedTheme, cardColor, rawSeed)
        } else cardColor
        // Keep dark editorial sheet chrome readable even on airy light swatches
        if (raw.luminance() > 0.45f) lerp(raw, Color(0xFF141218), 0.72f) else lerp(raw, Color.Black, 0.36f)
    }
    val backdropInk = Color.White
    val selectedLines = remember(selectedRange, selectableLines) {
        val range = selectedRange ?: return@remember emptyList()
        range.mapNotNull { selectableLines.getOrNull(it) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetGesturesEnabled = false,
        containerColor = Color(0xFF111014),
        scrimColor = Color.Black.copy(alpha = 0.72f),
        dragHandle = null
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 640.dp, max = 820.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0xFF121014), backdropSeed, lerp(backdropSeed, Color.Black, 0.45f))
                    )
                )
                .navigationBarsPadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            when {
                                activeEditorTab != null -> activeEditorTab = null
                                step == ShareLyricsStep.PREVIEW && selectableLines.isNotEmpty() -> {
                                    savedSuccess = false
                                    selectedStickerId = null
                                    step = ShareLyricsStep.SELECT_LINES
                                }
                                else -> onDismiss()
                            }
                        }
                    ) {
                        Icon(
                            imageVector = SimpIcons.KeyboardArrowDown,
                            contentDescription = "Back",
                            tint = backdropInk
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (step == ShareLyricsStep.SELECT_LINES) "Select lyrics to share" else "Share lyrics",
                            fontFamily = PoppinsFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.5.sp,
                            color = backdropInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val count = ShareLyricsSelection.lineCount(selectedRange)
                        Text(
                            text = when {
                                step == ShareLyricsStep.SELECT_LINES -> "$count of $MAX_SHARE_LYRIC_LINES lines selected"
                                cardMode == CardMode.CUSTOM_COLOR -> "Color card · customizable"
                                else -> "${selectedTheme.displayName} · 3D theme"
                            },
                            fontFamily = InterFontFamily,
                            fontSize = 12.sp,
                            color = backdropInk.copy(alpha = 0.70f),
                            maxLines = 1
                        )
                    }

                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = SimpIcons.Close,
                            contentDescription = "Close",
                            tint = backdropInk.copy(alpha = 0.85f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                if (step == ShareLyricsStep.SELECT_LINES) {
                    val listState = rememberLazyListState()
                    val scrollTarget = suggestedBestRange?.first ?: initialLineIndex
                    LaunchedEffect(track.id, scrollTarget, selectableLines.size) {
                        if (selectableLines.isNotEmpty() && scrollTarget > 0) {
                            listState.scrollToItem((scrollTarget - 2).coerceAtLeast(0))
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 92.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            itemsIndexed(selectableLines) { index, lineText ->
                                val isSelected = selectedRange?.contains(index) == true
                                val isSuggestedLine = suggestedBestRange?.contains(index) == true
                                val isFirstSuggested = suggestedBestRange?.first == index
                                val rowBg by animateColorAsState(
                                    targetValue = when {
                                        isSelected -> Color.White
                                        isSuggestedLine -> Color.White.copy(alpha = 0.16f)
                                        else -> Color.White.copy(alpha = 0.08f)
                                    },
                                    animationSpec = tween(160),
                                    label = "share_line_bg"
                                )
                                val rowFg by animateColorAsState(
                                    targetValue = if (isSelected) Color(0xFF141414) else Color.White.copy(alpha = 0.90f),
                                    animationSpec = tween(160),
                                    label = "share_line_fg"
                                )
                                Surface(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        selectedRange = ShareLyricsSelection.toggleLine(selectedRange, index)
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    color = rowBg,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                        if (isFirstSuggested) {
                                            Text(
                                                text = suggestedClip?.label ?: "CHORUS",
                                                fontFamily = InterFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 9.5.sp,
                                                letterSpacing = 1.sp,
                                                color = if (isSelected) Color(0xFF141414).copy(alpha = 0.65f) else Color.White.copy(alpha = 0.68f),
                                                modifier = Modifier.padding(bottom = 3.dp)
                                            )
                                        }
                                        Text(
                                            text = lineText,
                                            fontFamily = PoppinsFontFamily,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                            fontSize = 15.5.sp,
                                            lineHeight = 22.sp,
                                            color = rowFg
                                        )
                                    }
                                }
                            }
                        }

                        val hasSelection = ShareLyricsSelection.lineCount(selectedRange) > 0
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 18.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (suggestedBestRange != null) {
                                val isOnBest = selectedRange == suggestedBestRange
                                OutlinedButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        selectedRange = suggestedBestRange
                                        scope.launch {
                                            listState.animateScrollToItem((suggestedBestRange.first - 1).coerceAtLeast(0))
                                        }
                                    },
                                    shape = RoundedCornerShape(50),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = if (isOnBest) 0.78f else 0.35f)),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = if (isOnBest) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.32f),
                                        contentColor = Color.White
                                    ),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 11.dp)
                                ) {
                                    Text(
                                        text = if (isOnBest) "${suggestedClip?.label?.lowercase()?.replaceFirstChar { it.uppercase() } ?: "Best"} picked"
                                        else "Pick ${suggestedClip?.label?.lowercase() ?: "best part"}",
                                        fontFamily = InterFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.5.sp
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.width(1.dp))
                            }

                            Button(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    savedSuccess = false
                                    step = ShareLyricsStep.PREVIEW
                                },
                                enabled = hasSelection,
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = Color(0xFF141414),
                                    disabledContainerColor = Color.White.copy(alpha = 0.25f),
                                    disabledContentColor = Color(0xFF141414).copy(alpha = 0.5f)
                                ),
                                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp)
                            ) {
                                Text(
                                    text = "Continue",
                                    fontFamily = PoppinsFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                } else {
                    // ── PREVIEW STAGE ──────────────────────────────────────────────────────────
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        ShareLyricsCard(
                            track = track,
                            lines = selectedLines,
                            backgroundColor = cardColor,
                            themePreset = activeThemePreset,
                            seedColor = rawSeed,
                            customStyle = activeCustomStyle,
                            selectedStickerId = selectedStickerId,
                            onSelectSticker = { selectedStickerId = it },
                            onUpdateSticker = { updated ->
                                customStyle = customStyle.copy(
                                    placedStickers = customStyle.placedStickers.map {
                                        if (it.uid == updated.uid) updated else it
                                    }
                                )
                            },
                            onRemoveSticker = { uid ->
                                customStyle = customStyle.copy(
                                    placedStickers = customStyle.placedStickers.filterNot { it.uid == uid }
                                )
                                if (selectedStickerId == uid) selectedStickerId = null
                            }
                        )
                    }

                    // Mode Toggle: Color (Spotify-style customizable!) vs 3D Themes (pure animated 3D!)
                    if (activeEditorTab == null) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .padding(bottom = 10.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = 0.10f))
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            listOf(CardMode.CUSTOM_COLOR to "Color", CardMode.ANIMATED_3D to "3D Themes").forEach { (mode, label) ->
                                val active = cardMode == mode
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (active) Color.White else Color.Transparent)
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            cardMode = mode
                                            selectedStickerId = null
                                            savedSuccess = false
                                        }
                                        .padding(horizontal = 18.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = label,
                                        fontFamily = PoppinsFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp,
                                        color = if (active) Color(0xFF141414) else Color.White.copy(alpha = 0.80f)
                                    )
                                }
                            }
                        }
                    }

                    // Selected Sticker Quick Action Strip (Color mode only)
                    val activeSticker = if (cardMode == CardMode.CUSTOM_COLOR && activeEditorTab == null) {
                        customStyle.placedStickers.find { it.uid == selectedStickerId }
                    } else null
                    if (activeSticker != null) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .padding(bottom = 8.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color(0xD91A181E))
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "A-",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        customStyle = customStyle.copy(
                                            placedStickers = customStyle.placedStickers.map {
                                                if (it.uid == activeSticker.uid) it.copy(scale = (it.scale - 0.16f).coerceIn(0.45f, 2.2f)) else it
                                            }
                                        )
                                    }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                            Text(
                                text = "A+",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        customStyle = customStyle.copy(
                                            placedStickers = customStyle.placedStickers.map {
                                                if (it.uid == activeSticker.uid) it.copy(scale = (it.scale + 0.16f).coerceIn(0.45f, 2.2f)) else it
                                            }
                                        )
                                    }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                            Icon(
                                imageVector = SimpIcons.RotateRight,
                                contentDescription = "Rotate sticker",
                                tint = Color.White,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        customStyle = customStyle.copy(
                                            placedStickers = customStyle.placedStickers.map {
                                                if (it.uid == activeSticker.uid) it.copy(rotationDeg = (it.rotationDeg + 22f) % 360f) else it
                                            }
                                        )
                                    }
                                    .padding(5.dp)
                            )
                            Icon(
                                imageVector = SimpIcons.DeleteOutline,
                                contentDescription = "Remove sticker",
                                tint = Color(0xFFFF7A8A),
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        customStyle = customStyle.copy(
                                            placedStickers = customStyle.placedStickers.filterNot { it.uid == activeSticker.uid }
                                        )
                                        selectedStickerId = null
                                    }
                                    .padding(5.dp)
                            )
                        }
                    }

                    // ── Bottom Dock: Animated 3D Themes vs Spotify-Style Color Editor ──────────
                    AnimatedContent(
                        targetState = Pair(cardMode, activeEditorTab),
                        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                        label = "card_controls_dock"
                    ) { (mode, tab) ->
                        if (mode == CardMode.ANIMATED_3D) {
                            // Pure 3D Themes Swatch Row (no customization buttons!)
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CardThemePreset.entries.forEach { preset ->
                                        val isPicked = selectedTheme == preset
                                        val ringWidth by animateDpAsState(
                                            targetValue = if (isPicked) 2.5.dp else 1.dp,
                                            animationSpec = tween(150),
                                            label = "theme_ring"
                                        )
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier.clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null
                                            ) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                savedSuccess = false
                                                selectedTheme = preset
                                            }
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(46.dp)
                                                    .clip(CircleShape)
                                                    .border(ringWidth, if (isPicked) Color.White else Color.White.copy(alpha = 0.28f), CircleShape)
                                                    .padding(if (isPicked) 3.5.dp else 2.dp)
                                                    .clip(CircleShape)
                                            ) {
                                                Image(
                                                    painter = painterResource(id = preset.bgResId),
                                                    contentDescription = preset.displayName,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = preset.displayName,
                                                fontFamily = InterFontFamily,
                                                fontWeight = if (isPicked) FontWeight.SemiBold else FontWeight.Normal,
                                                fontSize = 10.5.sp,
                                                color = if (isPicked) Color.White else Color.White.copy(alpha = 0.68f)
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                        } else if (tab == null) {
                            // Exact Spotify 4-tile toolbar: color | images | text | stickers
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SpotifyToolTile(
                                    label = "color",
                                    modifier = Modifier.weight(1f),
                                    onClick = { activeEditorTab = ColorEditorTab.COLOR }
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(cardColor)
                                            .border(2.dp, Color.White, CircleShape)
                                    )
                                }
                                SpotifyToolTile(
                                    label = "images",
                                    modifier = Modifier.weight(1f),
                                    onClick = { activeEditorTab = ColorEditorTab.IMAGES }
                                ) {
                                    Icon(
                                        imageVector = SimpIcons.ImageIcon,
                                        contentDescription = "Images",
                                        tint = Color.White,
                                        modifier = Modifier.size(25.dp)
                                    )
                                }
                                SpotifyToolTile(
                                    label = "text",
                                    modifier = Modifier.weight(1f),
                                    onClick = { activeEditorTab = ColorEditorTab.TEXT }
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(Color.White),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("A", color = Color(0xFF141414), fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                                    }
                                }
                                SpotifyToolTile(
                                    label = "stickers",
                                    modifier = Modifier.weight(1f),
                                    onClick = { activeEditorTab = ColorEditorTab.STICKERS }
                                ) {
                                    StickerSmileyGlyph(modifier = Modifier.size(25.dp))
                                }
                            }
                        } else {
                            // Sub-tray panel (matching Spotify screenshots 2, 3, 4!)
                            Surface(
                                color = Color(0xFF1E1D21),
                                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 10.dp, bottom = 14.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(38.dp)
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(Color.White.copy(alpha = 0.25f))
                                            .clickable { activeEditorTab = null }
                                    )
                                    Spacer(modifier = Modifier.height(14.dp))

                                    when (tab) {
                                        ColorEditorTab.COLOR -> {
                                            // Dynamic 4-swatch cover palette + silky dark-to-light Shade slider!
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(14.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 24.dp, vertical = 4.dp)
                                            ) {
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    tonalPalette.forEachIndexed { idx, swatch ->
                                                        val isPicked = customStyle.imageMode == CardImageMode.NONE && cardColor == swatch
                                                        val ringW by animateDpAsState(if (isPicked) 2.5.dp else 0.dp, tween(140), label = "sw_ring")
                                                        Box(
                                                            modifier = Modifier
                                                                .size(46.dp)
                                                                .clip(CircleShape)
                                                                .then(
                                                                    if (isPicked) Modifier.border(ringW, Color.White, CircleShape).padding(3.5.dp) else Modifier
                                                                )
                                                                .clip(CircleShape)
                                                                .background(swatch)
                                                                .clickable {
                                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                    cardColor = swatch
                                                                    colorShade = when (idx) {
                                                                        0 -> 0.44f; 1 -> 0.14f; 2 -> 0.68f; else -> 0.94f
                                                                    }
                                                                    customStyle = customStyle.copy(imageMode = CardImageMode.NONE)
                                                                    savedSuccess = false
                                                                }
                                                        )
                                                    }
                                                }

                                                // Smooth continuous Dark -> Vibrant -> Light shade slider matching song cover hue
                                                Column(modifier = Modifier.fillMaxWidth()) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Text("Dark", color = Color.White.copy(alpha = 0.55f), fontSize = 10.5.sp, fontFamily = InterFontFamily)
                                                        Text("Shade", color = Color.White.copy(alpha = 0.78f), fontSize = 10.5.sp, fontWeight = FontWeight.Medium, fontFamily = InterFontFamily)
                                                        Text("Light", color = Color.White.copy(alpha = 0.55f), fontSize = 10.5.sp, fontFamily = InterFontFamily)
                                                    }
                                                    Box(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .height(8.dp)
                                                                .clip(RoundedCornerShape(50))
                                                                .background(
                                                                    Brush.horizontalGradient(
                                                                        listOf(tonalPalette[1], tonalPalette[0], tonalPalette[2], tonalPalette[3])
                                                                    )
                                                                )
                                                        )
                                                        Slider(
                                                            value = colorShade,
                                                            onValueChange = { v ->
                                                                colorShade = v
                                                                cardColor = when {
                                                                    v < 0.35f -> lerp(tonalPalette[1], tonalPalette[0], v / 0.35f)
                                                                    v < 0.70f -> lerp(tonalPalette[0], tonalPalette[2], (v - 0.35f) / 0.35f)
                                                                    else -> lerp(tonalPalette[2], tonalPalette[3], (v - 0.70f) / 0.30f)
                                                                }
                                                                customStyle = customStyle.copy(imageMode = CardImageMode.NONE)
                                                                savedSuccess = false
                                                            },
                                                            colors = SliderDefaults.colors(
                                                                thumbColor = Color.White,
                                                                activeTrackColor = Color.Transparent,
                                                                inactiveTrackColor = Color.Transparent
                                                            ),
                                                            modifier = Modifier.fillMaxWidth()
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        ColorEditorTab.IMAGES -> {
                                            // Song Cover + Artist Photo thumbnails (Screenshot 3!)
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(vertical = 6.dp)
                                            ) {
                                                ImageModeThumb(
                                                    label = "Color",
                                                    selected = customStyle.imageMode == CardImageMode.NONE,
                                                    onClick = { customStyle = customStyle.copy(imageMode = CardImageMode.NONE); savedSuccess = false }
                                                ) {
                                                    Box(
                                                        modifier = Modifier.fillMaxSize().background(cardColor),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Box(Modifier.size(20.dp).clip(CircleShape).border(1.5.dp, Color.White.copy(alpha = 0.85f), CircleShape))
                                                    }
                                                }
                                                ImageModeThumb(
                                                    label = "Cover",
                                                    selected = customStyle.imageMode == CardImageMode.SONG_COVER,
                                                    onClick = { customStyle = customStyle.copy(imageMode = CardImageMode.SONG_COVER); savedSuccess = false }
                                                ) {
                                                    AsyncImage(
                                                        model = ImageRequest.Builder(context).data(track.albumArtUri).size(220, 280).crossfade(true).build(),
                                                        contentDescription = "Song cover",
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                }
                                                if (!customStyle.artistImageUrl.isNullOrBlank()) {
                                                    ImageModeThumb(
                                                        label = "Artist",
                                                        selected = customStyle.imageMode == CardImageMode.ARTIST,
                                                        onClick = { customStyle = customStyle.copy(imageMode = CardImageMode.ARTIST); savedSuccess = false }
                                                    ) {
                                                        AsyncImage(
                                                            model = ImageRequest.Builder(context).data(customStyle.artistImageUrl).size(220, 280).crossfade(true).build(),
                                                            contentDescription = "Artist photo",
                                                            contentScale = ContentScale.Crop,
                                                            modifier = Modifier.fillMaxSize()
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        ColorEditorTab.TEXT -> {
                                            // Aesthetic Font Types + Alignment + Size + Case
                                            Column(
                                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                                verticalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    CardFontStyle.entries.forEach { font ->
                                                        val picked = customStyle.fontStyle == font
                                                        Surface(
                                                            onClick = { customStyle = customStyle.copy(fontStyle = font); savedSuccess = false },
                                                            shape = RoundedCornerShape(12.dp),
                                                            color = if (picked) Color.White else Color.White.copy(alpha = 0.10f)
                                                        ) {
                                                            Text(
                                                                text = font.displayName,
                                                                fontFamily = font.fontFamily,
                                                                fontStyle = if (font.isItalic) FontStyle.Italic else FontStyle.Normal,
                                                                fontWeight = FontWeight.Bold,
                                                                fontSize = 13.5.sp,
                                                                color = if (picked) Color(0xFF141414) else Color.White,
                                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    // Alignment group
                                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                        CardTextAlign.entries.forEach { align ->
                                                            val picked = customStyle.textAlign == align
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(36.dp)
                                                                    .clip(RoundedCornerShape(10.dp))
                                                                    .background(if (picked) Color.White else Color.White.copy(alpha = 0.10f))
                                                                    .clickable { customStyle = customStyle.copy(textAlign = align); savedSuccess = false },
                                                                contentAlignment = Alignment.Center
                                                            ) {
                                                                AlignBarsGlyph(
                                                                    align = align,
                                                                    tint = if (picked) Color(0xFF141414) else Color.White
                                                                )
                                                            }
                                                        }
                                                    }
                                                    // Size group
                                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                        CardTextSize.entries.forEach { sz ->
                                                            val picked = customStyle.textSize == sz
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(36.dp)
                                                                    .clip(RoundedCornerShape(10.dp))
                                                                    .background(if (picked) Color.White else Color.White.copy(alpha = 0.10f))
                                                                    .clickable { customStyle = customStyle.copy(textSize = sz); savedSuccess = false },
                                                                contentAlignment = Alignment.Center
                                                            ) {
                                                                Text(sz.badge, color = if (picked) Color(0xFF141414) else Color.White, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                                                            }
                                                        }
                                                    }
                                                    // Case group
                                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                        CardTextCase.entries.forEach { cs ->
                                                            val picked = customStyle.textCase == cs
                                                            Box(
                                                                modifier = Modifier
                                                                    .height(36.dp)
                                                                    .clip(RoundedCornerShape(10.dp))
                                                                    .background(if (picked) Color.White else Color.White.copy(alpha = 0.10f))
                                                                    .clickable { customStyle = customStyle.copy(textCase = cs); savedSuccess = false }
                                                                    .padding(horizontal = 10.dp),
                                                                contentAlignment = Alignment.Center
                                                            ) {
                                                                Text(cs.badge, color = if (picked) Color(0xFF141414) else Color.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        ColorEditorTab.STICKERS -> {
                                            // 4-column grid of all 30 trending glossy 3D stickers! (Screenshot 4!)
                                            Column(modifier = Modifier.fillMaxWidth()) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 2.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        if (customStyle.placedStickers.isNotEmpty())
                                                            "${customStyle.placedStickers.size} on card · drag, pinch & rotate"
                                                        else
                                                            "Tap to place · stays inside card",
                                                        color = Color.White.copy(alpha = 0.65f),
                                                        fontSize = 11.sp,
                                                        fontFamily = InterFontFamily
                                                    )
                                                    if (customStyle.placedStickers.isNotEmpty()) {
                                                        Text(
                                                            "Clear all",
                                                            color = Color(0xFFFF7A8A),
                                                            fontSize = 11.5.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            modifier = Modifier.clickable {
                                                                customStyle = customStyle.copy(placedStickers = emptyList())
                                                                selectedStickerId = null
                                                            }
                                                        )
                                                    }
                                                }
                                                LazyVerticalGrid(
                                                    columns = GridCells.Fixed(4),
                                                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
                                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(236.dp)
                                                ) {
                                                    items(TRENDING_LYRIC_STICKERS, key = { it.id }) { item ->
                                                        Box(
                                                            modifier = Modifier
                                                                .size(68.dp)
                                                                .clip(RoundedCornerShape(14.dp))
                                                                .clickable {
                                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                    val count = customStyle.placedStickers.size
                                                                    val jitterX = when (count % 4) {
                                                                        0 -> 0.18f; 1 -> 0.82f; 2 -> 0.80f; else -> 0.22f
                                                                    }
                                                                    val jitterY = when (count % 4) {
                                                                        0 -> 0.14f; 1 -> 0.78f; 2 -> 0.16f; else -> 0.80f
                                                                    }
                                                                    val uid = nextStickerUid++
                                                                    customStyle = customStyle.copy(
                                                                        placedStickers = customStyle.placedStickers + PlacedSticker(
                                                                            uid = uid,
                                                                            resId = item.resId,
                                                                            xFrac = jitterX,
                                                                            yFrac = jitterY,
                                                                            scale = 1.0f,
                                                                            rotationDeg = if (count % 2 == 0) -6f else 6f
                                                                        )
                                                                    )
                                                                    selectedStickerId = uid
                                                                    activeEditorTab = null
                                                                    savedSuccess = false
                                                                }
                                                                .padding(4.dp),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Image(
                                                                painter = painterResource(id = item.resId),
                                                                contentDescription = item.label,
                                                                contentScale = ContentScale.Fit,
                                                                modifier = Modifier.fillMaxSize()
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))
                                    Button(
                                        onClick = { activeEditorTab = null },
                                        shape = RoundedCornerShape(50),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF141414)),
                                        contentPadding = PaddingValues(horizontal = 32.dp, vertical = 10.dp)
                                    ) {
                                        Text("Done", fontFamily = PoppinsFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                    }
                                }
                            }
                        }
                    }

                    // Bottom Save & Share Capsule Buttons (hidden only while inside a sub-tray for clean focus!)
                    if (activeEditorTab == null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 22.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (!isWorking) {
                                        isWorking = true
                                        selectedStickerId = null
                                        scope.launch {
                                            val res = saveLyricsCardToGallery(
                                                context = context,
                                                track = track,
                                                lines = selectedLines,
                                                backgroundColor = cardColor,
                                                themePreset = activeThemePreset,
                                                seedColor = rawSeed,
                                                customStyle = activeCustomStyle
                                            )
                                            isWorking = false
                                            if (res.isSuccess) {
                                                savedSuccess = true
                                                Toast.makeText(context, "Saved to Pictures/EcoDot", Toast.LENGTH_SHORT).show()
                                            } else {
                                                Toast.makeText(context, "Could not save lyrics card", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                },
                                enabled = !isWorking,
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.45f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(if (savedSuccess) SimpIcons.Check else SimpIcons.Download, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(if (savedSuccess) "Saved" else "Save", fontFamily = PoppinsFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            }

                            Button(
                                onClick = {
                                    if (!isWorking) {
                                        isWorking = true
                                        selectedStickerId = null
                                        scope.launch {
                                            val res = shareLyricsCard(
                                                context = context,
                                                track = track,
                                                lines = selectedLines,
                                                backgroundColor = cardColor,
                                                themePreset = activeThemePreset,
                                                seedColor = rawSeed,
                                                customStyle = activeCustomStyle
                                            )
                                            isWorking = false
                                            if (res.isFailure) {
                                                Toast.makeText(context, "Could not share lyrics card", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                },
                                enabled = !isWorking,
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF141414)),
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                if (isWorking) {
                                    EcoDotLoadingIndicator(color = Color(0xFF141414), modifier = Modifier.size(18.dp))
                                } else {
                                    Icon(SimpIcons.Share, null, Modifier.size(18.dp))
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(if (isWorking) "Creating…" else "Share", fontFamily = PoppinsFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpotifyToolTile(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .height(68.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black.copy(alpha = 0.28f))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp)
    ) {
        icon()
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            color = Color.White.copy(alpha = 0.90f),
            maxLines = 1
        )
    }
}

@Composable
private fun ImageModeThumb(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .width(56.dp)
                .height(74.dp)
                .clip(RoundedCornerShape(10.dp))
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) Color.White else Color.White.copy(alpha = 0.24f),
                    shape = RoundedCornerShape(10.dp)
                )
                .clickable(onClick = onClick)
        ) {
            content()
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            fontFamily = InterFontFamily,
            fontSize = 10.5.sp,
            color = if (selected) Color.White else Color.White.copy(alpha = 0.65f)
        )
    }
}

@Composable
private fun StickerSmileyGlyph(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val r = w * 0.24f
        val body = Path().apply {
            moveTo(r, 0f)
            lineTo(w - r, 0f)
            quadraticTo(w, 0f, w, r)
            lineTo(w, h * 0.56f)
            lineTo(w * 0.56f, h)
            lineTo(r, h)
            quadraticTo(0f, h, 0f, h - r)
            lineTo(0f, r)
            quadraticTo(0f, 0f, r, 0f)
            close()
        }
        drawPath(body, color = Color.White)
        // Folded corner cutout
        val fold = Path().apply {
            moveTo(w, h * 0.56f)
            lineTo(w * 0.56f, h * 0.56f)
            lineTo(w * 0.56f, h)
            close()
        }
        drawPath(fold, color = Color(0xFF42383D))
        drawCircle(Color(0xFF1A1618), w * 0.065f, Offset(w * 0.34f, h * 0.36f))
        drawCircle(Color(0xFF1A1618), w * 0.065f, Offset(w * 0.66f, h * 0.36f))
        drawArc(
            color = Color(0xFF1A1618),
            startAngle = 20f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(w * 0.28f, h * 0.42f),
            size = Size(w * 0.42f, h * 0.28f),
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
private fun AlignBarsGlyph(align: CardTextAlign, tint: Color) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val w = size.width
        val h = size.height
        val stroke = 1.8.dp.toPx()
        val fracs = listOf(1.0f, 0.62f, 0.85f)
        val ys = listOf(h * 0.22f, h * 0.50f, h * 0.78f)
        fracs.forEachIndexed { i, frac ->
            val lineW = w * frac
            val sx = when (align) {
                CardTextAlign.LEFT -> 0f
                CardTextAlign.CENTER -> (w - lineW) / 2f
                CardTextAlign.RIGHT -> w - lineW
            }
            drawLine(tint, Offset(sx, ys[i]), Offset(sx + lineW, ys[i]), stroke, StrokeCap.Round)
        }
    }
}
