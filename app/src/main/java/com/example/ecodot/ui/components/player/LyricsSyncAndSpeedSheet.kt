package com.example.ecodot.ui.components.player

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ecodot.ui.components.LiquidGlassCapsule
import com.example.ecodot.ui.theme.*
import com.kyant.backdrop.Backdrop
import kotlin.math.roundToInt

/**
 * Shared live lyrics display configuration propagated down to all Now Playing styles and lyrics panels.
 */
@Immutable
data class LyricsDisplayConfig(
    val offsetMs: Int = 0,
    val romanizationEnabled: Boolean = true,
    val romanizationLanguages: Set<String> = emptySet(),
    val style: com.example.ecodot.data.local.prefs.LyricsStyle = com.example.ecodot.data.local.prefs.LyricsStyle.APPLE_MUSIC,
    val onSelectStyle: (com.example.ecodot.data.local.prefs.LyricsStyle) -> Unit = {},
    val provider: com.example.ecodot.data.remote.LyricsProvider = com.example.ecodot.data.remote.LyricsProvider.AUTO,
    val onSelectProvider: (com.example.ecodot.data.remote.LyricsProvider) -> Unit = {},
    val onAdjustOffset: (Int) -> Unit = {},
    val onResetOffset: () -> Unit = {}
)

val LocalLyricsDisplayConfig = compositionLocalOf { LyricsDisplayConfig() }

object LyricsTimingMath {
    const val STEP_MS = 100
    const val MIN_OFFSET_MS = -10_000
    const val MAX_OFFSET_MS = 10_000

    fun clampOffsetMs(offsetMs: Int): Int = offsetMs.coerceIn(MIN_OFFSET_MS, MAX_OFFSET_MS)

    fun effectiveLyricsPositionMs(rawPositionMs: Long, offsetMs: Int): Long =
        (rawPositionMs - offsetMs).coerceAtLeast(0L)

    fun seekPositionForLyricLineMs(lineTimeMs: Long, offsetMs: Int): Long =
        (lineTimeMs + offsetMs).coerceAtLeast(0L)

    fun formatSignedOffsetMs(offsetMs: Int): String = when {
        offsetMs > 0 -> "+$offsetMs ms"
        else -> "$offsetMs ms"
    }

    fun clampPlaybackSpeed(speed: Float): Float = speed.coerceIn(0.5f, 2.0f)

    fun clampPlaybackPitch(pitch: Float): Float = pitch.coerceIn(0.5f, 2.0f)

    fun snapToHundredth(value: Float, step: Float = 0.05f): Float =
        ((value / step).roundToInt() * step * 100f).roundToInt() / 100f
}

/**
 * Crystal Liquid Glass pill for adjusting live lyrics timing (`[-100 ms]  +200 ms  [+100 ms]  [↺]`).
 */
