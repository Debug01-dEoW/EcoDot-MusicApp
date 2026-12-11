package com.example.ecodot.ui.components.player

import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ecodot.data.local.entities.Track
import com.example.ecodot.ui.screens.CardThemePreset
import com.example.ecodot.ui.screens.MAX_SHARE_LYRIC_LINES
import com.example.ecodot.ui.screens.ShareLyricsCard
import com.example.ecodot.ui.screens.ShareLyricsSelection
import com.example.ecodot.ui.screens.resolveCardBackgroundColor
import com.example.ecodot.ui.screens.saveLyricsCardToGallery
import com.example.ecodot.ui.screens.shareCardInkColor
import com.example.ecodot.ui.screens.shareLyricsCard
import com.example.ecodot.ui.screens.shareLyricsPalettes
import com.example.ecodot.ui.screens.shareTintOn
import com.example.ecodot.ui.theme.Check
import com.example.ecodot.ui.theme.Close
import com.example.ecodot.ui.theme.Download
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.KeyboardArrowDown
import com.example.ecodot.ui.theme.PoppinsFontFamily
import com.example.ecodot.ui.theme.Share
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.viewmodel.LyricLine
import kotlinx.coroutines.launch

private enum class ShareLyricsStep {
    SELECT_LINES,
    PREVIEW
}

