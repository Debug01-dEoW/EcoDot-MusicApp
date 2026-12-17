package com.example.ecodot.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.example.ecodot.data.local.prefs.ThemeColorSource
import com.example.ecodot.data.local.prefs.ThemeMode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Centralized theme token contract exposed app-wide via [LocalEcoDotThemeTokens].
 * Every screen, dialog, bottom sheet, and player chrome consumes these tokens so
 * theme switches and music-reactive gradients stay unified across the entire product.
 */
@Immutable
data class EcoDotThemeTokens(
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceHighest: Color,
    val borderSubtle: Color,
    val borderStrong: Color,
    val accent: Color,
    val onAccent: Color,
    val secondaryAccent: Color,
    val coolGradient: Color,
    val warmGradient: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val isPureBlack: Boolean,
    val isPlaying: Boolean
)

val LocalWinterSnowEnabled = staticCompositionLocalOf { true }

val LocalEcoDotThemeTokens = staticCompositionLocalOf {
    EcoDotThemeTokens(
        background = PureBlack,
        surface = OledSurface,
        surfaceElevated = OledSurfaceElevated,
        surfaceHighest = OledSurfaceHighest,
        borderSubtle = OledBorderSubtle,
        borderStrong = OledBorderStrong,
        accent = PrimaryDark,
        onAccent = OnPrimaryDark,
        secondaryAccent = SecondaryDark,
        coolGradient = Color(0xFF1D4E89),
        warmGradient = Color(0xFFD97736),
        textPrimary = OnBackgroundDark,
        textSecondary = Color.White.copy(alpha = 0.68f),
        textMuted = Color.White.copy(alpha = 0.46f),
        isPureBlack = true,
        isPlaying = false
    )
}

private val DarkColorScheme = darkColorScheme(
    primary = PrimaryDark,
    onPrimary = OnPrimaryDark,
    primaryContainer = PrimaryContainerDark,
    onPrimaryContainer = OnPrimaryContainerDark,
    secondary = SecondaryDark,
    onSecondary = OnSecondaryDark,
    secondaryContainer = SecondaryContainerDark,
    onSecondaryContainer = OnSecondaryContainerDark,
    tertiary = TertiaryDark,
    onTertiary = OnTertiaryDark,
    tertiaryContainer = TertiaryContainerDark,
    onTertiaryContainer = OnTertiaryContainerDark,
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
    background = BackgroundDark,
    onBackground = OnBackgroundDark,
    surface = SurfaceDark,
    onSurface = OnSurfaceDark,
    surfaceContainerLow = OledSurfaceLow,
    surfaceContainer = OledSurface,
    surfaceContainerHigh = OledSurfaceElevated,
    surfaceContainerHighest = OledSurfaceHighest,
    surfaceVariant = OledSurface,
    outlineVariant = OledBorderSubtle
)

private val LightColorScheme = lightColorScheme(
    primary = PrimaryLight,
    onPrimary = OnPrimaryLight,
    primaryContainer = PrimaryContainerLight,
    onPrimaryContainer = OnPrimaryContainerLight,
    secondary = SecondaryLight,
    onSecondary = OnSecondaryLight,
    secondaryContainer = SecondaryContainerLight,
    onSecondaryContainer = OnSecondaryContainerLight,
    tertiary = TertiaryLight,
    onTertiary = OnTertiaryLight,
    tertiaryContainer = TertiaryContainerLight,
    onTertiaryContainer = OnTertiaryContainerLight,
    error = ErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
    background = BackgroundLight,
    onBackground = OnBackgroundLight,
    surface = SurfaceLight,
    onSurface = OnSurfaceLight,
)

val LocalAestheticThemeSpec = staticCompositionLocalOf<AestheticThemeSpec?> { null }

