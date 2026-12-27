@file:OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)

package com.example.ecodot.ui.components
import com.example.ecodot.ui.theme.Add
import com.example.ecodot.ui.theme.ChevronRight
import com.example.ecodot.ui.theme.Close
import com.example.ecodot.ui.theme.Groups
import com.example.ecodot.ui.theme.MoreVert
import com.example.ecodot.ui.theme.MusicNote
import com.example.ecodot.ui.theme.Notifications
import com.example.ecodot.ui.theme.Person
import com.example.ecodot.ui.theme.PlaylistAdd
import com.example.ecodot.ui.theme.PoppinsFontFamily
import com.example.ecodot.ui.theme.Refresh
import com.example.ecodot.ui.theme.Settings
import com.example.ecodot.ui.theme.Shuffle
import com.example.ecodot.ui.theme.SystemUpdate

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.example.ecodot.data.local.prefs.ThemeColorSource
import com.example.ecodot.ui.theme.AestheticThemeSpec
import com.example.ecodot.ui.theme.EcoDotAmbientBackdrop
import com.example.ecodot.ui.theme.LocalAestheticThemeSpec
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import com.example.ecodot.ui.theme.RobotoFontFamily
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.ecodot.data.local.entities.Track
import com.example.ecodot.data.local.entities.UserProfile
import com.example.ecodot.data.remote.HomeChartPodcast
import com.example.ecodot.data.remote.HomeMediaItem
import com.example.ecodot.data.remote.HomeSection
import com.example.ecodot.data.remote.MediaType
import com.example.ecodot.data.remote.YouTubeParser
import com.example.ecodot.ui.theme.EcoDotRed
import com.example.ecodot.ui.theme.PlayArrow
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.theme.animatedCombinedClickable
import com.example.ecodot.ui.viewmodel.Album
import com.example.ecodot.ui.viewmodel.MusicViewModel
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import dev.chrisbanes.haze.HazeDefaults
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.hazeEffect
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.math.absoluteValue

/**
 * Rich frosted Liquid Glass surface modifier for floating Home top controls.
 *
 * Unlike plain transparent overlays, this combines Kyant Backdrop lens refraction, blur,
 * vibrancy, inner bevel reflection (`InnerShadow`), specular edge highlight (`Highlight`),
 * and a frosted smoked-glass tint + vertical sheen so controls remain visibly sculpted
 * over both dark obsidian and bright ambient artwork backgrounds.
 */
@Composable
fun Modifier.homeLiquidGlass(
    backdrop: Backdrop?,
    shape: Shape,
    surfaceTint: Color = Color.Black,
    surfaceAlpha: Float = 0.14f,
    specularAlpha: Float = 0.85f,
    frostSheenAlpha: Float = 0.0f,
    blurDp: Dp = 6.dp,
    pressedScaleTarget: Float = 0.96f,
    isPressed: Boolean = false
): Modifier {
    val glassEnabled = LocalLiquidGlassEnabled.current
    val glassTint = LocalLiquidGlassTint.current
    val tilt = LocalTiltState.current
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScaleTarget else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 520f),
        label = "home_glass_scale"
    )
    val sheenScale = if (glassEnabled) liquidGlassSheenScale(glassTint) else 1f
    val resolvedSpecular = (specularAlpha * sheenScale).coerceAtMost(0.95f)
    val resolvedFrost = (frostSheenAlpha * sheenScale).coerceAtMost(0.16f)
    val resolvedAlpha = if (glassEnabled) liquidGlassAlpha(surfaceAlpha, glassTint) else surfaceAlpha
    val resolvedBlur = if (glassEnabled) blurDp * liquidGlassBlurScale(glassTint) else blurDp

    val rimBrush = remember(tilt.tiltX, tilt.tiltY, resolvedSpecular) {
        createSpecularRimBrush(
            tiltX = tilt.tiltX,
            tiltY = tilt.tiltY,
            baseAlpha = resolvedSpecular * 0.68f,
            secondaryAlpha = 0.24f * sheenScale
        )
    }

    val scaled = this.scale(scale)

    if (!glassEnabled) {
        val matteBase = Color(0xFF1A1C22)
        val matteFill = if (surfaceTint == Color.Black || surfaceTint == Color.Transparent) {
            matteBase
        } else {
            androidx.compose.ui.graphics.lerp(
                matteBase,
                surfaceTint.copy(alpha = 1f),
                (surfaceAlpha * 0.9f).coerceIn(0.14f, 0.72f)
            )
        }
        return scaled
            .clip(shape)
            .background(matteFill, shape)
            .border(0.75.dp, Color(0xFF2B2F3A), shape)
    }

    if (backdrop == null) {
        return scaled
            .clip(shape)
            .background(surfaceTint.copy(alpha = liquidGlassAlpha(0.32f, glassTint)), shape)
            .border(0.9.dp, rimBrush, shape)
    }

    return scaled
        .drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            highlight = {
                Highlight(
                    style = HighlightStyle.Default(
                        angle = 45f + (tilt.tiltX * 28f) + (tilt.tiltY * 14f)
                    ),
                    width = 1.dp,
                    alpha = resolvedSpecular
                )
            },
            effects = {
                vibrancy()
                colorControls(
                    brightness = 0.05f,
                    contrast = 1f,
                    saturation = 1.5f
                )
                blur(resolvedBlur.toPx())
                if (size.minDimension > 2f) {
                    lens(
                        refractionHeight = size.minDimension / 4f,
                        refractionAmount = size.minDimension / 2f,
                        depthEffect = false
                    )
                }
            },
            onDrawSurface = {
                drawRect(surfaceTint.copy(alpha = resolvedAlpha))
                if (resolvedFrost > 0.005f) {
                    drawRect(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = resolvedFrost),
                                Color.Transparent
                            )
                        )
                    )
                }
            }
        )
}

/**
 * Silky frosted blurred header container displayed behind floating top bars (Home, Library, Search)
 * once the user scrolls down — powered by Haze `hazeEffect` (matching SimpMusic's `ultraThinBarStyle()`)
 * with smoothly interpolated blur radius and zero offscreen `AnimatedVisibility` layer glitches.
 * MUST be placed on a sibling of the [hazeState] source (`hazeSource`) to avoid RenderNode cycles.
 */
