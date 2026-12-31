package com.example.ecodot.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.example.ecodot.ui.theme.Home
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import com.example.ecodot.ui.theme.QueueMusic
import com.example.ecodot.ui.theme.Search
import com.example.ecodot.ui.theme.SimpIcons
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import kotlin.math.PI
import kotlin.math.sin

/**
 * Aurora Bottom Strip + Active Soundwave Indicator Navigation Bar.
 *
 * Uses a unified smoked-glass pill container backed by Kyant Liquid Glass (`drawBackdrop` blur,
 * lens refraction, and gyroscope-reactive specular rim highlight) paired with a travelling warm-cool
 * aurora beam under the active icon, spring icon lift, and an animated playback soundwave pulse.
 */
@Composable
fun SimpBottomNavigationBar(
    currentRoute: String?,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = LocalBackdrop.current
) {
    val hapticFeedback = LocalHapticFeedback.current
    val tilt = LocalTiltState.current
    val glassEnabled = LocalLiquidGlassEnabled.current
    val glassTint = LocalLiquidGlassTint.current
    val snowEnabled = com.example.ecodot.ui.theme.LocalWinterSnowEnabled.current
    val tokens = LocalEcoDotThemeTokens.current
    val themePrimary = tokens.accent
    val coolColor = tokens.coolGradient
    val warmColor = tokens.warmGradient
    val capsuleBg = tokens.background
    val fallbackBg = tokens.surfaceElevated

    val safeNavigate: (String) -> Unit = { route ->
        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onNavigate(route)
    }

    val targetIndex = when (currentRoute) {
        "home" -> 0
        "search" -> 1
        "library" -> 2
        else -> 0
    }

    val animatedSlot by animateFloatAsState(
        targetValue = targetIndex.toFloat(),
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 360f),
        label = "aurora_slot"
    )

    val playbackStrength by animateFloatAsState(
        targetValue = if (tokens.isPlaying) 1f else 0f,
        animationSpec = tween(550, easing = FastOutSlowInEasing),
        label = "aurora_play_strength"
    )

    // Only tick the soundwave oscillator while audio/video is actively playing to save idle battery/GPU
    val wavePhase = if (tokens.isPlaying) {
        val waveTransition = rememberInfiniteTransition(label = "navbar_soundwave")
        val phase by waveTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1150, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "wave_phase"
        )
        phase
    } else {
        0f
    }

    val pillShape = remember { RoundedCornerShape(30.dp) }
    val rimBrush = remember(tilt.tiltX, tilt.tiltY) {
        createSpecularRimBrush(
            tiltX = tilt.tiltX,
            tiltY = tilt.tiltY,
            baseAlpha = 0.80f,
            secondaryAlpha = 0.32f
        )
    }

    val glassSurfaceModifier = remember(
        backdrop,
        glassEnabled,
        glassTint,
        pillShape,
        tilt.tiltX,
        tilt.tiltY,
        capsuleBg,
        fallbackBg,
        themePrimary
    ) {
        if (glassEnabled && backdrop != null) {
            val sheenScale = liquidGlassSheenScale(glassTint)
            val tintAlpha = liquidGlassAlpha(0.18f, glassTint)
            val scaledBlur = 6.5.dp * liquidGlassBlurScale(glassTint)
            Modifier.drawBackdrop(
                backdrop = backdrop,
                shape = { pillShape },
                highlight = {
                    Highlight(
                        style = HighlightStyle.Default(
                            angle = 45f + (tilt.tiltX * 35f) + (tilt.tiltY * 20f)
                        ),
                        width = 1.dp,
                        alpha = (0.82f * sheenScale).coerceAtMost(0.95f)
                    )
                },
                effects = {
                    vibrancy()
                    colorControls(
                        brightness = 0.05f,
                        contrast = 1f,
                        saturation = 1.5f
                    )
                    blur(scaledBlur.toPx())
                    if (size.minDimension > 2f) {
                        lens(
                            refractionHeight = size.minDimension / 4f,
                            refractionAmount = size.minDimension / 2f,
                            depthEffect = false
                        )
                    }
                },
                onDrawSurface = {
                    drawRect(Color.Black.copy(alpha = tintAlpha))
                }
            )
        } else {
            Modifier
                .clip(pillShape)
                .background(tokens.surfaceElevated, pillShape)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier.size(width = 252.dp, height = 60.dp)
        ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(glassSurfaceModifier)
                .clip(pillShape)
                .then(
                    if (glassEnabled) Modifier
                    else Modifier.border(
                        width = 0.8.dp,
                        brush = Brush.linearGradient(listOf(Color(0xFF2D313C), Color(0xFF22252E))),
                        shape = pillShape
                    )
                )
                .drawWithCache {
                    val corner = 30.dp.toPx()
                    val topBeamY = size.height * 0.10f
                    onDrawWithContent {
                        val slotWidth = size.width / 3f
                        val activeCenterX = (animatedSlot + 0.5f) * slotWidth
                        val blendT = (animatedSlot / 2f).coerceIn(0f, 1f)
                        val activeAuroraTint = lerp(coolColor, warmColor, blendT)

                        if (glassEnabled) {
                            // Soft inner frosted pill spotlight gliding smoothly behind active icon
                            val pillSpotlightBrush = Brush.radialGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.13f),
                                    themePrimary.copy(alpha = 0.12f + 0.06f * playbackStrength),
                                    Color.Transparent
                                ),
                                center = Offset(activeCenterX, size.height * 0.44f),
                                radius = slotWidth * 0.62f
                            )
                            drawRoundRect(
                                brush = pillSpotlightBrush,
                                cornerRadius = CornerRadius(corner, corner)
                            )
                        } else {
                            // Subtle matte active slot highlight
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.06f),
                                topLeft = Offset(animatedSlot * slotWidth + 6.dp.toPx(), 6.dp.toPx()),
                                size = Size(slotWidth - 12.dp.toPx(), size.height - 12.dp.toPx()),
                                cornerRadius = CornerRadius(corner, corner)
                            )
                        }

                        drawContent()

                        if (glassEnabled) {
                            // Travelling warm-cool neon aurora bloom hugging the bottom inner rim
                            val auroraBloom = Brush.radialGradient(
                                colors = listOf(
                                    activeAuroraTint.copy(alpha = 0.44f + 0.18f * playbackStrength),
                                    themePrimary.copy(alpha = 0.24f + 0.12f * playbackStrength),
                                    Color.Transparent
                                ),
                                center = Offset(activeCenterX, size.height * 0.96f),
                                radius = slotWidth * 0.82f
                            )
                            drawRoundRect(
                                brush = auroraBloom,
                                cornerRadius = CornerRadius(corner, corner),
                                blendMode = BlendMode.Plus
                            )

                            // Subtle upper prism glint tracking the active icon column
                            val glintBrush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.26f),
                                    Color.Transparent
                                ),
                                startX = activeCenterX - slotWidth * 0.36f,
                                endX = activeCenterX + slotWidth * 0.36f
                            )
                            drawLine(
                                brush = glintBrush,
                                start = Offset(activeCenterX - slotWidth * 0.34f, topBeamY * 0.25f),
                                end = Offset(activeCenterX + slotWidth * 0.34f, topBeamY * 0.25f),
                                strokeWidth = 1.1.dp.toPx()
                            )
                        }
                    }
                }
        ) {
            // Animated Active Soundwave / Aurora Beam Indicator along the bottom of the strip
            Canvas(modifier = Modifier.fillMaxSize()) {
                val slotWidth = size.width / 3f
                val activeCenterX = (animatedSlot + 0.5f) * slotWidth
                val blendT = (animatedSlot / 2f).coerceIn(0f, 1f)
                val barGradient = Brush.horizontalGradient(
                    colors = listOf(
                        lerp(coolColor, themePrimary, 0.35f),
                        themePrimary,
                        lerp(themePrimary, warmColor, 0.55f + 0.35f * blendT)
                    ),
                    startX = activeCenterX - 16.dp.toPx(),
                    endX = activeCenterX + 16.dp.toPx()
                )

                val bottomBaseY = size.height - 7.5.dp.toPx()
                if (playbackStrength > 0.08f) {
                    // 5 micro harmonic soundwave bars that morph smoothly into active pulse during playback
                    val barCount = 5
                    val barW = 2.6.dp.toPx()
                    val gap = 2.3.dp.toPx()
                    val totalW = barCount * barW + (barCount - 1) * gap
                    val startX = activeCenterX - totalW / 2f
                    val restH = 3.dp.toPx()

                    for (b in 0 until barCount) {
                        val harmonic = (sin(wavePhase + b * 1.18f) * 0.5f + 0.5f).coerceIn(0.15f, 1f)
                        val envelope = if (b == 2) 1.0f else if (b == 1 || b == 3) 0.82f else 0.58f
                        val maxPulseH = 7.2.dp.toPx() * envelope * (0.35f + 0.65f * harmonic)
                        val barH = restH + (maxPulseH - restH) * playbackStrength
                        val x = startX + b * (barW + gap)
                        drawRoundRect(
                            brush = barGradient,
                            topLeft = Offset(x, bottomBaseY - barH),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                        )
                    }
                } else {
                    // Sleek glowing aurora pill beam when idle/paused
                    val pillW = 22.dp.toPx()
                    val pillH = 3.dp.toPx()
                    drawRoundRect(
                        brush = barGradient,
                        topLeft = Offset(activeCenterX - pillW / 2f, bottomBaseY - pillH),
                        size = Size(pillW, pillH),
                        cornerRadius = CornerRadius(pillH / 2f, pillH / 2f)
                    )
                }
            }

            // Equal-width interactive icon buttons with upward spring lift
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AuroraNavIconButton(
                    icon = SimpIcons.Home,
                    contentDescription = "Home",
                    isSelected = targetIndex == 0,
                    onClick = { safeNavigate("home") },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                AuroraNavIconButton(
                    icon = SimpIcons.Search,
                    contentDescription = "Search",
                    isSelected = targetIndex == 1,
                    onClick = { safeNavigate("search") },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                AuroraNavIconButton(
                    icon = SimpIcons.QueueMusic,
                    contentDescription = "Library",
                    isSelected = targetIndex == 2,
                    onClick = { safeNavigate("library") },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }
        }

        CapsuleFrostbiteRim(
            cornerRadius = 30.dp,
            variant = 2,
            enabled = snowEnabled,
            modifier = Modifier.fillMaxSize()
        )
        }
    }
}