@Composable
fun EcoDotTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    themeMode: ThemeMode = ThemeMode.OLED_BLACK,
    dominantColor: Color? = null,
    accentColor: Color? = null,
    themeSpec: AestheticThemeSpec? = null,
    isPlaying: Boolean = false,
    content: @Composable () -> Unit
) {
    val isPureBlack = themeMode == ThemeMode.OLED_BLACK
    val isSlate = themeMode == ThemeMode.DARK_SLATE
    val baseBg = if (isSlate) {
        themeSpec?.slateBackground ?: SlateBackground
    } else {
        PureBlack
    }
    val baseCard = if (isSlate) {
        themeSpec?.slateCardColor ?: SlateSurface
    } else {
        themeSpec?.oledCardColor ?: OledSurface
    }

    val context = LocalContext.current
    val resolvedPrimary = themeSpec?.accentColor ?: accentColor ?: PrimaryDark
    val resolvedGlow = themeSpec?.dominantGlowColor ?: dominantColor ?: Color(0xFF1D4E89)
    val resolvedSecondary = themeSpec?.secondaryGlowColor ?: resolvedPrimary.copy(alpha = 0.85f)
    val resolvedCool = themeSpec?.coolGlowColor ?: resolvedGlow
    val resolvedWarm = themeSpec?.warmGlowColor ?: resolvedSecondary

    val bg = remember(isSlate, baseBg, resolvedGlow) {
        if (isSlate) {
            val mixWeight = 0.06f
            Color(
                red = resolvedGlow.red * mixWeight + baseBg.red * (1f - mixWeight),
                green = resolvedGlow.green * mixWeight + baseBg.green * (1f - mixWeight),
                blue = resolvedGlow.blue * mixWeight + baseBg.blue * (1f - mixWeight)
            )
        } else {
            PureBlack
        }
    }

    val highCard = remember(baseCard, isSlate) {
        if (isSlate) SlateSurfaceElevated else OledSurfaceElevated
    }
    val highestCard = remember(baseCard, isSlate) {
        if (isSlate) SlateSurfaceHighest else OledSurfaceHighest
    }
    val surfaceLow = remember(isSlate) {
        if (isSlate) SlateSurfaceLow else OledSurfaceLow
    }
    val onAccent = remember(resolvedPrimary) {
        if (resolvedPrimary.luminance() > 0.48f) Color(0xFF0A0B0F) else Color.White
    }

    val colorScheme = remember(
        themeMode,
        darkTheme,
        dynamicColor,
        resolvedGlow,
        resolvedPrimary,
        resolvedSecondary,
        resolvedWarm,
        bg,
        baseCard,
        surfaceLow,
        highCard,
        highestCard,
        onAccent,
        isSlate
    ) {
        when {
            dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }
            else -> darkColorScheme(
                primary = resolvedPrimary,
                onPrimary = onAccent,
                primaryContainer = resolvedPrimary.copy(alpha = 0.16f),
                onPrimaryContainer = resolvedPrimary,
                secondary = resolvedSecondary,
                onSecondary = if (resolvedSecondary.luminance() > 0.48f) Color(0xFF0A0B0F) else Color.White,
                secondaryContainer = resolvedWarm.copy(alpha = 0.15f),
                onSecondaryContainer = Color(0xFFF6EFE8),
                tertiary = resolvedWarm,
                onTertiary = if (resolvedWarm.luminance() > 0.48f) Color(0xFF0A0B0F) else Color.White,
                background = bg,
                onBackground = OnBackgroundDark,
                surface = bg,
                onSurface = OnBackgroundDark,
                surfaceContainerLow = surfaceLow,
                surfaceContainer = baseCard,
                surfaceContainerHigh = highCard,
                surfaceContainerHighest = highestCard,
                surfaceVariant = baseCard,
                outline = OledBorderStrong,
                outlineVariant = OledBorderSubtle,
                onSurfaceVariant = Color.White.copy(alpha = 0.68f),
                error = ErrorDark,
                onError = OnErrorDark
            )
        }
    }

    val tokens = remember(
        bg,
        baseCard,
        highCard,
        highestCard,
        resolvedPrimary,
        onAccent,
        resolvedSecondary,
        resolvedCool,
        resolvedWarm,
        isPureBlack,
        isPlaying
    ) {
        EcoDotThemeTokens(
            background = bg,
            surface = baseCard,
            surfaceElevated = highCard,
            surfaceHighest = highestCard,
            borderSubtle = OledBorderSubtle,
            borderStrong = OledBorderStrong,
            accent = resolvedPrimary,
            onAccent = onAccent,
            secondaryAccent = resolvedSecondary,
            coolGradient = resolvedCool,
            warmGradient = resolvedWarm,
            textPrimary = OnBackgroundDark,
            textSecondary = Color.White.copy(alpha = 0.68f),
            textMuted = Color.White.copy(alpha = 0.46f),
            isPureBlack = isPureBlack,
            isPlaying = isPlaying
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        LaunchedEffect(view, bg) {
            val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
            window.statusBarColor = Color.Transparent.toArgb()
            window.navigationBarColor = bg.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = false
            WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = false
        }
    }

    CompositionLocalProvider(
        LocalAestheticThemeSpec provides themeSpec,
        LocalEcoDotThemeTokens provides tokens
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}

/**
 * Centralized, GPU-only cool + warm ambient gradient backdrop reactive to music playback.
 * When [isPlaying] is true, gently shifts ambient cool & warm radial light fields in the
 * draw phase without triggering Compose tree recompositions.
 * When paused, settles cleanly at rest with zero infinite animation ticker running.
 */
@Composable
fun EcoDotAmbientBackdrop(
    modifier: Modifier = Modifier,
    isPlaying: Boolean = LocalEcoDotThemeTokens.current.isPlaying,
    coolColorOverride: Color? = null,
    warmColorOverride: Color? = null,
    topIntensity: Float = 1.0f,
    drawBaseBackground: Boolean = true,
    animateDrift: Boolean = false
) {
    val tokens = LocalEcoDotThemeTokens.current
    val coolTarget = coolColorOverride ?: tokens.coolGradient
    val warmTarget = warmColorOverride ?: tokens.warmGradient

    val animatedCoolState = animateColorAsState(
        targetValue = coolTarget,
        animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing),
        label = "ambient_cool"
    )
    val animatedWarmState = animateColorAsState(
        targetValue = warmTarget,
        animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing),
        label = "ambient_warm"
    )
    val playbackGainState = animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = tween(durationMillis = 1000, easing = FastOutSlowInEasing),
        label = "ambient_play_gain"
    )
    val shouldAnimateDrift by remember(animateDrift, isPlaying) {
        derivedStateOf { animateDrift && (isPlaying || playbackGainState.value > 0.01f) }
    }
    val driftPhaseState: State<Float> = if (shouldAnimateDrift) {
        val infinite = rememberInfiniteTransition(label = "ecodot_ambient_flow")
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 11000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "ambient_drift_phase"
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .then(if (drawBaseBackground) Modifier.background(tokens.background) else Modifier)
            .drawBehind {
                val w = size.width
                val h = size.height
                if (w <= 0f || h <= 0f) return@drawBehind

                // Read animated states strictly inside drawBehind to avoid 120Hz recompositions.
                val animatedCool = animatedCoolState.value
                val animatedWarm = animatedWarmState.value
                val playbackGain = playbackGainState.value
                val driftPhase = driftPhaseState.value

                val breathe = 0.5f + 0.5f * sin(driftPhase)
                val coolAlpha = ((0.14f + 0.08f * playbackGain * (0.35f + 0.65f * breathe)) * topIntensity)
                    .coerceIn(0f, 0.36f)
                val warmAlpha = ((0.10f + 0.08f * playbackGain * (0.35f + 0.65f * (1f - breathe))) * topIntensity)
                    .coerceIn(0f, 0.32f)

                val coolCenter = Offset(
                    x = w * (0.24f + 0.07f * playbackGain * cos(driftPhase)),
                    y = h * (0.07f + 0.03f * playbackGain * sin(driftPhase))
                )
                val warmCenter = Offset(
                    x = w * (0.82f - 0.07f * playbackGain * sin(driftPhase * 0.8f)),
                    y = h * (0.14f + 0.035f * playbackGain * cos(driftPhase * 0.8f))
                )

                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(animatedCool.copy(alpha = coolAlpha), Color.Transparent),
                        center = coolCenter,
                        radius = size.maxDimension * (0.64f + 0.05f * playbackGain * breathe)
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(animatedWarm.copy(alpha = warmAlpha), Color.Transparent),
                        center = warmCenter,
                        radius = size.maxDimension * (0.54f + 0.05f * playbackGain * (1f - breathe))
                    )
                )
            }
    )
}

fun Modifier.animatedClickable(onClick: () -> Unit): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val view = LocalView.current

    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.92f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "click_scale"
    )

    this
        .minimumInteractiveComponentSize()
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .indication(
            interactionSource = interactionSource,
            indication = ripple(),
        )
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = {
                view.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
                onClick()
            }
        )
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun Modifier.animatedCombinedClickable(
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val view = LocalView.current

    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 620f
        ),
        label = "click_scale"
    )

    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .combinedClickable(
            interactionSource = interactionSource,
            indication = ripple(),
            onClick = {
                view.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
                onClick()
            },
            onLongClick = onLongClick?.let {
                {
                    view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                    it()
                }
            }
        )
}