@Composable
fun Modifier.scrolledGlassHeader(
    backdrop: Backdrop?,
    hazeState: HazeState? = null,
    progress: Float = 1f,
    bottomLineColor: Color = Color.White.copy(alpha = 0.06f)
): Modifier {
    val p = progress.coerceIn(0f, 1f)
    if (p <= 0.01f) return this

    val glassEnabled = LocalLiquidGlassEnabled.current
    val glassTint = LocalLiquidGlassTint.current
    val tokens = LocalEcoDotThemeTokens.current

    if (!glassEnabled) {
        return this
            .background(tokens.background.copy(alpha = 0.94f * p))
            .drawWithContent {
                drawContent()
                drawLine(
                    color = tokens.borderSubtle.copy(alpha = p),
                    start = Offset(0f, size.height),
                    end = Offset(size.width, size.height),
                    strokeWidth = 0.6.dp.toPx()
                )
            }
    }

    val blurRadius = (26.dp * (0.85f + glassTint * 0.45f) * p).coerceIn(2.dp, 36.dp)
    val scrimAlpha = ((0.38f + glassTint * 0.28f) * p).coerceIn(0f, 0.72f)
    val baseFillAlpha = ((0.50f + glassTint * 0.22f) * p).coerceIn(0f, 0.80f)

    val blurMod = when {
        hazeState != null -> this.hazeEffect(
            state = hazeState,
            style = HazeStyle(
                backgroundColor = tokens.background.copy(alpha = baseFillAlpha),
                tint = HazeDefaults.tint(tokens.background.copy(alpha = scrimAlpha)),
                blurRadius = blurRadius,
                noiseFactor = 0.02f
            )
        )
        backdrop != null -> this.drawBackdrop(
            backdrop = backdrop,
            shape = { androidx.compose.ui.graphics.RectangleShape },
            effects = {
                vibrancy()
                colorControls(
                    brightness = 0.02f,
                    contrast = 1f,
                    saturation = 1.25f
                )
                blur(blurRadius.toPx())
            },
            onDrawSurface = {
                drawRect(tokens.background.copy(alpha = scrimAlpha))
            }
        )
        else -> this.background(tokens.background.copy(alpha = (0.84f * p)))
    }

    return blurMod.drawWithContent {
        drawContent()
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.04f * p),
                    Color.Transparent
                )
            )
        )
        drawLine(
            color = bottomLineColor.copy(alpha = bottomLineColor.alpha * p),
            start = Offset(0f, size.height),
            end = Offset(size.width, size.height),
            strokeWidth = 0.5.dp.toPx()
        )
    }
}

/**
 * Animated sweep-gradient rim stroke around active chips while Home refreshes or loads.
 */
@Composable
fun Modifier.homeLoadingRing(
    enabled: Boolean,
    shape: Shape
): Modifier {
    if (!enabled) return this
    val accent = LocalEcoDotThemeTokens.current.accent
    val transition = rememberInfiniteTransition(label = "chip_loading_ring")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 6.2831855f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring_phase"
    )
    return this.drawWithContent {
        drawContent()
        val radius = size.height / 2f
        val cx = size.width / 2f + kotlin.math.cos(phase) * (size.width * 0.35f)
        val cy = size.height / 2f + kotlin.math.sin(phase) * (size.height * 0.35f)
        drawRoundRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.92f),
                    accent.copy(alpha = 0.65f),
                    Color.White.copy(alpha = 0.08f)
                ),
                center = Offset(cx, cy),
                radius = size.maxDimension * 0.55f
            ),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius, radius),
            style = Stroke(width = 1.6.dp.toPx())
        )
    }
}

/**
 * Smooth DstIn edge fade for the scrollable Home chip strip (SimpMusic chipStripEdgeFades).
 */
fun Modifier.homeChipStripEdgeFades(
    width: Dp,
    start: () -> Float,
    end: () -> Float
): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val fadePx = width.toPx().coerceAtMost(size.width / 2f)
            val s = start()
            if (s > 0f) {
                drawRect(
                    brush = Brush.horizontalGradient(
                        colorStops = homeChipFadeStops(s, fadingOut = false),
                        startX = 0f,
                        endX = fadePx
                    ),
                    blendMode = BlendMode.DstIn
                )
            }
            val e = end()
            if (e > 0f) {
                drawRect(
                    brush = Brush.horizontalGradient(
                        colorStops = homeChipFadeStops(e, fadingOut = true),
                        startX = size.width - fadePx,
                        endX = size.width
                    ),
                    blendMode = BlendMode.DstIn
                )
            }
        }

private fun homeChipFadeStops(fade: Float, fadingOut: Boolean): Array<Pair<Float, Color>> =
    Array(25) { i ->
        val t = i / 24f
        val ramp = t * t * (3f - 2f * t)
        t to Color.Black.copy(alpha = 1f - fade * (if (fadingOut) ramp else 1f - ramp))
    }

/**
 * Circular Liquid Glass Account / Profile Button with SimpMusic greeting menu.
 */
@Composable
fun LiquidGlassProfileButton(
    userProfile: UserProfile?,
    username: String = "",
    isGuest: Boolean = false,
    unreadNotificationsCount: Int = 0,
    backdrop: Backdrop?,
    onOpenProfile: () -> Unit,
    onOpenNotifications: () -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onRefreshFeed: () -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onCheckUpdates: () -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onOpenSettings: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val greeting = remember(hour) {
        when (hour) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..21 -> "Good evening"
            else -> "Good night"
        }
    }
    val tokens = LocalEcoDotThemeTokens.current
    // Never display the user's real name — show public @username or neutral label only.
    val displayName = when {
        isGuest -> "Guest Listener"
        username.isNotBlank() -> "@${username.removePrefix("@")}"
        else -> "EcoDot Listener"
    }

    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .homeLiquidGlass(
                    backdrop = backdrop,
                    shape = CircleShape,
                    surfaceTint = Color.Black,
                    surfaceAlpha = 0.14f,
                    specularAlpha = 0.88f,
                    frostSheenAlpha = 0.0f,
                    blurDp = 5.5.dp,
                    isPressed = isPressed
                )
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = { menuExpanded = true }
                ),
            contentAlignment = Alignment.Center
        ) {
            if (!userProfile?.avatarUri.isNullOrEmpty()) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(userProfile?.avatarUri)
                        .size(160, 160)
                        .crossfade(true)
                        .build(),
                    contentDescription = "Profile",
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(2.dp)
                        .clip(CircleShape),
                    contentScale = ContentScale.Crop
                )
            } else {
                Icon(
                    imageVector = SimpIcons.Person,
                    contentDescription = "Profile",
                    tint = tokens.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        if (unreadNotificationsCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(tokens.accent)
                    .border(1.5.dp, tokens.background, CircleShape)
            )
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            modifier = Modifier
                .width(248.dp)
                .background(tokens.surfaceElevated)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        menuExpanded = false
                        onOpenProfile()
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(tokens.surfaceHighest),
                    contentAlignment = Alignment.Center
                ) {
                    if (!userProfile?.avatarUri.isNullOrEmpty()) {
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(userProfile?.avatarUri)
                                .size(160, 160)
                                .crossfade(true)
                                .build(),
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Icon(
                            imageVector = SimpIcons.Person,
                            contentDescription = null,
                            tint = tokens.accent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayName,
                        color = tokens.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = greeting,
                        color = tokens.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 1
                    )
                }
            }
            HorizontalDivider(color = tokens.borderSubtle)
            DropdownMenuItem(
                text = { Text("Profile & stats", color = tokens.textPrimary, fontSize = 14.sp) },
                leadingIcon = { Icon(SimpIcons.Person, null, tint = tokens.accent, modifier = Modifier.size(19.dp)) },
                onClick = {
                    menuExpanded = false
                    onOpenProfile()
                }
            )
            DropdownMenuItem(
                text = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Notifications", color = tokens.textPrimary, fontSize = 14.sp)
                        if (unreadNotificationsCount > 0) {
                            Surface(shape = CircleShape, color = tokens.accent) {
                                Text(
                                    text = unreadNotificationsCount.coerceAtMost(99).toString(),
                                    color = tokens.onAccent,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                },
                leadingIcon = { Icon(SimpIcons.Notifications, null, tint = tokens.accent, modifier = Modifier.size(19.dp)) },
                onClick = {
                    menuExpanded = false
                    onOpenNotifications()
                }
            )
        }
    }
}

