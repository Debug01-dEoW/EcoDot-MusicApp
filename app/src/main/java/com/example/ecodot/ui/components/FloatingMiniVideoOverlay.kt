package com.example.ecodot.ui.components

import android.view.LayoutInflater
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import com.example.ecodot.R
import com.example.ecodot.data.local.entities.Track
import com.example.ecodot.ui.theme.Close
import com.example.ecodot.ui.theme.OpenInFull
import com.example.ecodot.ui.theme.Pause
import com.example.ecodot.ui.theme.PlayArrow
import com.example.ecodot.ui.theme.SimpIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Pure clamp + corner-snap math for the draggable in-app mini video window.
 */
object MiniVideoBoundsMath {
    fun computeMiniWidthDp(screenWidthDp: Float, screenHeightDp: Float): Float {
        val minDim = minOf(screenWidthDp, screenHeightDp)
        return when {
            screenWidthDp < 360f -> (screenWidthDp * 0.56f).coerceIn(156f, 200f)
            screenWidthDp >= 720f -> (minDim * 0.34f).coerceIn(220f, 300f)
            else -> (screenWidthDp * 0.48f).coerceIn(176f, 232f)
        }
    }

    fun clampOffset(
        x: Float,
        y: Float,
        maxX: Float,
        maxY: Float,
        minX: Float = 0f,
        minY: Float = 0f
    ): Pair<Float, Float> {
        val cx = x.coerceIn(minX, maxX.coerceAtLeast(minX))
        val cy = y.coerceIn(minY, maxY.coerceAtLeast(minY))
        return cx to cy
    }

    fun snapHorizontalEdge(x: Float, minX: Float, maxX: Float): Float {
        val mid = (minX + maxX) * 0.5f
        return if (x >= mid) maxX else minX
    }
}

