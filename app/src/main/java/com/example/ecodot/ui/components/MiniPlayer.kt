package com.example.ecodot.ui.components
import com.example.ecodot.ui.theme.Favorite
import com.example.ecodot.ui.theme.FavoriteBorder
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import com.example.ecodot.ui.theme.MusicNote

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.MarqueeAnimationMode
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.theme.Pause
import com.example.ecodot.ui.theme.PlayArrow
import com.example.ecodot.ui.theme.Explicit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.ecodot.LocalHazeState
import com.example.ecodot.data.local.entities.Track
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import dev.chrisbanes.haze.HazeDefaults
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.hazeEffect
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun MiniPlayer(
    track: Track?,
    isPlaying: Boolean,
    progress: Float = 0f,
    progressProvider: (() -> Float)? = null,
    positionFlow: kotlinx.coroutines.flow.StateFlow<Long>? = null,
    durationFlow: kotlinx.coroutines.flow.StateFlow<Long>? = null,
    onTogglePlayback: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit = {},
    onLike: (() -> Unit)? = null,
    isLiked: Boolean = false,
    onClick: () -> Unit,
    onClose: (() -> Unit)? = null,
    dominantColor: Color = Color(0xFF1E1F2A),
    hazeState: HazeState? = null,
    backdrop: Backdrop? = LocalBackdrop.current,
    modifier: Modifier = Modifier
) {
    if (track == null) return

    val coroutineScope = rememberCoroutineScope()
    val offsetX = remember { Animatable(0f) }
    val offsetY = remember { Animatable(0f) }
    val burstState = rememberHeartBurstState()
    val tilt = LocalTiltState.current
    val glassEnabled = LocalLiquidGlassEnabled.current
    val snowEnabled = com.example.ecodot.ui.theme.LocalWinterSnowEnabled.current
    val tokens = LocalEcoDotThemeTokens.current
    val surfaceBase = tokens.background
    val accentColor = tokens.accent
    val playGlowAlpha by animateFloatAsState(
        targetValue = if (isPlaying) 0.12f else 0f,
        animationSpec = tween(550),
        label = "mini_play_glow"
    )

    // Authentic SimpMusic Liquid Glass Capsule Shape (RoundedCornerShape 26dp)
    val miniPlayerShape = remember { RoundedCornerShape(26.dp) }
    val rimBrush = remember(tilt.tiltX, tilt.tiltY) {
        createSpecularRimBrush(
            tiltX = tilt.tiltX,
            tiltY = tilt.tiltY,
            baseAlpha = 0.78f,
            secondaryAlpha = 0.34f
        )
    }
    val matteSurfaceColor = remember(tokens.surfaceElevated, accentColor) {
        androidx.compose.ui.graphics.lerp(Color(0xFF181A20), accentColor.copy(alpha = 1f), 0.06f)
    }
    val matteBorderColor = Color(0xFF2B2F3A)

    val activeHazeState = hazeState ?: LocalHazeState.current

    // Crystal-Clear Liquid Glass when enabled; crisp solid matte pill when disabled
    val glassModifier = remember(
        backdrop,
        activeHazeState,
        glassEnabled,
        tilt.tiltX,
        tilt.tiltY,
        surfaceBase,
        accentColor,
        matteSurfaceColor,
        playGlowAlpha
    ) {
        if (glassEnabled && backdrop != null) {
            Modifier.drawBackdrop(
                backdrop = backdrop,
                shape = { miniPlayerShape },
                highlight = {
                    Highlight(
                        style = com.kyant.backdrop.highlight.HighlightStyle.Default(
                            angle = 45f + (tilt.tiltX * 35f) + (tilt.tiltY * 20f),
                            falloff = 1.0f
                        ),
                        width = 1.dp,
                        alpha = 0.86f
                    )
                },
                effects = {
                    vibrancy()
                    blur(14.dp.toPx())
                    if (size.minDimension > 2f) {
                        lens(
                            refractionHeight = 14.dp.toPx(),
                            refractionAmount = 24.dp.toPx(),
                            depthEffect = true
                        )
                    }
                },
                onDrawSurface = {
                    drawRect(Color(0xFF0A0C10).copy(alpha = 0.34f))
                    drawRect(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.12f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.16f)
                            )
                        )
                    )
                    drawRect(
                        Brush.horizontalGradient(
                            listOf(
                                tokens.coolGradient.copy(alpha = 0.06f + playGlowAlpha * 0.4f),
                                accentColor.copy(alpha = 0.04f),
                                tokens.warmGradient.copy(alpha = 0.05f + playGlowAlpha * 0.4f)
                            )
                        )
                    )
                }
            )
        } else if (glassEnabled) {
            Modifier
                .clip(miniPlayerShape)
                .hazeEffect(
                    state = activeHazeState,
                    style = HazeStyle(
                        backgroundColor = Color(0xFF101218).copy(alpha = 0.56f),
                        tint = HazeDefaults.tint(Color.White.copy(alpha = 0.04f)),
                        blurRadius = 14.dp,
                        noiseFactor = 0f
                    )
                )
                .background(tokens.surface.copy(alpha = 0.84f), miniPlayerShape)
                .border(0.85.dp, rimBrush, miniPlayerShape)
        } else {
            Modifier
                .clip(miniPlayerShape)
                .background(matteSurfaceColor, miniPlayerShape)
                .border(0.85.dp, matteBorderColor, miniPlayerShape)
        }
    }

    Box(
        modifier = modifier
            .offset { IntOffset(0, offsetY.value.roundToInt()) }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .shadow(
                    elevation = if (glassEnabled) 14.dp else 8.dp,
                    shape = miniPlayerShape,
                    clip = false,
                    ambientColor = Color.Black.copy(alpha = 0.50f),
                    spotColor = Color.Black.copy(alpha = 0.80f)
                )
                .then(glassModifier)
                .clip(miniPlayerShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick
                )
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onVerticalDrag = { change, dragAmount ->
                            if (offsetY.value + dragAmount > 0) {
                                coroutineScope.launch {
                                    change.consume()
                                    offsetY.animateTo(offsetY.value + 2 * dragAmount)
                                }
                            } else if (dragAmount < -15f) {
                                onClick()
                            }
                        },
                        onDragCancel = {
                            coroutineScope.launch { offsetY.animateTo(0f) }
                        },
                        onDragEnd = {
                            coroutineScope.launch {
                                if (offsetY.value > 70f) {
                                    onClose?.invoke() ?: onTogglePlayback()
                                }
                                offsetY.animateTo(0f)
                            }
                        }
                    )
                }
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp)
            ) {
                // Track Artwork + Title/Artist container with horizontal swipe
                Box(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                            .pointerInput(Unit) {
                                detectHorizontalDragGestures(
                                    onHorizontalDrag = { change, dragAmount ->
                                        coroutineScope.launch {
                                            change.consume()
                                            offsetX.animateTo(offsetX.value + dragAmount * 2)
                                        }
                                    },
                                    onDragCancel = {
                                        coroutineScope.launch {
                                            if (offsetX.value > 150f) {
                                                onSkipPrevious()
                                            } else if (offsetX.value < -120f) {
                                                onSkipNext()
                                            }
                                            offsetX.animateTo(0f)
                                        }
                                    },
                                    onDragEnd = {
                                        coroutineScope.launch {
                                            if (offsetX.value > 150f) {
                                                onSkipPrevious()
                                            } else if (offsetX.value < -120f) {
                                                onSkipNext()
                                            }
                                            offsetX.animateTo(0f)
                                        }
                                    }
                                )
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 40dp Artwork (SimpMusic ArtworkShape 8dp)
                        var miniArtworkUrl by remember(track.id, track.albumArtUri) {
                            mutableStateOf(track.albumArtUri)
                        }
                        AsyncImage(
                            model = coil.request.ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current)
                                .data(miniArtworkUrl)
                                .size(160, 160)
                                .crossfade(true)
                                .build(),
                            contentDescription = null,
                            placeholder = androidx.compose.ui.graphics.vector.rememberVectorPainter(SimpIcons.MusicNote),
                            error = androidx.compose.ui.graphics.vector.rememberVectorPainter(SimpIcons.MusicNote),
                            onError = {
                                val fallback = miniArtworkUrl?.replace("maxresdefault", "hqdefault")
                                if (fallback != null && fallback != miniArtworkUrl) {
                                    miniArtworkUrl = fallback
                                }
                            },
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(tokens.surfaceElevated)
                        )

                        Spacer(modifier = Modifier.width(10.dp))

                        // Title & Artist with continuous marquee (SimpMusic style)
                        AnimatedContent(
                            targetState = track,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.CenterStart,
                            transitionSpec = {
                                (slideInHorizontally { it } + fadeIn()).togetherWith(
                                    slideOutHorizontally { -it } + fadeOut()
                                )
                            },
                            label = "mini_track_info"
                        ) { curTrack ->
                            Column(
                                modifier = Modifier
                                    .wrapContentHeight()
                                    .fillMaxWidth()
                                    .padding(end = 4.dp),
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = curTrack.title,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 13.5.sp
                                    ),
                                    color = Color.White,
                                    maxLines = 1,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(
                                            if (isPlaying) {
                                                Modifier
                                                    .basicMarquee(
                                                        iterations = Int.MAX_VALUE,
                                                        animationMode = MarqueeAnimationMode.Immediately,
                                                        repeatDelayMillis = 2000,
                                                        initialDelayMillis = 2000,
                                                        spacing = androidx.compose.foundation.MarqueeSpacing(40.dp)
                                                    )
                                                    .focusable()
                                            } else Modifier
                                        )
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (curTrack.isExplicit || curTrack.title.contains("explicit", true) || curTrack.album.contains("explicit", true)) {
                                        ExplicitBadge(
                                            modifier = Modifier
                                                .padding(end = 4.dp)
                                        )
                                    }
                                    Text(
                                        text = curTrack.artist,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontSize = 11.5.sp
                                        ),
                                        color = Color.White.copy(alpha = 0.70f),
                                        maxLines = 1,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .then(
                                                if (isPlaying) {
                                                    Modifier
                                                        .basicMarquee(
                                                            iterations = Int.MAX_VALUE,
                                                            animationMode = MarqueeAnimationMode.Immediately
                                                        )
                                                        .focusable()
                                                } else Modifier
                                            )
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                // Heart like button with HeartBurst particle animation (SimpMusic exact)
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .heartBurst(burstState)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            if (!isLiked) burstState.fire()
                            onLike?.invoke()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Crossfade(targetState = isLiked, label = "mini_like_crossfade") { liked ->
                        Icon(
                            imageVector = if (liked) SimpIcons.Favorite else SimpIcons.FavoriteBorder,
                            contentDescription = "Like",
                            tint = if (liked) Color(0xFFFF3B5C) else Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(2.dp))

                // Play / Pause Button
                val playButtonBg = when {
                    !glassEnabled && isPlaying -> androidx.compose.ui.graphics.lerp(
                        Color(0xFF232630),
                        tokens.accent,
                        0.28f
                    )
                    !glassEnabled -> Color(0xFF232630)
                    isPlaying -> tokens.accent.copy(alpha = 0.24f)
                    else -> Color.White.copy(alpha = 0.14f)
                }
                val playButtonBorder = when {
                    !glassEnabled && isPlaying -> tokens.accent.copy(alpha = 0.45f)
                    !glassEnabled -> Color(0xFF343846)
                    isPlaying -> tokens.accent.copy(alpha = 0.45f)
                    else -> Color.White.copy(alpha = 0.22f)
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(playButtonBg, CircleShape)
                        .border(0.75.dp, playButtonBorder, CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onTogglePlayback
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) SimpIcons.Pause else SimpIcons.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))
            }

            // Isolated progress indicator so 250ms ticks never recompose parent MiniPlayer or MainActivity
            MiniPlayerProgressBar(
                progress = progress,
                progressProvider = progressProvider,
                positionFlow = positionFlow,
                durationFlow = durationFlow,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .align(Alignment.BottomCenter)
            )
        }
    }

    CapsuleSnowCap(
        cornerRadius = 26.dp,
        variant = 1,
        enabled = snowEnabled,
        modifier = Modifier.fillMaxSize()
    )

    MiniPlayerSantaHat(
        enabled = snowEnabled,
        modifier = Modifier
            .align(Alignment.TopStart)
            .offset(x = 8.dp, y = (-19).dp)
    )
    }
}

@Composable
private fun MiniPlayerProgressBar(
    progress: Float,
    progressProvider: (() -> Float)?,
    positionFlow: kotlinx.coroutines.flow.StateFlow<Long>?,
    durationFlow: kotlinx.coroutines.flow.StateFlow<Long>?,
    modifier: Modifier = Modifier
) {
    val posState = positionFlow?.collectAsState()
    val durState = durationFlow?.collectAsState()
    Box(modifier = modifier) {
        LinearProgressIndicator(
            progress = {
                val computed = when {
                    posState != null && durState != null -> {
                        val d = durState.value
                        if (d > 0L) posState.value.toFloat() / d.toFloat() else 0f
                    }
                    progressProvider != null -> progressProvider.invoke()
                    else -> progress
                }
                computed.coerceIn(0f, 1f)
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(1.5.dp)
                .clip(RoundedCornerShape(1.dp)),
            color = androidx.compose.ui.graphics.lerp(
                Color.White,
                LocalEcoDotThemeTokens.current.accent,
                0.35f
            ).copy(alpha = 0.90f),
            trackColor = Color.Transparent,
            strokeCap = StrokeCap.Round,
            drawStopIndicator = {}
        )
    }
}