/**
 * Liquid Glass [All] filter capsule.
 * Selected state uses luminous frosted lavender glass; unselected state renders deep frosted Liquid Glass.
 */
@Composable
fun LiquidGlassAllChip(
    isSelected: Boolean,
    isLoading: Boolean,
    backdrop: Backdrop?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = CircleShape
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val tokens = LocalEcoDotThemeTokens.current

    val selectedBg = MaterialTheme.colorScheme.primary
    val labelColor by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimary else Color.White.copy(alpha = 0.94f),
        animationSpec = tween(200),
        label = "all_chip_label"
    )
    val surfaceMod = if (isSelected) {
        Modifier
            .scale(if (isPressed) 0.96f else 1f)
            .clip(shape)
            .background(selectedBg, shape)
    } else {
        Modifier.homeLiquidGlass(
            backdrop = backdrop,
            shape = shape,
            surfaceTint = Color.Black,
            surfaceAlpha = 0.14f,
            specularAlpha = 0.88f,
            frostSheenAlpha = 0.0f,
            blurDp = 5.dp,
            isPressed = isPressed
        )
    }

    Box(
        modifier = modifier
            .height(34.dp)
            .homeLoadingRing(enabled = isLoading && isSelected, shape = shape)
            .then(surfaceMod)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "All",
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = RobotoFontFamily,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = 13.sp
            ),
            color = labelColor,
            maxLines = 1
        )
    }
}

/**
 * SimpMusic-style Expandable Compound Liquid Glass [Mood] capsule.
 * Transitions fluidly in one pill across Closed ("Mood"), Expanded ("Mood | Relax Sleep ..."),
 * and Folded ("Mood | Relax") with genuine Liquid Glass frost & refraction.
 */
