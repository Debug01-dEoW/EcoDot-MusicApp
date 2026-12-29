package com.example.ecodot.ui.components
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.theme.ContentCut
import com.example.ecodot.ui.theme.MusicNote
import com.example.ecodot.ui.theme.Pause
import com.example.ecodot.ui.theme.PlayArrow

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import com.example.ecodot.data.local.entities.Track
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import com.example.ecodot.ui.theme.poppinsFamily
import com.example.ecodot.ui.viewmodel.MusicViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RingtoneClipperBottomSheet(
    track: Track,
    viewModel: MusicViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val tokens = LocalEcoDotThemeTokens.current

    // Layout States
    var startOffsetMs by remember { mutableStateOf(0L) }
    var isSettingRingtone by remember { mutableStateOf(false) }
    var isPreviewPlaying by remember { mutableStateOf(false) }

    val trackDurationMs = track.duration.coerceAtLeast(30_000L)
    val maxStartOffsetMs = (trackDurationMs - 30_000L).coerceAtLeast(0L)

    // Preview Player lifecycle
    var previewPlayer by remember { mutableStateOf<ExoPlayer?>(null) }

    DisposableEffect(Unit) {
        val player = ExoPlayer.Builder(context).build().apply {
            val localFile = com.example.ecodot.playback.EcoDotDownloadService.findDownloadedFile(context, track.id)
            if (localFile != null && localFile.exists()) {
                setMediaItem(MediaItem.fromUri(Uri.fromFile(localFile)))
                prepare()
            }
        }
        previewPlayer = player
        onDispose {
            player.release()
        }
    }

    // Monitor preview duration limits
    LaunchedEffect(isPreviewPlaying, startOffsetMs) {
        if (isPreviewPlaying) {
            val player = previewPlayer ?: return@LaunchedEffect
            player.seekTo(startOffsetMs)
            player.play()

            while (isPreviewPlaying) {
                delay(100)
                val currentPos = player.currentPosition
                if (currentPos >= startOffsetMs + 30_000L || currentPos >= trackDurationMs) {
                    player.pause()
                    isPreviewPlaying = false
                }
            }
        } else {
            previewPlayer?.pause()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.surface,
        contentColor = tokens.textPrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = tokens.borderStrong) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 40.dp, top = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(tokens.surfaceElevated, CircleShape)
                        .border(0.8.dp, tokens.borderSubtle, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = SimpIcons.ContentCut,
                        contentDescription = null,
                        tint = tokens.accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(16.dp))
                Column {
                    Text(
                        text = "Set as Ringtone",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = poppinsFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 21.sp
                        ),
                        color = tokens.textPrimary
                    )
                    Text(
                        text = "Clip a 30-second window of the song",
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = InterFontFamily),
                        color = tokens.textSecondary
                    )
                }
            }

            // Track Details Card
            Card(
                colors = CardDefaults.cardColors(containerColor = tokens.surfaceElevated),
                shape = RoundedCornerShape(16.dp),
                border = borderStroke(tokens.borderSubtle),
                modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(tokens.surfaceHighest, RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = SimpIcons.MusicNote,
                            contentDescription = null,
                            tint = tokens.textSecondary
                        )
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            color = tokens.textPrimary,
                            fontWeight = FontWeight.Medium,
                            style = MaterialTheme.typography.bodyLarge.copy(fontFamily = InterFontFamily),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = track.artist,
                            color = tokens.textSecondary,
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = InterFontFamily),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Time Selector / Slider
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Start: ${formatMs(startOffsetMs)}",
                        color = tokens.textPrimary,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "End: ${formatMs((startOffsetMs + 30_000L).coerceAtMost(trackDurationMs))}",
                        color = tokens.textSecondary,
                        fontFamily = InterFontFamily
                    )
                }
                
                Slider(
                    value = startOffsetMs.toFloat(),
                    onValueChange = {
                        startOffsetMs = it.toLong()
                        isPreviewPlaying = false
                    },
                    valueRange = 0f..maxStartOffsetMs.toFloat(),
                    colors = SliderDefaults.colors(
                        activeTrackColor = tokens.accent,
                        inactiveTrackColor = tokens.surfaceHighest,
                        thumbColor = tokens.textPrimary
                    ),
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            }

            // Play/Pause Clip Preview Button
            Box(
                modifier = Modifier
                    .padding(vertical = 16.dp)
                    .size(60.dp)
                    .clip(CircleShape)
                    .background(if (isPreviewPlaying) tokens.accent else tokens.surfaceElevated)
                    .border(1.dp, if (isPreviewPlaying) Color.Transparent else tokens.borderSubtle, CircleShape)
                    .clickable { isPreviewPlaying = !isPreviewPlaying },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPreviewPlaying) SimpIcons.Pause else SimpIcons.PlayArrow,
                    contentDescription = "Preview Clip",
                    tint = if (isPreviewPlaying) tokens.onAccent else tokens.textPrimary,
                    modifier = Modifier.size(28.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Action Button
            Button(
                onClick = {
                    isSettingRingtone = true
                    isPreviewPlaying = false
                    viewModel.setTrackAsRingtone(track, startOffsetMs) { success, message ->
                        isSettingRingtone = false
                        if (success) {
                            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                            onDismiss()
                        } else if (message == "PERMISSION_REQUIRED") {
                            // Redirect to system write settings permission
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                                    data = Uri.parse("package:${context.packageName}")
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                                Toast.makeText(context, "Please allow WRITE_SETTINGS permission first.", Toast.LENGTH_LONG).show()
                            }
                        } else {
                            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                        }
                    }
                },
                enabled = !isSettingRingtone,
                colors = ButtonDefaults.buttonColors(
                    containerColor = tokens.accent,
                    contentColor = tokens.onAccent,
                    disabledContainerColor = tokens.accent.copy(alpha = 0.45f)
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(54.dp)
            ) {
                if (isSettingRingtone) {
                    CircularProgressIndicator(color = tokens.onAccent, modifier = Modifier.size(24.dp))
                } else {
                    Text(
                        text = "Set System Ringtone",
                        fontFamily = poppinsFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.5.sp,
                        color = tokens.onAccent
                    )
                }
            }
        }
    }
}

private fun borderStroke(color: Color) = androidx.compose.foundation.BorderStroke(
    width = 0.8.dp,
    color = color
)

private fun formatMs(ms: Long): String {
    val sec = (ms / 1000) % 60
    val min = (ms / 1000) / 60
    return String.format("%02d:%02d", min, sec)
}