/**
 * SimpMusic & Spotify inspired two-step Lyric Share Bottom Sheet:
 * 1. Contiguous multi-line picker (up to 4 lines) pre-scrolled to the active lyric.
 * 2. Live editorial ShareLyricsCard preview with 5 curated palette swatches plus Save & Share pills.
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
                if (trimmed.isNotEmpty()) origIdx to trimmed else null
            }
            val lines = nonBlank.map { it.second }
            val mappedActive = nonBlank.indexOfFirst { it.first >= activeLineIndex }
                .let { idx -> if (idx >= 0) idx else (nonBlank.lastIndex).coerceAtLeast(0) }
            lines to mappedActive
        } else if (!plainLyrics.isNullOrBlank()) {
            val lines = plainLyrics.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toList()
            lines to 0
        } else {
            emptyList<String>() to 0
        }
    }
    val selectableLines = selectableData.first
    val initialLineIndex = selectableData.second

    val seedFallback = if (accentColor != Color.Unspecified && accentColor != Color.Black) {
        lerp(accentColor, Color(0xFF1E1A2C), 0.45f)
    } else {
        Color(0xFF28223A)
    }
    val palettes = remember(dominantColor, seedFallback) {
        val rawSeed = if (dominantColor == Color.Black || dominantColor == Color.Unspecified) {
            seedFallback
        } else {
            dominantColor
        }
        shareLyricsPalettes(rawSeed)
    }
    val backdropSeed = palettes.first()
    val backdropInk = shareCardInkColor(backdropSeed)

    // Keep sheet UI state strictly in remember (never Bundle-parceled rememberSaveable on IntRange/Color)
    var step by remember(track.id) {
        mutableStateOf(
            if (selectableLines.isNotEmpty()) ShareLyricsStep.SELECT_LINES else ShareLyricsStep.PREVIEW
        )
    }
    var selectedRange by remember(track.id, initialLineIndex, selectableLines.size) {
        mutableStateOf(
            if (selectableLines.isNotEmpty()) initialLineIndex..initialLineIndex else null
        )
    }
    var cardColor by remember(track.id) { mutableStateOf(palettes.first()) }
    var selectedTheme by remember(track.id) { mutableStateOf<CardThemePreset?>(CardThemePreset.MIDNIGHT_SKETCH) }
    var isWorking by remember { mutableStateOf(false) }
    var savedSuccess by remember { mutableStateOf(false) }

    val selectedLines = remember(selectedRange, selectableLines) {
        val range = selectedRange ?: return@remember emptyList()
        range.mapNotNull { selectableLines.getOrNull(it) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = backdropSeed,
        scrimColor = Color.Black.copy(alpha = 0.65f),
        dragHandle = null
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 580.dp, max = 740.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            backdropSeed,
                            lerp(backdropSeed, Color.Black, 0.84f)
                        )
                    )
                )
                .navigationBarsPadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Sheet Header Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            if (step == ShareLyricsStep.PREVIEW && selectableLines.isNotEmpty()) {
                                savedSuccess = false
                                step = ShareLyricsStep.SELECT_LINES
                            } else {
                                onDismiss()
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
                            text = if (step == ShareLyricsStep.SELECT_LINES) {
                                "Select lyrics to share"
                            } else {
                                "Share lyrics"
                            },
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
                                step == ShareLyricsStep.SELECT_LINES ->
                                    "$count of $MAX_SHARE_LYRIC_LINES lines selected"
                                selectedLines.isNotEmpty() ->
                                    "${selectedLines.size} line${if (selectedLines.size > 1) "s" else ""} · EcoDot card"
                                else -> "Song card · EcoDot"
                            },
                            fontFamily = InterFontFamily,
                            fontSize = 12.sp,
                            color = backdropInk.copy(alpha = 0.72f),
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
                    LaunchedEffect(track.id, initialLineIndex, selectableLines.size) {
                        if (selectableLines.isNotEmpty() && initialLineIndex > 0) {
                            listState.scrollToItem((initialLineIndex - 2).coerceAtLeast(0))
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(
                                start = 18.dp,
                                end = 18.dp,
                                top = 6.dp,
                                bottom = 92.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            itemsIndexed(selectableLines) { index, lineText ->
                                val isSelected = selectedRange?.contains(index) == true
                                val rowBg by animateColorAsState(
                                    targetValue = if (isSelected) backdropInk else backdropInk.copy(alpha = 0.08f),
                                    animationSpec = tween(160),
                                    label = "share_line_bg"
                                )
                                val rowFg by animateColorAsState(
                                    targetValue = if (isSelected) shareTintOn(backdropInk) else backdropInk.copy(alpha = 0.88f),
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
                                    Text(
                                        text = lineText,
                                        fontFamily = PoppinsFontFamily,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                        fontSize = 15.5.sp,
                                        lineHeight = 22.sp,
                                        color = rowFg,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp)
                                    )
                                }
                            }
                        }

                        // Floating Continue pill
                        val hasSelection = ShareLyricsSelection.lineCount(selectedRange) > 0
                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                savedSuccess = false
                                step = ShareLyricsStep.PREVIEW
                            },
                            enabled = hasSelection,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = backdropInk,
                                contentColor = shareTintOn(backdropInk),
                                disabledContainerColor = backdropInk.copy(alpha = 0.25f),
                                disabledContentColor = shareTintOn(backdropInk).copy(alpha = 0.55f)
                            ),
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 20.dp, bottom = 18.dp)
                        ) {
                            Text(
                                text = "Continue",
                                fontFamily = PoppinsFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Spacer(modifier = Modifier.height(6.dp))

                        ShareLyricsCard(
                            track = track,
                            lines = selectedLines,
                            backgroundColor = cardColor,
                            themePreset = selectedTheme,
                            seedColor = backdropSeed
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        // 5 Illustrated Theme Cards (Sakura, Midnight, Celestial, Journal, Aura)
                        Text(
                            text = "THEMES",
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.5.sp,
                            letterSpacing = 1.2.sp,
                            color = backdropInk.copy(alpha = 0.62f)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CardThemePreset.entries.forEach { preset ->
                                val isPicked = selectedTheme == preset
                                val previewBg = resolveCardBackgroundColor(preset, cardColor, backdropSeed)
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
                                            .size(42.dp)
                                            .clip(CircleShape)
                                            .border(
                                                width = ringWidth,
                                                color = if (isPicked) backdropInk else backdropInk.copy(alpha = 0.28f),
                                                shape = CircleShape
                                            )
                                            .padding(if (isPicked) 3.5.dp else 2.dp)
                                            .clip(CircleShape)
                                            .background(previewBg, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        ThemeSwatchMiniGlyph(preset = preset)
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = preset.displayName,
                                        fontFamily = InterFontFamily,
                                        fontWeight = if (isPicked) FontWeight.SemiBold else FontWeight.Normal,
                                        fontSize = 10.sp,
                                        color = if (isPicked) backdropInk else backdropInk.copy(alpha = 0.65f),
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // 5 Clean Matte Color Cards (Seed, Obsidian, Dusty Rose, Pine, Cream Paper)
                        Text(
                            text = "COLORS",
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.5.sp,
                            letterSpacing = 1.2.sp,
                            color = backdropInk.copy(alpha = 0.62f)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            palettes.forEach { swatchColor ->
                                val isPicked = selectedTheme == null && cardColor == swatchColor
                                val ringWidth by animateDpAsState(
                                    targetValue = if (isPicked) 2.5.dp else 1.dp,
                                    animationSpec = tween(150),
                                    label = "swatch_ring"
                                )
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .border(
                                            width = ringWidth,
                                            color = if (isPicked) backdropInk else backdropInk.copy(alpha = 0.28f),
                                            shape = CircleShape
                                        )
                                        .padding(if (isPicked) 3.5.dp else 2.dp)
                                        .clip(CircleShape)
                                        .background(swatchColor, CircleShape)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null
                                        ) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            savedSuccess = false
                                            selectedTheme = null
                                            cardColor = swatchColor
                                        }
                                )
                            }
                        }

                        if (selectableLines.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Tap down arrow to change lyrics",
                                fontFamily = InterFontFamily,
                                fontSize = 11.sp,
                                color = backdropInk.copy(alpha = 0.56f),
                                textAlign = TextAlign.Center
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    // Bottom Save & Share Capsule Buttons (SimpMusic style)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (!isWorking) {
                                    isWorking = true
                                    scope.launch {
                                        val res = saveLyricsCardToGallery(
                                            context = context,
                                            track = track,
                                            lines = selectedLines,
                                            backgroundColor = cardColor,
                                            themePreset = selectedTheme,
                                            seedColor = backdropSeed
                                        )
                                        isWorking = false
                                        if (res.isSuccess) {
                                            savedSuccess = true
                                            Toast.makeText(
                                                context,
                                                "Saved to Pictures/EcoDot",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        } else {
                                            Toast.makeText(
                                                context,
                                                "Could not save lyrics card",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                }
                            },
                            enabled = !isWorking,
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.2.dp, backdropInk.copy(alpha = 0.45f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = backdropInk
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(
                                imageVector = if (savedSuccess) SimpIcons.Check else SimpIcons.Download,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (savedSuccess) "Saved" else "Save",
                                fontFamily = PoppinsFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            )
                        }

                        Button(
                            onClick = {
                                if (!isWorking) {
                                    isWorking = true
                                    scope.launch {
                                        val res = shareLyricsCard(
                                            context = context,
                                            track = track,
                                            lines = selectedLines,
                                            backgroundColor = cardColor,
                                            themePreset = selectedTheme,
                                            seedColor = backdropSeed
                                        )
                                        isWorking = false
                                        if (res.isFailure) {
                                            Toast.makeText(
                                                context,
                                                "Could not share lyrics card",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                }
                            },
                            enabled = !isWorking,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = backdropInk,
                                contentColor = shareTintOn(backdropInk)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            if (isWorking) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = shareTintOn(backdropInk),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = SimpIcons.Share,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isWorking) "Creating…" else "Share",
                                fontFamily = PoppinsFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeSwatchMiniGlyph(preset: CardThemePreset) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = size.minDimension * 0.28f
        when (preset) {
            CardThemePreset.SAKURA_BLOOM -> {
                // 5-petal mini pink sakura dot
                for (i in 0 until 5) {
                    val rad = Math.toRadians((i * 72 - 90).toDouble())
                    val px = cx + (kotlin.math.cos(rad) * r * 0.62f).toFloat()
                    val py = cy + (kotlin.math.sin(rad) * r * 0.62f).toFloat()
                    drawCircle(color = Color(0xFFFBD2E0), radius = r * 0.42f, center = Offset(px, py))
                }
                drawCircle(color = Color(0xFF9F3B5F), radius = r * 0.25f, center = Offset(cx, cy))
            }
            CardThemePreset.MIDNIGHT_SKETCH -> {
                // Fine white 4-point star cross
                val s = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round)
                drawLine(Color.White, Offset(cx, cy - r), Offset(cx, cy + r), strokeWidth = s.width, cap = StrokeCap.Round)
                drawLine(Color.White, Offset(cx - r, cy), Offset(cx + r, cy), strokeWidth = s.width, cap = StrokeCap.Round)
                drawCircle(Color.White, radius = 1.8.dp.toPx(), center = Offset(cx, cy))
            }
            CardThemePreset.CELESTIAL_GOLD -> {
                val gold = preset.accentTint
                drawArc(
                    color = gold,
                    startAngle = 35f,
                    sweepAngle = 240f,
                    useCenter = false,
                    topLeft = Offset(cx - r * 0.85f, cy - r * 0.85f),
                    size = androidx.compose.ui.geometry.Size(r * 1.7f, r * 1.7f),
                    style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
                )
                drawCircle(gold, radius = 1.6.dp.toPx(), center = Offset(cx + r * 0.45f, cy - r * 0.45f))
            }
            CardThemePreset.PAPER_JOURNAL -> {
                val sage = preset.accentTint
                drawLine(
                    color = sage,
                    start = Offset(cx - r * 0.65f, cy + r * 0.7f),
                    end = Offset(cx + r * 0.65f, cy - r * 0.7f),
                    strokeWidth = 1.6.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawCircle(sage.copy(alpha = 0.75f), radius = 2.6.dp.toPx(), center = Offset(cx - r * 0.15f, cy - r * 0.2f))
                drawCircle(sage.copy(alpha = 0.75f), radius = 2.6.dp.toPx(), center = Offset(cx + r * 0.22f, cy + r * 0.18f))
            }
            CardThemePreset.SONIC_AURA -> {
                val thin = Stroke(width = 1.2.dp.toPx())
                drawCircle(Color.White.copy(alpha = 0.85f), radius = r * 0.45f, style = thin)
                drawCircle(Color.White.copy(alpha = 0.45f), radius = r * 0.90f, style = thin)
            }
        }
    }
}