@Composable
fun LiquidGlassMoodChip(
    selectedMood: String?,
    isExpanded: Boolean,
    isLoading: Boolean,
    options: List<String>,
    backdrop: Backdrop?,
    onExpandChange: (Boolean) -> Unit,
    onSelectMood: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = CircleShape
    val folded = !isExpanded && selectedMood != null
    val active = isExpanded || selectedMood != null

    var lastPicked by remember { mutableStateOf(selectedMood) }
    SideEffect { if (selectedMood != null) lastPicked = selectedMood }
    val pickedLabel = selectedMood ?: lastPicked.orEmpty()

    val tokens = LocalEcoDotThemeTokens.current
    val glassEnabled = LocalLiquidGlassEnabled.current
    val outerTint by animateColorAsState(
        targetValue = when {
            folded -> androidx.compose.ui.graphics.lerp(tokens.surfaceElevated, MaterialTheme.colorScheme.primary, 0.18f)
            isExpanded -> androidx.compose.ui.graphics.lerp(Color.Black, MaterialTheme.colorScheme.surfaceContainer, 0.45f)
            else -> Color.Black
        },
        animationSpec = tween(200),
        label = "mood_outer_tint"
    )
    val headTint by animateColorAsState(
        targetValue = if (active) MaterialTheme.colorScheme.primary else Color.Transparent,
        animationSpec = tween(200),
        label = "mood_head_tint"
    )
    val headTextColor by animateColorAsState(
        targetValue = if (active) MaterialTheme.colorScheme.onPrimary else Color.White.copy(alpha = 0.94f),
        animationSpec = tween(200),
        label = "mood_head_label"
    )

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    Row(
        modifier = modifier
            .height(34.dp)
            .homeLiquidGlass(
                backdrop = backdrop,
                shape = shape,
                surfaceTint = outerTint,
                surfaceAlpha = when {
                    !glassEnabled -> if (active) 0.55f else 0.35f
                    active -> 0.24f
                    else -> 0.14f
                },
                specularAlpha = if (folded) 0.55f else 0.88f,
                frostSheenAlpha = 0.0f,
                blurDp = 5.dp,
                isPressed = isPressed && !active
            )
            .homeLoadingRing(enabled = isLoading && selectedMood != null, shape = shape),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .padding(if (active) 2.dp else 0.dp)
                .clip(shape)
                .background(headTint, shape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = { onExpandChange(!isExpanded) }
                )
                .padding(horizontal = if (active) 13.dp else 15.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Mood",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = RobotoFontFamily,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    fontSize = 13.sp
                ),
                color = headTextColor,
                maxLines = 1
            )
        }

        AnimatedVisibility(
            visible = isExpanded,
            enter = expandHorizontally() + fadeIn(),
            exit = fadeOut() + shrinkHorizontally()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 2.dp, end = 6.dp)
            ) {
                options.forEach { mood ->
                    val isCurrent = selectedMood == mood
                    Box(
                        modifier = Modifier
                            .height(30.dp)
                            .clip(shape)
                            .background(
                                if (isCurrent) tokens.accent.copy(alpha = 0.22f) else Color.Transparent,
                                shape
                            )
                            .then(
                                if (isCurrent) Modifier.border(0.75.dp, tokens.accent.copy(alpha = 0.65f), shape)
                                else Modifier
                            )
                            .clickable { onSelectMood(mood) }
                            .padding(horizontal = 11.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = mood,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                                fontSize = 12.5.sp
                            ),
                            color = if (isCurrent) tokens.accent else tokens.textPrimary.copy(alpha = 0.88f),
                            maxLines = 1
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = folded,
            enter = expandHorizontally() + fadeIn(),
            exit = fadeOut() + shrinkHorizontally()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .clip(shape)
                    .clickable { onExpandChange(true) }
                    .padding(start = 10.dp, end = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = pickedLabel,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp
                    ),
                    color = tokens.accent,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Top-right Liquid Glass Action Pill containing [+] and [Settings].
 * Uses thick frosted glass optics with crisp icon contrast and press response.
 */
@Composable
fun LiquidGlassActionPill(
    backdrop: Backdrop?,
    onCreateClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = CircleShape
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val tokens = LocalEcoDotThemeTokens.current
    val snowEnabled = com.example.ecodot.ui.theme.LocalWinterSnowEnabled.current

    Box(modifier = modifier) {
    Row(
        modifier = Modifier
            .height(40.dp)
            .homeLiquidGlass(
                backdrop = backdrop,
                shape = shape,
                surfaceTint = Color.Black,
                surfaceAlpha = 0.14f,
                specularAlpha = 0.88f,
                frostSheenAlpha = 0.0f,
                blurDp = 5.5.dp,
                isPressed = isPressed
            )
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onCreateClick,
            modifier = Modifier.size(34.dp)
        ) {
            Icon(
                imageVector = SimpIcons.Add,
                contentDescription = "Create",
                tint = tokens.textPrimary,
                modifier = Modifier.size(20.dp)
            )
        }
        Box(
            modifier = Modifier
                .width(0.6.dp)
                .height(16.dp)
                .background(tokens.borderSubtle)
        )
        IconButton(
            onClick = onSettingsClick,
            modifier = Modifier.size(34.dp)
        ) {
            Icon(
                imageVector = SimpIcons.Settings,
                contentDescription = "Settings",
                tint = tokens.textPrimary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
    CapsuleSnowCap(
        cornerRadius = 20.dp,
        variant = 3,
        compact = true,
        enabled = snowEnabled,
        modifier = Modifier.matchParentSize()
    )
    }
}

/**
 * Ambient glow header backdrop combining SimpMusic's 25-degree dominant artwork gradient,
 * optional YouTube Home artwork background, mood glow orbs, and 24-stop S-curve scrim.
 */
@Composable
fun HomeAmbientBackground(
    activeMood: String?,
    heroColor: Color,
    headerImageUrl: String?,
    themeSpec: AestheticThemeSpec? = LocalAestheticThemeSpec.current
) {
    val tokens = LocalEcoDotThemeTokens.current
    val baseBg = tokens.background
    val useCuratedTheme = themeSpec != null &&
        themeSpec.source != ThemeColorSource.ALBUM_ART &&
        activeMood == null

    val (moodColor1, moodColor2, moodColor3) = when {
        activeMood != null -> when (activeMood.lowercase()) {
            "relax", "chill" -> Triple(Color(0xFF472C66), Color(0xFF213159), Color(0xFFD97736))
            "workout", "energize" -> Triple(Color(0xFFE63946), Color(0xFFFB8500), Color(0xFF3B82F6))
            "focus" -> Triple(Color(0xFF0077B6), Color(0xFF00B4D8), Color(0xFFF59E42))
            "romance" -> Triple(Color(0xFFE05780), Color(0xFF6366F1), Color(0xFFF59E42))
            "party" -> Triple(Color(0xFF7209B7), Color(0xFFF72585), Color(0xFF38BDF8))
            "sleep", "sad" -> Triple(Color(0xFF23324D), Color(0xFF10192D), Color(0xFF9E6B52))
            else -> Triple(heroColor, tokens.coolGradient, tokens.warmGradient)
        }
        useCuratedTheme -> {
            val spec = themeSpec
            Triple(spec.coolGlowColor, spec.warmGlowColor, spec.accentColor)
        }
        else -> {
            Triple(tokens.coolGradient, tokens.warmGradient, lerp(heroColor, tokens.accent, 0.45f))
        }
    }

    val color1 by animateColorAsState(moodColor1, tween(650), label = "ambient_c1")
    val color2 by animateColorAsState(moodColor2, tween(650), label = "ambient_c2")
    val color3 by animateColorAsState(moodColor3, tween(650), label = "ambient_c3")
    val playGain by animateFloatAsState(
        targetValue = if (tokens.isPlaying) 1f else 0f,
        animationSpec = tween(900, easing = FastOutSlowInEasing),
        label = "home_ambient_play_gain"
    )
    var bgImageFailed by remember(headerImageUrl) { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(450.dp)
    ) {
        if (!useCuratedTheme && !headerImageUrl.isNullOrBlank() && !bgImageFailed && activeMood == null) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(headerImageUrl)
                    .size(480, 480)
                    .crossfade(180)
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onError = { bgImageFailed = true },
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .angledGradientBackground(
                        listOf(baseBg.copy(alpha = 0.62f), baseBg),
                        25f
                    )
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .angledGradientBackground(
                        listOf(color1.copy(alpha = 0.44f + 0.14f * playGain), baseBg),
                        25f
                    )
            )
        }

        EcoDotAmbientBackdrop(
            isPlaying = tokens.isPlaying,
            coolColorOverride = color1,
            warmColorOverride = color2,
            topIntensity = 1.05f,
            drawBaseBackground = false,
            modifier = Modifier.fillMaxSize()
        )

        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val c3 = Offset(w * 0.52f, h * 0.36f)
                    val r3 = w * 0.42f
                    val b3 = Brush.radialGradient(
                        colors = listOf(color3.copy(alpha = 0.18f + 0.08f * playGain), Color.Transparent),
                        center = c3,
                        radius = r3
                    )
                    val showPalm = activeMood?.equals("relax", true) == true || activeMood?.equals("chill", true) == true
                    val palmRight = if (showPalm) {
                        Path().apply {
                            moveTo(w * 0.75f, 0f)
                            quadraticTo(w * 0.88f, h * 0.12f, w, h * 0.08f)
                            quadraticTo(w * 0.90f, h * 0.22f, w, h * 0.25f)
                            quadraticTo(w * 0.82f, h * 0.18f, w * 0.85f, h * 0.32f)
                            quadraticTo(w * 0.75f, h * 0.16f, w * 0.70f, h * 0.24f)
                            close()
                        }
                    } else null
                    val palmTint = Color.Black.copy(alpha = 0.40f)

                    onDrawBehind {
                        drawCircle(brush = b3, center = c3, radius = r3)
                        if (palmRight != null) {
                            drawPath(palmRight, palmTint)
                        }
                    }
                }
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.58f)
                .align(Alignment.BottomCenter)
                .background(artworkScrimBrush(baseBg))
        )
    }
}

