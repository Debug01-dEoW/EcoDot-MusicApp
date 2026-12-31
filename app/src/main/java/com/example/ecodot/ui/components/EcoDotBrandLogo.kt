package com.example.ecodot.ui.components

import android.net.Uri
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.ecodot.R
import com.example.ecodot.data.local.prefs.AppLogoStyle
import com.example.ecodot.util.AppIconManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Displays the user's selected EcoDot app logo emblem for Settings & auth headers.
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

@Immutable
internal data class WrappedSplashPalette(
    val backdrop: Color,
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val inkOnAccent: Color,
    val foregroundLogoRes: Int
)

/**
 * Pure palette & timing curve helpers retained for splash theme math and tests.
 */
internal object WrappedSplashMath {
    const val TOTAL_DURATION_MS = 2350

    fun paletteFor(style: AppLogoStyle): WrappedSplashPalette = when (style) {
        AppLogoStyle.PRISM_GOLD -> WrappedSplashPalette(
            backdrop = Color(0xFF070605),
            primary = Color(0xFFE6C67A),
            secondary = Color(0xFFB3842E),
            tertiary = Color(0xFFFFF2C6),
            inkOnAccent = Color(0xFF0D0A04),
            foregroundLogoRes = R.drawable.ic_logo_prism_gold_fg
        )
        AppLogoStyle.AURA_GRADIENT -> WrappedSplashPalette(
            backdrop = Color(0xFF06060B),
            primary = Color(0xFF9B5CFF),
            secondary = Color(0xFF28D7F5),
            tertiary = Color(0xFFFF4D8D),
            inkOnAccent = Color(0xFF07060B),
            foregroundLogoRes = R.drawable.ic_logo_prism_fg
        )
        AppLogoStyle.LIQUID_CRYSTAL -> WrappedSplashPalette(
            backdrop = Color(0xFF04080F),
            primary = Color(0xFF6CE5FF),
            secondary = Color(0xFF3E7BFA),
            tertiary = Color(0xFFE8F6FF),
            inkOnAccent = Color(0xFF04080F),
            foregroundLogoRes = R.drawable.ic_logo_prism_fg
        )
        AppLogoStyle.MONOCHROME_SATIN -> WrappedSplashPalette(
            backdrop = Color(0xFF050505),
            primary = Color(0xFFF4F4F5),
            secondary = Color(0xFF71717A),
            tertiary = Color(0xFFD4D4D8),
            inkOnAccent = Color(0xFF09090B),
            foregroundLogoRes = R.drawable.ic_logo_prism_fg
        )
        AppLogoStyle.CHROMATIC_GLASS -> WrappedSplashPalette(
            backdrop = Color(0xFF050508),
            primary = Color(0xFF00E5A0),
            secondary = Color(0xFFFF4D6D),
            tertiary = Color(0xFF4CC9F0),
            inkOnAccent = Color(0xFF050508),
            foregroundLogoRes = R.drawable.ic_logo_prism_fg
        )
    }

    fun smoothStep(value: Float, edge0: Float, edge1: Float): Float {
        if (edge1 <= edge0) return if (value >= edge1) 1f else 0f
        val x = ((value - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    fun easeOutBack(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        val c1 = 1.70158f
        val c3 = c1 + 1f
        val p = x - 1f
        return 1f + c3 * p * p * p + c1 * p * p
    }
}

/**
 * Two-stage full-screen splash overlay:
 * 1. Displays the Prism logo (`ic_logo_preview_prism`) seamlessly on pure black.
 * 2. Transitions straight into the `5.0s` watermark-free `res/raw/splash_screen.mp4`
 *    (real album covers flipping into the centered Prism logo, H.264 + synced AAC ident audio),
 *    muting automatically if external audio is already playing so it never clashes or steals focus.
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
    val logoAlpha = remember { Animatable(0f) }
    val logoScale = remember { Animatable(0.92f) }

    var logoPhaseDone by remember { mutableStateOf(false) }
    var isFirstFrameRendered by remember { mutableStateOf(false) }
    var isDismissing by remember { mutableStateOf(false) }

    val splashPlayer = remember(context) {
        val rawUri = Uri.parse("android.resource://${context.packageName}/${R.raw.splash_screen}")
        val am = context.getSystemService(android.content.Context.AUDIO_SERVICE) as? android.media.AudioManager
        val shouldPlaySound = am?.isMusicActive != true
        ExoPlayer.Builder(context).build().apply {
            setAudioAttributes(androidx.media3.common.AudioAttributes.DEFAULT, /* handleAudioFocus = */ false)
            volume = if (shouldPlaySound) 1f else 0f
            repeatMode = Player.REPEAT_MODE_OFF
            videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT
            setMediaItem(MediaItem.fromUri(rawUri))
            prepare()
            // Wait until the Prism logo intro phase finishes before playing video.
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
        // Phase 1: Prism logo intro on pure OLED black.
        launch {
            logoScale.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing)
            )
        }
        logoAlpha.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing)
        )
        delay(820L)
        logoPhaseDone = true

        // Phase 2: Play the 5.0s watermark-free splash video + synced stereo ident audio.
        splashPlayer.playWhenReady = true

        // Safety cap covering the 5.0s splash video in case a device decoder stalls near EOF.
        delay(6_500L)
        isDismissing = true
    }

    LaunchedEffect(isDismissing) {
        if (isDismissing) {
            launch {
                overlayScale.animateTo(
                    targetValue = 1.03f,
                    animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing)
                )
            }
            overlayAlpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing)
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
            exit = fadeOut(tween(380, easing = FastOutSlowInEasing))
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
