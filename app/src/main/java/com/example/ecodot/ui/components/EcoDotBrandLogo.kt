package com.example.ecodot.ui.components

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.RawResourceDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.ecodot.R
import com.example.ecodot.data.local.prefs.AppLogoStyle
import com.example.ecodot.util.AppIconManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Displays the user's selected EcoDot app logo emblem for Settings & pre-frame splash states.
 */
@Composable
fun EcoDotBrandMark(
    modifier: Modifier = Modifier,
    style: AppLogoStyle = AppLogoStyle.AURA_GRADIENT,
    size: Dp = 64.dp,
    showBadge: Boolean = true,
    showAmbientGlow: Boolean = true
) {
    val shape = RoundedCornerShape(percent = 24)
    Image(
        painter = painterResource(id = AppIconManager.previewDrawableFor(style)),
        contentDescription = "EcoDot Logo",
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(size)
            .clip(shape)
            .then(
                if (showBadge) {
                    Modifier.border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = 0.14f),
                        shape = shape
                    )
                } else {
                    Modifier
                }
            )
    )
}

/**
 * Two-stage full-screen splash overlay:
 * 1. Displays the Prism logo (`ic_logo_preview_prism`) seamlessly on pure black.
 * 2. Pre-prepares and transitions directly into the cleaned watermark-free `res/raw/splash_screen.mp4`
 *    with its stereo AAC audio track and smooth fade-out at completion.
 * No skip button is shown.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun EcoDotSplashOverlay(
    @Suppress("UNUSED_PARAMETER") logoStyle: AppLogoStyle = AppLogoStyle.CHROMATIC_GLASS,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val overlayAlpha = remember { Animatable(1f) }
    val overlayScale = remember { Animatable(1f) }
    val audioVolume = remember { Animatable(1f) }
    val logoAlpha = remember { Animatable(0f) }
    val logoScale = remember { Animatable(0.90f) }

    var logoPhaseDone by remember { mutableStateOf(false) }
    var isFirstFrameRendered by remember { mutableStateOf(false) }
    var isDismissing by remember { mutableStateOf(false) }

    val splashPlayer = remember(context) {
        val rawUri = RawResourceDataSource.buildRawResourceUri(R.raw.splash_screen)
        val splashAudioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .setUsage(C.USAGE_MEDIA)
            .build()
        ExoPlayer.Builder(context).build().apply {
            setAudioAttributes(splashAudioAttributes, true)
            volume = 1f
            repeatMode = Player.REPEAT_MODE_OFF
            videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT
            setMediaItem(MediaItem.fromUri(rawUri))
            prepare()
            // Wait until the Prism logo intro phase completes before starting video & audio.
            playWhenReady = false
        }
    }

    DisposableEffect(splashPlayer) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                isFirstFrameRendered = true
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    isDismissing = true
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                isDismissing = true
            }
        }
        splashPlayer.addListener(listener)
        onDispose {
            splashPlayer.removeListener(listener)
            splashPlayer.stop()
            splashPlayer.release()
        }
    }

    LaunchedEffect(Unit) {
        // Phase 1: Prism logo intro on pure black.
        launch {
            logoScale.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing)
            )
        }
        logoAlpha.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing)
        )
        delay(980L)
        logoPhaseDone = true

        // Phase 2: Start cleaned watermark-free splash video + audio.
        splashPlayer.playWhenReady = true

        // Safety cap covering full 10.03s video in case a device decoder stalls near EOF.
        delay(12_500L)
        isDismissing = true
    }

    LaunchedEffect(isDismissing) {
        if (isDismissing) {
            launch {
                audioVolume.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
                ) {
                    splashPlayer.volume = value
                }
            }
            launch {
                overlayScale.animateTo(
                    targetValue = 1.035f,
                    animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
                )
            }
            overlayAlpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
            )
            onFinished()
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = overlayAlpha.value
                scaleX = overlayScale.value
                scaleY = overlayScale.value
            }
            .background(Color.Black)
            // Absorb taps during splash without skipping or clicking through to content underneath.
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            ),
        contentAlignment = Alignment.Center
    ) {
        val isLandscape = maxWidth > maxHeight
        val targetResizeMode = if (isLandscape) {
            AspectRatioFrameLayout.RESIZE_MODE_FIT
        } else {
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        }

        AndroidView(
            factory = { ctx ->
                (LayoutInflater.from(ctx).inflate(R.layout.splash_video_view, null) as PlayerView).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    useController = false
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    resizeMode = targetResizeMode
                    player = splashPlayer
                }
            },
            update = { playerView ->
                if (playerView.player !== splashPlayer) {
                    playerView.player = splashPlayer
                }
                if (playerView.resizeMode != targetResizeMode) {
                    playerView.resizeMode = targetResizeMode
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Seamless pure-black Prism logo cover shown first, fading cleanly into video frame 0.
        AnimatedVisibility(
            visible = !logoPhaseDone || !isFirstFrameRendered,
            enter = fadeIn(tween(80)),
            exit = fadeOut(tween(420, easing = FastOutSlowInEasing))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_logo_preview_prism),
                    contentDescription = "EcoDot Logo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(210.dp)
                        .graphicsLayer {
                            alpha = logoAlpha.value
                            scaleX = logoScale.value
                            scaleY = logoScale.value
                        }
                )
            }
        }
    }
}