/**
 * SimpMusic HomeSectionHeader: optional circular topic/artist avatar, eyebrow strapline,
 * bold title, and compact "More" / "Play all" action pill on the right.
 */
fun shortenHomeSectionTitle(raw: String): String {
    val trimmed = raw.trim().replace(Regex("\\s+"), " ")
    if (trimmed.isEmpty()) return trimmed
    val lower = trimmed.lowercase()
    return when {
        lower.startsWith("trending in ") -> "Trending"
        lower == "trending music videos" || lower == "music video" -> "Music Videos"
        lower == "your daily discover" || lower == "daily discover" -> "Daily Discover"
        lower == "weekly top podcast shows" -> "Top Podcasts"
        lower == "your on repeat mix" -> "On Repeat"
        lower == "albums in library" -> "Your Albums"
        lower == "moods & moments" || lower == "moods and moments" -> "Moods"
        lower == "trending community playlists" -> "Community Playlists"
        lower == "video charts" -> "Video Charts"
        lower == "top artists" -> "Top Artists"
        lower == "quick picks" -> "Quick Picks"
        lower == "recently played" -> "Recently Played"
        lower == "romance right now" -> "Romance"
        else -> trimmed
            .replace(Regex("""(?i)\s+(for you|you might like|in your area|right now)$"""), "")
            .replace(Regex("""(?i)^weekly top\s+"""), "Top ")
            .replace(Regex("""(?i)^your\s+"""), "")
            .trim()
            .ifEmpty { trimmed }
    }
}