/**
 * Full-bleed live video surface rendered when Android System Picture-in-Picture is active.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun SystemPipVideoSurface(
    controller: Player?,
    modifier: Modifier = Modifier
) {
    val playerViewRef = remember { arrayOfNulls<PlayerView>(1) }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        if (controller != null) {
            AndroidView(
                factory = { ctx ->
                    (LayoutInflater.from(ctx).inflate(R.layout.responsive_player_video_view, null) as PlayerView).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        setShutterBackgroundColor(android.graphics.Color.BLACK)
                        setKeepContentOnPlayerReset(true)
                        player = controller
                        playerViewRef[0] = this
                    }
                },
                update = { pv ->
                    if (pv.player !== controller) pv.player = controller
                },
                modifier = Modifier.fillMaxSize()
            )
            DisposableEffect(controller) {
                onDispose { playerViewRef[0]?.player = null }
            }
        }
    }
}

/**
 * Draggable, corner-snapping in-app floating 16:9 mini-video window shown when the user hides
 * the full player while a music video is loaded. Responsive across phones, flip cover screens,
 * foldables, and tablets.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun FloatingMiniVideoOverlay(
    track: Track,
    controller: Player?,
    isPlaying: Boolean,
    onTogglePlayback: () -> Unit,
    onExpand: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    var showOverlayControls by remember { mutableStateOf(true) }

    LaunchedEffect(showOverlayControls, isPlaying) {
        if (showOverlayControls && isPlaying) {
            delay(3_200L)
            showOverlayControls = false
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .zIndex(50f)
    ) {
        val screenWidthDp = maxWidth.value
        val screenHeightDp = maxHeight.value
        val widthDp = MiniVideoBoundsMath.computeMiniWidthDp(screenWidthDp, screenHeightDp)
        val heightDp = widthDp * (9f / 16f)

        val marginPx = with(density) { 12.dp.toPx() }
        val topSafePx = with(density) { 78.dp.toPx() }
        val bottomSafePx = with(density) { 108.dp.toPx() }
        val winWPx = with(density) { widthDp.dp.toPx() }
        val winHPx = with(density) { heightDp.dp.toPx() }

        val minX = marginPx
        val maxX = (constraints.maxWidth.toFloat() - winWPx - marginPx).coerceAtLeast(minX)
        val minY = topSafePx.coerceAtMost((constraints.maxHeight.toFloat() - winHPx - marginPx).coerceAtLeast(marginPx))
        val maxY = (constraints.maxHeight.toFloat() - winHPx - bottomSafePx).coerceAtLeast(minY)

        val offsetX = remember { Animatable(maxX) }
        val offsetY = remember { Animatable(maxY) }

        // Keep window cleanly inside bounds whenever a foldable opens/closes or rotates.
        LaunchedEffect(minX, maxX, minY, maxY) {
            val (clampedX, clampedY) = MiniVideoBoundsMath.clampOffset(offsetX.value, offsetY.value, maxX, maxY, minX, minY)
            offsetX.snapTo(clampedX)
            offsetY.snapTo(clampedY)
        }

        val shape = RoundedCornerShape(18.dp)
        val playerViewRef = remember { arrayOfNulls<PlayerView>(1) }

        Box(
            modifier = Modifier
                .offset { IntOffset(offsetX.value.roundToInt(), offsetY.value.roundToInt()) }
                .width(widthDp.dp)
                .height(heightDp.dp)
                .shadow(18.dp, shape, ambientColor = Color.Black.copy(alpha = 0.7f), spotColor = Color.Black.copy(alpha = 0.9f))
                .clip(shape)
                .background(Color.Black, shape)
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0.08f))
                    ),
                    shape = shape
                )
                .pointerInput(minX, maxX, minY, maxY) {
                    detectDragGestures(
                        onDragEnd = {
                            val targetX = MiniVideoBoundsMath.snapHorizontalEdge(offsetX.value, minX, maxX)
                            scope.launch {
                                offsetX.animateTo(
                                    targetX,
                                    spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.82f)
                                )
                            }
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val (nx, ny) = MiniVideoBoundsMath.clampOffset(
                                offsetX.value + dragAmount.x,
                                offsetY.value + dragAmount.y,
                                maxX,
                                maxY,
                                minX,
                                minY
                            )
                            scope.launch {
                                offsetX.snapTo(nx)
                                offsetY.snapTo(ny)
                            }
                        }
                    )
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    if (showOverlayControls) onExpand() else showOverlayControls = true
                }
        ) {
            // Fallback artwork so mini-video is never a blank black rectangle while frames attach
            if (!track.albumArtUri.isNullOrBlank()) {
                AsyncImage(
                    model = track.albumArtUri,
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (controller != null) {
                AndroidView(
                    factory = { ctx ->
                        (LayoutInflater.from(ctx).inflate(R.layout.responsive_player_video_view, null) as PlayerView).apply {
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                            setKeepContentOnPlayerReset(true)
                            player = controller
                            playerViewRef[0] = this
                        }
                    },
                    update = { pv ->
                        if (pv.player !== controller) pv.player = controller
                    },
                    modifier = Modifier.fillMaxSize()
                )
                DisposableEffect(controller) {
                    onDispose { playerViewRef[0]?.player = null }
                }
            }

            // Soft edge scrim when controls are visible (bare icons — no circular containers)
            AnimatedVisibility(
                visible = showOverlayControls || !isPlaying,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.44f),
                                    Color.Black.copy(alpha = 0.16f),
                                    Color.Black.copy(alpha = 0.56f)
                                )
                            )
                        )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = androidx.compose.material3.ripple(
                                        bounded = false,
                                        color = Color.White.copy(alpha = 0.25f)
                                    ),
                                    onClick = onExpand
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = SimpIcons.OpenInFull,
                                contentDescription = "Expand player",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = androidx.compose.material3.ripple(
                                        bounded = false,
                                        color = Color.White.copy(alpha = 0.25f)
                                    ),
                                    onClick = onClose
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = SimpIcons.Close,
                                contentDescription = "Close mini video",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    // Center bare Play/Pause icon (no circular container)
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .align(Alignment.Center)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = androidx.compose.material3.ripple(
                                    bounded = false,
                                    color = Color.White.copy(alpha = 0.28f)
                                ),
                                onClick = onTogglePlayback
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) SimpIcons.Pause else SimpIcons.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = track.title,
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                shadow = Shadow(
                                    color = Color.Black.copy(alpha = 0.7f),
                                    offset = Offset(0f, 1f),
                                    blurRadius = 4f
                                )
                            ),
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                }
            }
        }
    }
}