@Composable
fun LyricsOffsetControlBar(
    offsetMs: Int,
    backdrop: Backdrop?,
    onAdjustOffset: (Int) -> Unit,
    onResetOffset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current

    LiquidGlassCapsule(
        backdrop = backdrop,
        surfaceAlpha = 0.22f,
        blurDp = 14.dp,
        refractionHeightDp = 10.dp,
        refractionAmountDp = 18.dp,
        keepMatteWhenGlassOff = true,
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .clickable {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onAdjustOffset(-LyricsTimingMath.STEP_MS)
                },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .width(12.dp)
                    .height(2.dp)
                    .clip(CircleShape)
                    .background(Color.White)
            )
        }

        Text(
            text = LyricsTimingMath.formatSignedOffsetMs(offsetMs),
            color = Color.White,
            fontFamily = InterFontFamily,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier
                .widthIn(min = 66.dp)
                .padding(horizontal = 4.dp)
        )

        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .clickable {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onAdjustOffset(LyricsTimingMath.STEP_MS)
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = SimpIcons.Add,
                contentDescription = "Delay lyrics +100ms",
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
        }

        AnimatedVisibility(visible = offsetMs != 0) {
            Box(
                modifier = Modifier
                    .padding(start = 2.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        onResetOffset()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = SimpIcons.RestartAlt,
                    contentDescription = "Reset lyrics offset",
                    tint = Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

private data class AudioSpeedPreset(
    val label: String,
    val speed: Float,
    val pitch: Float
)

private val SPEED_PITCH_PRESETS = listOf(
    AudioSpeedPreset("Normal", 1.0f, 1.0f),
    AudioSpeedPreset("Slowed", 0.85f, 0.88f),
    AudioSpeedPreset("Chill", 0.92f, 1.0f),
    AudioSpeedPreset("Nightcore", 1.25f, 1.15f),
    AudioSpeedPreset("Fast 1.5×", 1.5f, 1.0f)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpeedPitchBottomSheet(
    speed: Float,
    pitch: Float,
    onUpdateParameters: (speed: Float, pitch: Float) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalEcoDotThemeTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetGesturesEnabled = false,
        containerColor = tokens.surface,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 12.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(tokens.borderStrong)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Speed & Pitch",
                        color = tokens.textPrimary,
                        fontFamily = poppinsFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 18.sp
                    )
                    Text(
                        text = "Applies live across seamless queue transitions",
                        color = tokens.textSecondary,
                        fontFamily = InterFontFamily,
                        fontSize = 12.sp
                    )
                }
                TextButton(onClick = onReset, enabled = speed != 1.0f || pitch != 1.0f) {
                    Text(
                        text = "Reset",
                        color = if (speed != 1.0f || pitch != 1.0f) tokens.accent else tokens.textMuted,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Quick Vibes Presets
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SPEED_PITCH_PRESETS.forEach { preset ->
                    val isSelected = kotlin.math.abs(speed - preset.speed) < 0.02f &&
                        kotlin.math.abs(pitch - preset.pitch) < 0.02f
                    Surface(
                        onClick = { onUpdateParameters(preset.speed, preset.pitch) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) tokens.accent else tokens.surfaceElevated,
                        border = if (isSelected) null else BorderStroke(0.75.dp, tokens.borderSubtle),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
                        ) {
                            Text(
                                text = preset.label,
                                color = if (isSelected) tokens.onAccent else tokens.textSecondary,
                                fontFamily = InterFontFamily,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Playback Speed Slider
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = tokens.surfaceElevated,
                border = BorderStroke(0.75.dp, tokens.borderSubtle)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Playback Speed",
                            color = tokens.textPrimary,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp
                        )
                        Text(
                            text = String.format(java.util.Locale.US, "%.2f×", speed),
                            color = tokens.accent,
                            fontFamily = poppinsFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                    }
                    Slider(
                        value = speed,
                        onValueChange = { raw ->
                            onUpdateParameters(LyricsTimingMath.snapToHundredth(raw), pitch)
                        },
                        valueRange = 0.5f..2.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = tokens.accent,
                            activeTrackColor = tokens.accent,
                            inactiveTrackColor = tokens.surfaceHighest
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { quick ->
                            val selected = kotlin.math.abs(speed - quick) < 0.02f
                            Surface(
                                onClick = { onUpdateParameters(quick, pitch) },
                                shape = CircleShape,
                                color = if (selected) tokens.accent.copy(alpha = 0.18f) else Color.Transparent,
                                border = BorderStroke(0.75.dp, if (selected) tokens.accent else tokens.borderSubtle)
                            ) {
                                Text(
                                    text = "${quick}×",
                                    color = if (selected) tokens.accent else tokens.textSecondary,
                                    fontFamily = InterFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Pitch Shift Slider
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = tokens.surfaceElevated,
                border = BorderStroke(0.75.dp, tokens.borderSubtle)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Vocal Pitch",
                            color = tokens.textPrimary,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp
                        )
                        Text(
                            text = String.format(java.util.Locale.US, "%.2f×", pitch),
                            color = tokens.accent,
                            fontFamily = poppinsFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                    }
                    Slider(
                        value = pitch,
                        onValueChange = { raw ->
                            onUpdateParameters(speed, LyricsTimingMath.snapToHundredth(raw))
                        },
                        valueRange = 0.75f..1.25f,
                        colors = SliderDefaults.colors(
                            thumbColor = tokens.accent,
                            activeTrackColor = tokens.accent,
                            inactiveTrackColor = tokens.surfaceHighest
                        )
                    )
                }
            }
        }
    }
}