@Composable
fun SimpSectionHeader(
    title: String,
    eyebrow: String? = null,
    avatarUrl: String? = null,
    topPadding: Dp = 18.dp,
    actionText: String? = null,
    onHeaderClick: (() -> Unit)? = null,
    onActionClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val tokens = LocalEcoDotThemeTokens.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = topPadding, bottom = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f, fill = false)
                .clip(RoundedCornerShape(8.dp))
                .then(if (onHeaderClick != null) Modifier.clickable { onHeaderClick() } else Modifier),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!avatarUrl.isNullOrBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(avatarUrl)
                        .size(144, 144)
                        .crossfade(true)
                        .build(),
                    contentDescription = null,
                    modifier = Modifier
                        .padding(end = 10.dp)
                        .size(34.dp)
                        .clip(CircleShape)
                        .border(0.75.dp, tokens.borderSubtle, CircleShape),
                    contentScale = ContentScale.Crop
                )
            }
            Column {
                if (!eyebrow.isNullOrBlank()) {
                    Text(
                        text = eyebrow.uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = PoppinsFontFamily,
                            letterSpacing = 0.45.sp,
                            fontWeight = FontWeight.Normal,
                            fontSize = 11.sp
                        ),
                        color = tokens.textMuted,
                        maxLines = 1,
                        modifier = Modifier.ecoMarquee()
                    )
                    Spacer(modifier = Modifier.height(1.dp))
                }
                Text(
                    text = shortenHomeSectionTitle(title),
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontFamily = PoppinsFontFamily,
                        fontSize = 22.sp,
                        lineHeight = 26.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.3).sp
                    ),
                    color = tokens.textPrimary,
                    maxLines = 1,
                    modifier = Modifier.ecoMarquee()
                )
            }
        }

        if (!actionText.isNullOrBlank() && onActionClick != null) {
            Box(
                modifier = Modifier
                    .padding(start = 8.dp)
                    .clip(CircleShape)
                    .background(tokens.surfaceElevated.copy(alpha = 0.72f))
                    .border(0.75.dp, tokens.borderSubtle, CircleShape)
                    .clickable { onActionClick() }
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = actionText,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = tokens.textPrimary.copy(alpha = 0.88f),
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Artwork image with warm/cool atmospheric placeholder backing, progressive thumbnail
 * fallback retry on 404 (e.g. `maxresdefault.jpg` -> `sddefault.jpg` -> `hqdefault.jpg`),
 * and monogram/music crest fallback so cards never show flat blank boxes.
 */
@Composable
fun ResilientHomeImage(
    url: String?,
    contentDescription: String?,
    fallbackLabel: String = "",
    isCircular: Boolean = false,
    requestWidth: Int = 420,
    requestHeight: Int = 420,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val tokens = LocalEcoDotThemeTokens.current
    var resolvedUrl by remember(url) { mutableStateOf(url?.takeIf { it.isNotBlank() }) }
    var failed by remember(url) { mutableStateOf(url.isNullOrBlank()) }

    val imageRequest = remember(resolvedUrl, requestWidth, requestHeight, context) {
        resolvedUrl?.let { valid ->
            ImageRequest.Builder(context)
                .data(valid)
                .size(requestWidth, requestHeight)
                .diskCachePolicy(CachePolicy.ENABLED)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .crossfade(true)
                .listener(
                    onSuccess = { _, _ -> failed = false },
                    onError = { _, _ ->
                        val downgraded = YouTubeParser.getFallbackThumbUrl(resolvedUrl)
                        if (!downgraded.isNullOrBlank() && downgraded != resolvedUrl) {
                            resolvedUrl = downgraded
                        } else {
                            failed = true
                        }
                    }
                )
                .build()
        }
    }

    Box(
        modifier = modifier.background(
            Brush.linearGradient(
                colors = listOf(
                    tokens.coolGradient.copy(alpha = 0.22f),
                    tokens.surfaceElevated,
                    tokens.warmGradient.copy(alpha = 0.16f)
                )
            )
        ),
        contentAlignment = Alignment.Center
    ) {
        val initial = remember(fallbackLabel) {
            fallbackLabel.trim().firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString().orEmpty()
        }
        if (failed || imageRequest == null) {
            if (isCircular && initial.isNotBlank()) {
                Text(
                    text = initial,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = tokens.textPrimary.copy(alpha = 0.85f)
                )
            } else {
                Icon(
                    imageVector = SimpIcons.MusicNote,
                    contentDescription = null,
                    tint = tokens.textMuted.copy(alpha = 0.65f),
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        if (imageRequest != null && !failed) {
            AsyncImage(
                model = imageRequest,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/**
 * Centered Hero Discover Carousel matching SimpMusic's HomeDiscoverSection ("Your daily discover").
 * Shows large rounded cards with neighboring previews, smooth dark gradient scrim,
 * editorial badge, song title + artist subtitle, and glowing one-tap Play button.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeDiscoverHeroCarousel(
    items: List<HomeMediaItem>,
    onItemClick: (HomeMediaItem) -> Unit,
    onItemLongClick: (HomeMediaItem) -> Unit,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return
    val pagerState = rememberPagerState(pageCount = { items.size })
    val scope = rememberCoroutineScope()
    val tokens = LocalEcoDotThemeTokens.current

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val heroWidth = (maxWidth * 0.78f).coerceAtMost(336.dp)
        val sidePadding = ((maxWidth - heroWidth) / 2f).coerceAtLeast(16.dp)

        HorizontalPager(
            state = pagerState,
            pageSize = PageSize.Fixed(heroWidth),
            pageSpacing = 12.dp,
            contentPadding = PaddingValues(horizontal = sidePadding),
            modifier = Modifier
                .fillMaxWidth()
                .height(276.dp)
        ) { page ->
            val item = items[page]
    val isCentered = page == pagerState.currentPage
            val haptic = LocalHapticFeedback.current

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).absoluteValue
                        val scale = (1f - (pageOffset * 0.08f)).coerceIn(0.90f, 1f)
                        val cardAlpha = (1f - (pageOffset * 0.25f)).coerceIn(0.68f, 1f)
                        scaleX = scale
                        scaleY = scale
                        alpha = cardAlpha
                    }
                    .clip(RoundedCornerShape(26.dp))
                    .background(tokens.surface)
                    .combinedClickable(
                        onClick = {
                            if (isCentered) {
                                onItemClick(item)
                            } else {
                                scope.launch { pagerState.animateScrollToPage(page) }
                            }
                        },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onItemLongClick(item)
                        }
                    )
            ) {
                ResilientHomeImage(
                    url = item.thumbnailUrl,
                    contentDescription = item.title,
                    fallbackLabel = item.title,
                    requestWidth = 720,
                    requestHeight = 720,
                    modifier = Modifier.fillMaxSize()
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            smoothScrimBrush(
                                from = Color.Transparent,
                                to = Color.Black.copy(alpha = 0.86f),
                                startFraction = 0.34f
                            )
                        )
                )

                if (item.isLive) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(14.dp)
                    ) {
                        HomeLiveBadge()
                    }
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 18.dp, end = 68.dp, bottom = 18.dp)
                ) {
                    if (item.isExplicit) {
                        ExplicitBadge(modifier = Modifier.padding(bottom = 4.dp))
                    }
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = PoppinsFontFamily,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 22.sp,
                            letterSpacing = (-0.2).sp
                        ),
                        color = tokens.textPrimary,
                        maxLines = 1,
                        modifier = Modifier.fillMaxWidth().ecoMarquee()
                    )
                    if (item.subtitle.isNotBlank()) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = item.subtitle,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = PoppinsFontFamily,
                                fontSize = 12.sp
                            ),
                            color = tokens.textSecondary,
                            maxLines = 1,
                            modifier = Modifier.fillMaxWidth().ecoMarquee()
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp)
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(tokens.accent, tokens.warmGradient.copy(alpha = 0.90f))
                            )
                        )
                        .clickable { onItemClick(item) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = SimpIcons.PlayArrow,
                        contentDescription = "Play",
                        tint = tokens.onAccent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

/**
 * Circular Artist card matching SimpMusic's HomeItemArtist with dual-tone orbital ring.
 */
@Composable
fun HomeArtistCard(
    item: HomeMediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalEcoDotThemeTokens.current
    Column(
        modifier = modifier
            .width(136.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(128.dp)
                .clip(CircleShape)
        ) {
            ResilientHomeImage(
                url = item.thumbnailUrl,
                contentDescription = item.title,
                fallbackLabel = item.title,
                isCircular = true,
                requestWidth = 420,
                requestHeight = 420,
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.titleSmall.copy(
                fontFamily = PoppinsFontFamily,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = (-0.05).sp
            ),
            color = tokens.textPrimary,
            maxLines = 1,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().ecoMarquee()
        )
        if (item.subtitle.isNotBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = item.subtitle,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = PoppinsFontFamily,
                    fontSize = 11.5.sp
                ),
                color = tokens.textSecondary,
                maxLines = 1,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().ecoMarquee()
            )
        }
    }
}

/**
 * Ranked 16:9 Video Chart card with frosted rank badge, vignette, and resilient artwork.
 */
@Composable
fun RankedVideoChartCard(
    video: HomeMediaItem,
    rank: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalEcoDotThemeTokens.current
    val rankColor = when (rank) {
        1 -> Color(0xFFFFD54F)
        2 -> Color(0xFFE0E0E0)
        3 -> Color(0xFFFFB74D)
        else -> tokens.accent
    }
    Column(
        modifier = modifier
            .width(254.dp)
            .clickable(onClick = onClick)
            .padding(bottom = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(142.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(tokens.surface)
        ) {
            ResilientHomeImage(
                url = video.thumbnailUrl,
                contentDescription = video.title,
                fallbackLabel = video.title,
                requestWidth = 640,
                requestHeight = 360,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.25f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.45f)
                            )
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(9.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.62f))
                    .padding(horizontal = 9.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "#$rank",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = rankColor
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(9.dp)
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.68f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = SimpIcons.PlayArrow,
                    contentDescription = "Watch",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(rankColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = rank.toString(),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = rankColor
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = PoppinsFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        letterSpacing = (-0.05).sp
                    ),
                    color = tokens.textPrimary,
                    maxLines = 1,
                    modifier = Modifier.fillMaxWidth().ecoMarquee()
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = video.subtitle.ifBlank { "YouTube Music" },
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = PoppinsFontFamily,
                        fontSize = 12.sp
                    ),
                    color = tokens.textSecondary,
                    maxLines = 1,
                    modifier = Modifier.fillMaxWidth().ecoMarquee()
                )
            }
        }
    }
}

/**
 * Rich ranked row inside 3-row horizontal grids (Top Artists and Weekly Top Podcasts).
 * Features layered card surface, podium highlights, glowing artist ring, and monogram fallback.
 */
@Composable
fun RankedChartRow(
    rank: String,
    title: String,
    subtitle: String,
    thumbnailUrl: String,
    isCircularThumbnail: Boolean,
    itemWidth: Dp,
    onClick: () -> Unit
) {
    val thumbShape = if (isCircularThumbnail) CircleShape else RoundedCornerShape(10.dp)
    val tokens = LocalEcoDotThemeTokens.current
    val rankNum = rank.trim().toIntOrNull() ?: 99
    val isPodium = rankNum in 1..3
    val rankTint = when (rankNum) {
        1 -> Color(0xFFFFD54F)
        2 -> Color(0xFFE0E0E0)
        3 -> Color(0xFFFFB74D)
        else -> tokens.textSecondary
    }
    val cardShape = RoundedCornerShape(14.dp)

    Row(
        modifier = Modifier
            .width(itemWidth)
            .height(68.dp)
            .clip(cardShape)
            .background(
                Brush.horizontalGradient(
                    colors = if (isPodium) {
                        listOf(
                            tokens.surfaceElevated.copy(alpha = 0.80f),
                            tokens.surface.copy(alpha = 0.56f)
                        )
                    } else {
                        listOf(
                            tokens.surface.copy(alpha = 0.56f),
                            tokens.surface.copy(alpha = 0.36f)
                        )
                    }
                )
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(28.dp)
                .height(26.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (isPodium) rankTint.copy(alpha = 0.14f) else Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = rank,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = if (isPodium) 14.5.sp else 14.sp,
                    fontWeight = if (isPodium) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = rankTint,
                textAlign = TextAlign.Center
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        ResilientHomeImage(
            url = thumbnailUrl,
            contentDescription = title,
            fallbackLabel = title,
            isCircular = isCircularThumbnail,
            requestWidth = 220,
            requestHeight = 220,
            modifier = Modifier
                .size(50.dp)
                .clip(thumbShape)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = PoppinsFontFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = tokens.textPrimary,
                maxLines = 1,
                modifier = Modifier.fillMaxWidth().ecoMarquee()
            )
            if (subtitle.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = PoppinsFontFamily,
                        fontSize = 12.sp
                    ),
                    color = tokens.textSecondary,
                    maxLines = 1,
                    modifier = Modifier.fillMaxWidth().ecoMarquee()
                )
            }
        }
        Icon(
            imageVector = SimpIcons.ChevronRight,
            contentDescription = null,
            tint = tokens.textMuted.copy(alpha = 0.6f),
            modifier = Modifier.size(18.dp)
        )
    }
}

/**
 * Enhanced Quick Picks Row with subtle glass card surface, glowing playing state,
 * marquee title/artist, playing equalizer bars, and trailing options menu trigger.
 */
@Composable
fun SimpQuickPicksRowItem(
    track: Track,
    isPlaying: Boolean,
    itemWidth: Dp,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onAddToQueue: (() -> Unit)? = null
) {
    val tokens = LocalEcoDotThemeTokens.current
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.975f else 1f,
        animationSpec = spring(dampingRatio = 1.0f, stiffness = 620f),
        label = "qp_press_scale"
    )
    val rowShape = RoundedCornerShape(13.dp)
    Row(
        modifier = Modifier
            .width(itemWidth)
            .height(60.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(rowShape)
            .background(
                if (isPlaying) tokens.surfaceElevated.copy(alpha = 0.88f)
                else tokens.surface.copy(alpha = 0.44f)
            )
            .then(
                if (isPlaying) {
                    Modifier.border(0.9.dp, tokens.accent.copy(alpha = 0.55f), rowShape)
                } else Modifier
            )
            .combinedClickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                },
                onClick = onClick
            )
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ResilientHomeImage(
            url = track.albumArtUri,
            contentDescription = track.title,
            fallbackLabel = track.title,
            requestWidth = 200,
            requestHeight = 200,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(9.dp))
                .then(
                    if (isPlaying) Modifier.border(1.dp, tokens.accent.copy(alpha = 0.75f), RoundedCornerShape(9.dp))
                    else Modifier
                )
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = PoppinsFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.5.sp,
                    letterSpacing = (-0.05).sp
                ),
                color = if (isPlaying) tokens.accent else tokens.textPrimary,
                maxLines = 1,
                modifier = Modifier
                    .fillMaxWidth()
                    .ecoMarquee()
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (track.isExplicit || track.title.contains("explicit", true)) {
                    ExplicitBadge(modifier = Modifier.padding(end = 5.dp))
                }
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = PoppinsFontFamily,
                        fontSize = 11.5.sp
                    ),
                    color = tokens.textSecondary,
                    maxLines = 1,
                    modifier = Modifier.fillMaxWidth().ecoMarquee()
                )
            }
        }
        if (isPlaying) {
            Spacer(modifier = Modifier.width(6.dp))
            HomeMiniEqualizerBars(color = tokens.accent, modifier = Modifier.padding(end = 4.dp))
        }
        if (onAddToQueue != null) {
            val haptic = LocalHapticFeedback.current
            IconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onAddToQueue()
                },
                modifier = Modifier.size(30.dp)
            ) {
                Icon(
                    imageVector = SimpIcons.PlaylistAdd,
                    contentDescription = "Add to queue",
                    tint = tokens.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        IconButton(
            onClick = onLongClick,
            modifier = Modifier.size(32.dp)
        ) {
            Icon(
                imageVector = SimpIcons.MoreVert,
                contentDescription = "Track options",
                tint = tokens.textMuted,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun HomeMiniEqualizerBars(modifier: Modifier = Modifier, color: Color = LocalEcoDotThemeTokens.current.accent) {
    val infiniteTransition = rememberInfiniteTransition(label = "eq_bars")
    val h1 by infiniteTransition.animateFloat(
        initialValue = 0.25f, targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(420, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "h1"
    )
    val h2 by infiniteTransition.animateFloat(
        initialValue = 0.95f, targetValue = 0.2f,
        animationSpec = infiniteRepeatable(tween(360, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "h2"
    )
    val h3 by infiniteTransition.animateFloat(
        initialValue = 0.35f, targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(510, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "h3"
    )

    Row(
        modifier = modifier.size(width = 14.dp, height = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        Box(modifier = Modifier.weight(1f).fillMaxHeight().graphicsLayer { transformOrigin = TransformOrigin(0.5f, 1f); scaleY = h1 }.clip(RoundedCornerShape(1.dp)).background(color))
        Box(modifier = Modifier.weight(1f).fillMaxHeight().graphicsLayer { transformOrigin = TransformOrigin(0.5f, 1f); scaleY = h2 }.clip(RoundedCornerShape(1.dp)).background(color))
        Box(modifier = Modifier.weight(1f).fillMaxHeight().graphicsLayer { transformOrigin = TransformOrigin(0.5f, 1f); scaleY = h3 }.clip(RoundedCornerShape(1.dp)).background(color))
    }
}

/**
 * Live Red Badge matching YouTube Music & SimpMusic LiveBadge.
 */
@Composable
fun HomeLiveBadge(modifier: Modifier = Modifier) {
    Text(
        text = "LIVE",
        color = Color.White,
        fontSize = 9.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier
            .clip(RoundedCornerShape(3.dp))
            .background(Color(0xFFCC0000))
            .padding(horizontal = 4.dp, vertical = 1.dp)
    )
}

/**
 * Skeleton Loading Shimmer matching SimpMusic's HomeShimmer.
 */
@Composable
fun HomeFeedShimmer(modifier: Modifier = Modifier) {
    Column(modifier = modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Box(
            modifier = Modifier
                .width(170.dp)
                .height(24.dp)
                .clip(RoundedCornerShape(8.dp))
                .simpShimmer()
        )
        Spacer(modifier = Modifier.height(14.dp))
        LazyRow(
            userScrollEnabled = false,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(4) {
                Column(modifier = Modifier.width(148.dp)) {
                    Box(
                        modifier = Modifier
                            .size(148.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .simpShimmer()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .width(120.dp)
                            .height(14.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .simpShimmer()
                    )
                    Spacer(modifier = Modifier.height(5.dp))
                    Box(
                        modifier = Modifier
                            .width(88.dp)
                            .height(12.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .simpShimmer()
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(26.dp))
        Box(
            modifier = Modifier
                .width(140.dp)
                .height(24.dp)
                .clip(RoundedCornerShape(8.dp))
                .simpShimmer()
        )
        Spacer(modifier = Modifier.height(12.dp))
        repeat(4) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .simpShimmer()
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.68f)
                            .height(14.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .simpShimmer()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.45f)
                            .height(12.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .simpShimmer()
                    )
                }
            }
        }
    }
}

/**
 * SimpMusic-style Create Action Sheet opened from top-right [+] button.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeCreateActionBottomSheet(
    onDismiss: () -> Unit,
    onCreatePlaylist: () -> Unit,
    onInviteFriendsJam: () -> Unit = {},
    onShuffleQuickPicks: () -> Unit,
    onRefreshFeed: () -> Unit
) {
    val tokens = LocalEcoDotThemeTokens.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = tokens.surface,
        contentColor = tokens.textPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = "Create",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp
                ),
                color = tokens.textPrimary,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            HomeCreateSheetRow(
                icon = SimpIcons.Groups,
                title = "Invite friends & Jam",
                subtitle = "Search friends by @username & listen together from anywhere",
                onClick = {
                    onDismiss()
                    onInviteFriendsJam()
                }
            )
            HomeCreateSheetRow(
                icon = SimpIcons.PlaylistAdd,
                title = "Local playlist",
                subtitle = "Create a custom playlist stored on your device",
                onClick = {
                    onDismiss()
                    onCreatePlaylist()
                }
            )
            HomeCreateSheetRow(
                icon = SimpIcons.Shuffle,
                title = "Play Instant Radio",
                subtitle = "Start a shuffled queue from your current Quick picks",
                onClick = {
                    onDismiss()
                    onShuffleQuickPicks()
                }
            )
            HomeCreateSheetRow(
                icon = SimpIcons.Refresh,
                title = "Refresh YouTube Music Feed",
                subtitle = "Pull fresh recommendations, videos & charts",
                onClick = {
                    onDismiss()
                    onRefreshFeed()
                }
            )
        }
    }
}

@Composable
private fun HomeCreateSheetRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val tokens = LocalEcoDotThemeTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(tokens.surfaceElevated)
                .border(0.75.dp, tokens.borderSubtle, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(21.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = tokens.textPrimary,
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = tokens.textSecondary,
                fontSize = 12.5.sp
            )
        }
    }
}

/**
 * Interactive Bottom Sheet displaying live Mood / Genre / "More" shelf playlists & tracks.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeBrowseSheet(
    state: MusicViewModel.BrowseSheetUiState,
    onDismiss: () -> Unit,
    onApplyMoodFilter: ((String) -> Unit)? = null,
    onItemClick: (HomeMediaItem) -> Unit,
    onItemLongClick: (HomeMediaItem) -> Unit
) {
    if (!state.isVisible) return
    val tokens = LocalEcoDotThemeTokens.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = tokens.surface,
        contentColor = tokens.textPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.84f)
                .padding(bottom = 16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.title,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 20.sp
                        ),
                        color = tokens.textPrimary,
                        maxLines = 1,
                        modifier = Modifier.fillMaxWidth().ecoMarquee()
                    )
                    Text(
                        text = "YouTube Music",
                        color = tokens.textSecondary,
                        fontSize = 12.sp
                    )
                }
                if (!state.moodFilterName.isNullOrBlank() && onApplyMoodFilter != null) {
                    Box(
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .clip(CircleShape)
                            .background(tokens.accent)
                            .clickable {
                                val m = state.moodFilterName
                                onDismiss()
                                onApplyMoodFilter(m)
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "Filter Home",
                            color = tokens.onAccent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(SimpIcons.Close, contentDescription = "Close", tint = tokens.textSecondary)
                }
            }

            HorizontalDivider(color = tokens.borderSubtle)

            if (state.isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = tokens.accent)
                }
            } else if (state.sections.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No items available right now.",
                        color = tokens.textSecondary,
                        fontSize = 14.sp
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 28.dp)
                ) {
                    state.sections.forEachIndexed { idx, section ->
                        item(key = "browse_sec_${section.title}_$idx") {
                            SimpSectionHeader(
                                title = section.title,
                                eyebrow = section.strapline
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(section.items, key = { "${it.id}_${it.title}" }) { item ->
                                    Column(
                                        modifier = Modifier
                                            .width(if (item.aspectRatio > 1.2f) 220.dp else 140.dp)
                                            .combinedClickable(
                                                onClick = { onItemClick(item) },
                                                onLongClick = { onItemLongClick(item) }
                                            )
                                            .padding(bottom = 2.dp)
                                    ) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(LocalContext.current)
                                                .data(item.thumbnailUrl)
                                                .size(480, 480)
                                                .crossfade(true)
                                                .build(),
                                            contentDescription = item.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(if (item.aspectRatio > 1.2f) 124.dp else 140.dp)
                                                .clip(if (item.type == MediaType.ARTIST) CircleShape else RoundedCornerShape(12.dp))
                                                .background(tokens.surfaceElevated)
                                                .border(0.75.dp, tokens.borderSubtle, if (item.type == MediaType.ARTIST) CircleShape else RoundedCornerShape(12.dp))
                                        )
                                        Spacer(modifier = Modifier.height(7.dp))
                                        Text(
                                            text = item.title,
                                            color = tokens.textPrimary,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 13.5.sp,
                                            maxLines = 1,
                                            modifier = Modifier.fillMaxWidth().ecoMarquee()
                                        )
                                        if (item.subtitle.isNotBlank()) {
                                            Text(
                                                text = item.subtitle,
                                                color = tokens.textSecondary,
                                                fontSize = 11.5.sp,
                                                maxLines = 1,
                                                modifier = Modifier.fillMaxWidth().ecoMarquee()
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