/**
 * Matching Aurora Vertical Liquid Glass Navigation Rail for landscape phones, foldables, and tablets.
 */
@Composable
fun SimpNavigationRail(
    currentRoute: String?,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = LocalBackdrop.current
) {
    val hapticFeedback = LocalHapticFeedback.current
    val tilt = LocalTiltState.current
    val glassEnabled = LocalLiquidGlassEnabled.current
    val glassTint = LocalLiquidGlassTint.current
    val snowEnabled = com.example.ecodot.ui.theme.LocalWinterSnowEnabled.current
    val tokens = LocalEcoDotThemeTokens.current
    val themePrimary = tokens.accent
    val coolColor = tokens.coolGradient
    val warmColor = tokens.warmGradient
    val capsuleBg = tokens.background
    val fallbackBg = tokens.surfaceElevated

    val safeNavigate: (String) -> Unit = { route ->
        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onNavigate(route)
    }

    val targetIndex = when (currentRoute) {
        "home" -> 0
        "search" -> 1
        "library" -> 2
        else -> 0
    }

    val animatedSlot by animateFloatAsState(
        targetValue = targetIndex.toFloat(),
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 360f),
        label = "rail_aurora_slot"
    )
    val playbackStrength by animateFloatAsState(
        targetValue = if (tokens.isPlaying) 1f else 0f,
        animationSpec = tween(550, easing = FastOutSlowInEasing),
        label = "rail_play_strength"
    )

    val pillShape = remember { RoundedCornerShape(29.dp) }
    val rimBrush = remember(tilt.tiltX, tilt.tiltY) {
        createSpecularRimBrush(tilt.tiltX, tilt.tiltY, baseAlpha = 0.80f, secondaryAlpha = 0.32f)
    }
    val glassSurfaceModifier = remember(
        backdrop,
        glassEnabled,
        glassTint,
        pillShape,
        tilt.tiltX,
        tilt.tiltY,
        capsuleBg,
        fallbackBg
    ) {
        if (glassEnabled && backdrop != null) {
            val sheenScale = liquidGlassSheenScale(glassTint)
            val tintAlpha = liquidGlassAlpha(0.18f, glassTint)
            val scaledBlur = 6.5.dp * liquidGlassBlurScale(glassTint)
            Modifier.drawBackdrop(
                backdrop = backdrop,
                shape = { pillShape },
                highlight = {
                    Highlight(
                        style = HighlightStyle.Default(
                            angle = 45f + (tilt.tiltX * 35f) + (tilt.tiltY * 20f)
                        ),
                        width = 1.dp,
                        alpha = (0.82f * sheenScale).coerceAtMost(0.95f)
                    )
                },
                effects = {
                    vibrancy()
                    colorControls(
                        brightness = 0.05f,
                        contrast = 1f,
                        saturation = 1.5f
                    )
                    blur(scaledBlur.toPx())
                    if (size.minDimension > 2f) {
                        lens(
                            refractionHeight = size.minDimension / 4f,
                            refractionAmount = size.minDimension / 2f,
                            depthEffect = false
                        )
                    }
                },
                onDrawSurface = {
                    drawRect(Color.Black.copy(alpha = tintAlpha))
                }
            )
        } else {
            Modifier
                .clip(pillShape)
                .background(tokens.surfaceElevated, pillShape)
        }
    }

    Column(
        modifier = modifier
            .padding(start = 10.dp)
            .width(58.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier.size(width = 58.dp, height = 198.dp)
        ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(glassSurfaceModifier)
                .clip(pillShape)
                .then(
                    if (glassEnabled) Modifier
                    else Modifier.border(
                        width = 0.8.dp,
                        brush = Brush.linearGradient(listOf(Color(0xFF2D313C), Color(0xFF22252E))),
                        shape = pillShape
                    )
                )
                .drawWithCache {
                    val cr = 29.dp.toPx()
                    onDrawWithContent {
                        val slotH = size.height / 3f
                        val centerY = (animatedSlot + 0.5f) * slotH
                        val activeTint = lerp(coolColor, warmColor, (animatedSlot / 2f).coerceIn(0f, 1f))
                        if (glassEnabled) {
                            drawRoundRect(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.12f),
                                        themePrimary.copy(alpha = 0.12f + 0.06f * playbackStrength),
                                        Color.Transparent
                                    ),
                                    center = Offset(size.width * 0.54f, centerY),
                                    radius = slotH * 0.65f
                                ),
                                cornerRadius = CornerRadius(cr, cr)
                            )
                        } else {
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.06f),
                                topLeft = Offset(6.dp.toPx(), animatedSlot * slotH + 6.dp.toPx()),
                                size = Size(size.width - 12.dp.toPx(), slotH - 12.dp.toPx()),
                                cornerRadius = CornerRadius(cr, cr)
                            )
                        }
                        drawContent()
                        if (glassEnabled) {
                            drawRoundRect(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        activeTint.copy(alpha = 0.42f + 0.16f * playbackStrength),
                                        themePrimary.copy(alpha = 0.22f),
                                        Color.Transparent
                                    ),
                                    center = Offset(size.width * 0.06f, centerY),
                                    radius = slotH * 0.78f
                                ),
                                cornerRadius = CornerRadius(cr, cr),
                                blendMode = BlendMode.Plus
                            )
                        }
                        val barH = 20.dp.toPx()
                        val barW = 3.dp.toPx()
                        drawRoundRect(
                            brush = Brush.verticalGradient(listOf(coolColor, themePrimary, warmColor)),
                            topLeft = Offset(5.dp.toPx(), centerY - barH / 2f),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                        )
                    }
                }
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AuroraNavIconButton(
                    icon = SimpIcons.Home,
                    contentDescription = "Home",
                    isSelected = targetIndex == 0,
                    onClick = { safeNavigate("home") },
                    liftHorizontally = true,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
                AuroraNavIconButton(
                    icon = SimpIcons.Search,
                    contentDescription = "Search",
                    isSelected = targetIndex == 1,
                    onClick = { safeNavigate("search") },
                    liftHorizontally = true,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
                AuroraNavIconButton(
                    icon = SimpIcons.QueueMusic,
                    contentDescription = "Library",
                    isSelected = targetIndex == 2,
                    onClick = { safeNavigate("library") },
                    liftHorizontally = true,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
            }
        }

        CapsuleFrostbiteRim(
            cornerRadius = 29.dp,
            variant = 3,
            enabled = snowEnabled,
            modifier = Modifier.fillMaxSize()
        )
        }
    }
}

/**
 * Interactive Aurora nav icon with spring upward lift, active glow, and tactile micro-bounce.
 */
@Composable
private fun AuroraNavIconButton(
    icon: ImageVector,
    contentDescription: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    liftHorizontally: Boolean = false,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val pressScale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.88f
            isSelected -> 1.07f
            else -> 1.0f
        },
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 520f),
        label = "aurora_icon_scale"
    )

    val liftPx by animateFloatAsState(
        targetValue = if (isSelected) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.66f, stiffness = 420f),
        label = "aurora_icon_lift"
    )

    val contentColor by animateColorAsState(
        targetValue = if (isSelected) Color.White else Color.White.copy(alpha = 0.56f),
        animationSpec = tween(180),
        label = "aurora_icon_color"
    )

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
                if (liftHorizontally) {
                    translationX = liftPx * 3.dp.toPx()
                } else {
                    translationY = -liftPx * 4.5.dp.toPx()
                }
            }
            .drawWithContent {
                drawContent()
                if (isPressed) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White.copy(alpha = 0.22f), Color.Transparent),
                            radius = size.minDimension * 0.45f
                        ),
                        blendMode = BlendMode.Plus
                    )
                }
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = contentColor,
            modifier = Modifier.size(24.dp)
        )
    }
}
