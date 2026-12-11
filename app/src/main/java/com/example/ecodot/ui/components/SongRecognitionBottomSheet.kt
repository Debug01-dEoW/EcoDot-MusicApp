package com.example.ecodot.ui.components
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.theme.Close
import com.example.ecodot.ui.theme.GraphicEq
import com.example.ecodot.ui.theme.Mic
import com.example.ecodot.ui.theme.MicOff
import com.example.ecodot.ui.theme.MusicNote
import com.example.ecodot.ui.theme.MusicOff
import com.example.ecodot.ui.theme.PlayArrow
import com.example.ecodot.ui.theme.Refresh
import com.example.ecodot.ui.theme.Replay

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.ecodot.recognition.Recognition
import com.example.ecodot.recognition.SongRecognizer
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import com.example.ecodot.ui.theme.poppinsFamily
import kotlinx.coroutines.launch

private val OrbSize = 220.dp
private val CoreSize = 100.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongRecognitionBottomSheet(
    onFind: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val tokens = LocalEcoDotThemeTokens.current

    fun hasMic() = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.RECORD_AUDIO
    ) == PackageManager.PERMISSION_GRANTED

    var micGranted by remember { mutableStateOf(hasMic()) }
    var attempt by remember { mutableIntStateOf(0) }
    var recognition by remember { mutableStateOf<Recognition>(Recognition.Listening) }

    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        micGranted = granted
    }

    LaunchedEffect(micGranted, attempt) {
        if (!micGranted) return@LaunchedEffect
        recognition = Recognition.Listening
        recognition = SongRecognizer.recognize(
            onIdentifying = { recognition = Recognition.Identifying }
        )
    }

    fun close(action: (() -> Unit)? = null) {
        scope.launch {
            sheetState.hide()
        }.invokeOnCompletion {
            action?.invoke()
            onDismiss()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.surface,
        contentColor = tokens.textPrimary,
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        scrimColor = Color.Black.copy(alpha = 0.65f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(top = 16.dp, bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Drag Handle
            Box(
                modifier = Modifier
                    .width(38.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(tokens.borderStrong)
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Header Row: Title & Close Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = SimpIcons.GraphicEq,
                        contentDescription = null,
                        tint = tokens.accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Song Recognition",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = poppinsFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 17.sp
                        ),
                        color = tokens.textPrimary
                    )
                }

                IconButton(
                    onClick = { close() },
                    modifier = Modifier.size(32.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .background(tokens.surfaceElevated, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = SimpIcons.Close,
                            contentDescription = "Close",
                            tint = tokens.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            // Body Content based on recognition state
            when {
                !micGranted -> {
                    RecognitionOrb(
                        icon = SimpIcons.MicOff,
                        muted = true
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Text(
                        text = "Microphone Permission Required",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = poppinsFamily,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = tokens.textPrimary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "EcoDot needs microphone access to listen and identify songs playing nearby.",
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = InterFontFamily),
                        color = tokens.textSecondary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Button(
                        onClick = {
                            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.accent,
                            contentColor = tokens.onAccent
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(0.8f).height(48.dp)
                    ) {
                        Icon(SimpIcons.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Grant Permission", fontWeight = FontWeight.SemiBold, fontFamily = poppinsFamily)
                    }
                }

                recognition is Recognition.Found -> {
                    val found = recognition as Recognition.Found
                    Box(
                        modifier = Modifier
                            .size(180.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(tokens.surfaceElevated)
                            .border(0.8.dp, tokens.borderSubtle, RoundedCornerShape(20.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!found.coverArt.isNullOrEmpty()) {
                            AsyncImage(
                                model = found.coverArt,
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Icon(
                                imageVector = SimpIcons.MusicNote,
                                contentDescription = null,
                                tint = tokens.accent,
                                modifier = Modifier.size(60.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Text(
                        text = found.title,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = poppinsFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 20.sp
                        ),
                        color = tokens.textPrimary,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = found.artist,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = InterFontFamily,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Normal
                        ),
                        color = tokens.textSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(28.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = { attempt++ },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(16.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, tokens.borderStrong)
                        ) {
                            Icon(SimpIcons.Replay, contentDescription = null, tint = tokens.textPrimary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Listen Again", color = tokens.textPrimary, fontWeight = FontWeight.Medium, fontFamily = InterFontFamily)
                        }

                        Button(
                            onClick = {
                                val query = "${found.title} ${found.artist}".trim()
                                close { onFind(query) }
                            },
                            modifier = Modifier
                                .weight(1.3f)
                                .height(48.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.accent,
                                contentColor = tokens.onAccent
                            )
                        ) {
                            Icon(SimpIcons.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Play & Search", fontWeight = FontWeight.SemiBold, fontFamily = poppinsFamily)
                        }
                    }
                }

                recognition is Recognition.NoMatch || recognition is Recognition.Failed -> {
                    RecognitionOrb(
                        icon = SimpIcons.MusicOff,
                        muted = true
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Text(
                        text = if (recognition is Recognition.NoMatch) "No Song Identified" else "Recognition Interrupted",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = poppinsFamily,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = tokens.textPrimary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Try holding your phone closer to the speakers and make sure there is minimal background noise.",
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = InterFontFamily),
                        color = tokens.textSecondary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Button(
                        onClick = { attempt++ },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.accent,
                            contentColor = tokens.onAccent
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(0.75f).height(48.dp)
                    ) {
                        Icon(SimpIcons.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Try Again", fontWeight = FontWeight.SemiBold, fontFamily = poppinsFamily)
                    }
                }

                else -> {
                    val isListening = recognition is Recognition.Listening
                    RecognitionOrb(
                        icon = if (isListening) SimpIcons.GraphicEq else SimpIcons.MusicNote,
                        listening = isListening
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Text(
                        text = if (isListening) "Listening for music..." else "Identifying song...",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = poppinsFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 18.sp
                        ),
                        color = tokens.textPrimary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (isListening) "Make sure music is playing nearby" else "Matching audio with Shazam...",
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = InterFontFamily),
                        color = tokens.textSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun RecognitionOrb(
    icon: ImageVector,
    muted: Boolean = false,
    listening: Boolean = false
) {
    val tokens = LocalEcoDotThemeTokens.current
    Box(
        modifier = Modifier.size(if (muted) 140.dp else OrbSize),
        contentAlignment = Alignment.Center
    ) {
        if (listening) {
            val progress by rememberInfiniteTransition(label = "rings").animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing)),
                label = "ring_anim"
            )

            Canvas(modifier = Modifier.size(OrbSize)) {
                val stroke = 2.5.dp.toPx()
                val from = CoreSize.toPx() / 2
                val to = size.minDimension / 2 - stroke / 2
                for (k in 0..1) {
                    val p = (progress + k / 2f) % 1f
                    drawCircle(
                        color = tokens.accent,
                        radius = from + (to - from) * p,
                        alpha = 0.6f * (1f - p),
                        style = Stroke(stroke)
                    )
                }
            }
        }

        val orbBgBrush = remember(muted, tokens.accent, tokens.warmGradient, tokens.coolGradient, tokens.surfaceElevated) {
            if (muted) Brush.linearGradient(listOf(tokens.surfaceElevated, tokens.surfaceElevated))
            else Brush.radialGradient(
                listOf(
                    tokens.accent,
                    androidx.compose.ui.graphics.lerp(tokens.warmGradient, tokens.coolGradient, 0.25f)
                )
            )
        }

        Box(
            modifier = Modifier
                .size(CoreSize)
                .clip(CircleShape)
                .background(orbBgBrush)
                .border(
                    width = 1.5.dp,
                    color = if (muted) tokens.borderSubtle else tokens.borderStrong,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (muted) tokens.textMuted else tokens.onAccent,
                modifier = Modifier.size(46.dp)
            )
        }
    }
}
